"""[UP2-CODE-VERIFIED] Offline interoperability only. No BLE dependency."""
import re
from pathlib import Path

from cryptography.hazmat.primitives.ciphers import Cipher, algorithms, modes


def _check(data, length=16):
    if not isinstance(data, bytes) or len(data) != length:
        raise ValueError(f"expected {length} bytes")
    return data


def _cipher(key):
    return Cipher(algorithms.AES(_check(key)), modes.ECB())


def aes_ecb_encrypt_block(key: bytes, block: bytes) -> bytes:
    ctx = _cipher(key).encryptor()
    return ctx.update(_check(block)) + ctx.finalize()


def aes_ecb_decrypt_block(key: bytes, block: bytes) -> bytes:
    ctx = _cipher(key).decryptor()
    return ctx.update(_check(block)) + ctx.finalize()


def build_authenticate_payload(key: bytes, phone_rand: bytes) -> bytes:
    return aes_ecb_encrypt_block(key, _check(phone_rand, 8) + bytes(8))


def _xor(a, b):
    return bytes(x ^ y for x, y in zip(a, b, strict=True))


def build_challenge_payload(key: bytes, auth_res: bytes) -> bytes:
    dec = aes_ecb_decrypt_block(key, auth_res)
    return _xor(aes_ecb_encrypt_block(key, dec), bytes(8) + dec[8:])


class SecuredStream:
    """Use a fresh instance for each direction and session."""

    def __init__(self, seed: bytes, key: bytes):
        self._state = _check(seed)
        self._key = _check(key)
        self._offset = 0

    def xor(self, data: bytes) -> bytes:
        result = bytearray()
        for value in data:
            if self._offset == 0:
                self._state = aes_ecb_encrypt_block(self._key, self._state)
            result.append(value ^ self._state[self._offset])
            self._offset = (self._offset + 1) % 16
        return bytes(result)

    def crypt_packet(self, packet: bytes) -> bytes:
        if not 1 <= len(packet) <= 20:
            raise ValueError("invalid packet size")
        return packet[:1] + self.xor(packet[1:])


# [UP2-LOG-VERIFIED] Public known answers. Keep key material in ignored input.
GOLDEN_VECTORS = {
    "states": tuple(map(bytes.fromhex, (
        "6AB7C0132009B808A1B5FB6E672EB7BE",
        "2E7AFAF671508830E5C1C706EB46179E",
        "4AB106248CE95DC36F61C23C60594769",
        "1FC0C4E68BF82FAEB6DBBAFD28CBE909",
        "443942D5659CCE5468D425D4DEAC9200",
    ))),
    "xor": tuple(map(bytes.fromhex, ("0B42D56B", "3942D565", "3200000E"))),
    "phone_rand": bytes.fromhex("94E2963CAD32A757"),
    "auth_expected": bytes.fromhex("9E72AB68AF2519801B8E20513248B2BA"),
}


def verify_golden_vectors() -> bool:
    path = Path("references/up2_hacking/vibrate_logs.txt")
    with path.open(encoding="utf-8", errors="replace") as lines:
        match = next((m for line in lines if (m := re.search(
            r"Authentication Request : Key =([0-9A-Fa-f]{32})\b", line))), None)
    if not match:
        raise ValueError("public reference vector missing")
    key = bytes.fromhex(match[1])
    states = GOLDEN_VECTORS["states"]
    stream = SecuredStream(states[0], key)
    x, mask, result = GOLDEN_VECTORS["xor"]
    return (
        all(aes_ecb_encrypt_block(key, a) == b for a, b in zip(states, states[1:]))
        and stream.xor(bytes(49)) == b"".join(states[1:])[:49]
        and stream.xor(x) == result and _xor(x, mask) == result
        and build_authenticate_payload(key, GOLDEN_VECTORS["phone_rand"])
        == GOLDEN_VECTORS["auth_expected"]
    )
