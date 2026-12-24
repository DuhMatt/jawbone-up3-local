# Sparta 协议对照

## GATT

[LIVE-UP3-VERIFIED] Session #1 发现标准服务 `0x1800`、`0x1801`、`0x180A`。

[LIVE-UP3-VERIFIED] `0x180A` 下的固件版本 `0x2A26` 和软件版本 `0x2A28` 均为 `1.0.18-ded7be90-jenk`。

[LIVE-UP3-VERIFIED] 私有 UUID 统一省略后缀 `-4580-4111-9ca1-5056f3454fbc`。 每行前四列为 UP3 实测，破折号表示未列出。

| 服务 | 特征 | 属性 | CCCD | UP2 Java | UP2 日志 | UP3 APK |
|---|---|---|---|---|---|---|
| [LIVE-UP3-VERIFIED] `151c0000` | `151c0001` | `READ, WRITE` | — | [UP2-CODE-VERIFIED] `初始服务` | [UP2-LOG-VERIFIED] `ControlService` | [APK-4.29.0-DECOMPILED] `ControlService.l`，`LemondLink.DateTime`（12 B） |
| [LIVE-UP3-VERIFIED] `151c0000` | `151c0002` | `READ, WRITE` | — | [UP2-CODE-VERIFIED] `reset()` | [UP2-LOG-VERIFIED] `ControlService` | [APK-4.29.0-DECOMPILED] `ControlService.k`，1 B 控制寄存器，`e() = b(1)`。**仅限明确授权解绑时写入 `0x01`** |
| [LIVE-UP3-VERIFIED] `151c1000` | `151c1001` | `READ, WRITE` | — | [UP2-CODE-VERIFIED] `命令` | [UP2-LOG-VERIFIED] `StreamService` | [APK-4.29.0-DECOMPILED] `StreamService.m`，主机 → 手环的 Sparta 分帧命令 |
| [LIVE-UP3-VERIFIED] `151c1000` | `151c1002` | `READ, INDICATE` | `0x2902` | [UP2-CODE-VERIFIED] `响应` | [UP2-LOG-VERIFIED] `StreamService` | [APK-4.29.0-DECOMPILED] `StreamService.n`，手环 → 主机的 Sparta 响应（`INDICATE`） |
| [LIVE-UP3-VERIFIED] `151c1000` | `151c1003` | `READ, NOTIFY` | `0x2902` | — | [UP2-LOG-VERIFIED] 仅原始 UUID | [APK-4.29.0-DECOMPILED] `StreamService.i` 仅声明常量，类内无 `@Characteristic` 注解或读写 |
| [LIVE-UP3-VERIFIED] `151c2000` | `151c2001` | `READ, WRITE` | — | — | [UP2-LOG-VERIFIED] `not registered: 151c2000-...` | [APK-4.29.0-DECOMPILED] `StreamService.k`，仅声明常量 |
| [LIVE-UP3-VERIFIED] `151c2000` | `151c2002` | `READ, INDICATE` | `0x2902` | — | [UP2-LOG-VERIFIED] `not registered: 151c2000-...` | [APK-4.29.0-DECOMPILED] `StreamService.l`，仅声明常量 |
| [LIVE-UP3-VERIFIED] `151c3000` | `151c3001` | `READ, WRITE_NO_RESPONSE` | — | [UP2-CODE-VERIFIED] `OTA` | [UP2-LOG-VERIFIED] `OtaService` | [APK-4.29.0-DECOMPILED] `OtaService` 的 `BtleLink.OtaPacket`（`short seq` + 18 B 数据）。**严禁操作** |
| [LIVE-UP3-VERIFIED] `151c3000` | `151c3002` | `READ, NOTIFY` | `0x2902` | [UP2-CODE-VERIFIED] `otaCharacteristicUUID` | [UP2-LOG-VERIFIED] `OtaService` | [APK-4.29.0-DECOMPILED] `OtaService` 的 `Ota.OtaWriteIndication`（`-118`、`-117`、`-115`、`-114`）。**严禁操作** |

