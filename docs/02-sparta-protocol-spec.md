# Sparta protocol reference

## GATT

[LIVE-UP3-VERIFIED] Session #1 found standard services `0x1800`, `0x1801`, and `0x180A`.

[LIVE-UP3-VERIFIED] Under `0x180A`, firmware `0x2A26` and software `0x2A28` both returned `1.0.18-ded7be90-jenk`.

[LIVE-UP3-VERIFIED] Private UUIDs omit the suffix `-4580-4111-9ca1-5056f3454fbc`. The first four columns show UP3 measurements. A dash means no entry was listed.

| Service | Characteristic | Properties | CCCD | UP2 Java | UP2 logs | UP3 APK |
|---|---|---|---|---|---|---|
| [LIVE-UP3-VERIFIED] `151c0000` | `151c0001` | `READ, WRITE` | - | [UP2-CODE-VERIFIED] `initial service` | [UP2-LOG-VERIFIED] `ControlService` | [APK-4.29.0-DECOMPILED] `ControlService.l`, `LemondLink.DateTime` (12 B) |
| [LIVE-UP3-VERIFIED] `151c0000` | `151c0002` | `READ, WRITE` | - | [UP2-CODE-VERIFIED] `reset()` | [UP2-LOG-VERIFIED] `ControlService` | [APK-4.29.0-DECOMPILED] `ControlService.k`, one-byte control register. `e()` calls `b(1)`. **Write `0x01` only for explicitly authorized unpairing.** |
| [LIVE-UP3-VERIFIED] `151c1000` | `151c1001` | `READ, WRITE` | - | [UP2-CODE-VERIFIED] `command` | [UP2-LOG-VERIFIED] `StreamService` | [APK-4.29.0-DECOMPILED] `StreamService.m`, framed Sparta commands from host to band |
| [LIVE-UP3-VERIFIED] `151c1000` | `151c1002` | `READ, INDICATE` | `0x2902` | [UP2-CODE-VERIFIED] `response` | [UP2-LOG-VERIFIED] `StreamService` | [APK-4.29.0-DECOMPILED] `StreamService.n`, Sparta responses from band to host (`INDICATE`) |
| [LIVE-UP3-VERIFIED] `151c1000` | `151c1003` | `READ, NOTIFY` | `0x2902` | - | [UP2-LOG-VERIFIED] raw UUID only | [APK-4.29.0-DECOMPILED] `StreamService.i` is a constant only. No `@Characteristic` annotation or I/O in this class. |
| [LIVE-UP3-VERIFIED] `151c2000` | `151c2001` | `READ, WRITE` | - | - | [UP2-LOG-VERIFIED] `not registered: 151c2000-...` | [APK-4.29.0-DECOMPILED] `StreamService.k`, constant only |
| [LIVE-UP3-VERIFIED] `151c2000` | `151c2002` | `READ, INDICATE` | `0x2902` | - | [UP2-LOG-VERIFIED] `not registered: 151c2000-...` | [APK-4.29.0-DECOMPILED] `StreamService.l`, constant only |
| [LIVE-UP3-VERIFIED] `151c3000` | `151c3001` | `READ, WRITE_NO_RESPONSE` | - | [UP2-CODE-VERIFIED] `OTA` | [UP2-LOG-VERIFIED] `OtaService` | [APK-4.29.0-DECOMPILED] `OtaService`, `BtleLink.OtaPacket` (`short seq` plus 18 data bytes). **Do not operate.** |
| [LIVE-UP3-VERIFIED] `151c3000` | `151c3002` | `READ, NOTIFY` | `0x2902` | [UP2-CODE-VERIFIED] `otaCharacteristicUUID` | [UP2-LOG-VERIFIED] `OtaService` | [APK-4.29.0-DECOMPILED] `OtaService`, `Ota.OtaWriteIndication` (`-118`, `-117`, `-115`, `-114`). **Do not operate.** |

