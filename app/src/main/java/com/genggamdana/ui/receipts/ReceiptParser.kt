package com.genggamdana.ui.receipts

import java.time.LocalDate
import java.util.Locale

data class ReceiptSuggestion(val amount: Long?, val date: LocalDate?, val store: String?,
    val amountWarning: String?, val dateWarning: String?)

data class ReceiptBox(val left: Float, val top: Float, val right: Float, val bottom: Float) {
    val height: Float get() = bottom - top
    val centerY: Float get() = (top + bottom) / 2f
    val valid: Boolean get() = listOf(left, top, right, bottom).all { it.isFinite() } && right > left && height > 0
}
data class ReceiptElement(val text: String, val box: ReceiptBox?)
data class ReceiptLine(val text: String, val box: ReceiptBox?, val elements: List<ReceiptElement> = emptyList())

/** Conservative suggestions only. Neither the raw text nor the image is persisted. */
object ReceiptParser {
    private val excluded = Regex("SUB\\s*TOTAL|PAJAK|PPN|TAX|DISKON|DISCOUNT|TUNAI|CASH|KEMBALI|CHANGE|ANDA\\s+HEMAT", RegexOption.IGNORE_CASE)
    private val totalLabel = Regex("\\b(TOTAL\\s+BAYAR|GRAND\\s+TOTAL|TOTAL)\\b", RegexOption.IGNORE_CASE)
    private val money = Regex("(?<![\\d.,/:-])(?:Rp\\.?\\s*)?(\\d[\\d.,]*)(?![\\d.,/:-])", RegexOption.IGNORE_CASE)
    private val datePattern = Regex("\\b(\\d{1,4})[./-](\\d{1,2})[./-](\\d{2,4})\\b")