[APK-4.29.0-DECOMPILED] `151c0001` 依次保存 UTC 时间字段 `hour, minute, second, month, day, pad, year_le16, tz_offset_sec_le32`。末两项为小端有符号整数。

[LIVE-UP3-VERIFIED] Session #2 读到 `151c0001 = 00 × 12`，按上述布局解码为时钟未设置（`is_unset=True`）。

[APK-4.29.0-DECOMPILED] `StreamService.j/k/l` 分别声明 `151c2000/151c2001/151c2002`。4.29.0 的 `com.jawbone.ble.sparta` 未将该服务注册为 `GattService`。`151c1003` 和这组特征的固件用途仍待确认。

### APK 4.29.0

[APK-4.29.0-VERIFIED] `jawbone-upopen-4.29.0.apk` 含 `classes.dex` 和 `classes2.dex`。全部 13 个 `151c*` UUID 均见于 `classes.dex`。包内可见 `Thorpe`、`Spitz`、`Sparta` 和 `Pele`。

[APK-4.29.0-VERIFIED] 包内所有 ABI 均含 `libsleepAggregator.so`，库中可见 `com.jawbone`、`Sleep`、`Epoch` 和 `Sparta`，表明 APK 包含本地原生睡眠聚合逻辑。静态证据无法确认该手环的实际调用路径。

[LIVE-UP3-VERIFIED] UP3 型号 `0x2A24` 为 `Sparta`（末尾带 `\0`）。

### Session #2（Windows）

- [LIVE-UP3-VERIFIED] 广播服务为 `151c1000-4580-4111-9ca1-5056f3454fbc`。私有 GATT 的 handle 范围为 `12–37`，`151c0002` (13) 排在 `151c0001` (15) 之前，`baseline_diff: []`。
- [LIVE-UP3-VERIFIED] `0x2A24="Sparta\0"`，`0x2A29="Jawbone\0"`，`0x2A23` 带描述符 `0x2903`，未发现 `0x2A27`。
- [LIVE-UP3-VERIFIED] `PPCP 0x2A04` 的首选间隔、从机延迟、监督超时依次为 `20–40 ms / 0 / 3000 ms`。
- [APK-4.29.0-DECOMPILED] `Thorpe` 对应 UP3（`BandType(13)`，序列号末位为 `'7'`），`Spitz` 对应 UP2（`BandType(14)`），`Sky` 对应 UP4。`SpartaDevice.P()/Q()/R()` 仅对 `Thorpe` 和 `Sky` 启用 `HeartRateResponse`、`HeartRateNotification`。

### Session #5（控制寄存器与配对超时）

[LIVE-UP3-VERIFIED] 经用户授权，按 `ControlService.e()` 向 `151c0002` 写入 `0x01`。写前读值为 `00`，写入获确认，随后立即断连，回读报 `BleakError: disconnected`。此记录仅适用于该次授权操作。

[LIVE-UP3-VERIFIED] 重连后，`KeyExchangeRequest (0x03)` 收到 `01 fe fc fb 00`。第三字节是状态 `0xFC`（有符号值 `-4`，`PAIR_TIMEOUT`），消息类型为 `0xFE`，计数器为 `0xFB`，载荷为空。

[APK-4.29.0-DECOMPILED] `SpartaDevice.java:1699–1700` 在 `transaction.c.c() == -4` 时发出 `DeviceEvent.PAIR_TIMEOUT`。

## UP2 分帧

[UP2-CODE-VERIFIED] `framing.py` 每包最多 20 字节，首包为 `[pkt_idx, msg_type, flag_g, proto_counter, payload_len, payload[:15]]`，`payload_len` 是完整载荷长度。

[UP2-CODE-VERIFIED] 第 `k` 个续包（`k >= 1`）为 `[pkt_idx+k, payload[15+(k-1)*19 : 15+k*19]]`，不重复消息头。Java 示例仅实现一个续包。

### Session #3（版本握手）

[LIVE-UP3-VERIFIED] `StreamService` 经 `151c1001` 写入 `ProtocolVersionRequest (0x00)`，经 `151c1002` 的 `INDICATE` 收到 `ProtocolVersion`。实测 `000000fa00` → `00fe00fa096f1f00002906010100`。

