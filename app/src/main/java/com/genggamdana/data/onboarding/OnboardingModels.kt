package com.genggamdana.data.onboarding

import java.text.NumberFormat
import java.util.Locale

enum class WalletType(val value: String) { Bank("bank"), Ewallet("ewallet"), Cash("cash") }

data class WalletProvider(val id: String, val name: String, val type: WalletType)

object WalletCatalog {
    val providers = listOf(
        WalletProvider("bri", "BRI", WalletType.Bank),
        WalletProvider("bca", "BCA", WalletType.Bank),
        WalletProvider("bni", "BNI", WalletType.Bank),
        WalletProvider("mandiri", "Mandiri", WalletType.Bank),
        WalletProvider("seabank", "SeaBank", WalletType.Bank),
        WalletProvider("bank_jago", "Bank Jago", WalletType.Bank),
        WalletProvider("dana", "DANA", WalletType.Ewallet),
        WalletProvider("gopay", "GoPay", WalletType.Ewallet),
        WalletProvider("ovo", "OVO", WalletType.Ewallet),
        WalletProvider("shopeepay", "ShopeePay", WalletType.Ewallet),
        WalletProvider("linkaja", "LinkAja", WalletType.Ewallet),
        WalletProvider("cash", "Cash", WalletType.Cash)
    )
}

data class OnboardingDraft(
    val displayName: String = "",
    val selected: Set<String> = setOf("cash"),
    val balances: Map<String, String> = mapOf("cash" to "0")
) {
    val wallets: List<WalletProvider> get() = WalletCatalog.providers.filter { it.id in selected }
}

data class InitialWallet(val providerId: String, val type: WalletType, val openingBalance: Long, val active: Boolean = true)
data class OnboardingSubmission(val displayName: String, val wallets: List<InitialWallet>)
data class BalanceTotals(val digital: Long, val cash: Long, val overall: Long)

object OnboardingValidation {
    fun validName(name: String): Boolean = name.trim().isNotEmpty() && name.trim().length <= 60

    fun parseBalance(input: String): Long? = if (input.isNotEmpty() && input.all { it in '0'..'9' }) {
        input.toLongOrNull()
    } else null

    fun totals(wallets: List<InitialWallet>): BalanceTotals {
        var digital = 0L
        var cash = 0L
        wallets.forEach {
            require(it.openingBalance >= 0)
            if (it.type == WalletType.Cash) cash = Math.addExact(cash, it.openingBalance)
            else digital = Math.addExact(digital, it.openingBalance)
        }
        return BalanceTotals(digital, cash, Math.addExact(digital, cash))
    }

    fun submission(draft: OnboardingDraft): OnboardingSubmission {
        require(validName(draft.displayName))
        require("cash" in draft.selected)
        require(draft.selected.all { id -> WalletCatalog.providers.any { it.id == id } })
        val wallets = draft.wallets.map {
            InitialWallet(it.id, it.type, requireNotNull(parseBalance(draft.balances[it.id].orEmpty())))
        }
        totals(wallets)
        return OnboardingSubmission(draft.displayName.trim(), wallets)
    }

    fun validate(submission: OnboardingSubmission) {
        require(validName(submission.displayName))
        require(submission.wallets.map { it.providerId }.distinct().size == submission.wallets.size)
        require(submission.wallets.any { it.providerId == "cash" && it.type == WalletType.Cash })
        submission.wallets.forEach { wallet ->
            require(WalletCatalog.providers.any { it.id == wallet.providerId && it.type == wallet.type })
        }
        totals(submission.wallets)
    }
}

fun rupiah(value: Long): String = "Rp " + NumberFormat.getIntegerInstance(Locale.forLanguageTag("id-ID")).format(value)
