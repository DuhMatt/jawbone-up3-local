# Reference audit

Each label applies only to what its source establishes. Blog posts, model names, and third-party tests provide context. Device observations are recorded separately.

## Six public sources

| Source | Evidence | Scope |
|---|---|---|
| [cybercase/up2_hacking](https://github.com/cybercase/up2_hacking) | UP2 (`Spitz`) Java proof of concept and `com.jawbone.upopen` logs. [UP2-LOG-VERIFIED] The logs mention `BandSparta` and `UP3SpartaEvent`. All four private service UUIDs and nine characteristic UUIDs match the tested band. | [UP2-CODE-VERIFIED] Useful for checking framing and `SecuredStream`. Class names alone cannot establish UP3 provenance. |
| [Stefano Brilli's UP2 research](https://stefano.brilli.me/blog/up2_reverse_engineering/) | Reports that UP2 fixed unauthenticated vibration on UP24. Documents the `JBLog.smali` logging switch, single-connection limit, and 16-byte shared key in app storage. | Explains the public logs without establishing this band's key or authentication state. |
| [Jawbone-UP-Move-workaround](https://github.com/mazhar242/Jawbone-UP-Move-workaround) | UP Move (`Pele`) with Python `bleak`. [Scan output](https://github.com/mazhar242/Jawbone-UP-Move-workaround/blob/main/ble_scan_output.txt) shows legacy service `f7c9ba7e-6658-4390-b53c-1de5e1453654`. The sample used firmware `4.0.27` and hardware `14` and disconnected after about 15-17 seconds without authentication. | Reuse scanning, connection, and enumeration methods only. The timeout does not establish a UP3 threshold. |
| [FabLab Luenen UP Move](https://wiki.fablab-luenen.de/up-move) | `Pele`, `V3J-JL06`, `nRF8001D`, `MSP430F5528`, legacy `com.jawbone.up`, `f7c9ba7e-...`, and the `jadx --export-gradle --deobf` workflow. | Identifies the legacy platform. Its commands do not transfer to the target APK. |
| [AV-TEST UP3 review](https://www.iot-tests.org/2018/08/up-with-security-jawbone-up3/) | The 2018 test of `com.jawbone.upopen` 4.29.0 reported one BLE connection, a fixed pairing key in the app sandbox, encrypted payloads throughout communication, and heavy obfuscation. | Does not establish the current firmware's algorithm, key, or OS bonding requirements. |
| [Gadgetbridge](https://codeberg.org/Freeyourgadget/Gadgetbridge) | The [device catalog](https://gadgetbridge.org/gadgets/) review found no Jawbone UP support or reusable driver. | Phase 3 reference for SQLite storage and exports only. |

## Model comparison at Session #1

| Item | UP2 (`Spitz`) | UP3 (`Thorpe`) | UP Move (`Pele`) |
|---|---|---|---|
| Evidence | Java and public logs | Session #1 | Third-party projects and hardware documentation |
| App | `com.jawbone.upopen` | `com.jawbone.upopen` pending analysis | `com.jawbone.up` |
| Private services | `151c0000/1000/2000/3000` (shared `151c` prefix) | Same as UP2, see [comparison](02-sparta-protocol-spec.md) | `f7c9ba7e-...` |
| Connection and authentication | Logs show app-level authentication | `DIS` readable without bonding, private authentication pending | Sample disconnected shortly after connecting |
| Reusable material | Offline test vectors | Read-only baseline | `Bleak` calls |

## Static evidence from APK 4.29.0

[APK-4.29.0-VERIFIED] `jawbone-upopen-4.29.0.apk` contains `classes.dex` and `classes2.dex`. All 13 `151c*` UUIDs occur in `classes.dex`. The package includes `Thorpe`, `Spitz`, `Sparta`, and `Pele`.

[APK-4.29.0-VERIFIED] Every packaged ABI includes `libsleepAggregator.so` with the strings `com.jawbone`, `Sleep`, `Epoch`, and `Sparta`. This supports local native sleep aggregation. Static analysis alone cannot confirm the execution path for this band.

[LIVE-UP3-VERIFIED] UP3 model characteristic `0x2A24` returned `Sparta` with a trailing `\0`.

## Scope of the initial evidence

| Label | Established | Still open at the time |
|---|---|---|
| [LIVE-UP3-VERIFIED] | Advertising, connection state, both version values, services, and private characteristic properties | Authentication, sync, and writes |
| [UP2-CODE-VERIFIED] | Send and receive paths, framing, encryption, and reset writes in `references/up2_hacking/*.java` | Whether UP3 uses the same implementation |
| [UP2-LOG-VERIFIED] | UUIDs, messages, and state blocks in `references/up2_hacking/*_logs.txt` | Whether all descriptors and standard characteristics match |
| [UNVERIFIED-PENDING-APK] | Further analysis or device captures required | Purpose of `151c1003` and the `151c2000` family, UP3 messages, key negotiation, and health data formats |
