# Phase 2 只读采集指南

[LIVE-UP3-VERIFIED] Session #1 的目标为 `UP3`，地址为 `C5:DB:80:4A:8D:A0`。

## 1. 扫描

[UNVERIFIED-PENDING-APK] 以下步骤待在 UP3 上执行。先断开手机端连接，在仓库根目录使用已安装工具的虚拟环境运行。

```powershell
.\.venv\Scripts\python.exe -m up3_tool scan
```

## 2. 读取标准字段

[UNVERIFIED-PENDING-APK] 核对目标后执行一次，检查 `captures/` 下的 JSON 和 Markdown，保留缺失字段及原始错误。

```powershell
.\.venv\Scripts\python.exe -m up3_tool inspect --address C5:DB:80:4A:8D:A0
```

[UNVERIFIED-PENDING-APK] macOS 上仅在能唯一识别目标时按名称连接。

```sh
.venv/bin/python -m up3_tool inspect --name UP3
```

## 3. 可选读取私有值

[UNVERIFIED-PENDING-APK] 加入 `--read-private-readonly`，仅尝试读取工具已识别、带 `READ` 属性的非 OTA 私有特征。遇到配对提示时取消，读取失败就记录错误。

```powershell
.\.venv\Scripts\python.exe -m up3_tool inspect --address C5:DB:80:4A:8D:A0 --read-private-readonly
```

## 4. 用 Android nRF Connect 复核

- [ ] [UNVERIFIED-PENDING-APK] 断开电脑连接，扫描并核对名称、地址，记录时间、RSSI、连接和绑定状态。
- [ ] [UNVERIFIED-PENDING-APK] 展开服务，按[采集清单](04-live-device-observations.md)逐项使用 `Read`，记录 UUID、属性、原始十六进制值及错误。
- [ ] [UNVERIFIED-PENDING-APK] 只查看 `0x2902` 是否存在，禁止启用 `Notify` 或 `Indicate`。跳过 OTA 值，禁止所有写入，尤其是 `151c0002` 和 `151c3001`。
- [ ] [UNVERIFIED-PENDING-APK] 断开连接，将本次结果作为新会话单独保存。

## 5. 离线核对 APK

[UNVERIFIED-PENDING-APK] 将合法取得的 APK 放入 `apk_work/`，把 `<file>` 换成实际文件名，核对报告中的 UUID 和消息名。

```powershell
.\.venv\Scripts\python.exe -m up3_tool analyze-apk apk_work/<file>.apk
```
