# UP3 live device observations

## Session #1

- [LIVE-UP3-VERIFIED] Captured on `2026-12-24` using `nRF Connect` on Android.
- [LIVE-UP3-VERIFIED] The band advertised as `UP3` at `<UP3_BLE_ADDRESS>` with RSSI `-65 dBm`.
- [LIVE-UP3-VERIFIED] Connection state was `CONNECTED / NOT BONDED`.
- [LIVE-UP3-VERIFIED] Standard services included `0x1800`, `0x1801`, and `0x180A`.
- [LIVE-UP3-VERIFIED] Under `0x180A`, firmware `0x2A26` and software `0x2A28` both returned `1.0.18-ded7be90-jenk`.

### Private services

[LIVE-UP3-VERIFIED] Private UUIDs omit the suffix `-4580-4111-9ca1-5056f3454fbc`.

| Service | Characteristic | Properties | CCCD |
|---|---|---|---|
| [LIVE-UP3-VERIFIED] `151c0000` | `151c0001` | `READ, WRITE` | - |
| [LIVE-UP3-VERIFIED] `151c0000` | `151c0002` | `READ, WRITE` | - |
| [LIVE-UP3-VERIFIED] `151c1000` | `151c1001` | `READ, WRITE` | - |
| [LIVE-UP3-VERIFIED] `151c1000` | `151c1002` | `READ, INDICATE` | `0x2902` |
| [LIVE-UP3-VERIFIED] `151c1000` | `151c1003` | `READ, NOTIFY` | `0x2902` |
| [LIVE-UP3-VERIFIED] `151c2000` | `151c2001` | `READ, WRITE` | - |
| [LIVE-UP3-VERIFIED] `151c2000` | `151c2002` | `READ, INDICATE` | `0x2902` |
| [LIVE-UP3-VERIFIED] `151c3000` | `151c3001` | `READ, WRITE_NO_RESPONSE` | - |
| [LIVE-UP3-VERIFIED] `151c3000` | `151c3002` | `READ, NOTIFY` | `0x2902` |

## Session #2 (2026-12-24, read-only Windows Bleak inspection of `<UP3_BLE_ADDRESS>`)

[LIVE-UP3-VERIFIED] Captured at `2026-12-24T09:22:15Z` on Windows using `up3_tool` and `Bleak 3.1.0`.

[LIVE-UP3-VERIFIED] `scan` returned `UP3`, `<UP3_BLE_ADDRESS>`, and `-62 dBm`. The advertised service was `151c1000-4580-4111-9ca1-5056f3454fbc`, classified as `family: "sparta"`.

[LIVE-UP3-VERIFIED] `inspect` returned `baseline_diff: []`. All four private services, nine characteristics, properties, and `0x2902` CCCDs matched Session #1.

### Standard services

| Service (handle) | Characteristic (handle) | Value or properties |
|---|---|---|
| [LIVE-UP3-VERIFIED] `GAP 0x1800` (1) | `0x2A00` (2) | `555033` = `"UP3"`, `read, write` |
| [LIVE-UP3-VERIFIED] `GAP` (1) | `0x2A01` (4) | `0000`, `read` |
| [LIVE-UP3-VERIFIED] `GAP` (1) | `0x2A04` (6) | `PPCP` raw `1000200000002c01`, minimum interval `20.0 ms`, maximum interval `40.0 ms`, peripheral latency `0`, supervision timeout `3000 ms` |
| [LIVE-UP3-VERIFIED] `GATT 0x1801` (8) | `0x2A05` (9) Service Changed | `indicate`, `CCCD 0x2902` (11) |
| [LIVE-UP3-VERIFIED] `DIS 0x180A` (38) | `0x2A24` (39) | Model `53706172746100` = `"Sparta\0"` |
| [LIVE-UP3-VERIFIED] `DIS` (38) | `0x2A25` (41) | Serial `<UP3_SERIAL>` (redacted, full value retained only in ignored `captures/`) |
| [LIVE-UP3-VERIFIED] `DIS` (38) | `0x2A26` (43) | Firmware `1.0.18-ded7be90-jenk` |
| [LIVE-UP3-VERIFIED] `DIS` (38) | `0x2A29` (45) | Manufacturer `4a6177626f6e6500` = `"Jawbone\0"` |
| [LIVE-UP3-VERIFIED] `DIS` (38) | `0x2A28` (47) | Software `1.0.18-ded7be90-jenk` |
| [LIVE-UP3-VERIFIED] `DIS` (38) | `0x2A23` (49) | System ID `<UP3_SYSTEM_ID>`, `read, broadcast`, descriptor `0x2903` (51) = `0000` |
| [LIVE-UP3-VERIFIED] `DIS` (38) | `0x2A27` | Hardware revision characteristic absent |

