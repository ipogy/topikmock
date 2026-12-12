package com.topikmock.topik.ui.exam

import com.topikmock.topik.audio.ListeningAudioController
import com.topikmock.topik.audio.PlaybackClipItem
import com.topikmock.topik.data.local.AudioCacheManager
import com.topikmock.topik.domain.engine.ExistingQuestionBankEngine
import com.topikmock.topik.domain.gateway.ExamGenerationGateway
import com.topikmock.topik.domain.model.ExamQuestion
import com.topikmock.topik.domain.model.ExamSessionState
import com.topikmock.topik.domain.model.QuestionAudioSpec
import com.topikmock.topik.domain.model.TopikPart

/** Coordinates TTS audio prefetching, Media3 playback sequence construction, and group advancement. */
internal class ExamListeningCoordinator(
    private val gateway: ExamGenerationGateway,
    private val cacheManager: AudioCacheManager,
    private val audioController: ListeningAudioController
) {
    suspend fun prefetchRemainingAudio(
        isUnit2: Boolean,
        getSession: () -> ExamSessionState?,
        onQuestionVoiced: suspend (Int, ExamQuestion, Boolean) -> Unit
    ) {
        val initial = getSession() ?: return
        val initialList = unitQuestionsFor(initial, isUnit2)
        val missingIndices = initialList.indices.filter { idx ->
            !ExistingQuestionBankEngine.hasAudioFilesOnDisk(initialList[idx])
        }
        for (idx in missingIndices) {
            val latest = getSession() ?: return
            val question = unitQuestionsFor(latest, isUnit2).getOrNull(idx)
            if (question != null && !ExistingQuestionBankEngine.hasAudioFilesOnDisk(question)) {
                val voiced = runCatching {
                    gateway.synthesizeListeningAudioForQuestion(latest.sessionId, question)
                }.getOrNull()
                if (voiced != null) {
                    onQuestionVoiced(idx, voiced, isUnit2)
                }
            }
        }
    }

    suspend fun playGroupForCurrentIndex(
        session: ExamSessionState,
        onQuestionUpdated: suspend (ExamQuestion) -> Unit,
        onPlaybackFinished: () -> Unit
    ) {
        val unitQuestions = session.currentUnitQuestions()
        val idx = session.currentListeningIndexInUnit
        val currentQ = unitQuestions.getOrNull(idx) ?: return

        val targetQ = if (!ExistingQuestionBankEngine.hasAudioFilesOnDisk(currentQ)) {
            val synthesized = runCatching {
                gateway.synthesizeListeningAudioForQuestion(session.sessionId, currentQ)
            }.getOrElse { currentQ }
            onQuestionUpdated(synthesized)
            synthesized
        } else {
            currentQ
        }

        val clips = buildClipsForQuestionGroup(targetQ, unitQuestions, idx)
        if (clips.isNotEmpty()) {
            audioController.playSequence(clips, onPlaybackFinished)
        }
    }

    fun nextListeningIndexAfter(unitQuestions: List<ExamQuestion>, currentIdx: Int): Int {
        val currentQ = unitQuestions.getOrNull(currentIdx) ?: return currentIdx + 1
        return if (currentQ.part.isListeningSet) {
            val groupLen = unitQuestions.drop(currentIdx).takeWhile { it.setGroupId == currentQ.setGroupId }.size
            currentIdx + groupLen.coerceAtLeast(1)
        } else {
            currentIdx + 1
        }
    }

    private suspend fun buildClipsForQuestionGroup(
        currentQ: ExamQuestion,
        unitQuestions: List<ExamQuestion>,
        idx: Int
    ): List<PlaybackClipItem> {
        val spec = currentQ.audioSpec ?: return emptyList()
        val clips = mutableListOf<PlaybackClipItem>()
        if (spec.preReadSeconds > 0) {
            clips += PlaybackClipItem(
                filePath = cacheManager.getOrCreateSilenceWav(spec.preReadSeconds),
                label = "先読み時間 (${spec.preReadSeconds}秒)"
            )
        }
        when (currentQ.part) {
            TopikPart.LISTENING_SHORT -> appendDialogueClips(clips, spec)
            TopikPart.LISTENING_CONVERSATION, TopikPart.LISTENING_MONOLOGUE, TopikPart.LISTENING_SET ->
                appendTalkOrConversationClips(
                    clips = clips,
                    currentQ = currentQ,
                    unitQuestions = unitQuestions,
                    idx = idx,
                    spec = spec
                )
            else -> Unit
        }
        if (currentQ.part == TopikPart.LISTENING_SHORT) {
            clips += PlaybackClipItem(
                filePath = cacheManager.getOrCreateSilenceWav(spec.postAnswerPauseSeconds),
                label = "解答時間 (${spec.postAnswerPauseSeconds}秒)"
            )
        }
        return clips
    }

    private suspend fun appendDialogueClips(clips: MutableList<PlaybackClipItem>, spec: QuestionAudioSpec) {
        val gap = cacheManager.getOrCreateSilenceWav(1)
        if (spec.segmentAudioPaths.isNotEmpty()) {
            spec.segmentAudioPaths.forEach { segPath ->
                clips += PlaybackClipItem(segPath, "問題音声")
            }
        } else {
            spec.mainAudioPath?.let { clips += PlaybackClipItem(it, "問題音声") }
        }
        if (spec.optionAudioPaths.isNotEmpty()) {
            clips += PlaybackClipItem(gap, "選択肢")
        }
        spec.optionAudioPaths.forEachIndexed { optIdx, path ->
            clips += PlaybackClipItem(path, "選択肢 (${'A' + optIdx})", optIdx)
            clips += PlaybackClipItem(gap, "選択肢 (${'A' + optIdx})")
        }
    }

    private suspend fun appendTalkOrConversationClips(
        clips: MutableList<PlaybackClipItem>,
        currentQ: ExamQuestion,
        unitQuestions: List<ExamQuestion>,
        idx: Int,
        spec: QuestionAudioSpec
    ) {
        if (spec.segmentAudioPaths.isNotEmpty()) {
            spec.segmentAudioPaths.forEach { segPath ->
                clips += PlaybackClipItem(segPath, currentQ.part.labelJa)
            }
        } else {
            spec.mainAudioPath?.let { clips += PlaybackClipItem(it, currentQ.part.labelJa) }
        }
        val groupQuestions = unitQuestions.drop(idx).takeWhile { it.setGroupId == currentQ.setGroupId }
        val pausePath = cacheManager.getOrCreateSilenceWav(spec.postAnswerPauseSeconds)
        groupQuestions.forEach { gq ->
            gq.audioSpec?.questionPromptAudioPath?.let { qPath ->
                clips += PlaybackClipItem(qPath, "Q${gq.globalNumber} 設問")
            }
            clips += PlaybackClipItem(pausePath, "Q${gq.globalNumber} 解答時間")
        }
    }

    companion object {
        fun unitQuestionsFor(session: ExamSessionState, isUnit2: Boolean): List<ExamQuestion> =
            if (isUnit2) session.listeningUnit2 else session.listeningUnit1

        suspend fun buildReviewClips(question: ExamQuestion, cacheManager: AudioCacheManager): List<PlaybackClipItem> {
            val spec = question.audioSpec ?: return emptyList()
            val gap = cacheManager.getOrCreateSilenceWav(1)
            val clips = mutableListOf<PlaybackClipItem>()
            when (question.part) {
                TopikPart.LISTENING_SHORT -> {
                    val mainClips = spec.segmentAudioPaths.ifEmpty { listOfNotNull(spec.mainAudioPath) }
                    mainClips.forEachIndexed { idx, path ->
                        val suffix = if (mainClips.size > 1) " (${idx + 1}/${mainClips.size})" else ""
                        clips += PlaybackClipItem(path, "問題音声$suffix")
                    }
                    if (mainClips.isNotEmpty() && spec.optionAudioPaths.isNotEmpty()) {
                        clips += PlaybackClipItem(gap, "選択肢待機")
                    }
                    spec.optionAudioPaths.forEachIndexed { idx, path ->
                        clips += PlaybackClipItem(path, "選択肢 (${'A' + idx})", optionIndex = idx)
                        clips += PlaybackClipItem(gap, "選択肢 (${'A' + idx})")
                    }
                }
                else -> {
                    val mainClips = spec.segmentAudioPaths.ifEmpty { listOfNotNull(spec.mainAudioPath) }
                    mainClips.forEachIndexed { idx, path ->
                        val suffix = if (mainClips.size > 1) " (${idx + 1}/${mainClips.size})" else ""
                        clips += PlaybackClipItem(path, "${question.part.labelJa}$suffix")
                    }
                    spec.questionPromptAudioPath?.let { qPath ->
                        if (mainClips.isNotEmpty()) clips += PlaybackClipItem(gap, "設問待機")
                        clips += PlaybackClipItem(qPath, "Q${question.globalNumber} 設問")
                    }
                }
            }
            return clips
        }
    }
}
