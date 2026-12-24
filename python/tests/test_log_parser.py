from pathlib import Path

import pytest

from up3_tool.log_parser import parse_lines, parse_logs


def test_fields_and_redaction():
    result = parse_lines(["D/UPOPEN﹕ StreamService >>> writeOutputStream > KeyExchangeRequest >",
                          " f >> (0, 63, 0) > 0x03", " d >> (4, 63, 0) > ABCDEF",
                          "D/SecuredStream﹕ 0B42D56B xor 3942D565 = 3200000E"])
    assert result["messages"][0]["fields"] == {"f": "0x03"}
    assert result["secured_stream"][0]["result"] == "3200000E"


@pytest.mark.parametrize("file", ["connection", "vibrate"])
def test_reference(file):
    path = Path(__file__).resolve().parents[2] / f"references/up2_hacking/{file}_logs.txt"
    if not path.exists():
        pytest.skip("local UP2 log absent")
    report = parse_logs(path)
    assert len(report["services"]) == 7
    assert len(report["characteristics"]) == 19
    assert report["metadata"]["package"] == "com.jawbone.upopen"
    service = next(s for s in report["discovery"] if s["name"] == "StreamService")
    assert service["characteristics"][1]["properties"] == ["READ", "INDICATE"]
    assert report["battery_events"] and report["epoch_events"]
    assert any(x["kind"] == "seed" for x in report["secured_stream"])
    assert report["messages"][0]["name"] == "ProtocolVersionRequest"
