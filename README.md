# Jawbone UP3 离线复用与 Sparta BLE 协议研究

本项目让 Jawbone UP3（`Thorpe`，实测固件 `1.0.18-ded7be90-jenk`）在 Jawbone 云服务停运后仍能通过蓝牙低功耗（BLE）完成配对、校时和数据读取。手机和电脑均可在本地与手环通信。

## English Summary

Revive a Jawbone UP3 offline with a Python CLI or Android app. Pairing, encrypted Sparta BLE sessions, automatic reconnection and clock sync were verified on UP3 firmware `1.0.18-ded7be90-jenk`. No Jawbone account or cloud service is required. **Check that the band stays alive off the charger first.** During pairing, hold the band surface until you feel a long vibration while the three LEDs cycle. See [Quick Start](#quick-start).

## 先检查电池（Hardware Reality Check）

[LIVE-UP3-VERIFIED] 两只约十年机龄的 UP3（一只未使用的库存新品，一只曾经佩戴）接上充电器后均亮橙色常亮灯，USB 供电时微控制器可运行。两只手环拔下后都立即断电，轻触不亮灯，也没有 BLE 广播。

| 手环 | 充电器上的读数 |
| --- | --- |
| #1 | 起初为 4299–4302 mV / 57–58%，约 5.5 小时后降至 0 mV / 0%，重新插拔后恢复至 4298 mV / 57% |
| #2 | 4304 mV / 100% |

这些表现符合锂聚合物（LiPo）电池老化，第一只的读数变化可能与充电安全超时有关。接电时约 4.30 V 的读数反映电源管理芯片（PMIC）供电轨电压，无法据此判断电芯容量。**即使显示 100%，也要拔下充电器检查能否独立运行。**

## 已验证的发现（Verified Findings）

### 设备与配对

- [APK-4.29.0-DECOMPILED] [LIVE-UP3-VERIFIED] UP3（`Thorpe`，`BandType(13)`）与 UP2（`Spitz`，`BandType(14)`）共用 **Sparta** BLE 协议栈，与 UP Move（`Pele`）不兼容。UP3 的四组私有服务 UUID 简写为 `151c0000/1000/2000/3000-4580-4111-9ca1-5056f3454fbc`。
- [LIVE-UP3-VERIFIED] [APK-4.29.0-DECOMPILED] 原手机丢失时，**仅经用户明确授权解绑**，才可向 `151c0002`（`ControlService.k`）写入 `0x01` 清除旧配对，无需预先建立加密通道。解绑前 `KeyExchangeRequest (0x03)` 一直无响应，解绑后若未及时确认，手环会明确返回 `0xFC (-4) = PAIR_TIMEOUT`。
- [LIVE-UP3-VERIFIED] 当 `0x03` 触发三盏 LED 循环亮起时，**长按手环表面，直到手环长振一次**，即可接受新的 16 字节密钥。
- [LIVE-UP3-VERIFIED] 完整握手顺序为 `0x00 ProtocolVersion` → `0x03 KeyExchange` → `0x04 Authenticate` → `0x05 Challenge` → `0x06 SecureChannel`。UP3 的版本载荷共 9 字节，前 6 字节按 `<HHH` 解得 `8047/0/1577`，末尾为 `010100`。双向认证使用 AES-128-ECB，随后由 `SecuredStream` 以 OFB 模式加解密。保存密钥后可自动重连，无需触碰手环。

### 数据解码与功能边界

| 项目 | 解读 |
| --- | --- |
| 校时 | [APK-4.29.0-DECOMPILED] [LIVE-UP3-VERIFIED] `151c0001`（`ControlService.l`）使用 12 字节 `LemondLink.DateTime`，格式为 `<BBBBBBhi`（UTC 时间与时区偏移）。实机校时成功。 |
| 电池 | [APK-4.29.0-DECOMPILED] `BatteryReading (0x84)` 按 `<BBH` 解为 `(status_flag, battery_percent, voltage_mv)`。`SpartaDevice.java:465-475` 确认字段 `e` 为固件上报的电量百分比。 |
| 历史记录 | [LIVE-UP3-VERIFIED] `ReplayResponse (0x34)` 先跳过 **8 字节头部**，再按每条 13 字节读取 `TickRecord`。 |
| 心率 | [APK-4.29.0-DECOMPILED] [LIVE-UP3-VERIFIED] `HeartRate (0xC4 / 0xA1)` 仅在 `status_byte == 1` 时有效。未佩戴、放在充电器上时，实测 `0xC4` 在状态为 0 时仍可能给出看似正常的 bpm 和错误时间戳。 |
| 睡眠 | [APK-4.29.0-DECOMPILED] 官方 Android 4.29.0 随附本地原生库 `libsleepAggregator.so`，通过 `ClassifierHandler.classifySleep` 做睡眠分期和平滑处理。 |
| 温度与皮肤电反应 | [APK-4.29.0-DECOMPILED] 官方应用仅对固件 `>= 1.3.9` 启用 `UP_TEMP_GSR`（`data_type=2`）。实测手环为 `1.0.18`，低于该门槛。 |

## 仓库内容（Repository Contents）

- `docs/` 收录[参考审计](docs/01-reference-audit.md)、[Sparta 协议对照](docs/02-sparta-protocol-spec.md)、[采集指南](docs/03-phase2-live-probe-guide.md)和[真机记录](docs/04-live-device-observations.md)。
- `python/up3_tool/` 提供 BLE 命令行工具和协议解析器，配套 58 个单元测试位于 `python/tests/`。
- `android/` 为完全离线的 Kotlin / Jetpack Compose 应用，采用 Material 3 Expressive，无 `INTERNET` 权限，设置 `allowBackup="false"`。使用 KeyVault 管理密钥、SQLite 存储数据，通过系统文件选择器（SAF）导出 JSON 或 CSV。

文档以 [UP2-CODE-VERIFIED] 和 [UP2-LOG-VERIFIED] 区分 UP2 代码与日志证据。[UNVERIFIED-PENDING-APK] 和 [UNVERIFIED-PENDING-LIVE] 分别表示仍待应用分析或实机验证。

## Quick Start

### Python 3.10+（PowerShell）

在仓库根目录执行。先扫描，再把下方的 `<UP3_BLE_ADDRESS>` 替换为自己的手环地址。完全断网安装时需预先备好依赖包。

```powershell
py -3 -m venv .venv
$py = ".\.venv\Scripts\python.exe"
$env:PYTHONPATH = "python"
& $py -m pip install bleak cryptography pytest
& $py -m pytest python/tests
& $py -m up3_tool scan
& $py -m up3_tool inspect --address "<UP3_BLE_ADDRESS>"
```

首次配对时允许交换密钥，三灯循环时长按至长振。此命令不会自动解绑。

```powershell
& $py -m up3_tool session --address "<UP3_BLE_ADDRESS>" --allow-key-exchange
```

后续连接复用本地保存的密钥。

```powershell
& $py -m up3_tool session --address "<UP3_BLE_ADDRESS>"
```

### Android

配置好 JDK、Android SDK 和本机 Gradle 后，从仓库根目录执行以下命令。离线构建需要提前缓存构建依赖。

```sh
cd android
gradle testDebugUnitTest assembleDebug
```

## 安全与许可（Safety & Legal Notice）

仅在自有或获授权的设备上离线使用。项目不向云端上传数据，**任何情况下都不写入 OtaService（`151c3000/3001/3002`）**。请妥善保管本地密钥、采集记录和导出的健康数据。

本项目以 [MIT 许可证](LICENSE) 发布。公开发行内容不包含 Jawbone 专有 APK、反编译代码、原生 `.so` 二进制文件或个人配对密钥。
