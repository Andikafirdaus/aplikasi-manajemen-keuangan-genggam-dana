package com.genggamdana.ui.onboarding

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import com.genggamdana.R
import com.genggamdana.data.onboarding.OnboardingValidation
import com.genggamdana.data.onboarding.WalletProvider
import com.genggamdana.data.onboarding.rupiah

@Composable
internal fun OpeningBalanceField(
    provider: WalletProvider,
    input: String,
    enabled: Boolean,
    onBalance: (String, String) -> Unit
) {
    // Keep raw-digit selection locally; balances in the ViewModel remain plain strings.
    var editing by remember(provider.id) { mutableStateOf(TextFieldValue(input)) }
    val fieldValue = if (editing.text == input) editing else editing.copy(
        text = input,
        selection = androidx.compose.ui.text.TextRange(editing.selection.end.coerceAtMost(input.length)),
        composition = null
    )
    OutlinedTextField(
        value = fieldValue,
        onValueChange = { proposed ->
            normalizeBalanceEdit(proposed)?.let { normalized ->
                editing = normalized
                onBalance(provider.id, normalized.text)
            }
        },
        visualTransformation = RupiahVisualTransformation,
        label = { Text(provider.name) }, prefix = { Text("Rp ") },
        supportingText = { Text(OnboardingValidation.parseBalance(input)?.let(::rupiah)
            ?: stringResource(R.string.onboarding_balance_hint)) },
        isError = OnboardingValidation.parseBalance(input) == null,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        singleLine = true, enabled = enabled,
        modifier = Modifier.fillMaxWidth().testTag("balance_" + provider.id)
    )
}
