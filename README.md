# Jawbone UP3 本地只读研究

用 `Bleak` 采集自有手环的 `GATT` 信息，在本地对照公开的 UP2 日志、Java 实现和合法取得的 APK。当前没有验证 UP3 健康数据同步。

[LIVE-UP3-VERIFIED] 2026-12-24，Android `nRF Connect` 在 `CONNECTED / NOT BONDED` 下读到固件和软件版本均为 `1.0.18-ded7be90-jenk`。这次连接和标准 `DIS` 读取无需系统绑定。私有协议认证仍属 [UNVERIFIED-PENDING-APK]。

## 安全边界

- 仅离线处理，设备侧只扫描、枚举和读取。禁止盲写、重放、重置、振动和 `OTA`。禁止订阅通知或指示，因为订阅会写 `CCCD`。
- 不上传 APK、密钥、标识符或采集结果。保留错误和缺失值，不伪造数据，不把 UP2 样本当成 UP3 实测。

## 目录与证据

- `python/up3_tool/` 为 CLI 和解析器。`references/up2_hacking/` 下的 `*.java` 对应 [UP2-CODE-VERIFIED]，`*_logs.txt` 对应 [UP2-LOG-VERIFIED]。
- `captures/` 存本地采集与解析结果，`apk_work/` 存 APK 和静态报告。
- `docs/` 包含[参考审计](docs/01-reference-audit.md)、[协议对照](docs/02-sparta-protocol-spec.md)、[采集指南](docs/03-phase2-live-probe-guide.md)和[实测记录](docs/04-live-device-observations.md)。只有用户真机直接观察值使用 [LIVE-UP3-VERIFIED]。待 APK 或后续实测确认的结论使用 [UNVERIFIED-PENDING-APK]。

## 快速开始

在仓库根目录使用 Python 3.10 或以上版本。Windows PowerShell 直接调用 `.venv\Scripts\python.exe`。若旧环境引用的基础解释器已失效，先用可用的 Python 重建环境。离线安装需预备本地依赖包和构建依赖，下面假定它们位于 `D:\wheelhouse`。

```powershell
py -3 -m venv .venv
$py = ".\.venv\Scripts\python.exe"
& $py -m pip install --no-index --find-links D:\wheelhouse -e .\python
& $py -m up3_tool scan
& $py -m up3_tool inspect --address C5:DB:80:4A:8D:A0
& $py -m up3_tool parse-logs references/up2_hacking/connection_logs.txt references/up2_hacking/vibrate_logs.txt
& $py -m up3_tool analyze-apk apk_work/com.jawbone.upopen.apk
& $py -m up3_tool verify-vectors
```

`analyze-apk` 需要先放入合法取得的文件。`parse-logs` 会覆盖 `captures/parsed_logs.json`。`verify-vectors` 只核对公开 UP2 样本。

## 路线图

1. **Phase 1** 整理 UP2 证据，建立离线分帧和加密测试向量。
2. **Phase 2** 补齐 UP3 只读采集，对照 APK 静态分析结果。
3. **Phase 3** 为已验证的数据设计本地 `SQLite` 存储和导出，保留来源及原始时间。
4. **Phase 4** 用真实样本验证离线解析与导出的一致性，整理可重复运行的流程。
