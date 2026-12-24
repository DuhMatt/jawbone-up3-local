"""Inspection only. The OTA subtree is metadata only, even with both flags."""
import asyncio
import json
import struct
from datetime import datetime, timezone
from pathlib import Path

from bleak import BleakClient, BleakScanner
from bleak.exc import BleakDeviceNotFoundError

from .uuids import (CCCD, DIS, GAP, OTA, SERVICES, SPARTA_BASELINE, STANDARD,
                    classify_service_uuids, standard)


def decode_ppcp(raw: bytes) -> dict | None:
    if len(raw) != 8:
        return None
    low, high, latency, timeout = struct.unpack("<HHHH", raw)
    return dict(min_interval_ms=low * 1.25, max_interval_ms=high * 1.25,
                slave_latency=latency, supervision_timeout_ms=timeout * 10)


async def scan_devices(timeout=10.0, all_devices=False):
    found = await BleakScanner.discover(timeout=timeout, return_adv=True)
    rows = []
    for dev, adv in found.values():
        name = adv.local_name or dev.name or ""
        family = classify_service_uuids(adv.service_uuids)
        candidate = family != "unknown" or any(
            token in label.upper() for label in (name, dev.name or "")
            for token in ("UP", "JAWBONE", "THORPE", "SPITZ"))
        if candidate or all_devices:
            rows.append(dict(name=name, address=dev.address, rssi=adv.rssi,
                             service_uuids=adv.service_uuids, family=family,
                             candidate=candidate))
    return sorted(rows, key=lambda r: r["rssi"], reverse=True)


def baseline_diff(services):
    diff = []
    actual = {s["uuid"]: s["characteristics"] for s in services
              if s["uuid"].startswith("151c")}
    for sid in sorted(actual.keys() | SERVICES.keys()):
        if sid not in actual:
            diff.append(f"missing service {sid}")
            continue
        if sid not in SERVICES:
            diff.append(f"extra service {sid}")
            continue
        chars = {c["uuid"]: c for c in actual[sid]}
        expected = SPARTA_BASELINE[sid]
        for uid in sorted(chars.keys() | expected.keys()):
            if uid not in chars:
                diff.append(f"missing {uid}")
            elif uid not in expected:
                diff.append(f"extra {uid}")
            else:
                row = chars[uid]
                if set(row["properties"]) != set(expected[uid]["properties"]):
                    diff.append(f"properties {uid} expected {expected[uid]['properties']}")
                if any(d["uuid"] == CCCD for d in row["descriptors"]) != expected[uid]["cccd"]:
                    diff.append(f"CCCD mismatch {uid}")
    return diff


async def _read(operation, target):
    try:
        value = bytes(await operation(target))
    except BleakDeviceNotFoundError:
        raise
    except Exception as exc:
        return {"error": f"{type(exc).__name__}: {exc}"}
    result = {"hex": value.hex(), "utf8": value.decode("utf-8", errors="replace")}
    if getattr(target, "uuid", "").lower() == standard(0x2A04):
        decoded = decode_ppcp(value)
        if decoded is not None:
            result["decoded"] = decoded
    return result


async def _inspect_service(client, service, private, descriptors):
    sid = service.uuid.lower()
    row = dict(uuid=sid, handle=service.handle, name=SERVICES.get(sid, STANDARD.get(sid)),
               characteristics=[])
    for char in service.characteristics:
        uid = char.uuid.lower()
        spec = SPARTA_BASELINE.get(sid, {}).get(uid)
        item = dict(uuid=uid, handle=char.handle, properties=list(char.properties),
                    name=spec["log_name"] if spec else STANDARD.get(uid),
                    safety=spec["safety"] if spec else None, descriptors=[])
        row["characteristics"].append(item)
        # Deny unknown private UUIDs and unexpected parent/child combinations.
        allowed = ((sid in (GAP, DIS) and uid in STANDARD and uid.startswith("00002a"))
                   or (private and spec is not None and sid != OTA))
        if allowed and "read" in char.properties:
            item["value"] = await _read(client.read_gatt_char, char)
        for desc in char.descriptors:
            detail = dict(uuid=desc.uuid.lower(), handle=desc.handle)
            if allowed and descriptors and not detail["uuid"].startswith("151c3"):
                detail["value"] = await _read(client.read_gatt_descriptor, desc.handle)
            item["descriptors"].append(detail)
    return row


def _save(report, now):
    folder = Path("captures")
    folder.mkdir(exist_ok=True)
    root = folder / now.strftime("inspect-%Y%m%dT%H%M%S-%fZ")
    root.with_suffix(".json").write_text(json.dumps(report, indent=2), encoding="utf-8")
    lines = ["# BLE inspection", report["time"], report["address"], "## Sparta diff",
             *(report["baseline_diff"] or ["No differences detected"]), "## GATT"]
    for service in report["services"]:
        lines.append(f"### {service['uuid']} ({service['handle']}) {service['name'] or ''}")
        for item in service["characteristics"]:
            lines.append(f"- {item['uuid']} ({item['handle']}) {', '.join(item['properties'])}")
            if "value" in item:
                lines.append("  - " + json.dumps(item["value"]))
            lines.extend("  - " + json.dumps(d) for d in item["descriptors"])
    root.with_suffix(".md").write_text("\n".join(lines) + "\n", encoding="utf-8")


async def inspect_device(address=None, name=None, timeout=15.0,
                         read_private_readonly=False, read_descriptors=False,
                         retries: int = 3, retry_delay: float = 2.0):
    if bool(address) == bool(name):
        raise ValueError("specify exactly one address or name")
    if retries < 1 or retry_delay < 0:
        raise ValueError("retries must be positive and retry_delay nonnegative")
    last_error = None
    for attempt in range(retries):
        if attempt:
            await asyncio.sleep(retry_delay)
        try:
            if address:
                target = await BleakScanner.find_device_by_address(address, timeout=timeout)
            else:
                found = await BleakScanner.discover(timeout=timeout, return_adv=True)
                matches = [d for d, a in found.values() if (a.local_name or d.name) == name]
                if len(matches) > 1:
                    raise ValueError(f"{len(matches)} matching devices, use a unique identifier")
                target = matches[0] if matches else None
            if target is not None:
                return await _inspect_target(target, name, timeout, read_private_readonly,
                                             read_descriptors)
        except BleakDeviceNotFoundError as exc:
            last_error = exc
    raise BleakDeviceNotFoundError(
        address or name, f"{address or name} not found after {retries} attempts. "
        "Wait a few seconds or gently tap the UP3 to wake it. "
        "Ensure nRF Connect on your phone is disconnected.") from last_error


async def _inspect_target(target, name, timeout, read_private_readonly, read_descriptors):
    now = datetime.now(timezone.utc)
    async with BleakClient(target, timeout=timeout) as client:
        services = [await _inspect_service(client, s, read_private_readonly, read_descriptors)
                    for s in client.services]
        report = dict(time=now.isoformat(), address=client.address, name=name,
                      services=services, baseline_diff=baseline_diff(services))
    _save(report, now)
    return report
