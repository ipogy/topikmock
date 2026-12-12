package com.topikmock.topik.data.local

import com.topikmock.topik.domain.model.ExamSessionState
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.Json

/** Repository handling Room persistence and serialization of [ExamSessionState]. */
class ExamRepository(private val dao: ExamSessionDao, private val json: Json = defaultJson) {
    fun observeLatestInProgress(): Flow<ExamSessionState?> =
        dao.observeLatestInProgress().map { entity -> entity?.let(::decodeSession) }

    fun observeCompletedSessions(): Flow<List<ExamSessionState>> =
        dao.observeCompletedSessions().map { list -> list.mapNotNull(::decodeSession) }

    fun observeAllSessions(): Flow<List<ExamSessionState>> =
        dao.observeAllSessions().map { list -> list.mapNotNull(::decodeSession) }

    fun observeSession(sessionId: String): Flow<ExamSessionState?> =
        dao.observeById(sessionId).map { entity -> entity?.let(::decodeSession) }

    suspend fun getAllSessions(): List<ExamSessionState> = dao.getAllSessions().mapNotNull(::decodeSession)

    suspend fun getSession(sessionId: String): ExamSessionState? = dao.getById(sessionId)?.let(::decodeSession)

    suspend fun saveSession(session: ExamSessionState) {
        val summary = session.summary
        val entity = ExamSessionEntity(
            sessionId = session.sessionId,
            title = session.title,
            mode = session.mode.name,
            stage = session.stage.name,
            createdAtEpochMs = session.createdAtEpochMs,
            updatedAtEpochMs = session.updatedAtEpochMs,
            totalScore = summary?.totalScore,
            listeningScore = summary?.listeningScore,
            readingScore = summary?.readingScore,
            correctCount = summary?.totalCorrect,
            totalQuestions = summary?.totalQuestions,
            payloadJson = json.encodeToString(ExamSessionState.serializer(), session)
        )
        dao.upsert(entity)
    }

    suspend fun getRecentTopics(limitSessions: Int = 6): List<String> = dao.getRecentSessions(limitSessions)
        .mapNotNull(::decodeSession)
        .flatMap { session ->
            session.allQuestions().map { q ->
                val stem = q.prompt.replace('\n', ' ').trim().take(MAX_PROMPT_SNIPPET)
                if (stem.isNotBlank()) "${q.topic}: $stem" else q.topic
            }
        }
        .filter { it.isNotBlank() }
        .distinct()
        .take(MAX_AVOID_TOPICS)

    suspend fun deleteSession(sessionId: String) {
        dao.deleteById(sessionId)
    }

    private fun decodeSession(entity: ExamSessionEntity): ExamSessionState? = try {
        json.decodeFromString(ExamSessionState.serializer(), entity.payloadJson)
    } catch (_: IllegalArgumentException) {
        null
    }

    companion object {
        private const val MAX_AVOID_TOPICS = 36
        private const val MAX_PROMPT_SNIPPET = 48

        val defaultJson = Json {
            ignoreUnknownKeys = true
            encodeDefaults = true
        }
    }
}
