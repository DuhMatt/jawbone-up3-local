# Thorpe（UP3）健康数据与离线恢复

[APK-4.29.0-DECOMPILED] **睡眠聚合有本地实现。** 固件提供分期字段，Android 本地库提供分类和聚合函数。可优先在离线环境恢复这条处理路径。

[UNVERIFIED-PENDING-BYTECODE] 下表按已失效的 Jawbone 云端不可用评估。固件列依据 App 接口推断输出格式，UP3 连续健康数据与原 App 最终结果的一致性仍待验证。

| 功能 | UP3 固件输出或接口 | 本地 App / JNI | 已失效云端与离线边界 |
|---|---|---|---|
| 电量与电压 | [APK-4.29.0-DECOMPILED] `Alert.BatteryReading (0x84)` 上报 mV | [UP2-LOG-VERIFIED] `connection_logs.txt` 中 `getBatteryLevelInDays` 按百分比 `x/10` 估算，98% 得 9.8 天 | 估算可离线执行。[UNVERIFIED-PENDING-BYTECODE] UP3 电压到百分比的换算待核 |
| 时间同步 | [APK-4.29.0-DECOMPILED] `ControlService.l`（`151c0001`）提供 12 B `LemondLink.DateTime` | [LIVE-UP3-VERIFIED] 全零，解码为未设置 | 读值可离线解析，校时涉及写入 |
| 步数与活动 | [APK-4.29.0-DECOMPILED] 64 位 `Tick.ActivityData`（`data_type=0`）及 `Tick.ActivitySummary (0x36)` | 本地拆分位域，对照活动摘要 | [UNVERIFIED-PENDING-BYTECODE] 步数字段、跨日累计及云端修正待核 |
| 被动与静息心率 | [APK-4.29.0-DECOMPILED] `Heartrate.HeartRateRequest/Response (0xC4)` 响应含 `bpm`、`timestamp`，另有 `HeartRateNotification (0xA1)` | [APK-4.29.0-DECOMPILED] 仅 `Thorpe`、`Sky` 启用，响应状态为 1 时有效 | [UNVERIFIED-PENDING-BYTECODE] 长期趋势和静息心率汇总是否需额外本地算法或云端处理待实测 |
| 生物阻抗、GSR、皮肤与环境温度 | [APK-4.29.0-DECOMPILED] `Tick.GsrTempSignals`（`data_type=2`）记录多通道原始位域 | 可拆出 `a…g` | [UNVERIFIED-PENDING-BYTECODE] 通道映射、校准和物理量换算公式待核，暂保留原值 |
| 睡眠分期与聚合 | [APK-4.29.0-DECOMPILED] `ActivityData.sleepStage0/1` 各占 3 位 | [APK-4.29.0-DECOMPILED] 本地 JNI 分类并处理睡眠片段 | 本地聚合可离线恢复。[UNVERIFIED-PENDING-BYTECODE] 最终分期与原 App 的一致性待核 |

## 本地睡眠处理证据

[APK-4.29.0-DECOMPILED] Android 入口为 `ClassifierHandler.classifySleep(SleepTick[], long, long, int) -> ProcessedTick[]`。

[APK-4.29.0-VERIFIED] `lib/*/libsleepAggregator.so` 保留 C++ 符号 `sleepAggregator::processsleepBlocks`、`breakUpOnWakes`、`trimWakes`、`convertSound`、`smoothSleepStages`、`detectSpartaVersion`、`fixVersion1BIStartupEpochs`。

## 建议顺序

1. **Phase 3 · 离线验证。** 用 UP2 样本回归电压和 Epoch 解码，追踪 `SleepTick` 构造、时间单位及 JNI 参数。在断网 Android 环境用固定输入核对 `ProcessedTick` 的分期、清醒边界和持续时间。
2. **Phase 4 · UP3 对照。** 优先使用已有样本，比对连续 Tick、活动摘要和睡眠片段。若取样需向 UP3 写入，先列明目标 UUID、数据、风险和停止条件，**取得用户明确批准后才能写入**，包括订阅引起的 CCCD 写入。继续禁止重置和 OTA，遵守[禁止操作](02-sparta-protocol-spec.md#禁止操作-prohibited-operations)。
