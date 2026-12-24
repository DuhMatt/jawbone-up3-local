"""Static ZIP inspection. No extraction or execution of package code."""
import json
import re
import subprocess
from pathlib import Path
from struct import Struct, error as StructError, unpack_from
from zipfile import ZipFile

KEYWORDS = """Thorpe Spitz Sparta Pele BandSparta SpartaDevice StreamService
ControlService OtaService SecuredStream KeyExchange AuthenticateRequest ChallengeRequest
SecureChannel Epoch BatteryReading HeartRate RestingHeartRate Bioimpedance SkinTemp
AmbientTemp Sleep com.jawbone""".split()
UUID = re.compile(r"151c[0-9a-f]{4}-4580-4111-9ca1-5056f3454fbc|"
                  r"f7c9[0-9a-f]{4}(?:-[0-9a-f]{4}){3}-[0-9a-f]{12}", re.I)


CLASS = re.compile(r"Thorpe|Spitz|Sparta|Pele|Band|Stream|Control|Ota|Secured|Epoch|Battery|HeartRate|Sleep|Temp|Bioimpedance", re.I)
NATIVE = re.compile(r"Sparta|Epoch|HeartRate|Sleep", re.I)
# Instruction widths in 16-bit code units. Payload pseudo-instructions vary.
WIDTH = [1] * 256
for lo, hi, width in [(0x2d, 0x3d, 2), (0x44, 0x6d, 2), (0x6e, 0x78, 3),
                      (0x90, 0xaf, 2), (0xd0, 0xe2, 2)]:
    WIDTH[lo:hi+1] = [width] * (hi-lo+1)
for op in (2, 5, 8, 0x13, 0x15, 0x16, 0x19, 0x1a, 0x1c, 0x1f, 0x20, 0x22, 0x23, 0x29, 254, 255):
    WIDTH[op] = 2
for op in (3, 6, 9, 0x14, 0x17, 0x1b, 0x24, 0x25, 0x26, 0x2a, 0x2b, 0x2c, 252, 253):
    WIDTH[op] = 3
WIDTH[0x18], WIDTH[250], WIDTH[251] = 5, 4, 4


def _constants(code):
    pos = 0
    while pos + 2 <= len(code):
        op = code[pos]
        width = WIDTH[op]
        if op == 0 and code[pos+1]:
            kind = code[pos+1]
            size = unpack_from("<H", code, pos+2)[0]
            if kind == 3:
                width = 4 + (size * unpack_from("<I", code, pos+4)[0] + 1) // 2
            elif kind in (1, 2):
                width = 4 + 2*size if kind == 1 else 2 + 4*size
            else:
                return
        elif op in (0x1a, 0x1b):
            yield unpack_from("<H" if op == 0x1a else "<I", code, pos+2)[0]
        pos += width * 2


def parse_dex_index(data: bytes):
    """Best-effort static index. Never infer callers from raw string hits."""
    classes, refs, native = set(), {}, set()
    bad = (IndexError, ValueError, StructError)

    def u32(pos):
        return unpack_from("<I", data, pos)[0]

    def leb():
        nonlocal pos
        value = 0
        for shift in range(0, 35, 7):
            byte = data[pos]
            pos += 1
            value |= (byte & 127) << shift
            if byte < 128:
                return value
        raise ValueError("invalid ULEB128")

    def table(offset, fmt):
        count, start = unpack_from("<II", data, offset)
        item = Struct("<" + fmt)
        end = start + count * item.size
        if end > len(data) or count > 500_000 or (count and start < 112):
            raise ValueError("invalid DEX table")
        return item.iter_unpack(memoryview(data)[start:end])

    def signature(method):
        owner, proto, name = methods[method]
        _, result, params = protos[proto]
        count = u32(params) if params else 0
        if count > 65535:
            raise ValueError("invalid parameters")
        args = "".join(types[i] for i in unpack_from(f"<{count}H", data, params+4)) if count else ""
        return f"{types[owner]}->{strings[name]}({args}){types[result]}"

    try:
        if not re.match(rb"dex\n\d{3}\x00", data) or len(data) < 112:
            raise ValueError("invalid magic")
        if u32(32) != len(data) or u32(36) < 112 or u32(40) != 0x12345678:
            raise ValueError("unsupported header")
        strings = []
        budget = len(data) * 2
        for (pos,) in table(56, "I"):
            leb()
            end = data.index(b"\0", pos, pos + min(budget, 1 << 20))
            budget -= end - pos
            strings.append(data[pos:end].decode("utf8", "replace"))
        types = [strings[i] for (i,) in table(64, "I")]
        protos = list(table(72, "III"))
        fields = list(table(80, "HHI"))
        methods = list(table(88, "HHI"))
        ids = {i: s.lower() for i, s in enumerate(strings)
               if s.lower().startswith("151c") and UUID.fullmatch(s)}
        relevant = {i for i, s in enumerate(strings) if NATIVE.search(s)}
        seen = set()
        budget = len(data) * 2
        for owner, _, _, _, _, _, pos, _ in table(96, "8I"):
            try:
                cls = types[owner]
                if CLASS.search(cls):
                    classes.add(cls)
                if not pos or pos in seen:
                    continue
                seen.add(pos)
                match = bool(NATIVE.search(cls))
                candidates = []
                counts = [leb() for _ in range(4)]
                for count in counts[:2]:
                    idx = 0
                    for _ in range(count):
                        idx += leb()
                        leb()
                        parent, typ, name = fields[idx]
                        if parent != owner:
                            raise ValueError("invalid field owner")
                        match |= name in relevant or bool(NATIVE.search(types[typ]))
                for count in counts[2:]:
                    idx = 0
                    for _ in range(count):
                        idx += leb()
                        flags, off = leb(), leb()
                        parent, proto, name = methods[idx]
                        if parent != owner:
                            raise ValueError("invalid method owner")
                        match |= name in relevant
                        if flags & 0x100:
                            candidates.append(signature(idx))
                        if not off:
                            continue
                        size = 2 * u32(off+12)
                        budget -= size
                        if budget < 0 or off+16+size > len(data):
                            raise ValueError("invalid code size")
                        code = data[off+16:off+16+size]
                        if b"\x1a" not in code and b"\x1b" not in code:
                            continue
                        for key in _constants(code):
                            match |= key in relevant
                            if key in ids:
                                refs.setdefault(ids[key], set()).add(signature(idx))
                if match:
                    native.update(candidates)
            except bad:
                continue
    except bad:
        pass
    return dict(dex_classes_matching=sorted(classes)[:200], dex_native_methods=sorted(native),
                dex_uuid_refs={k: sorted(v) for k, v in refs.items()})


