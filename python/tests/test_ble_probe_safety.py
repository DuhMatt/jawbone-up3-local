import ast
import asyncio
import inspect
from types import SimpleNamespace as Obj
from unittest.mock import AsyncMock

import pytest

from up3_tool import ble_probe as probe
from up3_tool.uuids import CCCD, DIS, GAP, OTA, SPARTA_BASELINE, sparta, standard


def test_no_mutations():
    tree = ast.parse(inspect.getsource(probe))
    banned = {"write_gatt_char", "write_gatt_descriptor", "start_notify", "stop_notify", "pair"}
    assert not banned.intersection(n.attr for n in ast.walk(tree) if isinstance(n, ast.Attribute))
    assert not any(isinstance(n, ast.keyword) and n.arg == "pair" for n in ast.walk(tree))


def test_discovery(monkeypatch):
    devices = {n: (Obj(name=n, address=n), Obj(local_name=n, service_uuids=ids, rssi=-70))
               for n, ids in [("UP3", []), ("other", []), ("anon", [OTA])]}
    monkeypatch.setattr(probe.BleakScanner, "discover", AsyncMock(return_value=devices))
    assert len(asyncio.run(probe.scan_devices())) == 2
    assert len(asyncio.run(probe.scan_devices(all_devices=True))) == 3
    with pytest.raises(probe.BleakDeviceNotFoundError, match="nRF Connect"):
        asyncio.run(probe.inspect_device(name="missing", retry_delay=0))


def test_decode_ppcp():
    raw = bytes.fromhex("1000200000002c01")
    assert probe.decode_ppcp(raw) == {
        "min_interval_ms": 20.0, "max_interval_ms": 40.0,
        "slave_latency": 0, "supervision_timeout_ms": 3000,
    }
    assert probe.decode_ppcp(raw[:-1]) is None
    value = asyncio.run(probe._read(AsyncMock(return_value=raw), Obj(uuid=standard(0x2A04))))
    assert value == dict(hex=raw.hex(), utf8=raw.decode(), decoded=probe.decode_ppcp(raw))


def test_retry_address(monkeypatch):
    device = Obj(address="test")
    find = AsyncMock(side_effect=[None, device])
    monkeypatch.setattr(probe.BleakScanner, "find_device_by_address", find)
    client = AsyncMock()
    client.__aenter__.return_value = Obj(address=device.address, services=[])

    def connect(target, timeout):
        assert target is device
        return client

    monkeypatch.setattr(probe, "BleakClient", connect)
    monkeypatch.setattr(probe, "_save", lambda report, now: None)
    result = asyncio.run(probe.inspect_device(address=device.address, retries=2, retry_delay=0.0))
    assert result["address"] == device.address
    assert find.await_count == 2
    client.__aenter__.assert_awaited_once()


@pytest.mark.parametrize("private", [True, False])
@pytest.mark.parametrize("descriptors", [True, False])
def test_allowlist(private, descriptors, tmp_path, monkeypatch):
    monkeypatch.chdir(tmp_path)
    reads, desc_reads = [], []
    services = []
    for sid, specs in SPARTA_BASELINE.items():
        chars = [Obj(uuid=u, handle=i, properties=s["properties"],
                     descriptors=[Obj(uuid=CCCD, handle=u)] if s["cccd"] else [])
                 for i, (u, s) in enumerate(specs.items())]
        services.append(Obj(uuid=sid, handle=1, characteristics=chars))
    for sid, uid in [(GAP, standard(0x2A00)), (DIS, standard(0x2A26)), (DIS, sparta(0x3001))]:
        services.append(Obj(uuid=sid, handle=2, characteristics=[
            Obj(uuid=uid, handle=3, properties=["read"], descriptors=[])]))

    class Client:
        def __init__(self, address, timeout):
            self.address = address
            self.services = services

        async def __aenter__(self):
            return self

        async def __aexit__(self, *args):
            pass

        async def read_gatt_char(self, char):
            reads.append(char.uuid)
            if char.uuid == sparta(1):
                raise RuntimeError("ATT")
            return b"OK"

        async def read_gatt_descriptor(self, handle):
            desc_reads.append(handle)
            return bytes(2)

    monkeypatch.setattr(probe, "BleakClient", Client)
    monkeypatch.setattr(probe.BleakScanner, "find_device_by_address", AsyncMock(return_value="test"))
    result = asyncio.run(probe.inspect_device(address="test", read_private_readonly=private,
                                               read_descriptors=descriptors))
    assert not result["baseline_diff"]
    assert len(reads) == (9 if private else 2)
    assert len(desc_reads) == (3 if private and descriptors else 0)
    assert not any(u.startswith("151c3") for u in reads + desc_reads)
    if private:
        assert "error" in result["services"][0]["characteristics"][0]["value"]
    assert len(list((tmp_path / "captures").iterdir())) == 2
    assert probe.baseline_diff(result["services"][1:])
