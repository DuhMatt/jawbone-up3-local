from zipfile import ZipFile

from up3_tool.apk_analyzer import analyze_apk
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
