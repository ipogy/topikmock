package com.topikmock.topik.domain.gateway

/** No-op [ExamNotifier] implementation used in pure JVM tests and previews. */
object NoOpExamNotifier : ExamNotifier {
    override fun createChannels() = Unit
    override fun showGenerationProgress(stepTitle: String, detail: String, percent: Int) = Unit
    override fun showListeningPlayback(partLabel: String, detailLabel: String, isPlaying: Boolean) = Unit
    override fun showPausedSession(sessionTitle: String) = Unit
    override fun showExamCompleted(totalScore: Int, listeningScore: Int, readingScore: Int) = Unit
    override fun showNotificationPreview(): Boolean = true
    override fun clearOngoingExamNotifications() = Unit
}
