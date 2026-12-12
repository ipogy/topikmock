package com.topikmock.topik.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

/** DAO for persisting, resuming, and querying TOPIK exam sessions. */
@Dao
interface ExamSessionDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: ExamSessionEntity)

    @Query("SELECT * FROM exam_sessions WHERE sessionId = :sessionId LIMIT 1")
    suspend fun getById(sessionId: String): ExamSessionEntity?

    @Query("SELECT * FROM exam_sessions WHERE sessionId = :sessionId LIMIT 1")
    fun observeById(sessionId: String): Flow<ExamSessionEntity?>

    @Query("SELECT * FROM exam_sessions WHERE stage != 'COMPLETED' ORDER BY updatedAtEpochMs DESC LIMIT 1")
    fun observeLatestInProgress(): Flow<ExamSessionEntity?>

    @Query("SELECT * FROM exam_sessions WHERE stage = 'COMPLETED' ORDER BY updatedAtEpochMs DESC")
    fun observeCompletedSessions(): Flow<List<ExamSessionEntity>>

    @Query("SELECT * FROM exam_sessions ORDER BY updatedAtEpochMs DESC")
    fun observeAllSessions(): Flow<List<ExamSessionEntity>>

    @Query("SELECT * FROM exam_sessions ORDER BY updatedAtEpochMs DESC")
    suspend fun getAllSessions(): List<ExamSessionEntity>

    @Query("SELECT * FROM exam_sessions ORDER BY updatedAtEpochMs DESC LIMIT :limit")
    suspend fun getRecentSessions(limit: Int): List<ExamSessionEntity>

    @Query("DELETE FROM exam_sessions WHERE sessionId = :sessionId")
    suspend fun deleteById(sessionId: String)
}