[APK-4.29.0-DECOMPILED] `151c0001` stores UTC and offset fields in order as `hour, minute, second, month, day, pad, year_le16, tz_offset_sec_le32`. The last two are signed little-endian integers.

[LIVE-UP3-VERIFIED] Session #2 read 12 zero bytes from `151c0001`, indicating an unset clock (`is_unset=True`).

[APK-4.29.0-DECOMPILED] `StreamService.j/k/l` declare `151c2000/151c2001/151c2002`, respectively. In 4.29.0, `com.jawbone.ble.sparta` does not register this service as a `GattService`. Firmware use of these characteristics and `151c1003` remains unknown.

### APK 4.29.0

[APK-4.29.0-VERIFIED] `jawbone-upopen-4.29.0.apk` contains `classes.dex` and `classes2.dex`. All 13 `151c*` UUIDs occur in `classes.dex`. The package includes `Thorpe`, `Spitz`, `Sparta`, and `Pele`.

[APK-4.29.0-VERIFIED] Every packaged ABI includes `libsleepAggregator.so` with the strings `com.jawbone`, `Sleep`, `Epoch`, and `Sparta`. This supports local native sleep aggregation. Static analysis alone cannot confirm the execution path for this band.

[LIVE-UP3-VERIFIED] UP3 model characteristic `0x2A24` returned `Sparta` with a trailing `\0`.

### Session #2 (Windows)

- [LIVE-UP3-VERIFIED] The band advertised `151c1000-4580-4111-9ca1-5056f3454fbc`. Private GATT handles spanned `12-37`, with `151c0002` (13) before `151c0001` (15). Inspection returned `baseline_diff: []`.
- [LIVE-UP3-VERIFIED] `0x2A24="Sparta\0"` and `0x2A29="Jawbone\0"`. Characteristic `0x2A23` had descriptor `0x2903`. No `0x2A27` appeared.
- [LIVE-UP3-VERIFIED] `PPCP 0x2A04` specified a preferred interval of `20-40 ms`, peripheral latency `0`, and supervision timeout `3000 ms`.
- [APK-4.29.0-DECOMPILED] `Thorpe` identifies UP3 (`BandType(13)`, serial suffix `'7'`), `Spitz` identifies UP2 (`BandType(14)`), and `Sky` identifies UP4. `SpartaDevice.P()/Q()/R()` enable `HeartRateResponse` and `HeartRateNotification` only for `Thorpe` and `Sky`.

### Session #5 (control register and pairing timeout)

[LIVE-UP3-VERIFIED] With explicit user authorization, the probe followed `ControlService.e()` and wrote `0x01` to `151c0002` after reading `00`. The band acknowledged the write and immediately disconnected. Readback returned `BleakError: disconnected`. This observation applies only to that authorized operation.

[LIVE-UP3-VERIFIED] After reconnection, `KeyExchangeRequest (0x03)` received `01 fe fc fb 00`. The third byte was status `0xFC` (signed `-4`, `PAIR_TIMEOUT`). Message type was `0xFE`, counter `0xFB`, and payload empty.

[APK-4.29.0-DECOMPILED] `SpartaDevice.java:1699-1700` emits `DeviceEvent.PAIR_TIMEOUT` when `transaction.c.c() == -4`.

## UP2 framing

[UP2-CODE-VERIFIED] `framing.py` limits packets to 20 bytes. The first packet is `[pkt_idx, msg_type, flag_g, proto_counter, payload_len, payload[:15]]`, where `payload_len` is the full payload length.

[UP2-CODE-VERIFIED] Continuation `k` (`k >= 1`) is `[pkt_idx+k, payload[15+(k-1)*19 : 15+k*19]]` without a repeated message header. The Java example implements only one continuation.

### Session #3 (version handshake)

[LIVE-UP3-VERIFIED] `StreamService` sent `ProtocolVersionRequest (0x00)` via `151c1001` and received `ProtocolVersion` by `INDICATE` on `151c1002`. The exchange was `000000fa00` -> `00fe00fa096f1f00002906010100`.

