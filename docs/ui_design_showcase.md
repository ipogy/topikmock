# TopikMock — 画面仕様とデザイントークン

実装済みの Compose 画面構成とテーマトークンをまとめる。

- ナビゲーション: `app/src/main/kotlin/com/topikmock/topik/Navigation.kt`
- 画面: `app/src/main/kotlin/com/topikmock/topik/ui/`
- テーマ: `ui/theme/AppColors.kt` / `ui/theme/Theme.kt` / `ui/theme/Type.kt`

---

## 1. 画面一覧

| # | 画面 | 実装ファイル | 主な役割 |
|---|---|---|---|
| 01 | Home | `ui/home/HomeScreen.kt` | 模試開始、パート別演習、中断再開、直近スコア、非公式アプリの明記 |
| 02 | Settings | `ui/settings/SettingsScreen.kt` | 試験情報（表示のみ）、プロバイダ選択、API キー、接続テスト、モデル（会話音声／短文音声）、目標スコア、キャッシュ |
| 03 | Generation | `ui/exam/GenerationAndBridgeScreens.kt` | Unit 生成の進捗表示と「スタート」待ち |
| 04 | Unit Bridge | `ui/exam/GenerationAndBridgeScreens.kt` | Unit 1 完了と Unit 2 準備待ち |
| 05 | Listening Exam | `ui/exam/ListeningExamScreen.kt` | 音声同期の듣기受験画面 |
| 06 | Reading Exam | `ui/exam/ReadingExamScreen.kt` | タイマー付き읽기、消し込み、フラグ、問題グリッド |
| 07 | Writing Exam | `ui/exam/WritingExamScreen.kt` | TOPIK II 쓰기 51〜54番のエディタ・文字数カウント・提出 |
| 08 | Exam Result | `ui/exam/ExamResultScreen.kt` | 総合・セクション別スコア、級判定、쓰기 AI 講評、パート別正答率 |
| 09 | Review Detail | `ui/exam/ReviewDetailScreen.kt` | 解説・和訳・根拠文・音声リピート・再生成、쓰기 の再採点 |
| 10 | History | `ui/history/HistoryScreen.kt` | スコア推移、弱点パート分析、級判定の履歴 |

---

## 2. 主要画面の仕様

### 2.1 Home
- ヒーローカード: 試験種別（TOPIK I / II）・問題数・時間・満点を表示し、開始ボタンから `StartModePickerSheet`（新規生成 or 既存問題から）を開く。
- パート別演習は `TopikBlueprint` から動的生成（TOPIK I / II で自動的に出し分け。쓰기 は TOPIK II のみ）。
- 中断中セッションがあれば再開バナー、直近の推定スコアと級判定をカード表示。
- 画面下部に非公式アプリである旨を常時表示。

### 2.2 Listening Exam
- 上部: Unit 進捗・現在パート（`듣기 · 会話文` など）・問題番号。
- 短文（`LISTENING_SHORT`）は放送内容と一致する文を選ぶ形式。会話・談話・複合は設問文＋選択肢を表示。
- 図表（`GraphicTableCard`）は音声再生中も参照可能。
- 音声は自動進行。再生インジケータのみ表示し、シーク不可（中断レジュームを除く）。

### 2.3 Reading Exam
- 上部に残り時間（`21:42` 形式の等幅数字）と Unit 表示。
- 空欄補充は1文＋空欄＋4択を1画面で表示。資料問題は本文／案内文／図表を並べて表示。
- 選択肢の消し込み・フラグ・問題グリッドからのジャンプに対応。
- 提出で Unit 2 へ。TOPIK II は 듣기 完了後に 쓰기 を挟んでから 읽기 へ進む。

### 2.4 Writing Exam（TOPIK II のみ）
- 51・52番は短文完成（各10点）、53番は説明文（200〜300字・30点）、54番は論述文（600〜700字・50点）。
- 制限時間は 50 分。文字数カウントと進捗表示、提出後に AI 採点 → 읽기 へ自動遷移。

### 2.5 Exam Result
- 総合スコア / 満点（TOPIK I: 200、TOPIK II: 300）と級判定（未達は「급수 미달」）。
- 듣기／읽기／（TOPIK II のみ）쓰기 のセクションカード。
- 파트別正答率と、쓰기 の設問別配点（`51番: 8 / 10` 形式）。

### 2.6 Review
- 誤答／フラグ／セクション別フィルタで問題を切り替え。
- 解説・和訳・根拠文の引用、音声のリピートと速度変更（0.75x〜1.5x）。
- 쓰기 は講評・添削例・模範解答を表示し、再採点できる。

### 2.7 History
- 推定スコアの推移グラフ（0〜満点軸）と、パート別正答率のランキング。
- 最弱パートからそのまま集中演習を開始できる。

---

## 3. デザイントークン

- ベース: `AppColors`（Primary / Teal / Violet / Amber / Rose と各 Bg・Border）
- セクション色: 듣기 = Teal、읽기 = Primary、쓰기 = Violet
- 数値表示は `TabularNumberStyle`（等幅）で桁揃え
- 角丸: カード 16dp、ボタン 14dp、ピルは全周
- ダークテーマは未対応（ライト固定）。将来的に `Theme.kt` の ColorScheme を差し替えるだけで対応可能。
