# DevInfo · nsh edition

A Native Shell (nsh) rewrite of DevInfo. It lives beside the Android app and does not
change any Kotlin, Gradle or manifest file of the original.

Current milestone: **M4** — every page reads the collector. Overview, details and live
metrics come from `devinfo-native`; `ext/devinfo-native` reports real CPU, memory, disk,
network and battery data on the desktop and TUI hosts, and on Android it reads `Build`,
identifiers, memory, battery, network, display, camera and sensor data through JNI; on the
web a pure-TSX adapter fills the same typed boundary. The details list has eight sections,
and identifiers are masked by default, revealed per row, and always copied masked. Settings
persist through `nsh` `Storage`. Android on-device verification and field parity with the
original app are the next gate.

## Requirements

- nsh **0.8.1**
- Rust (for the native collector in M2)
- Android SDK 35 + JDK + NDK for Android packages
- GTK 4.14 development packages on Linux
- Visual Studio Build Tools on Windows for Rust builds

## Commands

```sh
nsh check nsh                 # TypeScript check
nsh test nsh                  # headless tests
nsh run nsh                   # the host platform
nsh run nsh --target web      # browser build
nsh run nsh --target tui      # terminal build
nsh package nsh --target android
nsh package nsh --target windows
nsh package nsh --target linux
nsh package nsh --target web

# The Rust collector's own tests
cargo test --manifest-path nsh/ext/devinfo-native/Cargo.toml
```

`nsh package` has no `tui` target in 0.8.1: the terminal build runs with
`nsh run --target tui` (or inside a ratatui host).

## Structure

```text
nsh/
├── App.tsx                 entry, mounts the shell in the main window
├── nsh.json                app id, version and nsh version constraint
├── src/
│   ├── shell/              responsive shell and navigation
│   ├── pages/              overview, details, live, settings, about
│   ├── ui/                 buttons, cards, rows, bars, segmented controls
│   ├── model/              Field<T>, section definitions and snapshot types
│   └── i18n.ts             zh-CN / en / ja UI strings
├── ext/devinfo-native/     Rust collector (M2)
└── tests/                  native-module tests (M2)
```

## Platform notes

| Target | What works now | Later |
| --- | --- | --- |
| Android | TSX UI, JNI collector and APK packaging; verified on an x86_64 Android 17 emulator | Physical device, optional Root/Magisk |
| Windows | TSX UI plus `sysinfo`/Win32 collector | Display and sensor APIs |
| Linux | TSX UI plus `/proc`, `/sys`, battery collector | `hwmon` sensors, display APIs |
| Web | TSX UI plus the browser adapter | Richer browser APIs, storage quota |
| TUI | Compact terminal layout plus the host-OS collector | Text export, keymap polish |

## Identity and licensing

- App id: `com.fioiu8.devinfo.nsh` (coexists with the original app).
- App code: MIT. Native Shell is Apache-2.0; Linux links GTK 4 (LGPL-2.1+)
  dynamically. See `legal/THIRD-PARTY-NOTICES.md`.
- Original app: unchanged, still built by Gradle from the repository root.