[LIVE-UP3-VERIFIED] 响应分为包序号 `00`、帧头 `fe 00 fa 09` 和 9 B 载荷。前 6 B 按 `<HHH` 解得 `8047, 0, 1577`，通过 4.29.0 版本检查。本次仅验证版本握手。

[UNVERIFIED-PENDING-APK] 末尾 `010100` 的含义待核。

## BtleLink 操作码

[APK-4.29.0-DECOMPILED] `jawbone-upopen-4.29.0.apk` 的解密流以 4 B 头部开头，依次为 `msg_type/g`、`status/h`、`counter/i`、`payload_len/j`。`Response` 偏移 4 对应 `frame.payload` 偏移 0。`swap=true` 字段按小端解码。

[APK-4.29.0-DECOMPILED] 下表按无符号字节列出 `python/up3_tool/protocol.py` 的全部 33 项。方向与上下文共同决定消息含义。

| 操作码 | 消息 |
|---|---|
| `0x00` | [LIVE-UP3-VERIFIED] `ProtocolVersionRequest` → `ProtocolVersion`（实测响应类型 `0xFE`） |
| `0x01` | `SetConnectionSpeed` |
| `0x02` | `SpeedChangeComplete` |
| `0x03` | [LIVE-UP3-VERIFIED] `KeyExchangeRequest`，Session #5 返回 `0xFC (-4) = PAIR_TIMEOUT`，Session #6 交换成功 |
| `0x04` | [LIVE-UP3-VERIFIED] `AuthenticateRequest`，Session #6 认证响应成功 |
| `0x05` | [LIVE-UP3-VERIFIED] `ChallengeRequest`，Session #6 挑战验证通过 |
| `0x06` | [LIVE-UP3-VERIFIED] `SecureChannelRequest`，Session #6 加密通道建立成功 |
| `0x31` | `TickResponse` |
| `0x32` | `EpochResponse` |
| `0x34` | `Replay` |
| `0x35` | [LIVE-UP3-VERIFIED] `Epoch`，Session #6 解密得到 5 条记录 |
| `0x36` | `ActivitySummary` |
| `0x37` | `RealTimeSummaryStateRequest` |
| `0x38` | `RecordRateRequest` |
| `0x40` | `AlertCommand/SyncVersionResponse` |
| `0x43` | `SmartAlarmFiredResponse` |
| `0x46` | `IdleAlertFiredResponse` |
| `0x48` | `ReminderFiredResponse` |
| `0x71` | `BeginWalkingNotification` |
| `0x72` | `EndWalkingNotification` |
| `0x84` | [LIVE-UP3-VERIFIED] `BatteryReading`，Session #6 解密主动上报得到 `4300 mV` |
| `0x86` | `GetStageFirmwareInfoResponse` |
| `0x87` | `OtaProgressResponse` |
| `0xA1` | `HeartRateNotification` |
| `0xC0` | `SyncVersionResponse` |
| `0xC1` | `SyncVersionResponse` |
| `0xC2` | `SettingsSyncVersionResponse` |
| `0xC4` | [LIVE-UP3-VERIFIED] `HeartRate`，Session #6 响应解密成功，`valid=False` |
| `0xC5` | `NfcIdResponse` |
| `0xC6` | `StartTimerResponse` |
| `0xC7` | `StopTimerResponse` |
| `0xC8` | `UserModeResponse` |
| `0xD1` | `UserModeChangedResponse` |

### UP3 数据字段

- [APK-4.29.0-DECOMPILED] `SpartaDevice.java:465-475` 确认 `BatteryReading (0x84)` 的 `<BBH` 字段依次为状态标志 `d`、固件上报的电量百分比 `e`（传给 `DeviceInfo.updateBatteryPercent`）及电压 `f`（`voltage_mv`）。
- [LIVE-UP3-VERIFIED] `ReplayResponse (0x34)` 的载荷以 **8 字节头部**开始，从偏移量 8 起按每条 13 字节解析 `TickRecord`。
- [LIVE-UP3-VERIFIED] `HeartRate (0xC4)` 仅在 `status_byte == 1` 时有效（`valid=True`）。当 `status_byte == 0` 时，`bpm` 可能是噪声，时间戳也可能错误，应丢弃该读数。

