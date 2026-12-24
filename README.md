# Jawbone UP3 Offline Revival

Revive the Jawbone UP3 (`Thorpe`, FW `1.0.18-ded7be90-jenk`) over BLE without Jawbone cloud servers using these Sparta protocol findings and tools.

## Findings

- **Sparta BLE** (`151c0000/1000/2000/3000-4580-4111-9ca1-5056f3454fbc`) is shared with UP2 (`Spitz`) and incompatible with UP Move (`Pele`).
- **Unpair only with authorization** by writing `0x01` to `151c0002` (`ControlService.k`). The next `0x03 KeyExchangeRequest` returns `0xFC (-4) PAIR_TIMEOUT` if unconfirmed.
- **Confirm pairing** while the three LEDs cycle by pressing and holding the band surface until one long vibration.
- **Encrypted sessions** follow `0x00 ProtocolVersion` (9 B, `<HHH` encoding `8047/0/1577` + `010100`) -> `0x03` -> `0x04` -> `0x05` -> `0x06`, using AES-128-ECB mutual authentication and OFB `SecuredStream`. The saved 16-byte key enables zero-tap auto-reconnect.
- **Clock sync** uses `151c0001` (`<BBBBBBhi`).
- **BatteryReading** (`0x84`) decodes as `<BBH` = `(flag, %, mV)`.
- **ReplayResponse** (`0x34`) has an 8-byte header followed by 13-byte `TickRecord` entries.
- **HeartRate** (`0xC4/0xA1`) is valid only when `status_byte == 1`.
- **Official APK 4.29.0** bundles `libsleepAggregator.so` for local processing and requires FW `>= 1.3.9` for `UP_TEMP_GSR`.

## Contents

- `docs/` — Sparta protocol notes
- `python/up3_tool/` — BLE CLI and protocol parsers
- `android/` — Android app source

## Quick Start

Run the Python 3.10+ CLI from PowerShell in the repository root.

```powershell
$env:PYTHONPATH = "python"
python -m pip install bleak cryptography
python -m up3_tool scan
python -m up3_tool session --address "<UP3_BLE_ADDRESS>" --allow-key-exchange
python -m up3_tool session --address "<UP3_BLE_ADDRESS>"
```

A prebuilt bilingual (English / Chinese) APK is in GitHub Releases. Build from source with `cd android && gradle testDebugUnitTest assembleDebug`.

## Safety & License

Use only offline on devices you own and never write to `OtaService (151c3000/3001/3002)`.
This project uses the [MIT License](LICENSE) and includes no Jawbone APKs, binaries, or keys.
