package com.topikmock.topik.data.remote.gemini

/**
 * Gemini Structured Outputs 用の JSON Schema。
 * DTO のフィールド名と完全に一致させる。
 */
object GeminiJsonSchemas {
    private const val STANDARD_CHOICES = 4

    private fun vocabularySchema(min: Int, max: Int): String = """
        {
          "type": "array",
          "minItems": $min,
          "maxItems": $max,
          "items": {
            "type": "object",
            "additionalProperties": false,
            "required": ["word", "romanization", "meaningJa"],
            "properties": {
              "word": { "type": "string" },
              "romanization": { "type": "string" },
              "meaningJa": { "type": "string" }
            }
          }
        }
    """.trimIndent()

    private fun graphicSchema(): String = """
        {
          "type": ["object", "null"],
          "additionalProperties": false,
          "required": ["graphicType", "title", "subtitle", "headers", "rows", "footnote"],
          "properties": {
            "graphicType": { "type": "string", "enum": ["TABLE", "SCHEDULE", "PRICE_LIST", "NOTICE_BOARD"] },
            "title": { "type": "string" },
            "subtitle": { "type": "string" },
            "headers": { "type": "array", "items": { "type": "string" } },
            "rows": { "type": "array", "items": { "type": "array", "items": { "type": "string" } } },
            "footnote": { "type": "string" }
          }
        }
    """.trimIndent()

    private fun audioSetQuestionSchema(optionCount: Int): String = """
        {
          "type": "object",
          "additionalProperties": false,
          "required": ["questionCategory", "question", "questionRomanization", "questionJa", "options", "correctIndex", "evidenceQuote", "explanationJa"],
          "properties": {
            "questionCategory": {
              "type": "string",
              "enum": ["MAIN_TOPIC", "DETAIL", "REASON", "EXAMPLE_PURPOSE", "ATTITUDE", "INFERENCE", "INTENTION", "NEXT_ACTION", "GRAPHIC_SYNTHESIS"]
            },
            "question": { "type": "string" },
            "questionRomanization": { "type": "string" },
            "questionJa": { "type": "string" },
            "options": {
              "type": "array",
              "minItems": $optionCount,
              "maxItems": $optionCount,
              "items": {
                "type": "object",
                "additionalProperties": false,
                "required": ["label", "text", "romanization", "translationJa"],
                "properties": {
                  "label": { "type": "string" },
                  "text": { "type": "string" },
                  "romanization": { "type": "string" },
                  "translationJa": { "type": "string" }
                }
              }
            },
            "correctIndex": { "type": "integer", "minimum": 0, "maximum": ${optionCount - 1} },
            "evidenceQuote": { "type": "string" },
            "explanationJa": { "type": "string" }
          }
        }
    """.trimIndent()

    private fun questionsArray(itemsSchema: String, count: Int): String = """
        {
          "type": "array",
          "minItems": $count,
          "maxItems": $count,
          "items": $itemsSchema
        }
    """.trimIndent()

    fun dialogueBatchSchema(expectedCount: Int, optionCount: Int = 4): String = """
        {
          "type": "object",
          "additionalProperties": false,
          "required": ["questions"],
          "properties": {
            "questions": ${questionsArray(dialogueQuestionSchema(optionCount), expectedCount)}
          }
        }
    """.trimIndent()