[UNVERIFIED-PENDING-APK] At this stage, serial suffixes `'7'` on UP3 and `'8'` in the UP2 log sample were only possible model indicators.

### Private services and characteristics

[LIVE-UP3-VERIFIED] Parentheses show decimal handles. Square brackets show `CCCD 0x2902` handles.

- [LIVE-UP3-VERIFIED] `151c0000` (12) -> `151c0002` (13, `k`) = `00`, `151c0001` (15, `l`) = `000000000000000000000000` (12 B).
- [LIVE-UP3-VERIFIED] `151c1000` (17) -> `151c1001` (18, `m`) = `00`, `151c1002` (20, `n`) = `00` [22] = `0000`, `151c1003` (23) = `00` [25] = `0000`.
- [LIVE-UP3-VERIFIED] `151c2000` (26) -> `151c2001` (27) = empty (0 B), `151c2002` (29) = empty (0 B) [31] = `0000`.
- [LIVE-UP3-VERIFIED] `151c3000` (32) -> `151c3001` (33, `m`), `151c3002` (35, `n`) [37]. Metadata only. All OTA values skipped.

[UP2-LOG-VERIFIED] The UP2 logs list these groups in order as `ControlService`, `StreamService`, `not registered`, and `OtaService`. Likewise, `connection_logs.txt` lists `151c0002` before `151c0001` and omits `0x2A27`.

### Reconnecting after disconnection

[LIVE-UP3-VERIFIED] Running a second command with `--read-private-readonly` immediately after disconnecting raised `bleak.exc.BleakDeviceNotFoundError` on WinRT. At the time, `ble_probe.py` passed the address directly to `BleakClient(target)` without scanning or retrying. That attempt returned no private values. A later read-only inspection produced the results above.

## Read-only checklist

- [x] [LIVE-UP3-VERIFIED] Read available DIS fields and confirmed `0x2A27` was absent.
- [x] [LIVE-UP3-VERIFIED] Read the GAP name, appearance, and PPCP.
- [x] [LIVE-UP3-VERIFIED] Read `151c0001`, `151c0002`, `151c1001`, `151c1002`, `151c1003`, `151c2001`, `151c2002` values. Skipped OTA values.

## Session #3 (2026-12-24, allowlisted version probe)

- [LIVE-UP3-VERIFIED] `<UP3_BLE_ADDRESS>` answered `ProtocolVersionRequest (0x00)` on the first attempt. TX on `151c1001` was `000000fa00` and RX on `151c1002` was `00fe00fa096f1f00002906010100`.
- [LIVE-UP3-VERIFIED] Response header `seq=0x00, msg_type=0xFE (254), status=0x00 (OK), tx_counter=0xFA (250), payload_len=0x09 (9)`.
- [LIVE-UP3-VERIFIED] `protocol_id=0x1F6F (8047), major=0, minor=0x0629 (1577)` satisfied the `com.jawbone.upopen` 4.29.0 version requirement (`minor >= 32`), yielding `matches_sparta_429=True`.
- [LIVE-UP3-VERIFIED] The probe called `stop_notify` in `finally` to attempt to unsubscribe from `151c1002`.
- [UNVERIFIED-PENDING-APK] The last three bytes `010100` remain unexplained and are preserved unchanged in `extra_hex`.

## Session #4 (2026-12-24, live key exchange test)

- [LIVE-UP3-VERIFIED] `2026-12-24T10:02:26Z` ran `up3_tool session --address <UP3_BLE_ADDRESS> --allow-key-exchange --key-exchange-timeout 15 --listen-seconds 4`.
- [LIVE-UP3-VERIFIED] `ProtocolVersionRequest (0x00)` again succeeded with `protocol_id=8047, major=0, minor=1577, matches_sparta_429=True, extra_hex="010100"`.
- [LIVE-UP3-VERIFIED] `KeyExchangeRequest (0x03)` timed out after 15 seconds. The report showed `stage="key_exchange", error="TimeoutError", key_exchanged=False, secured=False, unsolicited=[]`. No key was saved.

