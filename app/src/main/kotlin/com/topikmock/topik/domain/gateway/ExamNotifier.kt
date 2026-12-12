package com.topikmock.topik.domain.gateway

/** Notification bridge reporting exam progress, playback state, completion, and icon verification alerts. */
interface ExamNotifier {
    fun createChannels()
    fun showGenerationProgress(stepTitle: String, detail: String, percent: Int)
    fun showGenerationReady(title: String, detail: String) = Unit
    fun showListeningPlayback(partLabel: String, detailLabel: String, isPlaying: Boolean)
    fun showPausedSession(sessionTitle: String)
    fun showExamCompleted(totalScore: Int, listeningScore: Int, readingScore: Int)
    fun showNotificationPreview(): Boolean
    fun clearOngoingExamNotifications()
}
