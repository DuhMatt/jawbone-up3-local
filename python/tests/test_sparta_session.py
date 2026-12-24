import asyncio
import inspect
import json
from types import SimpleNamespace
from unittest.mock import AsyncMock, Mock

import pytest

from up3_tool import sparta_session as sp
from up3_tool.crypto import SecuredStream, build_challenge_payload

ADDRESS = "C5:DB:80:4A:8D:A0"
AUTH = bytes(range(16))
DEVICE = bytes(range(16, 32))
EPOCH = bytes.fromhex("0100590000000BBBA35500000000")


def test_safety():
    source = inspect.getsource(sp)
    for banned in ("151c000", "151c200", "151c300", ".pair("):
        assert banned not in source
    assert sp.STREAM_TX == "151c1001-4580-4111-9ca1-5056f3454fbc"
    assert sp.STREAM_RX == "151c1002-4580-4111-9ca1-5056f3454fbc"


class Band:
    def __init__(self, path):
        self.address = ADDRESS
        self.store = sp.KeyStore(path)
        self.key = self.seed = self.encrypt = self.decrypt = None
        self.tx_seq = self.rx_seq = 0
        self.buffer = bytearray()
        self.ops = []
        self.reject = self.echo = self.fail_challenge = self.silent = False
        self.stop_notify = AsyncMock()

    async def __aenter__(self):
        return self

    async def __aexit__(self, *args):
        pass

    async def start_notify(self, uuid, callback):
        assert uuid == sp.STREAM_RX
        self.notify = callback

    def frame(self, kind, counter, data, status=0):
        raw = bytes((kind, status, counter, len(data))) + data
        return self.encrypt.xor(raw) if self.encrypt else raw

    def emit(self, raw):
        # Split inside headers and payloads, including across the stream switch.
        while raw:
            size = (2, 7, 13)[self.rx_seq % 3]
            self.notify(None, bytes([self.rx_seq]) + raw[:size])
            self.rx_seq += 1
            raw = raw[size:]

    async def write_gatt_char(self, uuid, packet, response):
        assert uuid == sp.STREAM_TX and response is True
        assert packet[0] == self.tx_seq and 1 < len(packet) <= 20
        self.tx_seq += 1
        self.buffer.extend(self.decrypt.xor(packet[1:]) if self.decrypt else packet[1:])
        op, status, counter, length = self.buffer[:4]
        if len(self.buffer) < length + 4:
            assert len(packet) == 20
            return
        data = bytes(self.buffer[4:])
        self.buffer.clear()
        assert status == 0 and len(data) == length
        assert counter == (0xFA + len(self.ops)) % 256
        self.ops.append(op)
        if op == 0:
            assert packet.hex() == "000000fa00"
            result = bytes.fromhex("6f1f00002906010100")
        elif op == 3:
            assert len(data) == 16
            self.key = data
            if self.silent:
                return
            if self.reject:
                self.emit(self.frame(0xFD, counter, data if self.echo else b"", 0xFC))
                return
            result = b""
        elif op == 4:
            assert len(data) == 16 and self.store.load(ADDRESS) == self.key
            result = AUTH
        elif op == 5:
            assert data == build_challenge_payload(self.key, AUTH)
            result = bytes([not self.fail_challenge])
        elif op == 6:
            assert len(data) == 16
            self.seed = data
            final = self.frame(0xFE, counter, DEVICE)
            self.decrypt = SecuredStream(data, self.key)
            self.encrypt = SecuredStream(DEVICE, self.key)
            battery = self.frame(0x84, 0, bytes.fromhex("00086B0E"))
            self.emit(final + battery)
            return
        elif op == 0x35:
            assert self.decrypt and data == bytes(2)
            self.emit(self.frame(0xFD, counter, EPOCH[:3]) +
                      self.frame(0xFC, counter, EPOCH[3:9]) +
                      self.frame(0xFE, counter, EPOCH[9:]) +
                      self.frame(0x32, 42, EPOCH))
            return
        else:
            assert op == 0xC4 and self.decrypt and data == bytes(1)
            self.emit(self.frame(0xC4, counter, bytes.fromhex("01480bbba355")))
            return
        self.emit(self.frame(0xFE, counter, result))


