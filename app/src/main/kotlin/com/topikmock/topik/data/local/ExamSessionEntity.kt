package com.topikmock.topik.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

/** Room entity storing full exam session state JSON alongside indexed query columns. */
@Entity(tableName = "exam_sessions")
data class ExamSessionEntity(
    @PrimaryKey val sessionId: String,
    val title: String,
    val mode: String,
    val stage: String,
    val createdAtEpochMs: Long,
    val updatedAtEpochMs: Long,
    val totalScore: Int?,
    val listeningScore: Int?,
    val readingScore: Int?,
    val correctCount: Int?,
    val totalQuestions: Int?,
    val payloadJson: String
)
