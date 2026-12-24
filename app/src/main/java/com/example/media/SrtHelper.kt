package com.example.media

import com.example.model.SubtitleCue
import com.example.model.SubtitleFontStyle
import com.example.model.SubtitlePosition
import java.util.Locale

object SrtHelper {

    private val timeLineRegex = Regex(
        """(\d{2}):(\d{2}):(\d{2})[,.](\d{3})\s*-->\s*(\d{2}):(\d{2}):(\d{2})[,.](\d{3})"""
    )

    fun exportToSrt(cues: List<SubtitleCue>): String {
        val sorted = cues.sortedBy { it.startMs }
        val sb = StringBuilder()
        sorted.forEachIndexed { index, cue ->
            sb.appendLine(index + 1)
            sb.append(formatSrtTime(cue.startMs))
            sb.append(" --> ")
            sb.appendLine(formatSrtTime(cue.endMs.coerceAtLeast(cue.startMs + 200L)))
            sb.appendLine(cue.text.trim())
            sb.appendLine()
        }
        return sb.toString()
    }

    fun parseFromSrt(rawSrt: String, projectId: String): List<SubtitleCue> {
        val normalized = rawSrt.replace("\r\n", "\n").replace("\r", "\n").trim()
        if (normalized.isEmpty()) return emptyList()

        val blocks = normalized.split(Regex("\n\\s*\n"))
        val cues = mutableListOf<SubtitleCue>()

        for (block in blocks) {
            val lines = block.lines().map { it.trim() }.filter { it.isNotEmpty() }
            if (lines.size < 2) continue
            val timeIdx = lines.indexOfFirst { timeLineRegex.containsMatchIn(it) }
            if (timeIdx == -1 || timeIdx + 1 >= lines.size) continue
            val match = timeLineRegex.find(lines[timeIdx]) ?: continue

            val startMs = parseMs(match, offset = 1)
            val endMs = parseMs(match, offset = 5).coerceAtLeast(startMs + 300L)
            val text = lines.subList(timeIdx + 1, lines.size).joinToString(" ").take(500)
            if (text.isBlank()) continue

            cues.add(
                SubtitleCue(
                    projectId = projectId,
                    startMs = startMs,
                    endMs = endMs,
                    text = text,
                    position = SubtitlePosition.BOTTOM.name,
                    fontStyle = SubtitleFontStyle.CLEAN_SANS.name
                )
            )
        }
        return cues.sortedBy { it.startMs }
    }

    fun formatSrtTime(ms: Long): String {
        val clamped = ms.coerceAtLeast(0L)
        val hours = clamped / 3_600_000L
        val minutes = (clamped % 3_600_000L) / 60_000L
        val seconds = (clamped % 60_000L) / 1_000L
        val millis = clamped % 1_000L
        return String.format(Locale.US, "%02d:%02d:%02d,%03d", hours, minutes, seconds, millis)
    }

    private fun parseMs(match: MatchResult, offset: Int): Long {
        val h = match.groupValues[offset].toLongOrNull() ?: 0L
        val m = match.groupValues[offset + 1].toLongOrNull() ?: 0L
        val s = match.groupValues[offset + 2].toLongOrNull() ?: 0L
        val ms = match.groupValues[offset + 3].toLongOrNull() ?: 0L
        return h * 3_600_000L + m * 60_000L + s * 1_000L + ms
    }
}