@pytest.fixture
def band(tmp_path, monkeypatch):
    monkeypatch.chdir(tmp_path)
    band = Band(tmp_path / "private" / "keys.json")
    target = SimpleNamespace(address=ADDRESS, name="UP3")
    monkeypatch.setattr(sp.BleakScanner, "find_device_by_address", AsyncMock(side_effect=[None, target]))
    found = {ADDRESS: (target, SimpleNamespace(local_name="UP3"))}
    monkeypatch.setattr(sp.BleakScanner, "discover", AsyncMock(return_value=found))
    monkeypatch.setattr(sp, "BleakClient", Mock(return_value=band))
    return band


def run(band, **kwargs):
    if "name" not in kwargs:
        kwargs["address"] = ADDRESS
    result = asyncio.run(sp.connect_and_probe_session(
        key_file=band.store.path, listen_seconds=0, retry_delay=0, **kwargs))
    band.stop_notify.assert_awaited_once_with(sp.STREAM_RX)
    folder = band.store.path.parents[1] / "captures"
    path, = folder.glob("session-*Z.json")
    body = path.read_text(encoding="utf-8")
    assert json.loads(body) == result
    text = body + path.with_suffix(".md").read_text(encoding="utf-8")
    for field in ("key_hex", "phone_seed", "device_seed", "auth_res"):
        assert field not in text
    for secret in (band.key, band.seed, AUTH, DEVICE):
        if secret:
            assert secret.hex() not in text.lower()
    return result


def test_enroll_and_query(band, capsys):
    report = run(band, allow_key_exchange=True)
    assert report["error"] is None and report["stage"] == "complete"
    assert report["secured"] and report["key_exchanged"]
    assert band.ops == [0, 3, 4, 5, 6, 0x35, 0xC4]
    assert band.store.load(ADDRESS.lower()) == band.key
    assert report["version"]["minor"] == 1577
    assert report["unsolicited"][0]["voltage_mv"] == 3691
    assert report["unsolicited"][1]["opcode"] == 0x32
    assert report["epoch"]["entries"][0]["field_e"] == 1436793611
    assert report["heart_rate"]["bpm"] == 72
    assert not capsys.readouterr().out


def test_rejected(band):
    band.reject = True
    report = run(band, allow_key_exchange=True)
    assert report["stage"] == "key_exchange_failed" and report["status"] == 0xFC
    assert report["raw_rx_hex"] == "03fdfc04fb00"
    assert report["error"] and not band.store.path.exists()
    assert band.ops == [0, 3]


def test_rejected_fragmented_echo(band):
    band.reject = band.echo = True
    report = run(band, allow_key_exchange=True)
    assert report["raw_rx_hex"] == "[redacted]"
    assert not band.store.path.exists()


def test_reconnect(band):
    band.key = bytes(range(32, 48))
    band.store.save(ADDRESS.lower(), band.key)
    report = run(band, name="UP3", allow_key_exchange=True, query_epoch=False, query_hr=False)
    assert band.ops == [0, 4, 5, 6]
    assert report["secured"] and not report["key_exchanged"]


def test_missing(band):
    report = run(band)
    assert report["stage"] == "key_missing" and band.ops == [0]
    assert not band.store.path.exists()


def test_timeout(band):
    band.silent = True
    report = run(band, allow_key_exchange=True, key_exchange_timeout=0.01)
    assert report["error"] and not band.store.path.exists()
    assert band.ops == [0, 3]


def test_challenge_failure_keeps_accepted_key(band):
    band.fail_challenge = True
    report = run(band, allow_key_exchange=True)
    assert report["stage"] == "challenge" and not report["secured"]
    assert band.store.load(ADDRESS) == band.key
    assert band.ops == [0, 3, 4, 5]
