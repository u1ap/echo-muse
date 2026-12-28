# Echo Muse ローカル開発コンストラクト（構成・運用ドキュメント）

更新日: 2026-12-28  
対象実機: Echo Show 5 第2世代（LineageOS 18.1 / Android 11 / API 30 / `armeabi-v7a`、ADB シリアル `G091P3082225064W`）

---

## 1. ディレクトリ構成とリポジトリ関係

`/Users/yuichiaburakawa/Scripts/echo-mod/` 配下に 2 つのリポジトリを並列配置し、Gradle の **Composite Build** で連携ビルドする構成。

```text
/Users/yuichiaburakawa/Scripts/echo-mod/
├── echo-muse/                     # アプリ本体（本リポジトリ）
│   ├── app/                       # Android アプリモジュール (jp.nuits.echomuse)
│   ├── settings.gradle.kts        # ../muse-gadget-android を includeBuild で自動連携
│   ├── local.properties           # [Git除外] Android SDK パス・署名 keystore 指定
│   ├── echo-muse-debug.keystore   # [Git除外・公開厳禁] 実機上書き用の共通署名鍵
│   └── agent/                     # [Git除外] 作業メモ・設計資料 (wakeword.md 等)
└── muse-gadget-android/           # 通信・音声・ウェイクワード SDK
    ├── core/                      # BLE ペアリング、Noise、Link、コマンド検証、チャット
    ├── media-rtc/                 # リアルタイム音声/ビデオ通話 (Opus / H.264 / threadId 対応)
    ├── wakeword/                  # ウェイクワード検出 (ExecuTorch + libmuse_wakeword.so)
    └── local.properties           # [Git除外] Android SDK パス
```

### Composite Build の仕組み
`echo-muse/settings.gradle.kts` に `includeBuild("../muse-gadget-android")` と `dependencySubstitution` を定義しているため、`../muse-gadget-android` が存在する場合は JitPack ではなくローカル SDK ソースが直接コンパイル・リンクされる。SDK 側を改修しても JitPack リリースなしでそのままアプリへ反映できる。

---

## 2. Git リポジトリ・ブランチ戦略

両リポジトリとも、`origin`（Private リポジトリ）と `upstream`（公式上流リポジトリ）の 2 リモート構成。

