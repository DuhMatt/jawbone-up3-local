"""UP2 framing. Repeated continuations are an offline generalization."""
from dataclasses import dataclass

from .crypto import SecuredStream


@dataclass(frozen=True)
class SpartaFrame:
    pkt_idx: int
    msg_type: int
    flag_g: int = 0
    proto_counter: int = 0
    payload: bytes = b""


def encode_packets(frame: SpartaFrame, stream: SecuredStream | None = None) -> list[bytes]:
    data = frame.payload
    header = bytes((frame.pkt_idx, frame.msg_type, frame.flag_g,
                    frame.proto_counter, len(data)))
    packets = [header + data[:15]]
    for offset in range(15, len(data), 19):
        idx = (frame.pkt_idx + len(packets)) % 256
        packets.append(bytes([idx]) + data[offset:offset + 19])
    return [stream.crypt_packet(p) for p in packets] if stream else packets


class SpartaStreamDecoder:
    """Feed arbitrary chunks. Discard decoder and stream after a sequence error."""

    def __init__(self, stream: SecuredStream | None = None):
        self._stream = stream
        self._buffer = bytearray()
        self._header = None
        self._payload = bytearray()

    def _take(self, size):
        data = bytes(self._buffer[:size])
        del self._buffer[:size]
        return self._stream.xor(data) if self._stream else data

    def feed(self, data: bytes) -> list[SpartaFrame]:
        self._buffer.extend(data)
        frames = []
        while True:
            if self._header is None:
                if len(self._buffer) < 5:
                    break
                self._index = self._buffer.pop(0)
                self._header = bytes([self._index]) + self._take(4)
                self._first = True
            remaining = self._header[4] - len(self._payload)
            size = min(15 if self._first else 19, remaining)
            if len(self._buffer) < size + (0 if self._first else 1):
                break
            if not self._first:
                self._index = (self._index + 1) % 256
                if self._buffer.pop(0) != self._index:
                    raise ValueError("unexpected continuation index")
            self._payload.extend(self._take(size))
            self._first = False
            if remaining == size:
                frames.append(SpartaFrame(*self._header[:4], bytes(self._payload)))
                self._header = None
                self._payload.clear()
        return frames

    def finish(self):
        if self._buffer or self._header is not None:
            raise ValueError("truncated frame")
