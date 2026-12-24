"""Sparta session with opt-in enrollment and a fixed set of read queries."""
import asyncio
import json
import os
import secrets
from contextlib import suppress
from datetime import datetime, timezone
from pathlib import Path
from tempfile import NamedTemporaryFile

from bleak import BleakClient, BleakScanner
from bleak.exc import BleakDeviceNotFoundError, BleakError

from .crypto import SecuredStream, build_authenticate_payload, build_challenge_payload
from .protocol import decode_payload, decode_protocol_version

STREAM_TX = "151c1001-4580-4111-9ca1-5056f3454fbc"
STREAM_RX = "151c1002-4580-4111-9ca1-5056f3454fbc"


class KeyStore:
    def __init__(self, path="secrets/up3_key.json"):
        self.path = Path(path)

    def _devices(self):
        try:
            devices = json.loads(self.path.read_text(encoding="utf-8"))["devices"]
        except FileNotFoundError:
            return {}
        if not isinstance(devices, dict):
            raise ValueError("Invalid device store")
        return devices

    def load(self, address: str) -> bytes | None:
        devices = self._devices()
        if address.upper() not in devices:
            return None
        key = bytes.fromhex(devices[address.upper()]["key_hex"])
        if len(key) != 16:
            raise ValueError("Invalid stored key length")
        return key

    def save(self, address: str, key: bytes) -> None:
        if len(key) != 16:
            raise ValueError("Invalid key length")
        devices = self._devices()
        devices[address.upper()] = dict(key_hex=key.hex(), created_at=datetime.now(timezone.utc).isoformat())
        self.path.parent.mkdir(parents=True, exist_ok=True, mode=0o700)
        temp = NamedTemporaryFile("w", dir=self.path.parent, delete=False, encoding="utf-8")
        try:
            with temp:
                json.dump(dict(devices=devices), temp, indent=2)
            os.replace(temp.name, self.path)
        finally:
            Path(temp.name).unlink(missing_ok=True)


class _Session:
    def __init__(self, client, report):
        self.client = client
        self.report = report
        self.tx_seq = 0
        self.counter = 0xFA
        self.tx_stream = self.rx_stream = None
        self.buffer = bytearray()
        self.header = None
        self.pending = None
        self.private = set()

    def _take(self, n):
        chunk = bytes(self.buffer[:n])
        del self.buffer[:n]
        return self.rx_stream.xor(chunk) if self.rx_stream else chunk

    def on_indication(self, sender, packet):
        if not packet:
            return
        if self.pending and self.op == 0x03 and not self.pending.done():
            self.exchange_rx.append(bytes(packet))
        self.buffer.extend(packet[1:])
        while True:
            if self.header is None:
                if len(self.buffer) < 4:
                    return
                self.header = self._take(4)
            kind, status, counter, size = self.header
            if len(self.buffer) < size:
                return
            data = self._take(size)
            self.header = None
            self._dispatch(kind, status, counter, data)

    def _dispatch(self, kind, status, counter, data):
        active = self.pending and not self.pending.done() and counter == self.counter
        wrapped = kind in (0xFD, 0xFC, 0xFE)
        direct = active and (self.op, kind) in ((0x35, 0x32), (0xC4, 0xC4))
        if not wrapped:
            try:
                item = decode_payload(kind, data)
            except ValueError:
                item = dict(opcode=kind, error="Invalid payload length")
            self.report["unsolicited"].append(dict(item, status=status, tx_counter=counter))
        if not active or not (wrapped or direct):
            return

        if kind == 0xFD:
            self.parts.clear()
        self.parts.extend(data)
        if not status and kind in (0xFD, 0xFC):
            return
        payload = bytes(self.parts)
        # Another frame can follow in the same callback, before request() resumes.
        if self.op == 0x06 and not status and len(payload) == 16:
            self.private.add(payload.hex())
            self.rx_stream = SecuredStream(payload, self.key)
        self.pending.set_result((status, payload))

    async def request(self, op, payload=b"", timeout=5.0):
        if op not in (0, 3, 4, 5, 6, 0x35, 0xC4):
            raise ValueError("Unsupported operation")
        self.op = op
        self.parts = bytearray()
        self.exchange_rx = []
        self.pending = asyncio.get_running_loop().create_future()
        frame = bytes((op, 0, self.counter, len(payload))) + payload
        for start in range(0, len(frame), 19):
            chunk = frame[start:start+19]
            if self.tx_stream:
                chunk = self.tx_stream.xor(chunk)
            packet = bytes((self.tx_seq,)) + chunk
            self.tx_seq = (self.tx_seq + 1) & 255
            await self.client.write_gatt_char(STREAM_TX, packet, response=True)
            if self.pending.done():
                break
        status, result = await asyncio.wait_for(self.pending, timeout)
        self.counter = (self.counter + 1) & 255
        if status:
            if op == 3:
                # An echoed key may straddle packet sequence bytes.
                joined = b"".join(packet[1:] for packet in self.exchange_rx)
                raw = b"".join(self.exchange_rx).hex()
                if payload in joined or payload in result:
                    raw = "[redacted]"
                self.report.update(stage="key_exchange_failed", raw_rx_hex=raw)
            self.report.update(status=status, error=f"Request rejected (0x{status:02X})")
            return None
        return result

    async def run(self, store, allow_exchange, exchange_timeout, listen, epoch, hr):
        r = self.report
        r["stage"] = "version"
        version = await self.request(0)
        if version is None:
            return
        r["version"] = decode_protocol_version(version)
        if not r["version"]["matches_sparta_429"]:
            r["error"] = "Unsupported protocol version"
            return

        r["stage"] = "key_load"
        key = store.load(r["address"])
        if key is None:
            if not allow_exchange:
                r.update(stage="key_missing", error="No saved key. Key exchange requires explicit opt-in.")
                return
            r["stage"] = "key_exchange"
            key = secrets.token_bytes(16)
            self.private.add(key.hex())
            if await self.request(3, key, exchange_timeout) is None:
                return
            r["stage"] = "key_save"
            store.save(r["address"], key)
            r["key_exchanged"] = True

        self.key = key
        self.private.add(key.hex())
        r["stage"] = "authenticate"
        auth = await self.request(4, build_authenticate_payload(key, secrets.token_bytes(8)))
        if auth is None:
            return
        if len(auth) != 16:
            raise ValueError("Invalid authentication response")
        self.private.add(auth.hex())
        r["stage"] = "challenge"
        challenge = await self.request(5, build_challenge_payload(key, auth))
        if challenge is None:
            return
        if not challenge or not challenge[0]:
            r["error"] = "Challenge failed"
            return
        r["stage"] = "secure_channel"
        seed = secrets.token_bytes(16)
        self.private.add(seed.hex())
        device = await self.request(6, seed)
        if device is None:
            return
        if len(device) != 16:
            raise ValueError("Invalid secure channel response")
        self.tx_stream = SecuredStream(seed, key)
        r.update(secured=True, stage="listen")
        await asyncio.sleep(listen)
        for enabled, label, op, body in ((epoch, "epoch", 0x35, b"\0\0"), (hr, "heart_rate", 0xC4, b"\0")):
            if enabled:
                r["stage"] = label
                result = await self.request(op, body, timeout=5.0)
                if result is None:
                    return
                r[label] = decode_payload(op, result)
        r["stage"] = "complete"


