# TOPIK パート別 JSON スキーマ＆プロンプト設計

AI 生成（Gemini Structured Outputs / OpenRouter）で TOPIK 形式の 듣기・읽기・쓰기 問題を作るための
**レスポンス JSON スキーマ・プロンプト方針・アプリ側バリデーション** をまとめる。

- 実装: `app/src/main/kotlin/com/topikmock/topik/data/remote/`
  - `gemini/GeminiJsonSchemas.kt` — パート別 `responseJsonSchema`
  - `gemini/GeminiPromptFactory.kt` — パート別プロンプト
  - `gemini/GeminiQuestionMapper.kt` — DTO → `ExamQuestion` 変換と選択肢シャッフル
  - `gemini/GeminiPartQuestionGenerator.kt` / `ModularExamGateway.kt` — 生成〜検証〜リトライのオーケストレーション
  - `openrouter/OpenRouterTtsVoiceCatalog.kt` / `OpenRouterAudioSynthesizer.kt` — 音声合成
- 検証: `app/src/main/kotlin/com/topikmock/topik/domain/engine/QuestionValidator.kt`
- 型: `app/src/main/kotlin/com/topikmock/topik/domain/model/ExamModels.kt`

---

## 1. スキーマ設計の原則

1. **パートごとに独立したフラットなスキーマ**を使う（全パート共通の巨大な `anyOf` は Gemini のスキーマ上限に触れるため禁止）。
2. **配列長は `minItems` / `maxItems` で固定**し、生成数とアプリ側の期待値を一致させる。
3. **`additionalProperties: false`** を全オブジェクトに指定。
4. **選択肢の並びは AI に決めさせない**。`correctIndex` を受け取り、アプリ側でシャッフルする（`randomizeOptionOrder`）。
5. **和訳（`promptJa` / `translationJa`）と解説（`explanationJa`）は必須**。復習画面で必ず表示できる状態にする。
6. 読み（`romanization`）は任意フィールド。空文字を許容する。

---

## 2. 共通生成パラメータ

| パラメータ | 内容 |
|---|---|
| `type` | `TopikExamType`（TOPIK I / II）。設問タイプ・難易度の出し分けに使う |
| `level` | `TopikLevel`（1〜6급）。語彙・文法の難度基準 |
| `domain` / `domains` | 場面（会議・交通・買い物・職場・大学など）。`TopicDiversityEngine` が重複を避けて選択 |
| `avoidTopics` | 直近の出題履歴から作る禁止話題リスト |
| `[Variation #seed]` | 同一条件でも文面が固定化しないよう、生成ごとに付与 |
| `voices` | `KoreanVoice`（`FEMALE_WARM` など）。音声台本の話者割当に使う |

### API リクエスト共通設定
- `responseMimeType = "application/json"`、`responseJsonSchema = <パート別スキーマ>`
- 思考レベルは既定でオフ（OpenRouter の DeepSeek 系は `effort = "none"`、Gemini 系は `minimal` / `low` にフォールバック）
- 出力は**自然で規範的な現代韓国語（ハングル）**。日本語訳・解説は日本人学習者向け

---

## 3. パート別スキーマと生成方針

韓国語が入るすべてのフィールドは **ハングルのみ**（数字・句読点・必要な固有名詞のラテン文字は可）とし、
ローマ字表記は `romanization` フィールドにだけ入れる。IPA（発音記号）やローマ字のみの本文は
`KoreanScriptGuard` が検出して再生成させる。システムプロンプトと聴解プロンプトは韓国語で記述し、
話者ラベル（`남자:` 等）を本文に含めないことを明示している。

