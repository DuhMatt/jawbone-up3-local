# 参考资料审计

证据标签只覆盖对应来源能证明的事实。下表的博客、型号代号及第三方测试是背景资料，不能替代本机记录。

## 六个公开来源

| 来源 | 可用信息 | 适用范围 |
|---|---|---|
| [cybercase/up2_hacking](https://github.com/cybercase/up2_hacking) | UP2（`Spitz`）Java PoC 和 `com.jawbone.upopen` 日志。[UP2-LOG-VERIFIED] 可见 `BandSparta`、`UP3SpartaEvent`，四组私有服务与九个特征 UUID 均与本机一致。 | [UP2-CODE-VERIFIED] 可核对分帧与 `SecuredStream`。类名不能证明日志来自 UP3。 |
| [Stefano Brilli 的 UP2 研究](https://stefano.brilli.me/blog/up2_reverse_engineering/) | 作者报告 UP2 修复了 UP24 未认证振动问题，记录了 `JBLog.smali` 日志开关、单连接限制和应用存储中的 16 B 共享密钥。 | 用于理解公开日志的来源，不能推定本机密钥或认证状态。 |
| [Jawbone-UP-Move-workaround](https://github.com/mazhar242/Jawbone-UP-Move-workaround) | UP Move（`Pele`），Python `bleak`，[扫描输出](https://github.com/mazhar242/Jawbone-UP-Move-workaround/blob/main/ble_scan_output.txt)显示旧服务 `f7c9ba7e-6658-4390-b53c-1de5e1453654`。项目样本资料记载固件 `4.0.27`、硬件 `14`，未认证连接约 15–17 秒后断开。 | 仅复用扫描、连接和枚举方式。断开时间不作为 UP3 超时阈值。 |
| [FabLab Lünen UP Move](https://wiki.fablab-luenen.de/up-move) | `Pele`，`V3J-JL06`，`nRF8001D` 与 `MSP430F5528`，旧应用 `com.jawbone.up`、`f7c9ba7e-…` 和 `jadx --export-gradle --deobf` 工作流。 | 区分旧平台与目标 APK，不能移植命令。 |
| [AV-TEST 的 UP3 测试](https://www.iot-tests.org/2018/08/up-with-security-jawbone-up3/) | 2018 年测试 `com.jawbone.upopen` 版本 `4.29.0`，报告单一 BLE 连接、应用沙箱中保存固定配对密钥、通信载荷全程加密及强混淆。 | 历史测试不证明当前固件的算法、密钥或操作系统绑定要求。 |
| [Gadgetbridge](https://codeberg.org/Freeyourgadget/Gadgetbridge) | [公开设备目录](https://gadgetbridge.org/gadgets/)未见 Jawbone UP 支持，未找到可复用的 UP 驱动。 | 仅供 Phase 3 的 `SQLite` 与导出架构参考。 |

## 机型矩阵

| 对照项 | UP2（`Spitz`） | UP3（`Thorpe`） | UP Move（`Pele`） |
|---|---|---|---|
| 依据 | Java 与公开日志 | 用户 Session #1 | 第三方项目和硬件资料 |
| 应用线索 | `com.jawbone.upopen` | `com.jawbone.upopen` 待分析 | `com.jawbone.up` |
| 私有服务 | `151c0000/1000/2000/3000`（共用 `151c` 前缀） | 同左，详见[逐项对照](02-sparta-protocol-spec.md) | `f7c9ba7e-…` |
| 连接与认证 | 日志含应用层认证 | 未绑定可读 `DIS`，私有认证待证 | 样本短时断连 |
| 可复用内容 | 离线测试向量 | 只读基线 | `Bleak` 调用方式 |

## APK 4.29.0 静态证据

[APK-4.29.0-VERIFIED] `jawbone-upopen-4.29.0.apk` 含 `classes.dex` 和 `classes2.dex`。全部 13 个 `151c*` UUID 均见于 `classes.dex`。包内可见 `Thorpe`、`Spitz`、`Sparta` 和 `Pele`。

[APK-4.29.0-VERIFIED] 包内所有 ABI 均含 `libsleepAggregator.so`，库中可见 `com.jawbone`、`Sleep`、`Epoch` 和 `Sparta`，表明 APK 包含本地原生睡眠聚合逻辑。静态证据无法确认该手环的实际调用路径。

[LIVE-UP3-VERIFIED] UP3 型号 `0x2A24` 为 `Sparta`（末尾带 `\0`）。

## 已证与待证

| 证据标签 | 已有依据 | 不能据此推定 |
|---|---|---|
| [LIVE-UP3-VERIFIED] | 广播、连接状态、两个版本值、服务和私有特征属性 | 已认证、可同步、可写 |
| [UP2-CODE-VERIFIED] | `references/up2_hacking/*.java` 中的收发路径、分帧、加密和重置写入 | UP3 使用相同实现 |
| [UP2-LOG-VERIFIED] | `references/up2_hacking/*_logs.txt` 中的 UUID、消息、状态块 | 两机所有描述符及标准特征相同 |
| [UNVERIFIED-PENDING-APK] | 待进一步分析或真机采集 | `151c1003`、`151c2000` 系列用途，UP3 消息、密钥协商与健康数据格式 |
