# Sparta 协议对照

## GATT

[LIVE-UP3-VERIFIED] Session #1 发现标准服务 `0x1800`、`0x1801`、`0x180A`。

[LIVE-UP3-VERIFIED] `0x180A` 下的固件版本 `0x2A26` 和软件版本 `0x2A28` 均为 `1.0.18-ded7be90-jenk`。

[LIVE-UP3-VERIFIED] 私有 UUID 统一省略后缀 `-4580-4111-9ca1-5056f3454fbc`。 每行前四列为 UP3 实测，破折号表示未列出。

| 服务 | 特征 | 属性 | CCCD | UP2 Java | UP2 日志 | UP3 APK |
|---|---|---|---|---|---|---|
| [LIVE-UP3-VERIFIED] `151c0000` | `151c0001` | `READ, WRITE` | — | [UP2-CODE-VERIFIED] `初始服务` | [UP2-LOG-VERIFIED] `ControlService` | [APK-4.29.0-VERIFIED] UUID 存在 |
| [LIVE-UP3-VERIFIED] `151c0000` | `151c0002` | `READ, WRITE` | — | [UP2-CODE-VERIFIED] `reset()` | [UP2-LOG-VERIFIED] `ControlService` | [APK-4.29.0-VERIFIED] UUID 存在 |
| [LIVE-UP3-VERIFIED] `151c1000` | `151c1001` | `READ, WRITE` | — | [UP2-CODE-VERIFIED] `命令` | [UP2-LOG-VERIFIED] `StreamService` | [APK-4.29.0-VERIFIED] UUID 存在 |
| [LIVE-UP3-VERIFIED] `151c1000` | `151c1002` | `READ, INDICATE` | `0x2902` | [UP2-CODE-VERIFIED] `响应` | [UP2-LOG-VERIFIED] `StreamService` | [APK-4.29.0-VERIFIED] UUID 存在 |
| [LIVE-UP3-VERIFIED] `151c1000` | `151c1003` | `READ, NOTIFY` | `0x2902` | — | [UP2-LOG-VERIFIED] 仅原始 UUID | [APK-4.29.0-VERIFIED] UUID 存在 |
| [LIVE-UP3-VERIFIED] `151c2000` | `151c2001` | `READ, WRITE` | — | — | [UP2-LOG-VERIFIED] `not registered: 151c2000-...` | [APK-4.29.0-VERIFIED] UUID 存在 |
| [LIVE-UP3-VERIFIED] `151c2000` | `151c2002` | `READ, INDICATE` | `0x2902` | — | [UP2-LOG-VERIFIED] `not registered: 151c2000-...` | [APK-4.29.0-VERIFIED] UUID 存在 |
| [LIVE-UP3-VERIFIED] `151c3000` | `151c3001` | `READ, WRITE_NO_RESPONSE` | — | [UP2-CODE-VERIFIED] `OTA` | [UP2-LOG-VERIFIED] `OtaService` | [APK-4.29.0-VERIFIED] UUID 存在 |
| [LIVE-UP3-VERIFIED] `151c3000` | `151c3002` | `READ, NOTIFY` | `0x2902` | [UP2-CODE-VERIFIED] `otaCharacteristicUUID` | [UP2-LOG-VERIFIED] `OtaService` | [APK-4.29.0-VERIFIED] UUID 存在 |

[UNVERIFIED-PENDING-APK] `151c1003`、`151c2001`、`151c2002` 的用途及下述 UP2 协议在 UP3 上的适用性待核。

### APK 4.29.0

[APK-4.29.0-VERIFIED] `jawbone-upopen-4.29.0.apk` 含 `classes.dex` 和 `classes2.dex`。全部 13 个 `151c*` UUID 均见于 `classes.dex`。包内可见 `Thorpe`、`Spitz`、`Sparta` 和 `Pele`。

[APK-4.29.0-VERIFIED] 包内所有 ABI 均含 `libsleepAggregator.so`，库中可见 `com.jawbone`、`Sleep`、`Epoch` 和 `Sparta`，表明 APK 包含本地原生睡眠聚合逻辑。静态证据无法确认该手环的实际调用路径。

