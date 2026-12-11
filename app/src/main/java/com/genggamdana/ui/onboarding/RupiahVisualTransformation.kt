package com.genggamdana.ui.onboarding

import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation

/** Group the display only. Original offsets always refer to the unformatted digits. */
object RupiahVisualTransformation : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText {
        if (text.isEmpty() || text.any { it !in '0'..'9' }) {
            return TransformedText(text, OffsetMapping.Identity)
        }
        val originalToDisplay = IntArray(text.length + 1)
        val formatted = buildString {
            text.forEachIndexed { index, digit ->
                if (index > 0 && (text.length - index) % 3 == 0) append('.')
                originalToDisplay[index] = length
                append(digit)
            }
            originalToDisplay[text.length] = length
        }
        val displayToOriginal = IntArray(formatted.length + 1)
        formatted.forEachIndexed { index, char ->
            displayToOriginal[index + 1] = displayToOriginal[index] + if (char == '.') 0 else 1
        }
        return TransformedText(AnnotatedString(formatted), object : OffsetMapping {
            override fun originalToTransformed(offset: Int) = originalToDisplay[offset.coerceIn(0, text.length)]
            override fun transformedToOriginal(offset: Int) = displayToOriginal[offset.coerceIn(0, formatted.length)]
        })
    }
}

/** Accept plain digits or correctly grouped Indonesian thousands, never decimal-like input. */
internal fun normalizeBalanceEdit(value: TextFieldValue): TextFieldValue? {
    val text = value.text
    if (text.all { it in '0'..'9' }) return value
    if (!Regex("[0-9]{1,3}(\\.[0-9]{3})+").matches(text)) return null
    fun offset(position: Int) = text.take(position).count { it != '.' }
    return value.copy(
        text = text.replace(".", ""),
        selection = TextRange(offset(value.selection.start), offset(value.selection.end)),
        composition = null
    )
}
