"""Explicitly confirmed, single-attempt UP3 control register operation."""
import asyncio
import json
from datetime import datetime, timezone
from pathlib import Path

from bleak import BleakClient, BleakScanner
from bleak.exc import BleakDeviceNotFoundError, BleakError

CONTROL_REG = "151c0002-4580-4111-9ca1-5056f3454fbc"
UNPAIR_CMD = bytes((0x01,))
_BLE_ERRORS = (BleakError, EOFError, OSError, RuntimeError, asyncio.TimeoutError)


async def _find(address, name, timeout):
    if address:
        return await BleakScanner.find_device_by_address(address, timeout=timeout)
    found = await BleakScanner.discover(timeout=timeout, return_adv=True)
    matches = [dev for dev, adv in found.values() if (adv.local_name or dev.name) == name]
    if len(matches) > 1:
        raise ValueError("Multiple devices match, specify --address")
    return matches[0] if matches else None


async def _read(client, report, phase):
    try:
        report[f"{phase}_hex"] = (await client.read_gatt_char(CONTROL_REG)).hex()
    except _BLE_ERRORS as exc:
        report[f"{phase}_error"] = f"{type(exc).__name__}: {exc}"


async def _unpair_once(client, report):
    await _read(client, report, "before")
    try:
        await client.write_gatt_char(CONTROL_REG, UNPAIR_CMD, response=True)
    except _BLE_ERRORS as exc:
        report["write_error"] = f"{type(exc).__name__}: {exc}"
        report["disconnected_on_write"] = (
            isinstance(exc, (EOFError, ConnectionError, BleakDeviceNotFoundError))
            or not client.is_connected
            or "disconnect" in str(exc).lower()
            or "not connected" in str(exc).lower()
        )
        return
    report["write_ok"] = True
    report["disconnected_on_write"] = not client.is_connected
    if not report["disconnected_on_write"]:
        await _read(client, report, "after")


async def control_unpair(address=None, name=None, confirm=False, timeout=15.0,
                         retries=3, retry_delay=2.0) -> dict:
    if confirm is not True:
        raise ValueError("explicit confirmation required")
    if bool(address) == bool(name):
        raise ValueError("Specify exactly one address or name")
    if retries < 1 or retry_delay < 0 or timeout <= 0:
        raise ValueError("Invalid timeout or retry settings")

    now = datetime.now(timezone.utc)
    report = dict(time=now.isoformat(), address=address, name=name, write_ok=False,
                  disconnected_on_write=False, write_error=None, error=None)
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
                await _unpair_once(client, report)
        except _BLE_ERRORS as exc:
            # A disconnect after submission can mean the device acted on it.
            if not connected and isinstance(exc, BleakDeviceNotFoundError):
                continue
            report["error"] = f"{type(exc).__name__}: {exc}"
        break
    else:
        report["error"] = "Device not found. Disconnect other clients and wake the band."

    root = Path("captures") / now.strftime("control-unpair-%Y%m%dT%H%M%S-%fZ")
    root.parent.mkdir(exist_ok=True)
    body = json.dumps(report, indent=2)
    root.with_suffix(".json").write_text(body, encoding="utf-8")
    root.with_suffix(".md").write_text(
        f"# UP3 control unpair\n\n~~~json\n{body}\n~~~\n", encoding="utf-8")
    return report
