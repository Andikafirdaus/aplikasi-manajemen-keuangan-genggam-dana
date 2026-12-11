package com.genggamdana.onboarding

import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import com.genggamdana.ui.onboarding.RupiahVisualTransformation
import com.genggamdana.ui.onboarding.normalizeBalanceEdit
import org.junit.Assert.*
import org.junit.Test

class RupiahFormattingTest {
    @Test fun formatsIndonesianThousandsWithoutChangingDigits() {
        for ((raw, expected) in listOf("" to "", "0" to "0", "100" to "100", "1000" to "1.000",
            "10000" to "10.000", "100000" to "100.000", "1000000" to "1.000.000",
            Long.MAX_VALUE.toString() to "9.223.372.036.854.775.807")) {
            val result = RupiahVisualTransformation.filter(AnnotatedString(raw))
            assertEquals(expected, result.text.text)
            assertEquals(raw, result.text.text.replace(".", ""))
        }
    }

    @Test fun everyCursorBoundaryIsMonotonicBoundedAndRoundTrips() {
        for (length in 0..30) {
            val raw = "1".repeat(length)
            val transformed = RupiahVisualTransformation.filter(AnnotatedString(raw))
            val mapping = transformed.offsetMapping
            var previous = -1
            for (offset in 0..length) {
                val display = mapping.originalToTransformed(offset)
                assertTrue(display in 0..transformed.text.length)
                assertTrue(display >= previous)
                assertEquals(offset, mapping.transformedToOriginal(display))
                previous = display
            }
            previous = -1
            for (offset in 0..transformed.text.length) {
                val original = mapping.transformedToOriginal(offset)
                assertTrue(original in 0..length)
                assertTrue(original >= previous)
                assertEquals(transformed.text.text.take(offset).count { it != '.' }, original)
                previous = original
            }
        }
    }

    @Test fun bothSidesOfSeparatorMapToSameDigitBoundary() {
        val mapping = RupiahVisualTransformation.filter(AnnotatedString("1234")).offsetMapping
        assertEquals(1, mapping.transformedToOriginal(1))
        assertEquals(1, mapping.transformedToOriginal(2))
        assertEquals(2, mapping.originalToTransformed(1))
    }

    @Test fun formattedPasteNormalizesSelectionAndKeepsRawValue() {
        val normalized = normalizeBalanceEdit(TextFieldValue("1.234.567", TextRange(2, 9)))!!
        assertEquals("1234567", normalized.text)
        assertEquals(TextRange(1, 7), normalized.selection)
        assertEquals(TextRange(7, 1), normalizeBalanceEdit(TextFieldValue("1.234.567", TextRange(9, 2)))!!.selection)
        assertEquals("", normalizeBalanceEdit(TextFieldValue(""))!!.text)
        assertEquals("1000", normalizeBalanceEdit(TextFieldValue("1000"))!!.text)
    }

    @Test fun invalidInputIsNotSilentlyConvertedToDifferentAmount() {
        for (text in listOf("1.5", "-1000", "1,000", "a100", "1..000", "1.000.", ".")) {
            assertNull(normalizeBalanceEdit(TextFieldValue(text)))
        }
        // Overflow stays raw so the existing Long validator can reject it.
        assertEquals("9223372036854775808", normalizeBalanceEdit(TextFieldValue("9.223.372.036.854.775.808"))!!.text)
    }
}