| リポジトリ | `origin` (Private) | `upstream` (公式) | 現在のベース / 状態 |
| --- | --- | --- | --- |
| `echo-muse` | `git@github.com:u1ap/echo-muse.git` | `https://github.com/nuitsjp/echo-muse.git` | `upstream/main` (`5eac2ad`, PR #45 / SDK v0.4.0 取り込み済み) |
| `muse-gadget-android` | `git@github.com:u1ap/muse-gadget-android.git` | `https://github.com/nuitsjp/muse-gadget-android.git` | `upstream/main` (`895d9cd`, tag `v0.4.0` と完全一致) |

### `echo-muse` のブランチ分離
- **`main`**（`origin/main` と同期）
  - 上流 `upstream/main` に汎用的なローカル改修のみを乗せたブランチ。
  - 天気座標は汎用デフォルト（東京 `35.681, 139.767`）。
- **`local/personal`**（`origin/local/personal` へバックアップ同期）
  - `main` の上に個人固有設定（山形市の天気座標・表示）だけを載せたブランチ（秘密情報は含めない）。
  - 普段の開発・実機インストールは `local/personal` をチェックアウトした状態で行う。
  - `main` を更新した際は `git checkout local/personal && git rebase main && git push --force-with-lease origin local/personal` で追従・同期する。

### Git 除外（`.gitignore` 保護対象）
- `echo-muse-debug.keystore`（`*.keystore`, `*.jks`）— 実機上書き用の秘密鍵。**絶対にコミット・公開しない**。
- `local.properties` — マシン固有パスや keystore 参照設定。
- `/agent/` — 設計メモや検討資料。

---

## 3. 上流との差分サマリー

### `muse-gadget-android`
- 現在 **差分なし**（`v0.2.0` で `RealtimeVoiceCall` の `threadId` 対応が上流に取り込まれたため、旧 v10 独自パッチは廃止済み）。

### `echo-muse`（`upstream/main` → `main` の 10 ファイル）
- **ビルド・構成**:
  - `settings.gradle.kts` — `../muse-gadget-android` Composite Build 設定追加
  - `app/build.gradle.kts` — `versionCode = 11` / `versionName = "0.1.10-custom"`、`abiFilters += "armeabi-v7a"`、`local.properties` 経由での `echo-muse-debug.keystore` 署名設定
  - `.gitignore` — `*.keystore`, `*.jks`, `/agent/` 追加
- **機能改修**:
  - `app/src/main/assets/echo-clock.html` — 時計・カレンダー・Open-Meteo 天気ダッシュボード画面
  - `app/src/main/java/jp/nuits/echomuse/ui/WeatherIconView.kt` — 現在天気アイコンの Canvas 描画
  - `app/src/main/java/jp/nuits/echomuse/ui/MainActivity.kt` — 天気アイコンボタン、アバター右固定、待機⇔ダッシュボード自動切替、通知カード UI
  - `app/src/main/java/jp/nuits/echomuse/ui/StandbyMotion.kt` — 待機画面モーション調整（左右入替無効化）
  - `app/src/main/java/jp/nuits/echomuse/service/EchoMuseService.kt` — `display.notify` コマンド追加、夜間自動減光（20:00〜8:00、手動上書きは次の境界まで）。通話先サイドチャットは上流 v0.2.0 の `ChatTargets`（音声操作・設定画面選択）を使用
  - `app/src/main/java/jp/nuits/echomuse/audio/AndroidAudioEngine.kt` — `display.notify` 用ベル音合成・再生制御
  - `app/src/test/java/jp/nuits/echomuse/service/DeviceControlsTest.kt` — `display.notify` のユニットテスト追加

### `echo-muse`（`main` → `local/personal` の 2 ファイル）
- `app/src/main/assets/echo-clock.html` — 山形県山形市の緯度経度・ラベル
- `app/src/main/java/jp/nuits/echomuse/ui/MainActivity.kt` — 天気アイコン取得 URL の緯度経度（山形市）

---

## 4. ビルド・署名・実機環境

- **アプリ仕様**:
  - `applicationId`: `jp.nuits.echomuse`
  - `minSdk`: 30 / `targetSdk`: 34 / `compileSdk`: 35
  - `versionCode`: 11 / `versionName`: `0.1.10-custom`
  - `ABI`: `armeabi-v7a` のみ（`libmuse_opus.so`, `libmuse_wakeword.so`, `resources.arsc` は無圧縮 `Stored` 配置）
  - 署名証明書 SHA-256: `74d991b71d66d1c1cb7c2b7b44a1eb502ba66138a746c521d74439b505db9adf`
- **開発ツール（Mac ローカル）**:
  - JDK: `/usr/local/Cellar/openjdk/25.0.2/libexec/openjdk.jdk/Contents/Home`（`compileOptions` は Java 17 ターゲット）
  - Gradle: Wrapper `9.9.4`（AGP `9.5.3`）
  - Android SDK: `/usr/local/share/android-commandlinetools`（`platforms;android-35`, `build-tools;35.0.0`, `build-tools;36.0.0`, `platform-tools`）
- **`local.properties` の内容**（すべて Git 除外・秘密情報を含むためコミット厳禁）:
  ```properties
  sdk.dir=/usr/local/share/android-commandlinetools
  echo.keystoreFile=echo-muse-debug.keystore
  switchbot.token=<SwitchBot Open API Token>
  switchbot.secret=<SwitchBot Open API Secret>
  switchbot.rooms=リビング温湿度計:リビング,ランドリー温湿度計:ランドリー,ガレージ温湿度計:ガレージ,CO2センサー（温湿度計）:仕事部屋,寝室温湿度計:寝室
  ```
- **実機インストール済み最新 APK**:
  - パス: `app/build/outputs/apk/debug/app-debug.apk`（23 MB）
  - SHA-256: `9948290b4b4e89afe6c7140b7ad1fbab7ff0be5a310762a40d85e37557656290`

---

## 5. 日常の運用コマンド

### テスト・ビルド・実機上書きインストール
```bash
export JAVA_HOME="/usr/local/Cellar/openjdk/25.0.2/libexec/openjdk.jdk/Contents/Home"
export PATH="$JAVA_HOME/bin:$PATH"

# ユニットテスト + APK ビルド
./gradlew --no-daemon testDebugUnitTest assembleDebug

# 実機へ上書きインストール（ペアリング・トークン維持）
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

### 上流（`nuitsjp`）の更新を取り込む場合
```bash
# 1. SDK を上流へ追従
git -C ../muse-gadget-android fetch upstream
git -C ../muse-gadget-android checkout main
git -C ../muse-gadget-android merge upstream/main
git -C ../muse-gadget-android push origin main

# 2. echo-muse の main へマージし、local/personal を rebase して同期
git fetch upstream
git checkout main
git merge upstream/main
git push origin main

git checkout local/personal
git rebase main
git push --force-with-lease origin local/personal
```

---

## 6. 今後の拡張予定

- **独自ウェイクワード（「ミューズ、聞いて」）**: `agent/wakeword.md` に openWakeWord（自分の声専用モデル）＋ ONNX Runtime Android 組み込みまでの 10 ステップ計画を整理済み。
