package com.peopleradar.logger.core

import java.io.Closeable
import java.io.File
import java.io.FileOutputStream
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** One CSV file per session. Every row is flushed, so a killed process loses nothing logged. */
class SessionLog private constructor(val file: File) : Closeable {

    private val writer = FileOutputStream(file).bufferedWriter(Charsets.UTF_8)

    var rows = 0
        private set

    init {
        line(Csv.HEADER)
    }

    fun append(row: LogRow) {
        line(Csv.row(row))
        rows++
    }

    private fun line(text: String) {
        writer.write(text)
        writer.write("\n")
        writer.flush()
    }

    override fun close() = writer.close()

    companion object {
        private val stamp = DateTimeFormatter.ofPattern("yyyyMMdd_HHmm", Locale.US)

        /** Creates radar_YYYYMMDD_HHMM.csv (local time), never overwriting an earlier session. */
        fun create(dir: File, startMillis: Long, zone: ZoneId = ZoneId.systemDefault()): SessionLog {
            dir.mkdirs()
            val base = "radar_" + stamp.format(Instant.ofEpochMilli(startMillis).atZone(zone))
            var file = File(dir, "$base.csv")
            var n = 2
            while (file.exists()) file = File(dir, "${base}_${n++}.csv")
            return SessionLog(file)
        }
    }
}
