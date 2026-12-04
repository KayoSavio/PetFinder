package io.github.kayosavio.petfinder.util

import java.time.Duration
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

object TimeText {
    private val hourFmt = DateTimeFormatter.ofPattern("HH:mm")

    private fun parse(iso: String): OffsetDateTime? = runCatching { OffsetDateTime.parse(iso) }.getOrNull()

    /** "há 5 min", "há 3 h", "há 2 dias" */
    fun ago(iso: String): String {
        val t = parse(iso) ?: return ""
        val d = Duration.between(t, OffsetDateTime.now())
        return when {
            d.toMinutes() < 1 -> "agora"
            d.toMinutes() < 60 -> "há ${d.toMinutes()} min"
            d.toHours() < 24 -> "há ${d.toHours()} h"
            else -> "há ${d.toDays()} dia(s)"
        }
    }

    /** Hora local, ex.: "18:40" */
    fun localHour(iso: String): String =
        parse(iso)?.atZoneSameInstant(ZoneId.systemDefault())?.format(hourFmt) ?: ""
}
