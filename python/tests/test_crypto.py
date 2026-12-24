from pathlib import Path

import pytest

from up3_tool.crypto import (aes_ecb_decrypt_block, aes_ecb_encrypt_block,
                             build_authenticate_payload, build_challenge_payload,
                             SecuredStream, verify_golden_vectors)


def test_aes_and_challenge():
    key = bytes(range(16))
    block = bytes.fromhex("00112233445566778899aabbccddeeff")
    encrypted = bytes.fromhex("69c4e0d86a7b0430d8cdb78070b4c55a")
    assert aes_ecb_encrypt_block(key, block) == encrypted
    assert aes_ecb_decrypt_block(key, encrypted) == block
    assert build_challenge_payload(key, encrypted) == bytes.fromhex("69c4e0d86a7b043050541d3bbc692ba5")
    assert build_authenticate_payload(key, block[:8]) == aes_ecb_encrypt_block(key, block[:8] + bytes(8))
    for invalid in (b"", bytes(15), bytes(32)):
        with pytest.raises(ValueError):
            SecuredStream(block, invalid)
        with pytest.raises(ValueError):
            build_authenticate_payload(key, invalid)


def test_public_reference(monkeypatch):
    root = Path(__file__).resolve().parents[2]
    if not (root / "references/up2_hacking/vibrate_logs.txt").exists():
        pytest.skip("local UP2 reference absent")
    monkeypatch.chdir(root)
    assert verify_golden_vectors()
