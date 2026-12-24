# Phase 2 read-only probe guide

[LIVE-UP3-VERIFIED] Session #1 targeted `UP3`. Replace `<UP3_BLE_ADDRESS>` with your band's scan result.

## 1. Scan

[UNVERIFIED-PENDING-APK] Disconnect the phone first. Run the following UP3 checks from the repository root using a virtual environment with the tool installed.

```powershell
.\.venv\Scripts\python.exe -m up3_tool scan
```

## 2. Read standard fields

[UNVERIFIED-PENDING-APK] Confirm the target, run once, and review the JSON and Markdown in `captures/`. Preserve missing fields and original errors.

```powershell
.\.venv\Scripts\python.exe -m up3_tool inspect --address "<UP3_BLE_ADDRESS>"
```

[UNVERIFIED-PENDING-APK] On macOS, connect by name only if it uniquely identifies the band.

```sh
.venv/bin/python -m up3_tool inspect --name UP3
```

## 3. Optionally read private values

[UNVERIFIED-PENDING-APK] Use `--read-private-readonly` to read only recognized private characteristics with the `READ` property outside OTA. Cancel pairing prompts and record any read errors.

```powershell
.\.venv\Scripts\python.exe -m up3_tool inspect --address "<UP3_BLE_ADDRESS>" --read-private-readonly
```

## 4. Cross-check with nRF Connect on Android

- [ ] [UNVERIFIED-PENDING-APK] Disconnect the computer. Scan, confirm the name and address, and record the time, RSSI, connection state, and bond state.
- [ ] [UNVERIFIED-PENDING-APK] Expand the services and use `Read` for each item in the [checklist](04-live-device-observations.md#read-only-checklist). Record UUIDs, properties, raw hex values, and errors.
- [ ] [UNVERIFIED-PENDING-APK] Check only for the presence of `0x2902`. Never enable `Notify` or `Indicate`. Skip OTA values and avoid all writes, especially to `151c0002` and `151c3001`.
- [ ] [UNVERIFIED-PENDING-APK] Disconnect and save the results as a separate session.

## 5. Inspect the APK offline

[UNVERIFIED-PENDING-APK] Place a legally obtained APK in `apk_work/`, replace `<file>` with its base name, and check the UUIDs and message names in the report.

```powershell
.\.venv\Scripts\python.exe -m up3_tool analyze-apk apk_work/<file>.apk
```
