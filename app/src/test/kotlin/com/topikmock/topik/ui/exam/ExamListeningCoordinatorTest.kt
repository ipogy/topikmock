package com.topikmock.topik.ui.exam

import androidx.test.core.app.ApplicationProvider
import com.topikmock.topik.data.local.AudioCacheManager
import com.topikmock.topik.domain.model.ExamQuestion
import com.topikmock.topik.domain.model.ExamSection
import com.topikmock.topik.domain.model.ExamUnit
import com.topikmock.topik.domain.model.QuestionAudioSpec
import com.topikmock.topik.domain.model.QuestionOption
import com.topikmock.topik.domain.model.TopikLevel
import com.topikmock.topik.domain.model.TopikPart
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExamListeningCoordinatorTest {
    @Test
    fun buildReviewClips_part1_includesAllFourStatementsNotOnlyA() = runTest {
        val cache = AudioCacheManager(ApplicationProvider.getApplicationContext())
        val paths = listOf("/tmp/a.mp3", "/tmp/b.mp3", "/tmp/c.mp3", "/tmp/d.mp3")
        val part1Q = sampleQuestion(
            part = TopikPart.LISTENING_SHORT,
            spec = QuestionAudioSpec(
                audioGroupId = "p1_0",
                mainAudioPath = paths.first(),
                optionAudioPaths = paths
            )
        )
        val clips = ExamListeningCoordinator.buildReviewClips(part1Q, cache)
        val speechClips = clips.filter { it.optionIndex != null }
        assertEquals(4, speechClips.size)
        assertEquals(paths, speechClips.map { it.filePath })
        assertEquals(listOf(0, 1, 2, 3), speechClips.map { it.optionIndex })
        assertTrue(speechClips.last().label.contains("(D)"))
        assertTrue(clips.none { it.label.contains("再生中") })
    }

    @Test
    fun buildReviewClips_part2_includesPassageAndQuestionPrompt() = runTest {
        val cache = AudioCacheManager(ApplicationProvider.getApplicationContext())
        val part2Q = sampleQuestion(
            part = TopikPart.LISTENING_CONVERSATION,
            spec = QuestionAudioSpec(
                audioGroupId = "p2_0",
                mainAudioPath = "/tmp/passage.mp3",
                questionPromptAudioPath = "/tmp/p2_q0.mp3"
            )
        )
        val clips = ExamListeningCoordinator.buildReviewClips(part2Q, cache)
        assertEquals("/tmp/passage.mp3", clips.first().filePath)
        assertEquals("/tmp/p2_q0.mp3", clips.last().filePath)
    }

    @Test
    fun buildReviewClips_part3_includesSegmentsAndQuestionPrompt() = runTest {
        val cache = AudioCacheManager(ApplicationProvider.getApplicationContext())
        val segs = listOf("/tmp/turn0.mp3", "/tmp/turn1.mp3")
        val part3Q = sampleQuestion(
            part = TopikPart.LISTENING_MONOLOGUE,
            spec = QuestionAudioSpec(
                audioGroupId = "p3_0",
                mainAudioPath = segs.first(),
                segmentAudioPaths = segs,
                questionPromptAudioPath = "/tmp/p3_q0.mp3"
            )
        )
        val clips = ExamListeningCoordinator.buildReviewClips(part3Q, cache)
        val clipPaths = clips.map { it.filePath }
        assertTrue(clipPaths.containsAll(segs))
        assertEquals("/tmp/p3_q0.mp3", clipPaths.last())
    }

    private fun sampleQuestion(part: TopikPart, spec: QuestionAudioSpec): ExamQuestion = ExamQuestion(
        questionId = "q_${part.name}",
        setGroupId = spec.audioGroupId,
        section = ExamSection.LISTENING,
        unit = ExamUnit.UNIT_1,
        part = part,
        indexInUnit = 0,
        globalNumber = 1,
        level = TopikLevel.LEVEL_3,
        topic = "Office",
        prompt = "Where is the meeting?",
        options = listOf("Option A", "Option B", "Option C", "Option D").mapIndexed { i, t ->
            QuestionOption(('A' + i).toString(), t)
        },
        correctIndex = 0,
        explanationJa = "解説",
        audioSpec = spec
    )
}