[LIVE-UP3-VERIFIED] The response contained packet index `00`, header `fe 00 fa 09`, and a 9-byte payload. The first six bytes decoded as `8047, 0, 1577` using `<HHH`, passing the 4.29.0 version check. Only the version handshake was tested.

[UNVERIFIED-PENDING-APK] The trailing `010100` remains unexplained.

## BtleLink opcodes

[APK-4.29.0-DECOMPILED] In `jawbone-upopen-4.29.0.apk`, the decrypted stream starts with a four-byte header containing `msg_type/g`, `status/h`, `counter/i`, and `payload_len/j` in order. Offset 4 in `Response` maps to offset 0 in `frame.payload`. Fields marked `swap=true` decode as little-endian.

[APK-4.29.0-DECOMPILED] The table lists all 33 entries in `python/up3_tool/protocol.py` as unsigned bytes. Direction and context determine meaning.

| Opcode | Message |
|---|---|
| `0x00` | [LIVE-UP3-VERIFIED] `ProtocolVersionRequest` -> `ProtocolVersion` (observed response type `0xFE`) |
| `0x01` | `SetConnectionSpeed` |
| `0x02` | `SpeedChangeComplete` |
| `0x03` | [LIVE-UP3-VERIFIED] `KeyExchangeRequest` returned `0xFC (-4) = PAIR_TIMEOUT` in Session #5 and succeeded in Session #6 |
| `0x04` | [LIVE-UP3-VERIFIED] `AuthenticateRequest` received a successful response in Session #6 |
| `0x05` | [LIVE-UP3-VERIFIED] `ChallengeRequest` passed verification in Session #6 |
| `0x06` | [LIVE-UP3-VERIFIED] `SecureChannelRequest` established encryption in Session #6 |
| `0x31` | `TickResponse` |
| `0x32` | `EpochResponse` |
| `0x34` | `Replay` |
| `0x35` | [LIVE-UP3-VERIFIED] `Epoch` yielded five decrypted records in Session #6 |
| `0x36` | `ActivitySummary` |
| `0x37` | `RealTimeSummaryStateRequest` |
| `0x38` | `RecordRateRequest` |
| `0x40` | `AlertCommand/SyncVersionResponse` |
| `0x43` | `SmartAlarmFiredResponse` |
| `0x46` | `IdleAlertFiredResponse` |
| `0x48` | `ReminderFiredResponse` |
| `0x71` | `BeginWalkingNotification` |
| `0x72` | `EndWalkingNotification` |
| `0x84` | [LIVE-UP3-VERIFIED] An unsolicited `BatteryReading` decrypted to `4300 mV` in Session #6 |
| `0x86` | `GetStageFirmwareInfoResponse` |
| `0x87` | `OtaProgressResponse` |
| `0xA1` | `HeartRateNotification` |
| `0xC0` | `SyncVersionResponse` |
| `0xC1` | `SyncVersionResponse` |
| `0xC2` | `SettingsSyncVersionResponse` |
| `0xC4` | [LIVE-UP3-VERIFIED] `HeartRate` decrypted successfully in Session #6 with `valid=False` |
| `0xC5` | `NfcIdResponse` |
| `0xC6` | `StartTimerResponse` |
| `0xC7` | `StopTimerResponse` |
| `0xC8` | `UserModeResponse` |
| `0xD1` | `UserModeChangedResponse` |

### UP3 data fields

- [APK-4.29.0-DECOMPILED] `SpartaDevice.java:465-475` maps `BatteryReading (0x84)` layout `<BBH` to status flag `d`, firmware percentage `e` (passed to `DeviceInfo.updateBatteryPercent`), and voltage `f` (`voltage_mv`).
- [LIVE-UP3-VERIFIED] `ReplayResponse (0x34)` starts with an **8-byte payload header**. Parse 13-byte `TickRecord` entries from offset 8.
- [LIVE-UP3-VERIFIED] `HeartRate (0xC4)` is valid (`valid=True`) only for `status_byte == 1`. Discard `status_byte == 0` readings because `bpm` may be noise and timestamps may be wrong.