def analyze_apk(path, out_dir="apk_work", jadx=False):
    path, out = Path(path), Path(out_dir)
    out.mkdir(parents=True, exist_ok=True)
    report = dict(apk=path.name, dex=[], native_libraries=[], uuids={}, keywords={},
                  jadx="skipped", evidence="[UNVERIFIED-PENDING-APK]",
                  dex_classes_matching=[], dex_native_methods=[], dex_uuid_refs={})
    with ZipFile(path) as archive:
        entries = archive.infolist()
        if sum(entry.file_size for entry in entries) > 1024**3:
            raise ValueError("uncompressed archive exceeds 1 GiB")
        for entry in entries:
            name = entry.filename
            if name.lower().endswith(".so"):
                report["native_libraries"].append(name)
            if name.lower().endswith(".dex"):
                report["dex"].append(name)
                if entry.file_size <= 128 * 1024**2:
                    index = parse_dex_index(archive.read(entry))
                    for key in ("dex_classes_matching", "dex_native_methods"):
                        report[key] = sorted(set(report[key]).union(index[key]))
                    report["dex_classes_matching"] = report["dex_classes_matching"][:200]
                    for uid, callers in index["dex_uuid_refs"].items():
                        refs = report["dex_uuid_refs"]
                        refs[uid] = sorted(set(refs.get(uid, ())).union(callers))
            # DEX MUTF-8 preserves ASCII. Also cover UTF-16LE resources.
            hits, ids = set(), set()
            with archive.open(entry) as fp:
                tail = b""
                while chunk := fp.read(256 * 1024):
                    raw = tail + chunk
                    tail = raw[-80:]
                    for data in (raw, raw.replace(b"\0", b"")):
                        text = data.decode("latin1").lower().replace("/", ".")
                        ids.update(UUID.findall(text))
                        hits.update(k for k in KEYWORDS if k.lower() in text)
            for key in sorted(hits):
                report["keywords"].setdefault(key, []).append(name)
            for uid in sorted(ids):
                report["uuids"].setdefault(uid, []).append(name)
    if jadx:
        try:
            status = subprocess.run(["jadx", "--deobf", "-d", str((out / "jadx").resolve()),
                                     str(path.resolve())], timeout=600, stdout=subprocess.DEVNULL)
            report["jadx"] = status.returncode
        except (OSError, subprocess.TimeoutExpired) as exc:
            report["jadx"] = str(exc)
    root = out / "apk_analysis_report"
    root.with_suffix(".json").write_text(json.dumps(report, indent=2), encoding="utf-8")
    lines = ["# APK static analysis", report["evidence"], "Static evidence only. No protocol proof.",
             f"jadx = {report['jadx']}"]
    for key in ("dex", "native_libraries", "uuids", "keywords", "dex_classes_matching",
                "dex_uuid_refs", "dex_native_methods"):
        lines.append(f"## {key}")
        values = report[key]
        for item in values:
            detail = " → " + ", ".join(values[item]) if isinstance(values, dict) else ""
            lines.append("    " + (item + detail).replace("\n", " ").replace("\r", " "))
        if not values:
            lines.append("No hits")
    root.with_suffix(".md").write_text("\n\n".join(lines) + "\n", encoding="utf-8")
    return report
