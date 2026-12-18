package com.peopleradar.logger.core

/** The operator's hand count, and what is waiting to go into the next row. */
data class ManualEntry(
    val tally: Int = 0,
    val queuedCount: Int? = null,
    val queuedNote: String = "",
) {
    val isQueued: Boolean get() = queuedCount != null || queuedNote.isNotBlank()

    fun plusOne() = copy(tally = tally + 1)

    fun reset() = copy(tally = 0)

    /**
     * Queues the tally for the next row and starts again from zero. Ignored while a count
     * is already queued, so a double tap cannot replace it with 0.
     */
    fun logCount(note: String) =
        if (queuedCount != null) this else copy(tally = 0, queuedCount = tally, queuedNote = note)

    fun logNote(note: String) = copy(queuedNote = note)

    fun written() = copy(queuedCount = null, queuedNote = "")
}
