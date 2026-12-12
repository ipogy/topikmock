package com.topikmock.topik

import androidx.navigation3.runtime.NavKey
import kotlinx.serialization.Serializable

@Serializable data object HomeRoute : NavKey

@Serializable data object SettingsRoute : NavKey

@Serializable data object HistoryRoute : NavKey

@Serializable data class ExamFlowRoute(val sessionId: String) : NavKey

@Serializable data class ReviewRoute(val sessionId: String) : NavKey
