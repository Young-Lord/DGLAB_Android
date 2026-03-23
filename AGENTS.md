# AGENTS.md

This document helps future coding agents understand this repository quickly and make safe, consistent changes.

## 1) Project Overview

- Project: Android BLE controller for DG-LAB Coyote V3 host.
- Tech stack: Kotlin + Compose + ViewModel + Coroutines.
- Module layout: single app module (`:app`).
- Protocol basis: DG-LAB open-source V3 BLE protocol (`B0`, `BF`, `B1`).

Core behavior today:

- Scan BLE devices and connect.
- Subscribe to notify characteristic and battery characteristic.
- Send waveform control packet (`B0`) every 100ms.
- Send safety/limit settings (`BF`) after connect and on user action.
- Parse `B1` notify for ACK + actual channel strengths.

## 2) Build / Run / Test

- Build debug APK:

```bash
./gradlew :app:assembleDebug
```

- Run unit tests:

```bash
./gradlew :app:testDebugUnitTest
```

Environment assumptions in repo:

- Java 17 (`gradle.properties` pins `org.gradle.java.home` to JDK17 path).
- `compileSdk/targetSdk = 35`, `minSdk = 26`.

## 3) Important Files

- `app/src/main/AndroidManifest.xml`
  - BLE features and permissions.
  - For Android 12+: `BLUETOOTH_SCAN` + `BLUETOOTH_CONNECT`.
  - `BLUETOOTH_SCAN` uses `neverForLocation`.
  - For Android <= 30: legacy Bluetooth and location permissions.

- `app/src/main/java/com/dglab/coyotev3/MainActivity.kt`
  - Main Compose UI.
  - Permission request flow.
  - Device list, control buttons, logs panel, "copy logs" button.

- `app/src/main/java/com/dglab/coyotev3/ui/MainViewModel.kt`
  - App orchestration entry point.
  - Scanning, connect/disconnect, waveform start/stop.
  - Permission diagnostics, scan watchdog logs, UI state updates.

- `app/src/main/java/com/dglab/coyotev3/ble/CoyoteBleClient.kt`
  - Low-level BLE scan/connect/read/write/notify logic.
  - API-level compatible writes (Android 13+ new APIs, legacy fallback).
  - Detailed scan diagnostics logs.

- `app/src/main/java/com/dglab/coyotev3/domain/PulseScheduler.kt`
  - 100ms scheduler for `B0` sending.
  - Sequence/ACK gate behavior.
  - Pending strength delta queue and emergency stop logic.

- `app/src/main/java/com/dglab/coyotev3/protocol/V3ProtocolCodec.kt`
  - `encodeB0`, `encodeBf`, `decodeB1`.

- `app/src/main/java/com/dglab/coyotev3/protocol/WavePresets.kt`
  - Built-in waveform presets (frames parsed from V3 hex examples).

- `app/src/test/java/com/dglab/coyotev3/protocol/V3ProtocolCodecTest.kt`
  - Protocol codec tests and sample data assertions.

## 4) BLE Permission Policy (Current)

- Android 12+ (API 31+):
  - Request runtime permissions: `BLUETOOTH_SCAN`, `BLUETOOTH_CONNECT`.
  - Do not request location permission for BLE scanning.

- Android 10/11:
  - Request runtime permissions: `ACCESS_FINE_LOCATION`, `ACCESS_BACKGROUND_LOCATION`.

- Android 9 and below:
  - Request runtime permission: `ACCESS_FINE_LOCATION`.

Notes:

- On some OEM ROMs, BLE scan may still return empty results unless system location switch is ON, even with Android 12+ nearby-device permissions.
- Keep diagnostics logs; they are critical for field troubleshooting.

## 5) Protocol / Timing Rules (Do Not Break)

- `B0` packet length must remain 20 bytes.
- Scheduler interval is 100ms.
- Strength change with non-zero sequence should wait for matching `B1` ACK before next committed strength change.
- Reconnect path should (and currently does) re-send a default `BF` command.

If changing protocol behavior, update:

- `V3ProtocolCodec.kt`
- `PulseScheduler.kt`
- Unit tests in `V3ProtocolCodecTest.kt`

## 6) Debugging Playbook

When scan cannot find devices:

1. Check UI logs for:
   - Permission summary.
   - `扫描预检: ...`
   - `已调用 BluetoothLeScanner.startScan`.
   - First `广播[n]` lines.
2. If no `广播[n]` lines:
   - Verify phone Bluetooth is ON.
   - Verify device is advertising and near phone.
   - Verify system location switch (OEM quirk).
3. If broadcast exists but no candidate:
   - Inspect name/service UUID in logs and refine matching strategy.

## 7) Coding Conventions for Future Agents

- Keep ViewModel as orchestration layer; keep BLE details in `ble/`.
- Keep protocol encode/decode pure and testable in `protocol/`.
- Prefer additive logging when touching scan/connect flows.
- Before finishing: always run `:app:assembleDebug` at minimum.
- If protocol-related code changed: also run `:app:testDebugUnitTest`.

## 8) Git / Change Strategy

- Use small, phase-based commits.
- Commit messages in this repo typically use prefixes like `feat:`, `fix:`, `refactor:`, `docs:`.
- Avoid unrelated refactors in troubleshooting fixes.