    private fun dialogueQuestionSchema(optionCount: Int): String = """
        {
          "type": "object",
          "additionalProperties": false,
          "required": ["scenario", "turns", "options", "correctIndex", "explanationJa"],
          "properties": {
            "scenario": { "type": "string" },
            "turns": {
              "type": "array",
              "minItems": 2,
              "maxItems": 6,
              "items": {
                "type": "object",
                "additionalProperties": false,
                "required": ["speaker", "text", "romanization", "translationJa"],
                "properties": {
                  "speaker": { "type": "string", "enum": ["남자", "여자"] },
                  "text": { "type": "string" },
                  "romanization": { "type": "string" },
                  "translationJa": { "type": "string" }
                }
              }
            },
            "options": {
              "type": "array",
              "minItems": $optionCount,
              "maxItems": $optionCount,
              "items": {
                "type": "object",
                "additionalProperties": false,
                "required": ["label", "text", "romanization", "translationJa", "distractorTrapType"],
                "properties": {
                  "label": { "type": "string" },
                  "text": { "type": "string" },
                  "romanization": { "type": "string" },
                  "translationJa": { "type": "string" },
                  "distractorTrapType": { "type": "string" }
                }
              }
            },
            "correctIndex": { "type": "integer", "minimum": 0, "maximum": ${optionCount - 1} },
            "explanationJa": { "type": "string" }
          }
        }
    """.trimIndent()

    fun conversationSetSchema(questionCount: Int): String = """
        {
          "type": "object",
          "additionalProperties": false,
          "required": ["topic", "speakers", "turns", "hasGraphic", "graphic", "questions", "vocabulary"],
          "properties": {
            "topic": { "type": "string" },
            "speakers": {
              "type": "array",
              "minItems": 2,
              "maxItems": 2,
              "items": {
                "type": "object",
                "additionalProperties": false,
                "required": ["speakerId", "roleName", "gender", "voice"],
                "properties": {
                  "speakerId": { "type": "string", "enum": ["SPEAKER_A", "SPEAKER_B"] },
                  "roleName": { "type": "string" },
                  "gender": { "type": "string", "enum": ["FEMALE", "MALE"] },
                  "voice": { "type": "string", "enum": ["F1", "F2", "M1", "M2"] }
                }
              }
            },
            "turns": {
              "type": "array",
              "minItems": 4,
              "maxItems": 12,
              "items": {
                "type": "object",
                "additionalProperties": false,
                "required": ["speakerId", "text", "romanization", "ttsStyleHint", "translationJa"],
                "properties": {
                  "speakerId": { "type": "string", "enum": ["SPEAKER_A", "SPEAKER_B"] },
                  "text": { "type": "string" },
                  "romanization": { "type": "string" },
                  "ttsStyleHint": { "type": "string" },
                  "translationJa": { "type": "string" }
                }
              }
            },
            "hasGraphic": { "type": "boolean" },
            "graphic": ${graphicSchema()},
            "questions": ${questionsArray(audioSetQuestionSchema(optionCount = 4), questionCount)},
            "vocabulary": ${vocabularySchema(min = 3, max = 6)}
          }
        }
    """.trimIndent()

    fun monologueSetSchema(questionCount: Int): String = """
        {
          "type": "object",
          "additionalProperties": false,
          "required": ["topic", "speaker", "segments", "hasGraphic", "graphic", "questions", "vocabulary"],
          "properties": {
            "topic": { "type": "string" },
            "speaker": {
              "type": "object",
              "additionalProperties": false,
              "required": ["roleName", "gender", "voice", "speechCategory"],
              "properties": {
                "roleName": { "type": "string" },
                "gender": { "type": "string", "enum": ["FEMALE", "MALE"] },
                "voice": { "type": "string", "enum": ["F1", "F2", "M1", "M2"] },
                "speechCategory": { "type": "string", "enum": ["ANNOUNCEMENT", "LECTURE", "BROADCAST", "INTERVIEW", "EXPERIENCE", "TALK"] }
              }
            },
            "segments": {
              "type": "array",
              "minItems": 3,
              "maxItems": 7,
              "items": {
                "type": "object",
                "additionalProperties": false,
                "required": ["text", "romanization", "ttsStyleHint", "translationJa"],
                "properties": {
                  "text": { "type": "string" },
                  "romanization": { "type": "string" },
                  "ttsStyleHint": { "type": "string" },
                  "translationJa": { "type": "string" }
                }
              }
            },
            "hasGraphic": { "type": "boolean" },
            "graphic": ${graphicSchema()},
            "questions": ${questionsArray(audioSetQuestionSchema(STANDARD_CHOICES), questionCount)},
            "vocabulary": ${vocabularySchema(min = 3, max = 6)}
          }
        }
    """.trimIndent()

