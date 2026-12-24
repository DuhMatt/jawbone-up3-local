import asyncio
import inspect
import json
from unittest.mock import AsyncMock, Mock

import pytest

from up3_tool import sparta_probe as probe


def test_allowlist():
    source = inspect.getsource(probe)
    for forbidden in ("151c000", "151c200", "151c300", ".pair("):
        assert forbidden not in source
    assert source.count(".write_gatt_char(") == 1


@pytest.fixture
def run_probe(tmp_path, monkeypatch):
    monkeypatch.chdir(tmp_path)
    target = Mock(address="test")
    find = AsyncMock(side_effect=[None, target])
    monkeypatch.setattr(probe.BleakScanner, "find_device_by_address", find)
    client = AsyncMock(address="test")
    client.__aenter__.return_value = client
    monkeypatch.setattr(probe, "BleakClient", Mock(return_value=client))

    def run(*packets, disconnect=False):
        async def write(uuid, data, response):
            callback = client.start_notify.await_args.args[1]
            for packet in packets:
                callback(None, bytearray.fromhex(packet))
            if disconnect:
                raise probe.BleakDeviceNotFoundError("test", "lost")

        client.write_gatt_char.side_effect = write
        if disconnect:
            client.stop_notify.side_effect = probe.BleakError("disconnected")
        report = asyncio.run(probe.probe_protocol_version(
            address="test", retries=3, retry_delay=0, response_timeout=0.05))
        assert find.await_count == 2
        rx = "151c1002-4580-4111-9ca1-5056f3454fbc"
        client.start_notify.assert_awaited_once()
        assert client.start_notify.await_args.args[0] == rx
        client.write_gatt_char.assert_awaited_once_with(
            "151c1001-4580-4111-9ca1-5056f3454fbc", bytes.fromhex("000000fa00"), response=True)
        client.stop_notify.assert_awaited_once_with(rx)
        assert report["tx_hex"] == "000000fa00"
        assert [p["hex"] for p in report["rx_packets"]] == [bytes.fromhex(p).hex() for p in packets]
        path, = (tmp_path / "captures").glob("probe-version-*Z.json")
        assert json.loads(path.read_text(encoding="utf-8")) == report
        assert report["tx_hex"] in path.with_suffix(".md").read_text(encoding="utf-8")
        return report

    return run


@pytest.mark.parametrize("packets", [
    ("00 FE 00 FA 06 6F 1F 00 00 20 00",),
    ("00 00 00 FA 06 6F", "01 1F 00 00 20 00"),
])
def test_version(run_probe, packets):
    report = run_probe(*packets)
    assert report["error"] is None
    assert report["header"] == dict(msg_type=bytes.fromhex(packets[0])[1], status=0,
                                    tx_counter=0xFA, payload_len=6)
    assert report["decoded"] == dict(protocol_id=8047, major=0, minor=32,
                                     matches_sparta_429=True, extra_hex="")


def test_up3_session_3(run_probe):
    report = run_probe("00fe00fa096f1f00002906010100")
    assert report["error"] is None
    assert report["header"] == dict(msg_type=0xFE, status=0, tx_counter=0xFA, payload_len=9)
    assert report["decoded"] == dict(protocol_id=8047, major=0, minor=1577,
                                     matches_sparta_429=True, extra_hex="010100")


def test_timeout(run_probe):
    report = run_probe()
    assert "timeout" in report["error"].lower()
    assert report["decoded"] is None


def test_status(run_probe):
    report = run_probe("00 FE 01 FA 00")
    assert "0x01" in report["error"]
    assert report["decoded"] is None


def test_disconnect_does_not_repeat_write(run_probe):
    assert "lost" in run_probe(disconnect=True)["error"]
