package com.peopleradar.logger.service

import com.peopleradar.logger.core.ManualEntry
import com.peopleradar.logger.core.WindowStats
import kotlinx.coroutines.flow.MutableStateFlow

data class LiveStatus(
    val logging: Boolean = false,
    val fileName: String? = null,
    val rows: Int = 0,
    val stats: WindowStats? = null,
    val gpsAccuracyM: Float? = null,
    val scanState: String = "",
    val scanConfig: String = "",
    val error: String? = null,
)

/** What the service and the screen share. Holds aggregates only, never addresses. */
object LoggerState {
    val live = MutableStateFlow(LiveStatus())
    val manual = MutableStateFlow(ManualEntry())
}
