# UP3 真机观察记录

## Session #1

- [LIVE-UP3-VERIFIED] 采集日期为 `2026-12-24`，使用 Android `nRF Connect`。
- [LIVE-UP3-VERIFIED] 广播名为 `UP3`，BLE 地址为 `<UP3_BLE_ADDRESS>`，RSSI 为 `-65 dBm`。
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

## Session #2（2026-12-24 Windows Bleak 只读检查，`<UP3_BLE_ADDRESS>`）

[LIVE-UP3-VERIFIED] `2026-12-24T09:22:15Z`，Windows `up3_tool` / `Bleak 3.1.0`。

[LIVE-UP3-VERIFIED] `scan` 返回 `UP3`、`<UP3_BLE_ADDRESS>`、`-62 dBm`，广播服务为 `151c1000-4580-4111-9ca1-5056f3454fbc`，分类为 `family: "sparta"`。

[LIVE-UP3-VERIFIED] `inspect` 返回 `baseline_diff: []`。4 个私有服务、9 个特征、全部属性与 `0x2902` CCCD 均与 Session #1 一致。

### 标准服务

| 服务（handle） | 特征（handle） | 读值或属性 |
|---|---|---|
| [LIVE-UP3-VERIFIED] `GAP 0x1800` (1) | `0x2A00` (2) | `555033` = `"UP3"`，`read, write` |
| [LIVE-UP3-VERIFIED] `GAP` (1) | `0x2A01` (4) | `0000`，`read` |
| [LIVE-UP3-VERIFIED] `GAP` (1) | `0x2A04` (6) | `PPCP` 原始值 `1000200000002c01`，最小间隔 `20.0 ms`，最大间隔 `40.0 ms`，从机延迟 `0`，监督超时 `3000 ms` |
| [LIVE-UP3-VERIFIED] `GATT 0x1801` (8) | `0x2A05` (9) Service Changed | `indicate`，`CCCD 0x2902` (11) |
| [LIVE-UP3-VERIFIED] `DIS 0x180A` (38) | `0x2A24` (39) | 型号 `53706172746100` = `"Sparta\0"` |
| [LIVE-UP3-VERIFIED] `DIS` (38) | `0x2A25` (41) | 序列号 `<UP3_SERIAL>`（已遮蔽，完整值仅保留在 Git 忽略的 `captures/`） |
| [LIVE-UP3-VERIFIED] `DIS` (38) | `0x2A26` (43) | 固件 `1.0.18-ded7be90-jenk` |
| [LIVE-UP3-VERIFIED] `DIS` (38) | `0x2A29` (45) | 厂商 `4a6177626f6e6500` = `"Jawbone\0"` |
| [LIVE-UP3-VERIFIED] `DIS` (38) | `0x2A28` (47) | 软件 `1.0.18-ded7be90-jenk` |
| [LIVE-UP3-VERIFIED] `DIS` (38) | `0x2A23` (49) | 系统 ID `<UP3_SYSTEM_ID>`，`read, broadcast`，描述符 `0x2903` (51) = `0000` |
| [LIVE-UP3-VERIFIED] `DIS` (38) | `0x2A27` | 未发现硬件版本特征 |

[UNVERIFIED-PENDING-APK] UP3 序列号末位 `'7'` 与 UP2 日志样本末位 `'8'` 的差异仅是候选型号判别线索，尚不能据此区分型号。

### 私有服务与特征

[LIVE-UP3-VERIFIED] 括号内为十进制 handle，方括号内为 `CCCD 0x2902` 的 handle。

- [LIVE-UP3-VERIFIED] `151c0000` (12) → `151c0002` (13, `k`) = `00`、`151c0001` (15, `l`) = `000000000000000000000000`（12 B）。
- [LIVE-UP3-VERIFIED] `151c1000` (17) → `151c1001` (18, `m`) = `00`、`151c1002` (20, `n`) = `00` [22] = `0000`、`151c1003` (23) = `00` [25] = `0000`。
- [LIVE-UP3-VERIFIED] `151c2000` (26) → `151c2001` (27) = 空值（0 B）、`151c2002` (29) = 空值（0 B）[31] = `0000`。
- [LIVE-UP3-VERIFIED] `151c3000` (32) → `151c3001` (33, `m`)、`151c3002` (35, `n`) [37]。仅枚举元数据，跳过全部 OTA 值。