    fun readingFillBatchSchema(expectedCount: Int): String = """
        {
          "type": "object",
          "additionalProperties": false,
          "required": ["questions"],
          "properties": {
            "questions": ${questionsArray(readingFillQuestionSchema(), expectedCount)}
          }
        }
    """.trimIndent()

    private fun readingFillQuestionSchema(): String = """
        {
          "type": "object",
          "additionalProperties": false,
          "required": ["grammarCategory", "sentenceWithBlank", "translationJa", "options", "correctIndex", "explanationJa", "distractorNotesJa"],
          "properties": {
            "grammarCategory": {
              "type": "string",
              "enum": ["조사", "어미", "연결어", "높임법", "시제", "부사", "유의어", "반의어", "속담", "관용구", "단위명사", "피동·사동"]
            },
            "sentenceWithBlank": { "type": "string" },
            "translationJa": { "type": "string" },
            "options": {
              "type": "array",
              "minItems": 4,
              "maxItems": 4,
              "items": {
                "type": "object",
                "additionalProperties": false,
                "required": ["label", "text", "romanization", "partOfSpeech"],
                "properties": {
                  "label": { "type": "string" },
                  "text": { "type": "string" },
                  "romanization": { "type": "string" },
                  "partOfSpeech": { "type": "string" }
                }
              }
            },
            "correctIndex": { "type": "integer", "minimum": 0, "maximum": 3 },
            "explanationJa": { "type": "string" },
            "distractorNotesJa": { "type": "string" }
          }
        }
    """.trimIndent()

    fun readingPassageSchema(passageCount: Int, questionCount: Int): String = """
        {
          "type": "object",
          "additionalProperties": false,
          "required": ["passageSetType", "documents", "questions", "vocabulary"],
          "properties": {
            "passageSetType": { "type": "string", "enum": ["SINGLE", "DOUBLE", "TRIPLE"] },
            "documents": {
              "type": "array",
              "minItems": $passageCount,
              "maxItems": $passageCount,
              "items": ${passageDocumentSchema()}
            },
            "questions": ${questionsArray(passageQuestionSchema(passageCount), questionCount)},
            "vocabulary": ${vocabularySchema(min = 3, max = 6)}
          }
        }
    """.trimIndent()

    private fun passageDocumentSchema(): String = """
        {
          "type": "object",
          "additionalProperties": false,
          "required": ["docLabel", "docType", "titleOrSubject", "metadataPairs", "bodyText", "tableData", "translationJa"],
          "properties": {
            "docLabel": { "type": "string" },
            "docType": { "type": "string", "enum": ["EMAIL", "CHAT_THREAD", "ARTICLE", "NOTICE", "WEBPAGE", "SCHEDULE_OR_TABLE", "ADVERTISEMENT", "MESSAGE"] },
            "titleOrSubject": { "type": "string" },
            "metadataPairs": {
              "type": "array",
              "items": {
                "type": "object",
                "additionalProperties": false,
                "required": ["key", "value"],
                "properties": { "key": { "type": "string" }, "value": { "type": "string" } }
              }
            },
            "bodyText": { "type": "string" },
            "tableData": {
              "type": ["object", "null"],
              "additionalProperties": false,
              "required": ["headers", "rows"],
              "properties": {
                "headers": { "type": "array", "items": { "type": "string" } },
                "rows": { "type": "array", "items": { "type": "array", "items": { "type": "string" } } }
              }
            },
            "translationJa": { "type": "string" }
          }
        }
    """.trimIndent()

