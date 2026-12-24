import argparse
import asyncio
import json
import sys
from pathlib import Path
from zipfile import BadZipFile

from .apk_analyzer import analyze_apk
from .crypto import verify_golden_vectors
from .log_parser import parse_logs


def main(argv=None):
    parser = argparse.ArgumentParser(prog="up3-tool")
    commands = parser.add_subparsers(dest="command", required=True)
    scan = commands.add_parser("scan", help="discover nearby BLE advertisements")
    scan.add_argument("--timeout", type=float, default=10)
    scan.add_argument("--all", "--all-devices", dest="all_devices", action="store_true")
    inspect = commands.add_parser("inspect", help="inspect GATT, save under captures/")
    version = commands.add_parser("probe-version", help="subscribe and write one ProtocolVersionRequest")
    version.add_argument("--response-timeout", type=float, default=5.0)
    for command in (inspect, version):
        target = command.add_mutually_exclusive_group(required=True)
        target.add_argument("--address")
        target.add_argument("--name")
        command.add_argument("--timeout", type=float, default=15)
        command.add_argument("--retries", type=int, default=3, help="total attempts including the first")
        command.add_argument("--retry-delay", type=float, default=2.0, help="seconds between attempts")
    inspect.add_argument("--read-private-readonly", action="store_true",
                         help="read known non-OTA Sparta characteristics")
    inspect.add_argument("--read-descriptors", action="store_true")
    logs = commands.add_parser("parse-logs")
    logs.add_argument("files", nargs="+", type=Path)
    apk = commands.add_parser("analyze-apk")
    apk.add_argument("path", type=Path)
    apk.add_argument("--out-dir", default="apk_work")
    apk.add_argument("--jadx", action="store_true")
    commands.add_parser("verify-vectors")
    args = vars(parser.parse_args(argv))
    cmd = args.pop("command")
    try:
        if cmd in ("scan", "inspect"):
            from .ble_probe import scan_devices, inspect_device
            operation = scan_devices if cmd == "scan" else inspect_device
            output = asyncio.run(operation(**args))
        elif cmd == "probe-version":
            from .sparta_probe import probe_protocol_version
            output = asyncio.run(probe_protocol_version(**args))
            if output["error"]:
                print(json.dumps(output, indent=2))
                return 1
        elif cmd == "parse-logs":
            output = [parse_logs(path) for path in args["files"]]
            folder = Path("captures")
            folder.mkdir(exist_ok=True)
            (folder / "parsed_logs.json").write_text(json.dumps(output, indent=2), encoding="utf-8")
        elif cmd == "analyze-apk":
            output = analyze_apk(**args)
            if args["jadx"] and output["jadx"] != 0:
                print(f"jadx failed ({output['jadx']}), static reports saved", file=sys.stderr)
                return 1
        else:
            output = {"verified": verify_golden_vectors()}
            if not output["verified"]:
                print("UP2 vector mismatch", file=sys.stderr)
                return 1
        print(json.dumps(output, indent=2))
        return 0
    except (OSError, ValueError, RuntimeError, BadZipFile) as exc:
        print(f"{cmd}: {exc}", file=sys.stderr)
        return 1