[UP2-LOG-VERIFIED] 上述四组在 UP2 日志中依次为 `ControlService`、`StreamService`、`not registered`、`OtaService`。`connection_logs.txt` 同样先列 `151c0002` 再列 `151c0001`，也未见 `0x2A27`。

### 断开后重连

[LIVE-UP3-VERIFIED] 断开后立即运行带 `--read-private-readonly` 的第二条命令，WinRT 抛出 `bleak.exc.BleakDeviceNotFoundError`。当时 `ble_probe.py` 直接把地址传给 `BleakClient(target)`，未先扫描或重试，该次未取得私有值。后续只读检查成功，结果见上表及列表。

## 只读采集清单

- [x] [LIVE-UP3-VERIFIED] 已读取可用的 DIS 字段，确认缺少 `0x2A27`。
- [x] [LIVE-UP3-VERIFIED] 已读取 GAP 名称、外观和 PPCP。
- [x] [LIVE-UP3-VERIFIED] 已读取 `151c0001`、`151c0002`、`151c1001`、`151c1002`、`151c1003`、`151c2001`、`151c2002` 的值。已跳过 OTA 值。

## Session #3（2026-12-24，白名单版本探测）

- [LIVE-UP3-VERIFIED] `<UP3_BLE_ADDRESS>` 首次即响应 `ProtocolVersionRequest (0x00)`。TX（`151c1001`）为 `000000fa00`，RX（`151c1002`）为 `00fe00fa096f1f00002906010100`。
- [LIVE-UP3-VERIFIED] 响应头为 `seq=0x00, msg_type=0xFE (254), status=0x00 (OK), tx_counter=0xFA (250), payload_len=0x09 (9)`。
- [LIVE-UP3-VERIFIED] `protocol_id=0x1F6F (8047), major=0, minor=0x0629 (1577)`，满足 `com.jawbone.upopen` 4.29.0 的版本条件（`minor >= 32`），`matches_sparta_429=True`。
- [LIVE-UP3-VERIFIED] 探测结束时通过 `finally` 调用 `stop_notify`，尝试取消 `151c1002` 订阅。
- [UNVERIFIED-PENDING-APK] 尾部 3 字节 `010100` 的含义待核，原样保留在 `extra_hex`。

## Session #4（2026-12-24，真机密钥交换测试）

- [LIVE-UP3-VERIFIED] `2026-12-24T10:02:26Z` 执行 `up3_tool session --address <UP3_BLE_ADDRESS> --allow-key-exchange --key-exchange-timeout 15 --listen-seconds 4`。
- [LIVE-UP3-VERIFIED] `ProtocolVersionRequest (0x00)` 再次成功，返回 `protocol_id=8047, major=0, minor=1577, matches_sparta_429=True, extra_hex="010100"`。
- [LIVE-UP3-VERIFIED] `KeyExchangeRequest (0x03)` 等待 15 秒后超时。报告为 `stage="key_exchange", error="TimeoutError", key_exchanged=False, secured=False, unsolicited=[]`。未向 `secrets/up3_key.json` 保存密钥。

### 可能原因

1. [UNVERIFIED-PENDING-LIVE] 手环可能需要接入充电线唤醒或轻触确认，未在 15 秒内完成配对。
2. [UNVERIFIED-PENDING-LIVE] 手环可能仍保留旧手机的绑定关系或共享密钥，因而忽略新的密钥交换请求。

### 后续选项（待用户选择或操作）

**未经用户明确批准，禁止恢复出厂设置。**

- A [UNVERIFIED-PENDING-LIVE] 使用 `session --allow-key-exchange --key-exchange-timeout 30` 重试，手环振动或闪灯时立即轻触表面。
- B [UNVERIFIED-PENDING-LIVE] 若曾与已取得 root 权限的自有旧 Android 手机配对，可尝试从 `com.jawbone.upopen` 应用数据中找回原有 16 B 密钥，无需重置手环。
- C [UNVERIFIED-PENDING-LIVE] 接上充电器，观察手环能否进入配对模式，不执行重置。

## Session #5（2026-12-24，授权解绑与配对超时）