    private fun passageQuestionSchema(passageCount: Int): String = """
        {
          "type": "object",
          "additionalProperties": false,
          "required": ["questionType", "question", "questionRomanization", "questionJa", "options", "correctIndex", "evidenceDocIndex", "evidenceQuote", "explanationJa"],
          "properties": {
            "questionType": { "type": "string", "enum": ["DETAIL", "NOT_TRUE", "INFERENCE", "PURPOSE", "SYNONYM_IN_CONTEXT", "SENTENCE_INSERTION", "CROSS_DOCUMENT", "ORDERING"] },
            "question": { "type": "string" },
            "questionRomanization": { "type": "string" },
            "questionJa": { "type": "string" },
            "options": {
              "type": "array",
              "minItems": 4,
              "maxItems": 4,
              "items": {
                "type": "object",
                "additionalProperties": false,
                "required": ["label", "text", "romanization", "translationJa"],
                "properties": {
                  "label": { "type": "string" },
                  "text": { "type": "string" },
                  "romanization": { "type": "string" },
                  "translationJa": { "type": "string" }
                }
              }
            },
            "correctIndex": { "type": "integer", "minimum": 0, "maximum": 3 },
            "evidenceDocIndex": { "type": "integer", "minimum": 0, "maximum": ${passageCount - 1} },
            "evidenceQuote": { "type": "string" },
            "explanationJa": { "type": "string" }
          }
        }
    """.trimIndent()

    val solverCheckSchema: String = """
        {
          "type": "object",
          "additionalProperties": false,
          "required": ["selectedIndex", "isUnambiguous", "reason"],
          "properties": {
            "selectedIndex": { "type": "integer", "minimum": 0, "maximum": 3 },
            "isUnambiguous": { "type": "boolean" },
            "reason": { "type": "string" }
          }
        }
    """.trimIndent()

    val writingTaskSetSchema: String = """
        {
          "type": "object",
          "additionalProperties": false,
          "required": ["tasks"],
          "properties": {
            "tasks": {
              "type": "array",
              "minItems": 4,
              "maxItems": 4,
              "items": {
                "type": "object",
                "additionalProperties": false,
                "required": ["type", "promptKo", "promptJa", "requirements", "minChars", "maxChars", "maxScore", "keyPoints", "referenceAnswer", "sourceText"],
                "properties": {
                  "type": { "type": "string", "enum": ["SHORT_51", "SHORT_52", "EXPLANATORY_53", "ARGUMENTATIVE_54"] },
                  "promptKo": { "type": "string" },
                  "promptJa": { "type": "string" },
                  "requirements": {
                    "type": "array",
                    "minItems": 1,
                    "maxItems": 5,
                    "items": { "type": "string" }
                  },
                  "minChars": { "type": "integer", "minimum": 5, "maximum": 700 },
                  "maxChars": { "type": "integer", "minimum": 20, "maximum": 800 },
                  "maxScore": { "type": "integer", "enum": [10, 30, 50] },
                  "keyPoints": {
                    "type": "array",
                    "minItems": 2,
                    "maxItems": 5,
                    "items": { "type": "string" }
                  },
                  "referenceAnswer": { "type": "string" },
                  "sourceText": { "type": "string" }
                }
              }
            }
          }
        }
    """.trimIndent()

    val writingGradeSchema: String = """
        {
          "type": "object",
          "additionalProperties": false,
          "required": ["score", "feedbackJa", "strengthsJa", "improvementsJa", "correctedText", "modelAnswer"],
          "properties": {
            "score": { "type": "integer", "minimum": 0, "maximum": 100 },
            "feedbackJa": { "type": "string" },
            "strengthsJa": {
              "type": "array",
              "minItems": 1,
              "maxItems": 3,
              "items": { "type": "string" }
            },
            "improvementsJa": {
              "type": "array",
              "minItems": 1,
              "maxItems": 4,
              "items": { "type": "string" }
            },
            "correctedText": { "type": "string" },
            "modelAnswer": { "type": "string" }
          }
        }
    """.trimIndent()
}
