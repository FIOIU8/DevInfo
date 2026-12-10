# Third-Party Notices · nsh edition

The nsh edition's own code is MIT, like the rest of DevInfo. It runs on Native Shell and
links a small set of third-party components. This file records their licenses so the
attribution terms travel with every package. It is a dependency record, not legal advice.

## Runtime and framework

| Component | License | Scope |
| --- | --- | --- |
| Native Shell (`nsh`, `nsh-core`, `nsh/base`, `nsh/desktop`, `nsh/mobile`) | Apache-2.0 | UI framework and runtime |
| QuickJS | MIT | JavaScript engine inside nsh |
| Oxc | MIT | TypeScript stripping in the nsh bundler |
| Rolldown | MIT | Bundler inside nsh |
| Taffy | MIT | Layout engine inside nsh |
| LLRT standard modules | Apache-2.0 | `buffer`, `crypto`, `path`, `url`, `zlib` and friends |

nsh's Apache-2.0 license and NOTICE must stay with every distribution. nsh's
documentation is CC BY 4.0 and is not copied into this app.

## The app's Rust collector

| Component | License | Scope |
| --- | --- | --- |
| `nsh-core` | Apache-2.0 | Rust bridge to the nsh runtime |
| `sysinfo` | MIT | CPU, memory, disks, networks and processes |
| `serde`, `serde_json` | MIT OR Apache-2.0 | JSON boundary |
| `windows-sys` | MIT OR Apache-2.0 | Windows battery API |

## Platform libraries

| Component | License | Scope |
| --- | --- | --- |
| GTK 4 | LGPL-2.1-or-later | Linux GUI backend, linked dynamically |
| WebKitGTK | LGPL-2.1-or-later | Only if a WebView is added; not used in v1 |
| Inno Setup | Inno Setup License | Windows installer, build time only |

Linux packages dynamically link the system GTK 4. They do not modify it, and users can
replace it with their distribution's copy. The GTK source is available from
<https://gitlab.gnome.org/GNOME/gtk>. The same notice applies to any other LGPL system
library a platform package links.

## Deliberately not included

- `Android_CN_OAID` (Mulan PSL v2) and the Huawei/Honor advertising-identifier SDKs
  (vendor licenses): OAID is deferred until the license and privacy review is done.
- WebView2: not needed while the app does not add a Windows WebView.
- GPL/AGPL code: none.

## Icons, fonts and assets

| Component | License | Scope |
| --- | --- | --- |
| Feather icons | MIT | Geometry of the line icons in `src/ui/Icon.tsx` |

The icons are drawn as stroke paths on a 24 × 24 grid with the platform canvas, so no
icon font or image asset is bundled. Feather's licence text is available at
<https://github.com/feathericons/feather/blob/main/LICENSE>.

If another icon set or a font is added later, its license (for example Lucide's ISC or
the SIL OFL for fonts) must be listed here before release.