| パート | DTO / スキーマ | 生成単位 | ポイント |
|---|---|---|---|
| `LISTENING_SHORT` | `DialogueBatchResponseDto` | まとめて `count` 問 | 台本は `turns[{speaker,text}]`（`남자`/`여자`）。話者名は発話 text に含めず、TTS は text のみ読み上げる |
| `LISTENING_CONVERSATION` | `ConversationSetResponseDto` | 1音声（複数設問） | 話者・声色・台本（`turns`）＋設問群 |
| `LISTENING_MONOLOGUE` / `LISTENING_SET` | `MonologueSetResponseDto` | 1音声（複数設問） | 談話・説明文。`graphic` を任意で持つ |
| `READING_FILL` | `ReadingFillBatchResponseDto` | まとめて `count` 問 | 1文の空欄（`____`）に語彙・文法を補う |
| `READING_SHORT` / `NOTICE` / `MAIN_IDEA` / `PASSAGE` / `LONG` | `ReadingPassageSetResponseDto` | 資料1〜3点＋設問群 | `documents` と `evidenceDocIndex` で根拠資料を特定 |
| `READING_ORDER` | `ReadingOrderSetResponseDto` | 1組 | (ア)〜(라) の並べ替え |
| `WRITING_51`〜`54` | `WritingTaskSetResponseDto` | 4問一括 | 配点 10/10/30/50、字数指定、模範解答・要点 |

### 設問設計の共通ルール

| 原則 | 内容 |
|---|---|
| 正解の作り方 | 原文の**言い換え・要約**。整句コピー禁止。原文だけから一意に支持できること |
| 誤答の作り方 | 1か所だけ変える（主体・数量・時間・範囲・因果・肯定否定・未提及の比較） |
| 絶対語の禁止 | 原文にない「반드시」「항상」「전혀」を正解に使わない |
| 設問順 | 音声・本文の流れと設問順を一致させる |
| 難易度 | TOPIK I は初級（1,500〜2,000語）、TOPIK II は中上級（3,000〜6,000語） |
| 採点可能性 | 解説で「原文のどの文が根拠か」「どの誤答がなぜ違うか」を言語化 |
| 多様性 | `[Variation #seed]` と `avoidTopics` で重複を防ぐ |
| 陳詞の排除 | 教科書的な人物名・展開を禁止し、具体的で現代的な場面を要求 |

---

## 4. アプリ側バリデーション（`QuestionValidator`）

- 選択肢数が 4 であること（`STANDARD_CHOICES`）
- `correctIndex` が選択肢範囲内であること
- 選択肢テキストに重複がないこと
- 短文聴解は `turns` が 2 つ以上あり、`남자` と `여자` の両方を含むこと
- `turns[].text` に `남자:` などの話者ラベルを入れないこと（そのまま音声合成されるため）
- 空欄補充は `____` を含み、正解が空欄位置に入ること
- 資料問題は `evidenceDocIndex` が `documents` の範囲内であること
- 書き取りセットは 4 問・配点 10/10/30/50・本文が空でないこと

検証に失敗した場合は同一条件で最大 `MAX_VALIDATION_RETRIES` 回まで再生成し、
それでも失敗した場合はエラーを UI に返してセッションを安全に中断する。

---

## 5. 音声合成

- **Qwen Audio 3.1 TTS Flash（既定）**: 韓国語に対応する音声は次の2つ。性別ごとに固定して使う。
  - 女性: `longanhuan_v3.1`（多言語・韓国語対応）
  - 男性: `qwen-audio-3.1-tts-flash-haneul_ko`（韓国語専用の男性音声）
  - 他の Qwen 音声（`longanlingxin` / `longanfengyue` / `xunanchuan` など）は韓国語非対応のため使わない。
- **듣기 短文**: `ttsConversationModel` で話者ごとに声を切り替えて合成（`남자`/`여자` の2声、ラベルは読まない）。
- **会話・談話・複合**: `ttsConversationModel` でまとめて1音声（モデルが分割合成の場合のみ `segmentAudioPaths`）。
- 音声はセッション単位のディレクトリへ WAV/MP3 としてキャッシュし、グループ単位で重複生成を防ぐ。
- 無音パート（`getOrCreateSilenceWav`）を挟み、TOPIK の「問題→間隔→次の問題」に近いテンポを作る。
