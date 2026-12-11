package com.genggamdana.onboarding

import com.genggamdana.data.onboarding.*
import org.junit.Assert.*
import org.junit.Test

class OnboardingValidationTest {
    @Test fun catalogHasStableUniqueIdsAndCash() {
        assertEquals(listOf("bri", "bca", "bni", "mandiri", "seabank", "bank_jago", "dana", "gopay", "ovo", "shopeepay", "linkaja", "cash"),
            WalletCatalog.providers.map { it.id })
        assertEquals(12, WalletCatalog.providers.map { it.id }.distinct().size)
    }

    @Test fun namesAndIntegerBalancesAreValidated() {
        assertFalse(OnboardingValidation.validName("   "))
        assertFalse(OnboardingValidation.validName("a".repeat(61)))
        assertTrue(OnboardingValidation.validName("a".repeat(60)))
        for (invalid in listOf("", "-1", "+1", "1.5", "1,000", "abc", " 1", "9223372036854775808")) {
            assertNull(OnboardingValidation.parseBalance(invalid))
        }
        assertEquals(0L, OnboardingValidation.parseBalance("0"))
        assertEquals(Long.MAX_VALUE, OnboardingValidation.parseBalance(Long.MAX_VALUE.toString()))
    }

    @Test fun cashOnlyAndMultipleDigitalWalletTotals() {
        val cash = OnboardingValidation.submission(OnboardingDraft(displayName = "Nama"))
        assertEquals(listOf("cash"), cash.wallets.map { it.providerId })
        assertEquals(BalanceTotals(0, 0, 0), OnboardingValidation.totals(cash.wallets))
        val result = OnboardingValidation.submission(OnboardingDraft(" Nama ", setOf("bri", "bca", "dana", "cash"),
            mapOf("bri" to "100", "bca" to "200", "dana" to "300", "cash" to "400")))
        assertEquals("Nama", result.displayName)
        assertEquals(BalanceTotals(600, 400, 1000), OnboardingValidation.totals(result.wallets))
        assertEquals("Rp 1.000", rupiah(1000))
    }

    @Test fun totalOverflowIsRejected() {
        assertThrows(ArithmeticException::class.java) {
            OnboardingValidation.submission(OnboardingDraft("Nama", setOf("bri", "cash"),
                mapOf("bri" to Long.MAX_VALUE.toString(), "cash" to "1")))
        }
    }

    @Test fun missingCashUnknownProviderAndDuplicatesAreRejected() {
        assertThrows(IllegalArgumentException::class.java) {
            OnboardingValidation.submission(OnboardingDraft("Nama", setOf("unknown", "cash")))
        }
        assertThrows(IllegalArgumentException::class.java) {
            OnboardingValidation.validate(OnboardingSubmission("Nama", emptyList()))
        }
        val cash = InitialWallet("cash", WalletType.Cash, 0)
        assertThrows(IllegalArgumentException::class.java) {
            OnboardingValidation.validate(OnboardingSubmission("Nama", listOf(cash, cash)))
        }
    }
}