- [LIVE-UP3-VERIFIED] `10:14:10Z` 经用户明确授权，对 `<UP3_BLE_ADDRESS>` 执行 `control-unpair`。写前 `before_hex="00"`，向 `151c0002` 写入 `0x01` 后收到确认（`write_ok=true`），随即断连，回读报 `after_error="BleakError: disconnected"`。
- [LIVE-UP3-VERIFIED] `10:15:11Z` 再次执行 `session --allow-key-exchange`。`ProtocolVersionRequest (0x00)` 成功，版本为 `8047 / 0 / 1577`，`extra_hex="010100"`。
- [LIVE-UP3-VERIFIED] 与 Session #4 的客户端等待超时不同，本次手环对 `KeyExchangeRequest (0x03)` 明确返回 `01fefcfb00`，即 `seq=0x01, msg_type=0xFE, status=0xFC (-4), tx_counter=0xFB, payload_len=0x00`。
- [APK-4.29.0-DECOMPILED] `SpartaDevice.java:1699–1700` 将 `transaction.c.c() == -4` 映射为 `PAIR_TIMEOUT`。
- [UNVERIFIED-PENDING-LIVE] 响应符合手环已解除旧配对、等待轻触表面确认直至超时的解释。旧密钥是否已清除、轻触能否完成配对仍待验证。

## Session #6（FULL ENCRYPTED SESSION SUCCESS）

- [LIVE-UP3-VERIFIED] `2026-12-24T10:21:22Z`，`<UP3_BLE_ADDRESS>` 完成配对、双向认证和加密通道建立。用户在确认配对时看到三盏指示灯循环亮起。
- [LIVE-UP3-VERIFIED] `stage="complete", error=null, key_exchanged=true, secured=true`。16 B 密钥已保存至 Git 忽略的本地文件 `secrets/up3_key.json`。
- [LIVE-UP3-VERIFIED] `protocol_id=8047, major=0, minor=1577, matches_sparta_429=True, extra_hex="010100"`。

### SecuredStream 解密结果

| 消息 | 实测字段 |
|---|---|
| [LIVE-UP3-VERIFIED] `BatteryReading (0x84)` 主动上报 | `d_byte=1, e_byte=58, voltage_mv=4300`（4.300 V） |
| [LIVE-UP3-VERIFIED] `Epoch (0x35)` | `count=5`。前四条 `field_d=40..43`，均为 `field_e=536896676, field_f=1`。末条 `field_d=44, field_e=0, field_f=1` |
| [LIVE-UP3-VERIFIED] `HeartRate (0xC4)` | `status_byte=0, valid=False, bpm=0, timestamp=2260055177`。当时未佩戴、无活动测量，未取得有效心率 |

## Session #7（零触碰自动重连）

[LIVE-UP3-VERIFIED] 复用 Session #6 保存的 16 字节密钥，手环自动重连并建立加密通道（`key_exchanged=false, secured=true`）。全程无需轻触或长按，也未重新交换密钥。

## Session #8（离线 Android App 实机联调与 10 年电池老化观察）

### 校时与数据解码

- [LIVE-UP3-VERIFIED] 离线 Android 应用通过 `151c0001` 同步时钟后，手环上报的 Epoch 时间戳已更新至 2026 年。
- [LIVE-UP3-VERIFIED] 修正 `ReplayResponse (0x34)` 的解析起点，先跳过 8 字节头部，再按每条 13 字节读取 `TickRecord`。
- [LIVE-UP3-VERIFIED] 手环未佩戴且放在充电器上时，`HeartRate (0xC4)` 在 `status_byte=0` 时仍上报 90、91、92 bpm，时间戳却落在 1995 年或 1997 年。应用仅接受 `status == 1` 的记录，已正确排除这些噪声读数。

### 两只 UP3 的供电表现

[LIVE-UP3-VERIFIED] 两只手环均约有十年机龄，一只为未使用的库存新品，另一只曾经佩戴。接上充电器时两只均亮橙色常亮灯，USB 可为微控制器供电。

| 设备 | 接入充电器 | 拔下充电器 |
| --- | --- | --- |
| [LIVE-UP3-VERIFIED] #1 | 4299–4302 mV / 57–58%，约 5.5 小时后变为 0 mV / 0%，重新插拔后恢复至 4298 mV / 57% | 立即断电，轻触不亮灯，无 BLE 广播 |
| [LIVE-UP3-VERIFIED] #2 | 4304 mV / 100% | 立即断电，轻触不亮灯，无 BLE 广播 |

[UNVERIFIED-PENDING-LIVE] 两只手环的表现符合 LiPo 电池老化。#1 的读数归零可能由充电安全超时触发。接电时约 4.30 V 的供电轨读数无法说明电芯实际容量，应单独检查脱离充电器后的运行情况。
