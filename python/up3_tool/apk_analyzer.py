"""Static ZIP inspection. No extraction or execution of package code."""
import json
import re
import subprocess
from pathlib import Path
from zipfile import ZipFile

KEYWORDS = """Thorpe Spitz Sparta Pele BandSparta SpartaDevice StreamService
ControlService OtaService SecuredStream KeyExchange AuthenticateRequest ChallengeRequest
SecureChannel Epoch BatteryReading HeartRate RestingHeartRate Bioimpedance SkinTemp
AmbientTemp Sleep com.jawbone""".split()
UUID = re.compile(r"151c[0-9a-f]{4}-4580-4111-9ca1-5056f3454fbc|"
                  r"f7c9[0-9a-f]{4}(?:-[0-9a-f]{4}){3}-[0-9a-f]{12}", re.I)


def analyze_apk(path, out_dir="apk_work", jadx=False):
    path, out = Path(path), Path(out_dir)
    out.mkdir(parents=True, exist_ok=True)
    report = dict(apk=path.name, dex=[], native_libraries=[], uuids={}, keywords={},
                  jadx="skipped", evidence="[UNVERIFIED-PENDING-APK]")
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
    lines = ["# APK static analysis", report["evidence"], "String hits only. No protocol proof.",
             f"jadx = {report['jadx']}"]
    for key in ("dex", "native_libraries", "uuids", "keywords"):
        lines.append(f"## {key}")
        values = report[key]
        for item in values:
            detail = " → " + ", ".join(values[item]) if isinstance(values, dict) else ""
            lines.append("    " + (item + detail).replace("\n", " ").replace("\r", " "))
        if not values:
            lines.append("No hits")
    root.with_suffix(".md").write_text("\n\n".join(lines) + "\n", encoding="utf-8")
    return report
