import asyncio
import inspect
import json
from types import SimpleNamespace
from unittest.mock import AsyncMock, Mock

import pytest

from up3_tool import control_ops as ops

ADDRESS = "C5:DB:80:4A:8D:A0"
REGISTER = "151c0002-4580-4111-9ca1-5056f3454fbc"


def test_safety():
    source = inspect.getsource(ops)
    assert "151c300" not in source and ".pair(" not in source


@pytest.mark.parametrize("confirm", [False, None, 1])
def test_confirmation_before_ble(monkeypatch, confirm):
    scanner, client = Mock(), Mock()
    monkeypatch.setattr(ops, "BleakScanner", scanner)
    monkeypatch.setattr(ops, "BleakClient", client)
    with pytest.raises(ValueError, match="explicit confirmation required"):
        asyncio.run(ops.control_unpair(address=ADDRESS, confirm=confirm))
    assert not scanner.mock_calls and not client.mock_calls


@pytest.fixture
def client(monkeypatch, tmp_path):
    monkeypatch.chdir(tmp_path)
    target = SimpleNamespace(address=ADDRESS)
    find = AsyncMock(side_effect=[None, target])
    monkeypatch.setattr(ops.BleakScanner, "find_device_by_address", find)
    device = AsyncMock(address=ADDRESS, is_connected=True)
    device.__aenter__.return_value = device
    device.read_gatt_char.side_effect = [b"\x00", b"\x01"]
    monkeypatch.setattr(ops, "BleakClient", Mock(return_value=device))
    return device


def run(client, tmp_path):
    report = asyncio.run(ops.control_unpair(address=ADDRESS, confirm=True, retry_delay=0))
    client.write_gatt_char.assert_awaited_once_with(REGISTER, bytes([1]), response=True)
    file, = (tmp_path / "captures").glob("control-unpair-*Z.json")
    assert json.loads(file.read_text(encoding="utf-8")) == report
    assert json.dumps(report, indent=2) in file.with_suffix(".md").read_text(encoding="utf-8")
    return report


def test_connected(client, tmp_path):
    report = run(client, tmp_path)
    assert report["write_ok"] and not report["disconnected_on_write"]
    assert report["before_hex"] == "00" and report["after_hex"] == "01"
    assert [c.args for c in client.read_gatt_char.await_args_list] == [(REGISTER,), (REGISTER,)]


@pytest.mark.parametrize("exc", [EOFError(), ops.BleakError("Device disconnected")])
def test_disconnect_on_write(client, tmp_path, exc):
    client.write_gatt_char.side_effect = exc
    report = run(client, tmp_path)
    assert report["disconnected_on_write"] and not report["write_ok"]
    assert report["write_error"] and "after_hex" not in report
    client.read_gatt_char.assert_awaited_once_with(REGISTER)


def test_read_errors(client, tmp_path):
    client.read_gatt_char.side_effect = ops.BleakError("Read failed")
    report = run(client, tmp_path)
    assert report["write_ok"] and report["before_error"] and report["after_error"]
