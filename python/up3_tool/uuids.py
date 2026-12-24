"""[LIVE-UP3-VERIFIED] Properties. [UP2-LOG-VERIFIED] Service labels."""
BT_SUFFIX = "-0000-1000-8000-00805f9b34fb"
SPARTA_SUFFIX = "-4580-4111-9ca1-5056f3454fbc"


def standard(short):
    return f"{short:08x}{BT_SUFFIX}"


def sparta(short):
    return f"151c{short:04x}{SPARTA_SUFFIX}"


GAP, GATT, DIS, CCCD = map(standard, (0x1800, 0x1801, 0x180A, 0x2902))
STANDARD = {GAP: "Generic Access", GATT: "Generic Attribute",
            DIS: "Device Information", CCCD: "Client Characteristic Configuration"}
STANDARD.update({standard(i): f"0x{i:04X}" for i in range(0x2A00, 0x2A2A)})
STANDARD.update({standard(k): v for k, v in {
    0x2A00: "Device Name", 0x2A01: "Appearance", 0x2A02: "Peripheral Privacy Flag",
    0x2A03: "Reconnection Address", 0x2A04: "Peripheral Preferred Connection Parameters",
    0x2A05: "Service Changed", 0x2A23: "System ID", 0x2A24: "Model Number",
    0x2A25: "Serial Number", 0x2A26: "Firmware Revision", 0x2A27: "Hardware Revision",
    0x2A28: "Software Revision", 0x2A29: "Manufacturer Name",
}.items()})
LEGACY_SERVICE = "f7c9ba7e-6658-4390-b53c-1de5e1453654"
LEGACY = (LEGACY_SERVICE, "f7c9b162", "f7c9ba82", "f7c9ba91")
READ_ONLY_SAFE = "READ_ONLY_SAFE"
WRITE_FORBIDDEN_RESET = "WRITE_FORBIDDEN_RESET"
WRITE_FORBIDDEN_OTA = "WRITE_FORBIDDEN_OTA"
WRITE_UNVERIFIED = "WRITE_UNVERIFIED"
OTA = sparta(0x3000)
SERVICES = {sparta(0): "ControlService", sparta(0x1000): "StreamService",
            sparta(0x2000): "not registered", OTA: "OtaService"}
SPARTA_BASELINE = {uuid: {} for uuid in SERVICES}
for code, alias, prop, tier in (
    (0x0001, "l", "write", WRITE_UNVERIFIED),
    (0x0002, "k", "write", WRITE_FORBIDDEN_RESET),
    (0x1001, "m", "write", WRITE_UNVERIFIED),
    (0x1002, "n", "indicate", READ_ONLY_SAFE),
    (0x1003, sparta(0x1003), "notify", READ_ONLY_SAFE),
    (0x2001, None, "write", WRITE_UNVERIFIED),
    (0x2002, None, "indicate", READ_ONLY_SAFE),
    (0x3001, "m", "write-without-response", WRITE_FORBIDDEN_OTA),
    (0x3002, "n", "notify", WRITE_FORBIDDEN_OTA),
):
    SPARTA_BASELINE[sparta(code & 0xF000)][sparta(code)] = {
        "log_name": alias, "properties": ["read", prop], "safety": tier,
        "cccd": prop in ("indicate", "notify"),
    }


def classify_service_uuids(uuids):
    prefixes = {str(u).lower()[:4] for u in uuids}
    if {"151c", "f7c9"} <= prefixes:
        return "mixed"
    if "151c" in prefixes:
        return "sparta"
    return "legacy" if "f7c9" in prefixes else "unknown"
