# UP3 真机观察记录

## Session #1

- [LIVE-UP3-VERIFIED] 采集日期为 `2026-12-24`，使用 Android `nRF Connect`。
- [LIVE-UP3-VERIFIED] 广播名为 `UP3`，BLE 地址为 `C5:DB:80:4A:8D:A0`，RSSI 为 `-65 dBm`。
- [LIVE-UP3-VERIFIED] 连接状态为 `CONNECTED / NOT BONDED`。
- [LIVE-UP3-VERIFIED] 标准服务包括 `0x1800`、`0x1801`、`0x180A`。
- [LIVE-UP3-VERIFIED] `0x180A` 下的固件版本 `0x2A26` 和软件版本 `0x2A28` 均为 `1.0.18-ded7be90-jenk`。

### 私有服务

[LIVE-UP3-VERIFIED] 私有 UUID 统一省略后缀 `-4580-4111-9ca1-5056f3454fbc`。

| 服务 | 特征 | 属性 | CCCD |
|---|---|---|---|
| [LIVE-UP3-VERIFIED] `151c0000` | `151c0001` | `READ, WRITE` | — |
| [LIVE-UP3-VERIFIED] `151c0000` | `151c0002` | `READ, WRITE` | — |
| [LIVE-UP3-VERIFIED] `151c1000` | `151c1001` | `READ, WRITE` | — |
| [LIVE-UP3-VERIFIED] `151c1000` | `151c1002` | `READ, INDICATE` | `0x2902` |
| [LIVE-UP3-VERIFIED] `151c1000` | `151c1003` | `READ, NOTIFY` | `0x2902` |
| [LIVE-UP3-VERIFIED] `151c2000` | `151c2001` | `READ, WRITE` | — |
| [LIVE-UP3-VERIFIED] `151c2000` | `151c2002` | `READ, INDICATE` | `0x2902` |
| [LIVE-UP3-VERIFIED] `151c3000` | `151c3001` | `READ, WRITE_NO_RESPONSE` | — |
| [LIVE-UP3-VERIFIED] `151c3000` | `151c3002` | `READ, NOTIFY` | `0x2902` |

## 下次只读采集清单

- [ ] [UNVERIFIED-PENDING-APK] 在 `0x180A` 下读取系统 ID `0x2A23`、型号 `0x2A24`、序列号 `0x2A25`、硬件版本 `0x2A27` 和厂商名 `0x2A29`。
- [ ] [UNVERIFIED-PENDING-APK] 枚举 `GAP (0x1800)` 下的特征，读取可读项，重点核对 `0x2A00` 和 `0x2A01`。
- [ ] [UNVERIFIED-PENDING-APK] 仅读取 `151c0001`、`151c0002`、`151c1001`、`151c1002`、`151c1003`、`151c2001`、`151c2002` 的值。跳过 OTA，禁止写入和订阅。
- [ ] [UNVERIFIED-PENDING-APK] 按 UUID 记录原始值、解码值或错误，区分未发现、未读取和读取失败。
