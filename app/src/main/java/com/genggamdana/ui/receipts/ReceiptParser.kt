package com.genggamdana.ui.receipts

import java.time.LocalDate
import java.util.Locale

data class ReceiptSuggestion(val amount: Long?, val date: LocalDate?, val store: String?,
    val amountWarning: String?, val dateWarning: String?)

/** Conservative suggestions only. Neither the raw text nor the image is persisted. */
object ReceiptParser {
    private val excluded = Regex("SUB\\s*TOTAL|PAJAK|PPN|TAX|DISKON|DISCOUNT|TUNAI|CASH|KEMBALI|CHANGE", RegexOption.IGNORE_CASE)
    private val totalLabel = Regex("\\b(TOTAL\\s+BAYAR|GRAND\\s+TOTAL|TOTAL)\\b", RegexOption.IGNORE_CASE)
    private val money = Regex("(?<![\\d.,/:-])(?:Rp\\.?\\s*)?((?:\\d{1,3}(?:\\.\\d{3})+|\\d+)(?:,\\d{2})?)(?![\\d.,/:-])", RegexOption.IGNORE_CASE)
    private val datePattern = Regex("\\b(\\d{1,4})[./-](\\d{1,2})[./-](\\d{2,4})\\b")

    fun parse(text: String): ReceiptSuggestion {
        val lines = text.lines().map { it.trim() }.filter { it.isNotEmpty() }
        val candidates = mutableListOf<Pair<Int, Long>>()
        lines.forEachIndexed { index, line ->
            val label = totalLabel.find(line)
            if (label != null && !excluded.containsMatchIn(line)) {
                val tail = line.substring(label.range.last + 1)
                val values = amounts(tail)
                // Some receipts place the value on the next line. Never cross another label.
                val next = lines.getOrNull(index + 1).orEmpty()
                val chosen = if (values.isNotEmpty()) values else if (
                    next.matches(Regex("(?i)\\s*(?:Rp\\.?\\s*)?[0-9.,]+\\s*"))) amounts(next) else emptyList()
                val rank = if (label.value.uppercase(Locale.ROOT).contains("BAYAR") || label.value.uppercase(Locale.ROOT).contains("GRAND")) 2 else 1
                chosen.forEach { candidates += rank to it }
            }
        }
        // Prefer explicit payment labels, but do not silently accept a conflicting TOTAL.
        val totals = candidates.sortedByDescending { it.first }.map { it.second }.distinct()
        val dates = mutableSetOf<LocalDate>()
        var ambiguousDate = false
        datePattern.findAll(text).forEach { match ->
            val a = match.groupValues[1]; val b = match.groupValues[2]; val c = match.groupValues[3]
            if (a.length == 4) {
                runCatching { LocalDate.of(a.toInt(), b.toInt(), c.toInt()) }.getOrNull()?.let { dates += it }
            } else if (c.length == 4) {
                val day = a.toInt(); val month = b.toInt()
                if (day in 1..12 && month in 1..12 && day != month) ambiguousDate = true
                else runCatching { LocalDate.of(c.toInt(), month, day) }.getOrNull()?.let { dates += it }
            } else ambiguousDate = true // Do not guess century or day/month ordering.
        }
        val date = dates.singleOrNull()?.takeUnless { ambiguousDate }
        val store = lines.take(4).firstOrNull { line ->
            line.length in 3..100 && line.count { it.isLetter() } >= 3 &&
                !line.any { it.isDigit() } && !excluded.containsMatchIn(line) && !totalLabel.containsMatchIn(line) &&
                !Regex("STRUK|RECEIPT|TERIMA KASIH|INVOICE", RegexOption.IGNORE_CASE).containsMatchIn(line)
        }
        return ReceiptSuggestion(totals.singleOrNull(), date, store,
            when { totals.size > 1 -> "Total bertentangan. Isi atau periksa nominal secara manual."
                totals.isEmpty() -> "Total belum terbaca dengan pasti. Isi nominal secara manual."; else -> null },
            if (date == null) "Tanggal tidak terbaca atau ambigu. Pilih tanggal secara manual." else null)
    }
    private fun amounts(text: String): List<Long> = money.findAll(text).mapNotNull { match ->
        val value = match.groupValues[1]
        // Transactions use whole Rupiah; non-zero decimal fractions require manual review.
        if (',' in value && value.substringAfter(',') != "00") null
        else value.substringBefore(',').replace(".", "").toLongOrNull()?.takeIf { it > 0 }
    }.toList()
}