    fun parse(text: String, positionedLines: List<ReceiptLine>? = null): ReceiptSuggestion {
        val lines = text.lines().map { it.trim() }.filter { it.isNotEmpty() }
        val candidates = mutableListOf<Pair<Int, Long>>()
        var uncertainAmount = false
        if (positionedLines == null) lines.forEachIndexed { index, line ->
            val label = totalLabel.find(line)
            if (label != null && !excluded.containsMatchIn(line)) {
                val tail = line.substring(label.range.last + 1)
                val values = amounts(tail)
                if (money.findAll(tail).count() != values.size) uncertainAmount = true
                // Some receipts place the value on the next line. Never cross another label.
                val next = lines.getOrNull(index + 1).orEmpty()
                val chosen = if (values.isNotEmpty()) values else if (
                    next.matches(Regex("(?i)\\s*(?:Rp\\.?\\s*)?[0-9.,]+\\s*"))) amounts(next) else emptyList()
                val rank = if (label.value.uppercase(Locale.ROOT).contains("BAYAR") || label.value.uppercase(Locale.ROOT).contains("GRAND")) 2 else 1
                chosen.forEach { candidates += rank to it }
            }
        }
        if (positionedLines != null) {
            val spatial = spatialTotals(positionedLines)
            candidates += spatial.first.map { 1 to it }
            uncertainAmount = spatial.second
        }
        // Prefer explicit payment labels, but do not silently accept a conflicting TOTAL.
        val totals = candidates.sortedByDescending { it.first }.map { it.second }.distinct()
        val dates = mutableSetOf<LocalDate>()
        var ambiguousDate = false
        val shortDates = Regex("(?<![\\d./])([0-9]{2})\\.([0-9]{2})\\.([0-9]{2})-([0-9]{2}):([0-9]{2})(?![0-9])").findAll(text).toList()
        shortDates.forEach { match ->
            val day = match.groupValues[1].toInt(); val month = match.groupValues[2].toInt()
            val hour = match.groupValues[4].toInt(); val minute = match.groupValues[5].toInt()
            val parsed = runCatching { LocalDate.of(2000 + match.groupValues[3].toInt(), month, day) }.getOrNull()
            if (parsed == null || hour !in 0..23 || minute !in 0..59 ||
                (day in 1..12 && month in 1..12 && day != month)) ambiguousDate = true
            else dates += parsed
        }
        datePattern.findAll(text).filterNot { match ->
            shortDates.any { match.range.first <= it.range.last && match.range.last >= it.range.first } ||
                (match.range.first > 0 && text[match.range.first - 1] in "/:")
        }.forEach { match ->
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
        return ReceiptSuggestion(totals.singleOrNull()?.takeUnless { uncertainAmount }, date, store,
            when { uncertainAmount -> "Format nominal belum pasti atau memiliki pecahan. Isi nominal secara manual."
                totals.size > 1 -> "Total bertentangan. Isi atau periksa nominal secara manual."
                totals.isEmpty() -> "Total belum terbaca dengan pasti. Isi nominal secara manual."; else -> null },
            if (date == null) "Tanggal tidak terbaca atau ambigu. Pilih tanggal secara manual." else null)
    }
    private data class SpatialLabel(val box: ReceiptBox, val total: Boolean)
    private data class SpatialAmount(val box: ReceiptBox, val value: Long?)

    private fun spatialTotals(lines: List<ReceiptLine>): Pair<List<Long>, Boolean> {
        val labels = mutableListOf<SpatialLabel>()
        val numbers = mutableListOf<SpatialAmount>()
        var uncertain = false
        lines.forEach { line ->
            val labelMatch = excluded.find(line.text) ?: totalLabel.find(line.text)
            val isTotal = totalLabel.containsMatchIn(line.text) && !excluded.containsMatchIn(line.text)
            if (labelMatch != null) {
                // Element boxes isolate the label from an amount included in the same ML Kit line.
                var cursor = 0
                val labelBoxes = line.elements.mapNotNull { element ->
                    val start = line.text.indexOf(element.text, cursor)
                    if (start < 0) null else {
                        cursor = start + element.text.length
                        element.box?.takeIf { it.valid && start <= labelMatch.range.last && cursor > labelMatch.range.first }
                    }
                }
                val box = if (labelBoxes.isNotEmpty()) ReceiptBox(labelBoxes.minOf { it.left }, labelBoxes.minOf { it.top },
                    labelBoxes.maxOf { it.right }, labelBoxes.maxOf { it.bottom }) else line.box
                if (box?.valid == true) labels += SpatialLabel(box, isTotal)
                else if (isTotal) uncertain = true
            }
            // A whole numeric line avoids splitting Rp + amount or decimal/grouping tokens.
            val numericLine = line.text.trim().matches(Regex("(?i)(?:Rp\\.?\\s*)?\\d[\\d.,]*"))
            if (numericLine && line.box?.valid == true) {
                numbers += SpatialAmount(line.box, amounts(line.text).singleOrNull())
            } else line.elements.forEach { element ->
                if (element.box?.valid == true && element.text.trim().matches(Regex("(?i)(?:Rp\\.?\\s*)?\\d[\\d.,]*"))) {
                    numbers += SpatialAmount(element.box, amounts(element.text).singleOrNull())
                }
            }
        }
        val totals = mutableListOf<Long>()
        labels.filter { it.total }.forEach { label ->
            val matches = numbers.filter { number ->
                alignment(label.box, number.box) != null
            }.filter { number ->
                val score = requireNotNull(alignment(label.box, number.box))
                // A tie is ambiguous. Never borrow cash/change/discount from a neighboring row.
                labels.none { other -> other !== label && alignment(other.box, number.box)?.let { it <= score + 0.2f } == true }
            }.distinctBy { it.box }
            if (matches.size != 1 || matches.singleOrNull()?.value == null) uncertain = true
            else totals += requireNotNull(matches.single().value)
        }
        return totals to uncertain
    }

    private fun alignment(label: ReceiptBox, number: ReceiptBox): Float? {
        if (number.left < label.right) return null
        val height = maxOf(label.height, number.height)
        val gap = number.left - label.right
        // At most ~2 degrees of skew, capped to avoid reaching a neighboring row on wide images.
        val tolerance = height * 0.45f + minOf(gap * 0.035f, height * 0.35f)
        val vertical = kotlin.math.abs(number.centerY - label.centerY)
        return if (vertical <= tolerance) vertical / height else null
    }

    private fun amounts(text: String): List<Long> = money.findAll(text).mapNotNull { match ->
        val value = match.groupValues[1]
        val digits = when {
            value.matches(Regex("\\d{1,3}(,\\d{3})+")) -> value.replace(",", "")
            value.matches(Regex("(?:\\d{1,3}(?:\\.\\d{3})+|\\d+)(?:,00)?")) ->
                value.removeSuffix(",00").replace(".", "")
            else -> return@mapNotNull null
        }
        digits.toLongOrNull()?.takeIf { it > 0 }
    }.toList()
}