### UP2 日志解码

- [UP2-LOG-VERIFIED] `BatteryReading (0x84)` 的 `00086B0E` 按 `<BBH` 解得 `d=0, e=8, voltage_mv=3691`（3.691 V）。
- [UP2-LOG-VERIFIED] `EpochResponse (0x32)` 的 `0100590000000BBBA35500000000` 按 `<H` 读取 `count=1`，再按 `<III` 解得 `field_d=89, field_e=1436793611, field_f=0`。将 `field_e` 作为 Unix 秒换算得 `2015-07-13T13:20:11Z`，与 `vibrate_logs.txt` 的 `07-13` 日期一致。

## UP2 消息索引

- [UP2-LOG-VERIFIED] 版本与认证涉及 `ProtocolVersionRequest (0x00)`、`KeyExchangeRequest (0x03)`、`AuthenticateRequest (0x04)`、`ChallengeRequest (0x05)`、`SecureChannelRequest (0x06)`。
- [UP2-LOG-VERIFIED] 状态与配置记录包括 `BatteryReading`、`EpochResponse`、`UserModeRequest/Response`、`NfcIdRequest/Response`、`SetErrorCursor`、`GetStageFirmwareInfo/Response`。
- [UP2-LOG-VERIFIED] 连接记录包括 `SetConnectionSpeedRequest/Response`、`SpeedChangeCompleteResponse`。
- [UP2-CODE-VERIFIED] Java 的 `alertReq` 示例对应 `Alert/Vibrate (0x40, [0x04])`。[UNVERIFIED-PENDING-APK] 同名日志消息待核。

## UP3 加密通道

[LIVE-UP3-VERIFIED] [Session #6](04-live-device-observations.md#session-6full-encrypted-session-success) 完成密钥交换和双向认证。`SecuredStream` 使用 `AES-128-ECB` 单块运算生成 `OFB` 密钥流，成功发送加密查询并解密电池、Epoch 和心率数据。

## UP2 加密与黄金向量

[UP2-CODE-VERIFIED] `crypto.py` 使用 `AES-128-ECB` 单块运算。`SecuredStream(seed, key)` 按 `OFB` 方式反复加密前一块，跨包连续取密钥流，与受保护包的字节 `[1..]` 异或，字节 `[0]` 保持明文。

[UP2-CODE-VERIFIED] 测试通过 `verify_golden_vectors()` 从 Git 已忽略的 `references/up2_hacking/vibrate_logs.txt` 读取样本密钥。

[UP2-LOG-VERIFIED] UP2 样本密钥已省略，日志中的连续块如下。

```text
6AB7C0132009B808A1B5FB6E672EB7BE
-> 2E7AFAF671508830E5C1C706EB46179E
-> 4AB106248CE95DC36F61C23C60594769
-> 1FC0C4E68BF82FAEB6DBBAFD28CBE909
-> 443942D5659CCE5468D425D4DEAC9200
```

[UP2-LOG-VERIFIED] 异或校验为 `0B42D56B xor 3942D565 = 3200000E`。

## 禁止操作 (Prohibited Operations)

- [LIVE-UP3-VERIFIED] 默认禁止写入 `151c0002`。唯一例外是用户明确授权解除旧配对后写入 `0x01`。CLI 要求显式指定 `control-unpair` 和 `--i-confirm-unpair`，普通连接失败不得自动触发解绑。

- [UP2-CODE-VERIFIED] **禁止照搬 UP2 的 `151c0002` 重置写法**。`JawboneDevice.reset()` 向它写入 `{0x00}` 以强制断开或重置。
- [UP2-LOG-VERIFIED] `151c3001` 属于 `OtaService`。**无条件禁止操作整个 OtaService（`151c3000/3001/3002`）**，仅可枚举元数据。
- [UNVERIFIED-PENDING-APK] UP3 只读阶段跳过整个 `OTA` 服务的值读取，禁止任何写入、订阅、认证、重放、振动、模式切换、调速及升级，包括写入 `CCCD 0x2902`。
