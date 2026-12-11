package com.genggamdana.ui.onboarding

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.genggamdana.R
import com.genggamdana.data.onboarding.*
import com.genggamdana.ui.components.DanaCard
import com.genggamdana.ui.components.DanaPrimaryButton
import com.genggamdana.ui.theme.DanaSpacing
import com.genggamdana.ui.theme.GenggamDanaTheme

@Composable
fun OnboardingScreen(
    state: OnboardingUiState,
    onName: (String) -> Unit,
    onToggle: (String) -> Unit,
    onBalance: (String, String) -> Unit,
    onNext: () -> Unit,
    onBack: () -> Unit,
    onSave: () -> Unit,
    onRetry: () -> Unit,
    onLogout: () -> Unit
) {
    BackHandler(enabled = state.step > 1 || state.saving) { if (!state.saving) onBack() }
    Surface(color = MaterialTheme.colorScheme.background, modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier.fillMaxSize().safeDrawingPadding().imePadding()
                .verticalScroll(rememberScrollState()).padding(DanaSpacing.ScreenHorizontal),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Column(
                modifier = Modifier.widthIn(max = 560.dp).fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(DanaSpacing.Large)
            ) {
                Text(stringResource(R.string.onboarding_title), style = MaterialTheme.typography.headlineMedium,
                    modifier = Modifier.testTag("onboarding_title"))
                when (state.phase) {
                    OnboardingPhase.Checking -> {
                        CircularProgressIndicator(modifier = Modifier.testTag("onboarding_loading"))
                        Text(stringResource(R.string.onboarding_checking))
                    }
                    OnboardingPhase.CheckError -> {
                        Text(stringResource(R.string.onboarding_check_error), modifier = Modifier.testTag("onboarding_error"))
                        DanaPrimaryButton(stringResource(R.string.onboarding_retry), onRetry,
                            modifier = Modifier.testTag("onboarding_retry"))
                    }
                    OnboardingPhase.Editing -> {
                        Text(stringResource(R.string.onboarding_progress, state.step), style = MaterialTheme.typography.labelLarge)
                        LinearProgressIndicator(progress = { state.step / 4f }, modifier = Modifier.fillMaxWidth())
                        Text(stringResource(stepTitle(state.step)), style = MaterialTheme.typography.titleLarge)
                        StepContent(state, onName, onToggle, onBalance)
                        state.error?.let {
                            Text(stringResource(errorMessage(it)), color = MaterialTheme.colorScheme.error,
                                modifier = Modifier.testTag("onboarding_error"))
                        }
                        if (state.step > 1) OutlinedButton(onClick = onBack, enabled = !state.saving,
                            modifier = Modifier.fillMaxWidth().testTag("onboarding_back")) {
                            Text(stringResource(R.string.onboarding_back))
                        }
                        DanaPrimaryButton(
                            text = stringResource(if (state.step == 4) R.string.onboarding_save else R.string.onboarding_next),
                            onClick = if (state.step == 4) onSave else onNext, loading = state.saving,
                            modifier = Modifier.fillMaxWidth().testTag("onboarding_next")
                        )
                    }
                    OnboardingPhase.Complete -> Unit
                }
                TextButton(onClick = onLogout, enabled = !state.saving,
                    modifier = Modifier.testTag("onboarding_logout")) { Text(stringResource(R.string.auth_logout)) }
                Spacer(Modifier.height(DanaSpacing.Large))
            }
        }
    }
}


@Composable
private fun StepContent(state: OnboardingUiState, onName: (String) -> Unit,
    onToggle: (String) -> Unit, onBalance: (String, String) -> Unit) {
    when (state.step) {
        1 -> OutlinedTextField(
            value = state.draft.displayName, onValueChange = onName,
            label = { Text(stringResource(R.string.onboarding_name)) },
            supportingText = { Text(stringResource(R.string.onboarding_name_hint)) },
            isError = state.error == OnboardingError.InvalidName,
            enabled = !state.saving, singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("onboarding_name")
        )
        2 -> ProviderSelection(state.draft, onToggle)
        3 -> state.draft.wallets.forEach { provider ->
            val input = state.draft.balances[provider.id].orEmpty()
            OutlinedTextField(
                value = input, onValueChange = { onBalance(provider.id, it) },
                label = { Text(provider.name) }, prefix = { Text("Rp ") },
                supportingText = { Text(OnboardingValidation.parseBalance(input)?.let(::rupiah)
                    ?: stringResource(R.string.onboarding_balance_hint)) },
                isError = OnboardingValidation.parseBalance(input) == null,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true, enabled = !state.saving,
                modifier = Modifier.fillMaxWidth().testTag("balance_" + provider.id)
            )
        }
        4 -> Confirmation(state.draft)
    }
}

