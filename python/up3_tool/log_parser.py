"""Parse upopen logcat without copying arbitrary lines, account IDs or keys."""
import re
from pathlib import Path

UUID = r"[a-fA-F0-9]{8}-(?:[a-fA-F0-9]{4}-){3}[a-fA-F0-9]{12}"
DISCOVERY = re.compile(r"onGet(Service|Characteristic)\(\).*?UUID=(" + UUID + ")", re.I)
LABEL = re.compile(r"onServicesDiscovered > (service|characteristic|properties|not registered): (.*)")
MESSAGE = re.compile(r"StreamService\s*>>>\s*(writeOutputStream|readFromDevice) > (\w+) >")
FIELD = re.compile(r"\s*(\w+) >> \([\d, ]+\) > (0x[\da-f]+|[\da-f]+)\s*$", re.I)
SEED = re.compile(r"generateSeed > ([a-f0-9]{32})", re.I)
XOR = re.compile(r"([a-f0-9]+) xor ([a-f0-9]+) = ([a-f0-9]+)", re.I)
STAMP = re.compile(r"(?:\d{4}-)?\d\d-\d\d \d\d:\d\d:\d\d\.\d+")


def parse_lines(lines):
    metadata = {"lines": 0, "package": None, "first": None, "last": None}
    result = dict(metadata=metadata, services=[], characteristics=[], discovery=[],
                  messages=[], secured_stream=[], battery_events=[], epoch_events=[])
    service = char = message = None
    for n, line in enumerate(lines, 1):
        metadata["lines"] = n
        if "com.jawbone.upopen" in line:
            metadata["package"] = "com.jawbone.upopen"
        if stamp := STAMP.match(line):
            metadata["first"] = metadata["first"] or stamp[0]
            metadata["last"] = stamp[0]
        event = {"line": n, "time": stamp[0] if stamp else None}
        if message and (field := FIELD.match(line)):
            if field[1] in ("f", "g", "h", "i") or message["name"] in ("BatteryReading", "EpochResponse"):
                message["fields"][field[1]] = field[2]
            continue
        message = None
        if found := DISCOVERY.search(line):
            table = result["services" if found[1].lower() == "service" else "characteristics"]
            if found[2].lower() not in table:
                table.append(found[2].lower())
        elif label := LABEL.search(line):
            kind, value = label[1], label[2].strip()
            if kind in ("service", "not registered"):
                service = dict(event, name=value, registered=kind == "service", characteristics=[])
                result["discovery"].append(service)
                char = None
            elif kind == "characteristic" and service:
                char = dict(name=value, properties=[])
                service["characteristics"].append(char)
            elif kind == "properties" and char:
                char["properties"] = [p.strip() for p in value.split(",") if p.strip()]
        elif msg := MESSAGE.search(line):
            message = dict(event, direction="TX" if msg[1] == "writeOutputStream" else "RX",
                           name=msg[2], fields={})
            result["messages"].append(message)
            if msg[2] == "BatteryReading":
                result["battery_events"].append(message)
            elif msg[2] == "EpochResponse":
                result["epoch_events"].append(message)
        elif "SecuredStream" in line:
            if seed := SEED.search(line):
                result["secured_stream"].append(dict(event, kind="seed", state=seed[1]))
            elif xor := XOR.search(line):
                result["secured_stream"].append(dict(event, kind="xor", data=xor[1],
                                                     mask=xor[2], result=xor[3]))
    return result


def parse_logs(path):
    path = Path(path)
    with path.open(encoding="utf-8-sig", errors="replace") as lines:
        result = parse_lines(lines)
    result["metadata"]["file"] = path.name
    return result