[LIVE-UP3-VERIFIED] UP3 型号 `0x2A24` 为 `Sparta`（末尾带 `\0`）。

### Session #2（Windows）

- [LIVE-UP3-VERIFIED] 广播服务为 `151c1000-4580-4111-9ca1-5056f3454fbc`。私有 GATT 的 handle 范围为 `12–37`，`151c0002` (13) 排在 `151c0001` (15) 之前，`baseline_diff: []`。
- [LIVE-UP3-VERIFIED] `0x2A24="Sparta\0"`，`0x2A29="Jawbone\0"`，`0x2A23` 带描述符 `0x2903`，未发现 `0x2A27`。
- [LIVE-UP3-VERIFIED] `PPCP 0x2A04` 的首选间隔、从机延迟、监督超时依次为 `20–40 ms / 0 / 3000 ms`。
- [UNVERIFIED-PENDING-APK] UP3 序列号末位 `'7'` 与 UP2 日志样本末位 `'8'` 的差异仅是候选型号判别线索，尚不能据此区分型号。

## UP2 分帧

[UP2-CODE-VERIFIED] `framing.py` 每包最多 20 字节，首包为 `[pkt_idx, msg_type, flag_g, proto_counter, payload_len, payload[:15]]`，`payload_len` 是完整载荷长度。

[UP2-CODE-VERIFIED] 第 `k` 个续包（`k >= 1`）为 `[pkt_idx+k, payload[15+(k-1)*19 : 15+k*19]]`，不重复消息头。Java 示例仅实现一个续包。

## UP2 消息索引

- [UP2-LOG-VERIFIED] 版本与认证涉及 `ProtocolVersionRequest (0x00)`、`KeyExchangeRequest (0x03)`、`AuthenticateRequest (0x04)`、`ChallengeRequest (0x05)`、`SecureChannelRequest (0x06)`。
- [UP2-LOG-VERIFIED] 状态与配置记录包括 `BatteryReading`、`EpochResponse`、`UserModeRequest/Response`、`NfcIdRequest/Response`、`SetErrorCursor`、`GetStageFirmwareInfo/Response`。
- [UP2-LOG-VERIFIED] 连接记录包括 `SetConnectionSpeedRequest/Response`、`SpeedChangeCompleteResponse`。
- [UP2-CODE-VERIFIED] Java 的 `alertReq` 示例对应 `Alert/Vibrate (0x40, [0x04])`。[UNVERIFIED-PENDING-APK] 同名日志消息待核。

## UP2 加密与黄金向量

[UP2-CODE-VERIFIED] `crypto.py` 使用 `AES-128-ECB` 单块运算。`SecuredStream(seed, key)` 按 `OFB` 方式反复加密前一块，跨包连续取密钥流，与受保护包的字节 `[1..]` 异或，字节 `[0]` 保持明文。

[UP2-CODE-VERIFIED] 测试通过 `verify_golden_vectors()` 从 Git 已忽略的 `references/up2_hacking/vibrate_logs.txt` 读取样本密钥。

[UP2-LOG-VERIFIED] UP2 样本为 `key = 80A0735CBCD4610B29D36367D924CA84`，日志中的连续块如下。

```text
6AB7C0132009B808A1B5FB6E672EB7BE
-> 2E7AFAF671508830E5C1C706EB46179E
-> 4AB106248CE95DC36F61C23C60594769
-> 1FC0C4E68BF82FAEB6DBBAFD28CBE909
-> 443942D5659CCE5468D425D4DEAC9200
```

[UP2-LOG-VERIFIED] 异或校验为 `0B42D56B xor 3942D565 = 3200000E`。

## 禁止操作 (Prohibited Operations)

- [UP2-CODE-VERIFIED] **禁止写入 `151c0002`**。`JawboneDevice.reset()` 向它写入 `{0x00}` 以强制断开或重置。
- [UP2-LOG-VERIFIED] **严禁写入 `151c3001`**。该特征属于 `OtaService`。
- [UNVERIFIED-PENDING-APK] UP3 只读阶段跳过整个 `OTA` 服务的值读取，禁止任何写入、订阅、认证、重放、振动、模式切换、调速及升级，包括写入 `CCCD 0x2902`。