@Composable
private fun ProviderSelection(draft: OnboardingDraft, onToggle: (String) -> Unit) {
    WalletType.entries.forEach { type ->
        Text(stringResource(when (type) {
            WalletType.Bank -> R.string.onboarding_bank
            WalletType.Ewallet -> R.string.onboarding_ewallet
            WalletType.Cash -> R.string.onboarding_cash
        }), style = MaterialTheme.typography.titleMedium)
        WalletCatalog.providers.filter { it.type == type }.forEach { provider ->
            DanaCard(modifier = Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    // Letter tile is a placeholder, not an unofficial provider logo.
                    Surface(shape = MaterialTheme.shapes.small, color = MaterialTheme.colorScheme.secondaryContainer) {
                        Text(provider.name.take(1), modifier = Modifier.padding(DanaSpacing.Medium))
                    }
                    Text(provider.name, modifier = Modifier.weight(1f).padding(start = DanaSpacing.Medium))
                    Checkbox(checked = provider.id in draft.selected,
                        onCheckedChange = { onToggle(provider.id) }, enabled = provider.id != "cash",
                        modifier = Modifier.testTag("provider_" + provider.id))
                }
            }
        }
    }
    Text(stringResource(R.string.onboarding_cash_hint), style = MaterialTheme.typography.bodySmall)
}

@Composable
private fun Confirmation(draft: OnboardingDraft) {
    val submission = OnboardingValidation.submission(draft)
    val totals = OnboardingValidation.totals(submission.wallets)
    DanaCard(modifier = Modifier.fillMaxWidth()) {
        Text(submission.displayName, style = MaterialTheme.typography.titleLarge)
        submission.wallets.forEach { wallet ->
            val provider = WalletCatalog.providers.first { it.id == wallet.providerId }
            Text(provider.name + ": " + rupiah(wallet.openingBalance))
        }
        HorizontalDivider(modifier = Modifier.padding(vertical = DanaSpacing.Medium))
        Text(stringResource(R.string.onboarding_total_digital, rupiah(totals.digital)))
        Text(stringResource(R.string.onboarding_total_cash, rupiah(totals.cash)))
        Text(stringResource(R.string.onboarding_total, rupiah(totals.overall)),
            style = MaterialTheme.typography.titleMedium, modifier = Modifier.testTag("onboarding_total"))
    }
}

private fun stepTitle(step: Int): Int = when (step) {
    1 -> R.string.onboarding_profile
    2 -> R.string.onboarding_sources
    3 -> R.string.onboarding_balances
    else -> R.string.onboarding_confirmation
}

private fun errorMessage(error: OnboardingError): Int = when (error) {
    OnboardingError.CheckFailed -> R.string.onboarding_check_error
    OnboardingError.SaveFailed -> R.string.onboarding_save_error
    OnboardingError.InvalidName -> R.string.onboarding_name_hint
    OnboardingError.InvalidBalance -> R.string.onboarding_balance_error
}

@Preview(showBackground = true, widthDp = 360, heightDp = 800)
@Composable
private fun OnboardingLightPreview() { GenggamDanaTheme(darkTheme = false) { OnboardingPreviewContent() } }

@Preview(showBackground = true, widthDp = 360, heightDp = 800)
@Composable
private fun OnboardingDarkPreview() { GenggamDanaTheme(darkTheme = true) { OnboardingPreviewContent() } }

@Composable
private fun OnboardingPreviewContent() {
    OnboardingScreen(OnboardingUiState(phase = OnboardingPhase.Editing), {}, {}, { _, _ -> }, {}, {}, {}, {}, {})
}
