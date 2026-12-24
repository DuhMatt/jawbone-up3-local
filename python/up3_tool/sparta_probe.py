"""One fixed Sparta version request. Only discovery and connection may retry."""
import asyncio
import json
from contextlib import suppress
from datetime import datetime, timezone
from pathlib import Path

from bleak import BleakClient, BleakScanner
from bleak.exc import BleakDeviceNotFoundError, BleakError

from .protocol import decode_protocol_version

STREAM_TX = "151c1001-4580-4111-9ca1-5056f3454fbc"
STREAM_RX = "151c1002-4580-4111-9ca1-5056f3454fbc"
PROTOCOL_VERSION_PACKET = bytes((0x00, 0x00, 0x00, 0xFA, 0x00))


async def _find(address, name, timeout):
    if address:
        return await BleakScanner.find_device_by_address(address, timeout=timeout)
    found = await BleakScanner.discover(timeout=timeout, return_adv=True)
    matches = [d for d, adv in found.values() if (adv.local_name or d.name) == name]
    if len(matches) > 1:
        raise ValueError("Multiple matching devices, specify --address")
    return matches[0] if matches else None


async def _exchange(client, report, response_timeout):
    frame = bytearray()
    complete = asyncio.Event()

    def on_indication(sender, packet):
        report["rx_packets"].append(dict(time=datetime.now(timezone.utc).isoformat(),
                                         hex=packet.hex()))
        if complete.is_set() or report["tx_hex"] is None:
            return
        frame.extend(packet[1:])
        if len(frame) >= 4:
            report["header"] = dict(msg_type=frame[0], status=frame[1],
                                    tx_counter=frame[2], payload_len=frame[3])
            if len(frame) >= 4 + frame[3]:
                complete.set()

    await client.start_notify(STREAM_RX, on_indication)
    try:
        report["tx_hex"] = PROTOCOL_VERSION_PACKET.hex()
        await client.write_gatt_char(STREAM_TX, PROTOCOL_VERSION_PACKET, response=True)
        try:
            await asyncio.wait_for(complete.wait(), response_timeout)
        except asyncio.TimeoutError:
            report["error"] = "Timeout waiting for a complete version response"
            return
        if frame[1]:
            report["error"] = f"Unexpected status 0x{frame[1]:02X}"
        elif frame[0] not in (0xFE, 0x00) or frame[3] < 6:
            report["error"] = "Unexpected version response type or length"
        else:
            report["decoded"] = decode_protocol_version(bytes(frame[4:4 + frame[3]]))
    finally:
        with suppress(BleakError, OSError, RuntimeError):
            await client.stop_notify(STREAM_RX)


def _save(report, now):
    root = Path("captures") / now.strftime("probe-version-%Y%m%dT%H%M%S-%fZ")
    root.parent.mkdir(exist_ok=True)
    body = json.dumps(report, indent=2)
    root.with_suffix(".json").write_text(body, encoding="utf-8")
    root.with_suffix(".md").write_text(
        f"# Sparta ProtocolVersionRequest\n\n```json\n{body}\n```\n", encoding="utf-8")


async def probe_protocol_version(address=None, name=None, timeout=15.0,
                                 response_timeout=5.0, retries=3, retry_delay=2.0) -> dict:
    if bool(address) == bool(name):
        raise ValueError("Specify exactly one address or name")
    if retries < 1 or retry_delay < 0 or timeout <= 0 or response_timeout <= 0:
        raise ValueError("Invalid attempt count or timeout")
    now = datetime.now(timezone.utc)
    report = dict(time=now.isoformat(), address=address, name=name, tx_hex=None,
                  rx_packets=[], header=None, decoded=None, error=None)
    connected = False
    for attempt in range(retries):
        if attempt:
            await asyncio.sleep(retry_delay)
        try:
            target = await _find(address, name, timeout)
            if target is None:
                continue
            async with BleakClient(target, timeout=timeout) as client:
                connected = True
                report["address"] = client.address
                await _exchange(client, report, response_timeout)
        except (BleakError, OSError, RuntimeError, asyncio.TimeoutError) as exc:
            if not connected and isinstance(exc, BleakDeviceNotFoundError):
                continue
            report["error"] = report["error"] or f"{type(exc).__name__}: {exc}"
        break
    else:
        report["error"] = "Device not found. Disconnect nRF Connect, wait or gently wake the UP3."
    _save(report, now)
    return report
