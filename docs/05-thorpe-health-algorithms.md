# Thorpe (UP3) health data and offline processing

[APK-4.29.0-DECOMPILED] **Sleep aggregation runs locally in the original app.** The firmware exposes stage fields and the Android native library provides classification and aggregation functions. This makes sleep processing a candidate for offline reconstruction.

[UNVERIFIED-PENDING-BYTECODE] The assessment assumes Jawbone cloud services are unavailable. Firmware formats are inferred from app interfaces. Agreement between continuous UP3 data and the original app's final results remains unverified.

| Feature | Firmware output or interface | Local app or JNI | Offline capabilities and limits |
|---|---|---|---|
| Battery telemetry | [APK-4.29.0-DECOMPILED] `Alert.BatteryReading (0x84)` reports mV | [UP2-LOG-VERIFIED] In `connection_logs.txt`, `getBatteryLevelInDays` estimates days as percentage `x/10`, giving 9.8 days at 98% | The estimate works offline. [UNVERIFIED-PENDING-BYTECODE] UP3 voltage-to-percentage conversion remains unknown. |
| Clock sync | [APK-4.29.0-DECOMPILED] `ControlService.l` (`151c0001`) exposes a 12-byte `LemondLink.DateTime` | [LIVE-UP3-VERIFIED] All zeros decoded as unset | Readings decode offline. Sync requires a write. |
| Steps and activity | [APK-4.29.0-DECOMPILED] 64-bit `Tick.ActivityData` (`data_type=0`) and `Tick.ActivitySummary (0x36)` | Unpack bit fields locally and compare with activity summaries | [UNVERIFIED-PENDING-BYTECODE] Step fields, accumulation across midnight, and cloud corrections remain unknown. |
| Passive and resting heart rate | [APK-4.29.0-DECOMPILED] `Heartrate.HeartRateRequest/Response (0xC4)` returns `bpm` and `timestamp`. Notifications use `HeartRateNotification (0xA1)`. | [APK-4.29.0-DECOMPILED] Enabled only for `Thorpe` and `Sky`. Only status 1 is valid. | [UNVERIFIED-PENDING-BYTECODE] Long-term trends and resting summaries may require additional local or cloud processing. |
| Bioimpedance, GSR, skin and ambient temperature | [APK-4.29.0-DECOMPILED] `Tick.GsrTempSignals` (`data_type=2`) stores multichannel raw bit fields | Extract fields `a` through `g` | [UNVERIFIED-PENDING-BYTECODE] Keep raw values pending channel mapping, calibration, and conversion to physical units. |
| Sleep staging and aggregation | [APK-4.29.0-DECOMPILED] `ActivityData.sleepStage0/1` occupy three bits each | [APK-4.29.0-DECOMPILED] Local JNI functions classify and process sleep segments | Local aggregation could be recovered offline. [UNVERIFIED-PENDING-BYTECODE] Agreement with the original app's final stages remains untested. |

## Evidence for local sleep processing

[APK-4.29.0-DECOMPILED] The Android entry point is `ClassifierHandler.classifySleep(SleepTick[], long, long, int) -> ProcessedTick[]`.

[APK-4.29.0-VERIFIED] `lib/*/libsleepAggregator.so` retains the C++ symbols `sleepAggregator::processsleepBlocks`, `breakUpOnWakes`, `trimWakes`, `convertSound`, `smoothSleepStages`, `detectSpartaVersion`, and `fixVersion1BIStartupEpochs`.

## Recommended validation order

1. **Phase 3 offline validation.** Run voltage and Epoch regression tests on UP2 samples. Trace `SleepTick` construction, time units, and JNI arguments. Use fixed inputs on an offline Android device to check `ProcessedTick` stages, wake boundaries, and durations.
2. **Phase 4 UP3 comparison.** Compare consecutive ticks, activity summaries, and sleep segments using existing samples first. If sampling requires a write, document the UUID, data, risks, and stop conditions. **Obtain explicit user approval before any write**, including subscription-related CCCD writes. Resets and OTA remain prohibited. See [Prohibited Operations](02-sparta-protocol-spec.md#prohibited-operations).
