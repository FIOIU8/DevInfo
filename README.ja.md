# DevInfo

<p align="center">
  <a href="README.md">简体中文</a> |
  <a href="README.en.md">English</a> |
  日本語
</p>

| デバイス概要 | リアルタイム指標とカテゴリ | ハードウェア詳細 |
| --- | --- | --- |
| <img src="assets/readme/readme_overview.png" width="220" alt="デバイス概要"> | <img src="assets/readme/readme_overview_metrics.png" width="220" alt="リアルタイム指標とカテゴリ"> | <img src="assets/readme/readme_hardware_details.png" width="220" alt="ハードウェア詳細"> |

[![License](https://img.shields.io/github/license/FIOIU8/DevInfo?color=blue)](LICENSE)
[![Android](https://img.shields.io/badge/Android-12%2B-brightgreen.svg)](https://developer.android.com)
[![GitHub Release](https://img.shields.io/github/v/release/FIOIU8/DevInfo?style=flat&logo=github)](https://github.com/FIOIU8/DevInfo/releases)
[![Downloads](https://img.shields.io/github/downloads/FIOIU8/DevInfo/total?logo=github)](https://github.com/FIOIU8/DevInfo/releases)
[![CI](https://img.shields.io/github/actions/workflow/status/FIOIU8/DevInfo/build.yml?branch=main&label=CI)](https://github.com/FIOIU8/DevInfo/actions/workflows/build.yml)

DevInfo は Kotlin と Jetpack Compose で作られた Android デバイス情報ビューアです。端末情報をローカルで収集し、リアルタイムのハードウェア概要、カテゴリ別の詳細、テーマと言語設定を提供します。情報を Magisk/KernelSU の ZIP モジュールとして書き出すこともできます。

## 機能

### デバイス情報とリアルタイム概要

- 詳細画面は 1 本の連続スクロールリストで、デバイス、ディスプレイ、SoC とストレージ、バッテリーとネットワーク、カメラ、センサー、その他の 7 つの固定見出しセクションに分かれます。既存の項目を保持して再分類し、概要画面のカテゴリから入ると該当セクションまで直接スクロールします。
- Android バージョン、SDK、ABI、カーネル、セキュリティパッチ、画面、メモリ/ストレージ、バッテリー、ネットワーク、センサー、アプリ情報を表示します。
- カメラページはカメラ権限を要求せず、システムから読み取れる基本情報を表示します。センサーページはセンサー一覧を表示し、そのページが前面にある間だけ加速度計とジャイロスコープの三軸データを読み取ります。
- 概要画面には端末モデルとシステム概要、表示可能な項目数、CPU/メモリ/ストレージ/バッテリーの円形指標、独立した CPU グラフ、カテゴリ概要を表示し、プル・トゥ・リフレッシュにも対応します。GPU、動き、明るさ、ストレージ読み取り速度、Wi-Fi 信号は端末が対応する場合に表示されます。
- 通常モードでは CPU 統計が制限される場合があります。オプションの Root モードは、まずリスクの告知を表示し、同意してから Root マネージャーに権限を要求します。失敗時は原因を表示し、アプリ内の許可ヘルプを確認できます。

### エクスポートと更新

- システムのファイル選択画面を使い、Magisk/KernelSU の ZIP モジュールを書き出します。出力内容は固定の最小セット（ブランド、モデル、デバイス名、製品名、Android バージョン/SDK、ABI 一覧）です。
- モジュールの version / versionCode はアプリのバージョンから取得します。モジュールを適用すると ro.product.* などのシステムプロパティが書き込まれ、システムの動作に影響する可能性があります。
- 正式ビルドでは GitHub Releases を確認し、リリースノートを表示できます。ネットワーク障害はエラー状態として表示されます。

### UI とローカライズ

- Material 3 に統一した技術ダッシュボード。詳細画面の上部には戻る操作と設定を配置します。メイン画面に下部ナビゲーションは表示せず、幅広い画面ではナビゲーションレールを使用します。カードと上部バーの操作は既定で Liquid Glass 表面を使用します。
- すべてのページで Material 3 Expressive を使用します。ページタイトルの共有要素トランジション、コンテンツ内の大きな見出し、強調タイプスケール、押下時の縮小フィードバック、形状が変化するローディングインジケーター、統一されたシェイプスケールを備えます。押下アニメーションはテーマ設定で無効にできます。
- 液体ガラス効果には AndroidLiquidGlass を使用しており、テーマ設定でオフにできます。Android 12 / 12L でも背景のぼかしは有効ですが、レンズの屈折効果には Android 13 以降が必要です。オフにするとカードは純粋な Material 3 のトーナル表面（コンテナ色と形状は同じ）に戻り、自前描画のガラス層は残りません。
- 動的カラーモードでは、カラースタイル（Tonal Spot、Vibrant、Expressive、Fidelity、Content、Neutral、Monochrome、Rainbow、Fruit Salad）とコントラスト段階が実際にパレット生成に反映されます。
- システム、ライト、ダーク、動的カラー、テーマ色、カラースタイル、ページ倍率の設定。設定項目はセグメントリストに統一されています。
- 簡体字中国語、英語、日本語、カスタム BCP-47 locale タグ。
- Android 14 以降の予測型戻るジェスチャー（進行状況プレビュー付き）、Splash 画面、アプリ全体のプル・トゥ・リフレッシュ。

## データ可用性とプライバシー

取得できる項目はメーカー、Android バージョン、権限ポリシー、`/proc`/`/sys` の制限によって異なります。個別の失敗は他の表示を妨げず、利用できない CPU 使用率を `0%` として表示することはありません。

Android ID、シリアル番号、ビルドの fingerprint/host/user、OAID/AAID は既定で固定長のアスタリスク表示になり、目のアイコンで明示的に表示する必要があります。ページを離れる、更新する、画面を回転すると再び非表示になります。エクスポートした ZIP にこれらの識別子は含まれません。

スクリーンショット保護（`FLAG_SECURE`）は既定で有効です。無効にすると Android 14 以降では撮影を検出し、現在のページにある機密項目を表示します。Android 13 以下では検出できないため、UI にその旨を表示します。OAID/AAID は Android_CN_OAID により端末内で読み取られ、ネットワーク通信は行いません。AAID は GMS 広告 ID に依存するため `AD_ID` 権限がマージされます。

本アプリに独自バックエンドやデバイス情報のアップロード機能はありません。更新確認では GitHub API にアクセスします。ZIP の共有・適用前に内容とリスクを確認してください。Root モードは必須ではありません。

Manifest が宣言するのは `INTERNET`、`ACCESS_NETWORK_STATE`、`ACCESS_WIFI_STATE`、`NFC`、`DETECT_SCREEN_CAPTURE`、および AAID に必要な GMS `AD_ID` です。NFC 機能は任意です。OAID ライブラリがマージする電話・ストレージ・システム設定の権限は削除しており、Bluetooth 権限は宣言していません。

## ダウンロードとビルド

### ダウンロード

- 正式版：[Releases](https://github.com/FIOIU8/DevInfo/releases)。
- テスト版：[Actions](https://github.com/FIOIU8/DevInfo/actions) の workflow Artifact。

### 必要な環境

- Android Studio と Android SDK 37。
- JDK 21、`app`/`feature-main` のコンパイルターゲットは JVM 21、`core`/`data`/`ui` は JVM 11 のままです。
- 最低対応 Android は Android 12（API 31）です。

### ローカルビルド

```bash
# Windows
gradlew.bat testDebugUnitTest
gradlew.bat ktlintCheck
gradlew.bat lintDebug
gradlew.bat assembleDebug

# Linux/macOS: gradlew.bat を ./gradlew に置き換える
```

Debug APK は `app/build/outputs/apk/debug/` に出力されます。

## 技術スタックと構成

| 項目 | 現在の設定 |
| --- | --- |
| Kotlin | 2.5.0 |
| Jetpack Compose | BOM 2026.12.00 |
| Android Gradle Plugin | 9.4.1 |
| Gradle | 9.8.1 |
| compileSdk / targetSdk | 37.1 / 37 |
| minSdk | 31（Android 12） |
| Java ターゲット / ツールチェーン | `app`/`feature-main`: JVM 21、`core`/`data`/`ui`: JVM 11、JDK 21 |

```text
DevInfo/
├── app/                 # Android エントリ、Manifest、リソース、ビルド
├── core/                # 純 Kotlin/JVM のモデル、CPU 解析、更新状態
├── data/                # 収集、監視、設定、更新、モジュール出力
├── feature-main/        # メイン、概要、詳細、設定、About
├── ui/                  # Material 3 テーマと共有コンポーネント
├── .github/workflows/   # CI、ビルド、Release
├── gradle/libs.versions.toml
└── LICENSE
```

`MainActivity` が依存関係を組み立て、`MainViewModel` がロード、更新、フォアグラウンド監視を調整します。画面は `StateFlow` を収集します。テーマと言語の設定は SharedPreferences、更新キャッシュは DataStore を使用し、旧 SharedPreferences 互換経路も保持します。画面状態は `MainScreen` が管理し、Navigation Compose は使用していません。

## CI とリリース

- `build.yml` は `main`、`dev`、`test` への push、Pull Request、手動実行でテスト、ktlint、Android lint、ビルドを実行します。
- 手動ビルドではバージョン名と `debug`/`release` 署名種別を指定でき、APK とビルド情報の Artifact をアップロードします。
- `release.yml` は `main` への push、`vMAJOR.MINOR.PATCH` tag、`main` からの手動リリースに対応します。
- テスト、ktlint、lint の後、`KEYSTORE_BASE64`、`KEYSTORE_PASSWORD`、`KEY_ALIAS`、`KEY_PASSWORD` を使って署名 APK と Draft Release を作成します。

## コントリビューション

変更前に実装とテストを確認し、対象モジュールだけを変更して必要な Gradle チェックを実行してください。コミット形式は `英文プレフィックス: 中国語の説明`（例：`docs: 更新开发文档`）です。問題は [Issues](https://github.com/FIOIU8/DevInfo/issues) へ報告してください。

## ライセンスとリンク

本プロジェクトは [MIT ライセンス](LICENSE) で公開されています。サードパーティ製コンポーネントとそのライセンスは [THIRD-PARTY-NOTICES.md](legal/THIRD-PARTY-NOTICES.md) に記載しています。

ライセンスの経緯：`v1.0.0`–`v1.3.3` は MIT、`v1.3.4`–`v1.4.3` はサードパーティの GPL-3.0 コードを含むため GPL-3.0-or-later、本変更以降のリリースは再び MIT です。既に入手済みの GPL-3.0-or-later 版のコピーは同ライセンスのまま扱われ、本変更の影響を受けません。

- [ソースコード](https://github.com/FIOIU8/DevInfo)
- [Releases](https://github.com/FIOIU8/DevInfo/releases)
- [Actions](https://github.com/FIOIU8/DevInfo/actions)