async def _find(address, name, timeout):
    if address:
        return await BleakScanner.find_device_by_address(address, timeout=timeout)
    found = await BleakScanner.discover(timeout=timeout, return_adv=True)
    matches = [d for d, adv in found.values() if (adv.local_name or d.name) == name]
    if len(matches) > 1:
        raise ValueError("Multiple devices match, specify --address")
    return matches[0] if matches else None


async def connect_and_probe_session(address=None, name=None, key_file="secrets/up3_key.json",
                                    allow_key_exchange=False, timeout=15.0, key_exchange_timeout=15.0,
                                    listen_seconds=4.0, query_epoch=True, query_hr=True,
                                    retries=3, retry_delay=2.0) -> dict:
    if bool(address) == bool(name):
        raise ValueError("Specify exactly one address or name")
    if retries < 1 or min(timeout, key_exchange_timeout) <= 0 or min(listen_seconds, retry_delay) < 0:
        raise ValueError("Invalid timing or retry count")
    now = datetime.now(timezone.utc)
    report = dict(time=now.isoformat(), address=address, stage="connect", error=None,
                  key_exchanged=False, secured=False, unsolicited=[])
    session = None
    for attempt in range(retries):
        if attempt:
            await asyncio.sleep(retry_delay)
        try:
            target = await _find(address, name, timeout)
            if target is None:
                continue
            async with BleakClient(target, timeout=timeout) as client:
                session = _Session(client, report)
                report.update(address=client.address, stage="subscribe")
                try:
                    await client.start_notify(STREAM_RX, session.on_indication)
                    await session.run(KeyStore(key_file), allow_key_exchange, key_exchange_timeout,
                                      listen_seconds, query_epoch, query_hr)
                finally:
                    with suppress(BleakError, OSError, RuntimeError):
                        await client.stop_notify(STREAM_RX)
        except (BleakError, OSError, RuntimeError, asyncio.TimeoutError, ValueError, KeyError, TypeError) as exc:
            if session is None and isinstance(exc, BleakDeviceNotFoundError):
                continue
            # Backend exception messages may include the outgoing packet.
            report["error"] = report["error"] or type(exc).__name__
        break
    else:
        report["error"] = "Device not found. Disconnect other clients and wake the band."

    body = json.dumps(report, indent=2)
    if session:
        for value in session.private:
            body = body.replace(value, "[redacted]")
    root = Path("captures") / now.strftime("session-%Y%m%dT%H%M%S-%fZ")
    root.parent.mkdir(exist_ok=True)
    root.with_suffix(".json").write_text(body, encoding="utf-8")
    root.with_suffix(".md").write_text("# Sparta session\n\n~~~json\n" + body + "\n~~~\n", encoding="utf-8")
    return json.loads(body)
