package com.genggamdana.receipts

import com.genggamdana.ui.receipts.ReceiptParser
import com.genggamdana.ui.receipts.ReceiptBox
import com.genggamdana.ui.receipts.ReceiptLine
import com.genggamdana.ui.receipts.ReceiptElement
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate

class ReceiptParserTest {
    private fun line(text: String, x: Float, y: Float, width: Float = 130f) =
        ReceiptLine(text, ReceiptBox(x, y, x + width, y + 20f))

    @Test fun linksTotalAcrossDistantBlocksUsingVisualPositionNotTextOrder() {
        // Synthetic geometry reproducing the debugger-observed separate-block pattern.
        val lines = listOf(line("TOTAL BELANJA :", 10f, 100f), line("DISKON", 10f, 70f),
            line("TUNAI", 10f, 140f), line("KEMBALI", 10f, 180f), line("ANDA HEMAT", 10f, 220f),
            line("30,000", 300f, 142f), line("4,500", 300f, 182f), line("1,000", 300f, 72f),
            line("2,000", 300f, 222f), line("25,500", 300f, 104f))
        val text = "13.12.26-06:09/4.6.2\n" + lines.joinToString("\n") { it.text }
        val result = ReceiptParser.parse(text, lines)
        assertEquals(25500L, result.amount)
        assertEquals(LocalDate.of(2026, 12, 13), result.date)
        assertEquals(25500L, ReceiptParser.parse(text, lines.reversed()).amount)
    }

    @Test fun doesNotStealNumberFromBetterMatchingExcludedLabel() {
        for (label in listOf("DISKON", "TUNAI", "KEMBALI", "ANDA HEMAT", "PAJAK", "SUBTOTAL")) {
            val lines = listOf(line("TOTAL BELANJA :", 10f, 100f), line(label, 10f, 110f), line("30,000", 300f, 110f))
            assertNull(label, ReceiptParser.parse("TOTAL BELANJA :\n30,000", lines).amount)
        }
    }

    @Test fun ambiguousSpatialCandidatesAndConflictingTotalsRemainManual() {
        val total = line("TOTAL", 10f, 100f)
        assertNull(ReceiptParser.parse("TOTAL\n25,500", listOf(total,
            line("25,500", 300f, 100f), line("26,000", 450f, 101f))).amount)
        assertNull(ReceiptParser.parse("TOTAL\n25,500", listOf(total, line("TUNAI", 10f, 100f),
            line("25,500", 300f, 100f))).amount)
        assertNull(ReceiptParser.parse("TOTAL\n25,500", listOf(total, line("25,500", 300f, 100f),
            line("GRAND TOTAL", 10f, 160f), line("26,000", 300f, 160f))).amount)
        // OCR order must not make an unrelated last/next number into the total.
        assertNull(ReceiptParser.parse("TOTAL\n25,500", listOf(total, line("25,500", 300f, 200f))).amount)
        assertNull(ReceiptParser.parse("TOTAL\n25,500", listOf(total, line("25,500", -150f, 100f))).amount)
    }

    @Test fun usesElementsForLabelAndAmountInOneLine() {
        val elements = listOf(ReceiptElement("TOTAL", ReceiptBox(10f, 100f, 70f, 120f)),
            ReceiptElement("BELANJA", ReceiptBox(80f, 100f, 150f, 120f)),
            ReceiptElement(":", ReceiptBox(160f, 100f, 165f, 120f)),
            ReceiptElement("25,500", ReceiptBox(300f, 102f, 400f, 122f)))
        val row = ReceiptLine("TOTAL BELANJA : 25,500", ReceiptBox(10f, 100f, 400f, 122f), elements)
        assertEquals(25500L, ReceiptParser.parse(row.text, listOf(row)).amount)
        val fractional = row.copy(text = "TOTAL BELANJA : 25.500,01", elements = elements.dropLast(1) +
            ReceiptElement("25.500,01", ReceiptBox(300f, 102f, 400f, 122f)))
        assertNull(ReceiptParser.parse(fractional.text, listOf(fractional)).amount)
    }

    @Test fun parsesReportedReceiptWithoutUsingCashOrChange() {
        val result = ReceiptParser.parse("TOKO MAJU\n13.12.26-06:09/4.6.2\nTOTAL BELANJA : 25,500\nTUNAI : 30,000\nKEMBALI : 4,500")
        assertEquals(25500L, result.amount)
        assertEquals(LocalDate.of(2026, 12, 13), result.date)
        assertNull(result.amountWarning)
        assertNull(result.dateWarning)
    }
    @Test fun retainsWholeRupiahFormats() {
        for (value in listOf("25.500", "25.500,00", "25500", "25,500", "1,025,500")) {
            val expected = if (value == "1,025,500") 1025500L else 25500L
            assertEquals(value, expected, ReceiptParser.parse("GRAND TOTAL Rp$value").amount)
        }
        assertEquals(45000L, ReceiptParser.parse("TOTAL Rp45.000\nTUNAI Rp50.000\nKEMBALI Rp5.000").amount)
        assertEquals(25500L, ReceiptParser.parse("TOTAL\n25,500").amount)
    }
    @Test fun rejectsFractionsInvalidGroupingAndOverflow() {
        for (value in listOf("25.500,01", "25,50", "25,50,000", "25.50", "25,500.01", "9223372036854775808")) {
            val result = ReceiptParser.parse("TOTAL $value")
            assertNull(value, result.amount)
            assertNotNull(result.amountWarning)
        }
    }
    @Test fun ignoresNonTotalLabelsAndRejectsConflictingTotals() {
        assertNull(ReceiptParser.parse("SUBTOTAL 25,500\nPAJAK 1,000\nDISKON 500\nTUNAI 30,000\nKEMBALI 4,500").amount)
        assertNull(ReceiptParser.parse("TOTAL 25,500\nGRAND TOTAL 26.000").amount)
        assertEquals(25500L, ReceiptParser.parse("TOTAL 25,500\nTOTAL BAYAR 25.500,00").amount)
    }
    @Test fun preservesOldDatesAndValidatesShortTimestamp() {
        for (date in listOf("2026-12-13", "13/12/2026", "13.12.26-06:09", "13.12.26-06:09/4.6.2026")) {
            assertEquals(date, LocalDate.of(2026, 12, 13), ReceiptParser.parse(date).date)
        }
        assertEquals(LocalDate.of(2099, 12, 13), ReceiptParser.parse("13.12.99-23:59").date)
        assertEquals(LocalDate.of(2000, 12, 13), ReceiptParser.parse("13.12.00-00:00").date)
    }
    @Test fun ambiguousInvalidOrConflictingDatesNeedManualReview() {
        for (date in listOf("03/04/2026", "03.04.26-06:09", "31.02.26-06:09", "13.12.26-24:09",
            "13/12/26", "2026-12-13\n2026-12-14")) {
            val result = ReceiptParser.parse(date)
            assertNull(date, result.date)
            assertNotNull(result.dateWarning)
        }
    }
}
