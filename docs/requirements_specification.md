# 要件定義：TopikMock（TOPIK I / TOPIK II 模試 Android アプリ）

- **文書ステータス**: v1.0（TOPIK PBT 構成に準拠）
- **プロジェクト**: `apps/topikmock/`（パッケージ: `com.topikmock.topik`）
- **対象**: Android（Kotlin / Jetpack Compose / Material 3）
- **ビルド**: 1 プロジェクト・2 フレーバー（`topik1` / `topik2`）

> [!IMPORTANT]
> 本アプリは **TOPIK 公式試験とは無関係の個人開発アプリ**です。TOPIK は韓国国立国際教育院（NIIED）の登録商標です。
> 問題・音声・採点はすべて AI による生成物で、公式の過去問や公式採点ではありません。

---

## 1. プロダクト概要

### 1.1 コンセプト
毎回 AI が新しい問題と韓国語音声を生成し、TOPIK PBT の構成・時間配分で通し演習と復習ができる Android アプリ。
TOPIK I 版と TOPIK II 版は同一コードベースで、設問構成・級判定・쓰기 の有無のみを切り替える。

### 1.2 AI 接続（BYOK）
- Google AI Studio（Gemini）または OpenRouter の API キーを Android Keystore で暗号化保存し、端末から直接 REST API へ接続。
- 音声モデルは **会話用** と **短文用** を設定画面で個別に切り替え可能。

---

## 2. テスト仕様

### 2.1 TOPIK I（70問 / 100分 / 200点）

| セクション | Unit | 時間 | 問題数 | 内訳 |
|---|---|---|---|---|
| **듣기（100点）** | Unit 1 | 音声連動 | 18問 | 短い会話 14問 / 会話文 2組×2問 |
| **듣기** | Unit 2 | 音声連動 | 12問 | 会話文 3組×2問 / 談話 2組×3問 |
| **읽기（100点）** | Unit 1 | 30分 | 18問 | 短文 3 / 空欄補充 6 / 案内文・図表 3組×2 / 中心思想 3 |
| **읽기** | Unit 2 | 30分 | 22問 | 本文理解 4組×2 / 文の順序 2組×1 / 長文 3組×4 |

- 級判定: **1級 80点以上 / 2級 140点以上**

### 2.2 TOPIK II（104問 / 180分 / 300点）

| セクション | Unit | 時間 | 問題数 | 内訳 |
|---|---|---|---|---|
| **듣기（100点）** | Unit 1 | 音声連動 | 25問 | 短い会話 20問 / 会話文 1組×5問 |
| **듣기** | Unit 2 | 音声連動 | 25問 | 会話文 1組×5 / 談話 2組×5 / 複合設問 2組×5 |
| **쓰기（100点）** | — | 50分 | 4問 | 51番 短文（10点）/ 52番 短文（10点）/ 53番 説明文 200〜300字（30点）/ 54番 論述文 600〜700字（50点） |
| **읽기（100点）** | Unit 1 | 35分 | 30問 | 空欄補充 12 / 文の順序 6組×1 / 本文理解 6組×2 |
| **읽기** | Unit 2 | 35分 | 20問 | 長文 5組×4 |

- 試験順は **듣기 → 쓰기 → 읽기**。쓰기 は AI 採点後に 읽기 へ進む。
- 級判定: **3級 120点 / 4級 150点 / 5級 190点 / 6級 230点以上**

### 2.3 パート構成（`TopikPart`）

| パート | セクション | 内容 | 選択肢 |
|---|---|---|---|
| `LISTENING_SHORT` | 듣기 | 短い会話・短文（放送内容と一致する文を選ぶ） | 4 |
| `LISTENING_CONVERSATION` | 듣기 | 会話文（1音声につき複数設問） | 4 |
| `LISTENING_MONOLOGUE` | 듣기 | 談話・説明文 | 4 |
| `LISTENING_SET` | 듣기 | 複合設問（図表・資料付き） | 4 |
| `READING_SHORT` | 읽기 | 短文（文法・語彙） | 4 |
| `READING_FILL` | 읽기 | 空欄補充 | 4 |
| `READING_NOTICE` | 읽기 | 案内文・図表 | 4 |
| `READING_MAIN_IDEA` | 읽기 | 中心思想 | 4 |
| `READING_PASSAGE` | 읽기 | 本文理解 | 4 |
| `READING_ORDER` | 읽기 | 文の順序 | 4 |
| `READING_LONG` | 읽기 | 長文 | 4 |
| `WRITING_51`〜`WRITING_54` | 쓰기 | TOPIK II のみ | — |

### 2.4 スコア算出（`TopikScoreEngine`）
- **TOPIK II**: 듣기・읽기 は各問 2 点（各 50 問 → 100 点）。쓰기 は各設問の配点（10/10/30/50）に AI 採点（0〜100 の素点）の割合を掛けて合算。
- **TOPIK I**: 듣기・읽기 の正答率を 100 点へ換算。
- **級判定**: `TopikLevel.fromScore(examType, totalScore)`。未達は 0（급수 미달）として扱う。

### 2.5 学習・受験モード
1. **模擬テスト**: 通し演習（듣기 → 쓰기 → 읽기 → 結果・復習）。Unit ごとに生成完了を待って開始。
2. **パート別演習**: 任意のパートを集中演習（TOPIK II は 쓰기 単体も可）。
3. **既存問題からランダム出題**: 保存済み問題を重複なく再出題（API 消費なし）。
4. **復習モード**: 誤答／フラグ／セクション別フィルタ、音声リピート・速度変更、解説・和訳・根拠文、쓰기 の AI 再採点。

---

## 3. 品質ゲートとビルド

```bash
./gradlew ktlintCheck detekt
./gradlew :app:testTopik1DebugUnitTest :app:assembleTopik1Debug
./gradlew :app:testTopik2DebugUnitTest :app:assembleTopik2Debug
```

- 共通基盤として `shared/android-core` を composite build で参照。
- 配布 APK 名: `TopikMockI-v<versionName>+b<versionCode>-debug-<YYYYMMDD>.apk`（II 版は `TopikMockII`）。
