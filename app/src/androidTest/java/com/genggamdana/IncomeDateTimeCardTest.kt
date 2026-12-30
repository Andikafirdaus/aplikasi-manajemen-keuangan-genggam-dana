package com.genggamdana

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.genggamdana.data.transactions.TransactionMath
import com.genggamdana.ui.theme.GenggamDanaTheme
import com.genggamdana.ui.transactions.IncomeDateTimeCard
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import java.time.Instant

class IncomeDateTimeCardTest {
    @get:Rule val rule = createComposeRule()

    @Test fun indonesianValuesFitAtLargeFontAndRowsDispatchSeparateActions() {
        var dateClicks = 0
        var timeClicks = 0
        val time = Instant.parse("2026-12-29T16:55:00Z").atZone(TransactionMath.jakarta)
        rule.setContent {
            GenggamDanaTheme {
                CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, 2f)) {
                    Box(Modifier.widthIn(max = 360.dp).padding(horizontal = 20.dp)) {
                        IncomeDateTimeCard(time, true, { dateClicks++ }, { timeClicks++ })
                    }
                }
            }
        }
        for (value in listOf("29 Desember 2026", "23.55 WIB")) {
            rule.onNodeWithText(value, useUnmergedTree = true).assertIsDisplayed()
                .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { getLayout ->
                    val layouts = mutableListOf<TextLayoutResult>()
                    check(getLayout(layouts))
                    assertFalse(layouts.single().hasVisualOverflow)
                }
        }
        rule.onNodeWithText("Tanggal").performClick()
        rule.onNodeWithText("Waktu").performClick()
        rule.runOnIdle { assertEquals(1, dateClicks); assertEquals(1, timeClicks) }
    }
}
