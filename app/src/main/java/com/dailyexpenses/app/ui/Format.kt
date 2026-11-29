package com.dailyexpenses.app.ui

import java.text.NumberFormat
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val indianLocale: Locale = Locale.Builder().setLanguage("en").setRegion("IN").build()
private val dateFmt = DateTimeFormatter.ofPattern("d MMM yyyy", indianLocale)
private val shortDateFmt = DateTimeFormatter.ofPattern("EEE, d MMM", indianLocale)
private val dateTimeFmt = DateTimeFormatter.ofPattern("d MMM yyyy, h:mm a", indianLocale)
private val monthFmt = DateTimeFormatter.ofPattern("MMMM yyyy", indianLocale)

/** ₹1,23,456.78 (Indian digit grouping). */
fun formatMoney(value: Double): String =
    NumberFormat.getCurrencyInstance(indianLocale).apply { maximumFractionDigits = 2 }.format(value)

fun formatDate(date: LocalDate): String = date.format(dateFmt)

fun formatDayHeader(date: LocalDate): String {
    val today = LocalDate.now()
    return when (date) {
        today -> "Today"
        today.minusDays(1) -> "Yesterday"
        else -> if (date.year == today.year) date.format(shortDateFmt) else date.format(dateFmt)
    }
}

fun formatDateTime(epochMs: Long): String =
    Instant.ofEpochMilli(epochMs).atZone(ZoneId.systemDefault()).format(dateTimeFmt)

fun formatMonth(month: YearMonth): String = month.format(monthFmt)

fun masked(account: String?): String = account?.let { "••$it" }.orEmpty()
