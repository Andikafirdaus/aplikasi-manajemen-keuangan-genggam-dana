package com.genggamdana

import androidx.compose.runtime.*
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextRange
import com.genggamdana.data.onboarding.WalletCatalog
import com.genggamdana.ui.onboarding.OpeningBalanceField
import com.genggamdana.ui.theme.GenggamDanaTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalTestApi::class)
class OpeningBalanceFormattingTest {
    @get:Rule val rule = createComposeRule()
    private var raw = mutableStateOf("")

    private fun show(id: String = "cash") {
        rule.setContent {
            GenggamDanaTheme {
                OpeningBalanceField(WalletCatalog.providers.first { it.id == id }, raw.value, true,
                    onBalance = { _, value -> raw.value = value })
            }
        }
    }

    private fun assertDisplayedDigits(id: String, formatted: String, expectedRaw: String) {
        rule.onNodeWithTag("balance_$id").assert(
            SemanticsMatcher.expectValue(SemanticsProperties.EditableText, AnnotatedString(formatted)))
        rule.runOnIdle { assertEquals(expectedRaw, raw.value) }
    }

    @Test fun cashTypingDeletionAndMiddleInsertionKeepCursor() {
        show()
        val field = rule.onNodeWithTag("balance_cash")
        field.performClick().performTextInput("1000")
        assertDisplayedDigits("cash", "1.000", "1000")
        field.performTextInput("0")
        assertDisplayedDigits("cash", "10.000", "10000")
        field.performKeyInput { pressKey(Key.Backspace) }
        assertDisplayedDigits("cash", "1.000", "1000")
        // Display offset 2 is just after the first separator, raw offset 1.
        field.performTextInputSelection(TextRange(2), relativeToOriginalText = false)
        field.performTextInput("2")
        assertDisplayedDigits("cash", "12.000", "12000")
        field.performKeyInput { pressKey(Key.Backspace) }
        assertDisplayedDigits("cash", "1.000", "1000")
        field.performTextClearance()
        assertDisplayedDigits("cash", "", "")
    }

    @Test fun formattedPasteAndReplacementWorkForDigitalWallet() {
        show("bri")
        val field = rule.onNodeWithTag("balance_bri")
        field.performTextReplacement("1.234.567")
        assertDisplayedDigits("bri", "1.234.567", "1234567")
        field.performTextInputSelection(TextRange(2, 5), relativeToOriginalText = false)
        field.performTextInput("9")
        assertDisplayedDigits("bri", "19.567", "19567")
        field.performTextReplacement("100000")
        assertDisplayedDigits("bri", "100.000", "100000")
    }
}
