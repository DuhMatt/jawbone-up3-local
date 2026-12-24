from struct import pack, pack_into
from zipfile import ZipFile

from up3_tool.apk_analyzer import analyze_apk, parse_dex_index
from up3_tool.uuids import LEGACY_SERVICE, OTA


def test_zip(tmp_path, monkeypatch):
    path = tmp_path / "sample.apk"
    with ZipFile(path, "w") as z:
        z.writestr("classes.dex", b"dex\n035\0Lcom/jawbone/Thorpe/BandSparta;")
        z.writestr("classes2.dex", "x" * 262140 + OTA.upper())
        z.writestr("lib/x86/libtest.so", LEGACY_SERVICE)
        z.writestr("resources.arsc", "RestingHeartRate".encode("utf-16le"))
    def missing(*args, **kwargs):
        assert args[0][:2] == ["jadx", "--deobf"]
        raise FileNotFoundError("missing")
    monkeypatch.setattr("up3_tool.apk_analyzer.subprocess.run", missing)
    report = analyze_apk(path, tmp_path, jadx=True)
    assert report["jadx"] == "missing"
    assert len(report["dex"]) == 2
    assert report["native_libraries"] == ["lib/x86/libtest.so"]
    assert {"Thorpe", "com.jawbone", "RestingHeartRate", "Sparta"} <= report["keywords"].keys()
    assert set(report["uuids"]) == {LEGACY_SERVICE, OTA}
    for ext in ("json", "md"):
        assert OTA in (tmp_path / f"apk_analysis_report.{ext}").read_text(encoding="utf-8")


def test_dex_index(tmp_path):
    # Minimal table fixture with two direct methods and one code item.
    data = bytearray(240)
    data[:8] = b"dex\n035\0"
    pack_into("<12I", data, 56, 5, 112, 2, 132, 1, 140, 0, 0, 2, 152, 1, 168)
    pack_into("<2I3I", data, 132, 0, 1, 1, 1, 0)
    pack_into("<HHIHHI", data, 152, 0, 0, 2, 0, 0, 3)
    pack_into("<I", data, 168+24, 200)
    data[200:212] = bytes.fromhex("00000200 0009d401 01890200")
    pack_into("<I", data, 212+12, 6)
    for i, s in enumerate(["LSparta;", "V", "load", "sleep", OTA]):
        pack_into("<I", data, 112+4*i, len(data))
        data.extend(bytes([len(s)]) + s.encode() + b"\0")
    pack_into("<III", data, 32, len(data), 112, 0x12345678)
    for instructions in ("1a000400 0e00000000000000", "1b0004000000 0e0000000000"):
        data[228:240] = bytes.fromhex(instructions)
        index = parse_dex_index(bytes(data))
        assert index["dex_classes_matching"] == ["LSparta;"]
        assert index["dex_uuid_refs"] == {OTA: ["LSparta;->load()V"]}
        assert index["dex_native_methods"] == ["LSparta;->sleep()V"]
    path = tmp_path / "index.apk"
    with ZipFile(path, "w") as archive:
        archive.writestr("classes.dex", data)
        archive.writestr("classes2.dex", data[:110])
    assert analyze_apk(path, tmp_path)["dex_uuid_refs"] == index["dex_uuid_refs"]
    pack_into("<I", data, 60, 0xffffffff)
    assert not parse_dex_index(bytes(data))["dex_uuid_refs"]
