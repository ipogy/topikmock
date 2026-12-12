# TopikMock — TOPIK I / TOPIK II 模試アプリ

AI が毎回新しい問題と韓国語音声を生成する、TOPIK（韓国語能力試験）PBT 形式の Android 模試アプリです。
**TOPIK I 版**と**TOPIK II 版**を、1 つのコードベースから 2 つのプロダクトフレーバーとしてビルドします。

> [!IMPORTANT]
> 本アプリは個人学習用の**非公式アプリ**です。TOPIK は韓国国立国際教育院（NIIED）の登録商標であり、
> 本アプリは同機関・実施団体とは一切関係ありません。生成される問題・音声・採点はすべて AI によるもので、
> 公式の過去問・公式採点ではありません。

## 2 つのアプリ

| アプリ | applicationId | フレーバー | 構成 | 満点 |
|---|---|---|---|---|
| TOPIK I 模試 | `com.topikmock.topik.i` | `topik1` | 듣기 30問＋읽기 40問（70問／100分） | 200点 |
| TOPIK II 模試 | `com.topikmock.topik.ii` | `topik2` | 듣기 50問＋쓰기 4問＋읽기 50問（104問／180分） | 300点 |

共通コードは `app/src/main` に置き、`BuildConfig.EXAM_TYPE`（`I` / `II`）で試験種別を切り替えます。
違いは主に **設問構成（`TopikBlueprint`）**、**級判定（`TopikLevel`）**、**쓰기 の有無** の 3 点です。

## 試験仕様

### TOPIK I
- 듣기 30問（40分）／읽기 40問（60分）
- 聴解・読解はセクションの正答率を 100 点へ換算（各 100 点、合計 200 点）
- 級判定: **1級 80点以上 / 2級 140点以上**

### TOPIK II
- 듣기 50問（60分）／쓰기 4問（50分）／읽기 50問（70分）
- 聴解・読解は各問 2 点（各 100 点）
- 쓰기 は 51番 10点・52番 10点・53番 30点・54番 50点（合計 100 点）を AI が採点
- 級判定: **3級 120点 / 4級 150点 / 5級 190点 / 6級 230点以上**
- 試験順は公式どおり **듣기 → 쓰기 → 읽기**（쓰기 採点後に 읽기 へ進む）

## 主な機能

- **模擬テスト**: 本番と同じ順序・時間配分で通し演習。Unit 単位でバックグラウンド生成し、準備完了後にスタート
- **パート別ミニ演習**: 듣기／읽기 の大問ごとに集中演習（TOPIK II は 쓰기 単体も可）
- **既存問題からランダム出題**: 保存済みの問題を重複なく再出題（API 消費なし・即スタート）
- **復習**: 誤答／フラグ／セクション別フィルタ、音声リピート・速度変更、解説・和訳・根拠文の表示、쓰기 の再採点
- **学習履歴**: 推定スコア推移、パート別正答率、級判定
- **バックグラウンド生成**: Foreground Service によりアプリを離れても問題・音声生成を継続
- **通知**: 生成完了・試験終了を通知
- **AI 接続（BYOK）**: Google AI Studio（Gemini）または OpenRouter を設定画面で切り替え。API キーは Android Keystore で暗号化保存

## 構成

```
topikmock/
├─ app/
│  ├─ src/main/kotlin/com/topikmock/topik/
│  │  ├─ domain/model/      ExamModels.kt（TopikExamType / TopikPart / TopikLevel / セッション）
│  │  ├─ domain/engine/     TopikBlueprint.kt（設問構成） / TopikScoreEngine.kt（採点・級判定）
│  │  ├─ domain/gateway/    AI・音声・通知のインターフェース
│  │  ├─ data/local/        Room（セッション永続化）・音声キャッシュ
│  │  ├─ data/remote/       Gemini / OpenRouter 実装、JSON スキーマ・プロンプト
│  │  ├─ service/           生成マネージャ（Foreground Service）
│  │  └─ ui/                Compose 画面（home / exam / history / settings）
│  └─ src/test/kotlin/      単体テスト（TOPIK 採点・構成・画面・REST クライアント）
├─ config/detekt/           detekt 設定
├─ docs/                    仕様・プロンプト設計メモ
└─ shared/android-core       （composite build）共通 UI・テスト基盤
```

## ビルド

```bash
# 品質ゲート
./gradlew ktlintCheck detekt

# TOPIK I
./gradlew :app:testTopik1DebugUnitTest :app:assembleTopik1Debug

# TOPIK II
./gradlew :app:testTopik2DebugUnitTest :app:assembleTopik2Debug
```

- 必要環境: JDK 21、Android SDK Platform 36
- minSdk 26 / targetSdk 36
- APK 出力: `app/build/outputs/apk/topik1/debug/app-topik1-debug.apk` / `app/build/outputs/apk/topik2/debug/app-topik2-debug.apk`
- 配布時のファイル名は `TopikMockI-v<versionName>+b<versionCode>-debug-<YYYYMMDD>.apk`（II 版は `TopikMockII`）

## ドキュメント

- [要件定義](docs/requirements_specification.md)
- [JSON スキーマとプロンプト設計](docs/json_schema_and_prompts.md)
- [画面構成](docs/ui_design_showcase.md)