### Decoding UP2 logs

- [UP2-LOG-VERIFIED] `BatteryReading (0x84)` payload `00086B0E` decodes with `<BBH` to `d=0, e=8, voltage_mv=3691` (3.691 V).
- [UP2-LOG-VERIFIED] For `EpochResponse (0x32)` payload `0100590000000BBBA35500000000`, read `count=1` with `<H`, then `field_d=89, field_e=1436793611, field_f=0` with `<III`. Interpreting `field_e` as Unix seconds gives `2015-07-13T13:20:11Z`, matching `07-13` in `vibrate_logs.txt`.

## UP2 message index

- [UP2-LOG-VERIFIED] Version and authentication include `ProtocolVersionRequest (0x00)`, `KeyExchangeRequest (0x03)`, `AuthenticateRequest (0x04)`, `ChallengeRequest (0x05)`, `SecureChannelRequest (0x06)`.
- [UP2-LOG-VERIFIED] Status and configuration include `BatteryReading`, `EpochResponse`, `UserModeRequest/Response`, `NfcIdRequest/Response`, `SetErrorCursor`, `GetStageFirmwareInfo/Response`.
- [UP2-LOG-VERIFIED] Connection management include `SetConnectionSpeedRequest/Response`, `SpeedChangeCompleteResponse`.
- [UP2-CODE-VERIFIED] The Java `alertReq` example maps to `Alert/Vibrate (0x40, [0x04])`. [UNVERIFIED-PENDING-APK] A matching log message remains unconfirmed.

## UP3 encrypted channel

[LIVE-UP3-VERIFIED] [Session #6](04-live-device-observations.md#session-6-encrypted-session) completed key exchange and mutual authentication. `SecuredStream` generated an `OFB` keystream using single-block `AES-128-ECB` operations. Encrypted queries succeeded and battery, Epoch, and heart rate data decrypted correctly.

## UP2 encryption and golden vectors

[UP2-CODE-VERIFIED] `crypto.py` uses single-block `AES-128-ECB` operations. `SecuredStream(seed, key)` repeatedly encrypts the previous block in `OFB` mode. The continuous keystream spans packets and XORs with protected bytes `[1..]`. Byte `[0]` remains clear.

[UP2-CODE-VERIFIED] Tests use `verify_golden_vectors()` to load the sample key from the untracked `references/up2_hacking/vibrate_logs.txt`.

[UP2-LOG-VERIFIED] The following consecutive UP2 log blocks omit the sample key.

```text
6AB7C0132009B808A1B5FB6E672EB7BE
-> 2E7AFAF671508830E5C1C706EB46179E
-> 4AB106248CE95DC36F61C23C60594769
-> 1FC0C4E68BF82FAEB6DBBAFD28CBE909
-> 443942D5659CCE5468D425D4DEAC9200
```

[UP2-LOG-VERIFIED] The XOR check gives `0B42D56B xor 3942D565 = 3200000E`.

## Prohibited Operations

- [LIVE-UP3-VERIFIED] Writes to `151c0002` are disabled by default. The sole exception is `0x01` for explicitly authorized unpairing. The CLI requires both `control-unpair` and `--i-confirm-unpair`. Connection failures must never trigger automatic unpairing.

- [UP2-CODE-VERIFIED] **Never copy the UP2 reset write to `151c0002`.** `JawboneDevice.reset()` writes `{0x00}` to force disconnection or reset.
- [UP2-LOG-VERIFIED] `151c3001` belongs to `OtaService`. **All OtaService operations (`151c3000/3001/3002`) are prohibited** except metadata enumeration.
- [UNVERIFIED-PENDING-APK] During read-only UP3 probing, skip all OTA values. Prohibit writes (including `CCCD 0x2902`), subscriptions, authentication, replay, vibration, mode changes, speed changes, and upgrades.
