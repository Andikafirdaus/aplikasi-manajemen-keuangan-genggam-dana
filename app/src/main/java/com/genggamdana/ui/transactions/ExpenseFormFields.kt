package com.genggamdana.ui.transactions

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.genggamdana.data.onboarding.OnboardingValidation
import com.genggamdana.ui.onboarding.RupiahVisualTransformation
import com.genggamdana.ui.onboarding.normalizeBalanceEdit

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun FormDropdown(selectedLabel: String, options: List<Pair<String, String>>,
    enabled: Boolean, selectedId: String = "", leading: (@Composable (String) -> Unit)? = null, onSelect: (String) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    ExposedDropdownMenuBox(expanded = expanded && enabled,
        onExpandedChange = { if (enabled) expanded = it }) {
        OutlinedTextField(value = selectedLabel, onValueChange = {}, readOnly = true,
            singleLine = true, enabled = enabled,
            leadingIcon = leading?.takeIf { selectedId.isNotEmpty() }?.let { icon -> { icon(selectedId) } },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded && enabled) },
            shape = MaterialTheme.shapes.medium,
            modifier = Modifier.fillMaxWidth().menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable, enabled))
        ExposedDropdownMenu(expanded = expanded && enabled, onDismissRequest = { expanded = false }) {
            options.forEach { (id, label) ->
                DropdownMenuItem(text = { Text(label) }, onClick = { expanded = false; onSelect(id) }, leadingIcon = leading?.let { icon -> { icon(id) } })
            }
        }
    }
}

@Composable
internal fun TransactionAmountField(value: String, enabled: Boolean, accent: androidx.compose.ui.graphics.Color = MaterialTheme.colorScheme.primary, onValueChange: (String) -> Unit) {
    var editing by remember { mutableStateOf(TextFieldValue(value)) }
    val fieldValue = if (editing.text == value) editing else editing.copy(text = value,
        selection = TextRange(editing.selection.end.coerceAtMost(value.length)), composition = null)
    val style = MaterialTheme.typography.titleLarge.copy(fontSize = 26.sp, color = accent)
    OutlinedTextField(value = fieldValue, onValueChange = { proposed ->
        normalizeBalanceEdit(proposed)?.let { normalized ->
            editing = normalized
            onValueChange(normalized.text)
        }
    }, visualTransformation = RupiahVisualTransformation,
        placeholder = { Text("0", style = style, color = MaterialTheme.colorScheme.onSurfaceVariant) },
        prefix = { Text("Rp ", style = style) }, textStyle = style,
        isError = value.isNotEmpty() && OnboardingValidation.parseBalance(value)?.takeIf { it > 0 } == null,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        shape = MaterialTheme.shapes.medium, singleLine = true, enabled = enabled,
        modifier = Modifier.fillMaxWidth().heightIn(min = 64.dp))
}
