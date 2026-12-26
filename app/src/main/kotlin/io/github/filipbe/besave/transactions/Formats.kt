package io.github.filipbe.besave.transactions

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

fun LocalDate.format(): String = format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM))

fun Instant.format(): String =
    atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT))
