import pytest

from up3_tool.crypto import SecuredStream
from up3_tool.framing import SpartaFrame, SpartaStreamDecoder, encode_packets


@pytest.mark.parametrize("secure", [True, False])
@pytest.mark.parametrize("chunk", [1, 4, 20, 1000])
def test_roundtrip(secure, chunk):
    tx = SecuredStream(bytes(16), bytes(range(16))) if secure else None
    rx = SecuredStream(bytes(16), bytes(range(16))) if secure else None
    frames = [SpartaFrame(255, 5, 0, 9, bytes(range(n))) for n in (0, 15, 16, 34, 35, 255)]
    wire = bytearray()
    for frame in frames:
        packets = encode_packets(frame, tx)
        assert all(p[0] == (255 + i) % 256 and len(p) <= 20 for i, p in enumerate(packets))
        wire.extend(b"".join(packets))
    decoder = SpartaStreamDecoder(rx)
    assert [f for i in range(0, len(wire), chunk)
            for f in decoder.feed(wire[i:i + chunk])] == frames
    decoder.finish()


def test_exact_header_and_errors():
    packets = encode_packets(SpartaFrame(1, 4, 0, 7, bytes(range(16))))
    assert packets == [b"\x01\x04\x00\x07\x10" + bytes(range(15)), b"\x02\x0f"]
    decoder = SpartaStreamDecoder()
    assert decoder.feed(packets[0]) == []
    with pytest.raises(ValueError):
        decoder.finish()
    with pytest.raises(ValueError):
        decoder.feed(b"\x03\x0f")
    with pytest.raises(ValueError):
        encode_packets(SpartaFrame(0, 0, payload=bytes(256)))