### Hypotheses at the time

1. [UNVERIFIED-PENDING-LIVE] The band might have needed a charging cable to wake it or a touch to confirm pairing within 15 seconds.
2. [UNVERIFIED-PENDING-LIVE] An existing pairing or shared key from the old phone might have caused the band to ignore new requests.

### Options considered after Session #4

**Never perform a factory reset without explicit user approval.**

- A [UNVERIFIED-PENDING-LIVE] Retry with `session --allow-key-exchange --key-exchange-timeout 30` and tap immediately when the band vibrates or flashes.
- B [UNVERIFIED-PENDING-LIVE] If previously paired with an owner-controlled rooted Android phone, the original 16-byte key might still be available in `com.jawbone.upopen` app data, avoiding a reset.
- C [UNVERIFIED-PENDING-LIVE] Observe whether connecting the charger initiates pairing mode without a reset.

## Session #5 (2026-12-24, authorized unpairing and pairing timeout)

- [LIVE-UP3-VERIFIED] At `10:14:10Z`, the user explicitly authorized `control-unpair` on `<UP3_BLE_ADDRESS>`. The initial read gave `before_hex="00"`. The band acknowledged `0x01` on `151c0002` (`write_ok=true`), then immediately disconnected. Readback produced `after_error="BleakError: disconnected"`.
- [LIVE-UP3-VERIFIED] At `10:15:11Z`, another `session --allow-key-exchange` completed `ProtocolVersionRequest (0x00)` with `8047 / 0 / 1577` and `extra_hex="010100"`.
- [LIVE-UP3-VERIFIED] Session #4 timed out on the client. This time the band explicitly answered `KeyExchangeRequest (0x03)` with `01fefcfb00`, decoding as `seq=0x01, msg_type=0xFE, status=0xFC (-4), tx_counter=0xFB, payload_len=0x00`.
- [APK-4.29.0-DECOMPILED] `SpartaDevice.java:1699-1700` maps `transaction.c.c() == -4` to `PAIR_TIMEOUT`.
- [UNVERIFIED-PENDING-LIVE] The response suggested the band had unpaired and timed out waiting for touch confirmation. This session alone could not establish whether the old key was erased or a tap would complete pairing.

## Session #6 Encrypted session

- [LIVE-UP3-VERIFIED] At `2026-12-24T10:21:22Z`, `<UP3_BLE_ADDRESS>` completed pairing, mutual authentication, and encrypted channel setup. The user observed three cycling LEDs during confirmation.
- [LIVE-UP3-VERIFIED] `stage="complete", error=null, key_exchanged=true, secured=true`. The 16-byte key was saved locally in a file excluded from version control.
- [LIVE-UP3-VERIFIED] `protocol_id=8047, major=0, minor=1577, matches_sparta_429=True, extra_hex="010100"`.

### SecuredStream decryption results

| Message | Observed fields |
|---|---|
| [LIVE-UP3-VERIFIED] Unsolicited `BatteryReading (0x84)` | `d_byte=1, e_byte=58, voltage_mv=4300` (4.300 V) |
| [LIVE-UP3-VERIFIED] `Epoch (0x35)` | `count=5`. The first four records had `field_d=40..43`, each with `field_e=536896676, field_f=1`. The last had `field_d=44, field_e=0, field_f=1`. |
| [LIVE-UP3-VERIFIED] `HeartRate (0xC4)` | `status_byte=0, valid=False, bpm=0, timestamp=2260055177`. The band was unworn with no active measurement. No valid heart rate was obtained. |

## Session #7 Automatic reconnection

[LIVE-UP3-VERIFIED] The saved 16-byte key from Session #6 restored the encrypted channel automatically (`key_exchanged=false, secured=true`). No tap, long press, or new key exchange was needed.

## Session #8 Offline Android app sync

### Clock sync and data decoding

- [LIVE-UP3-VERIFIED] After the offline Android app synchronized the clock via `151c0001`, the band's Epoch timestamps updated to 2026.
- [LIVE-UP3-VERIFIED] The corrected `ReplayResponse (0x34)` parser skips the 8-byte header before reading 13-byte `TickRecord` entries.
- [LIVE-UP3-VERIFIED] While unworn on the charger, the band reported `HeartRate (0xC4)` values of 90, 91, and 92 bpm with `status_byte=0` and timestamps in 1995 or 1997. Requiring `status == 1` correctly rejected all three spurious readings.
