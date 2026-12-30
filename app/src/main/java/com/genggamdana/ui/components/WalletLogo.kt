package com.genggamdana.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.genggamdana.R
import com.genggamdana.data.onboarding.WalletCatalog
import com.genggamdana.data.onboarding.WalletType

/** Only assets with documented provenance are listed here; see WALLET_LOGO_SOURCES.md. */
@DrawableRes
internal fun walletBrandLogo(providerId: String): Int? = when (providerId) {
    "bri" -> R.drawable.logo_bri
    "bca" -> R.drawable.logo_bca
    "bni" -> R.drawable.logo_bni
    "mandiri" -> R.drawable.logo_mandiri
    "seabank" -> R.drawable.logo_seabank
    "bank_jago" -> R.drawable.logo_bank_jago
    "dana" -> R.drawable.logo_dana
    "ovo" -> R.drawable.logo_ovo
    else -> null
}

@DrawableRes
internal fun walletFallbackIcon(providerId: String): Int = when (WalletCatalog.providers.firstOrNull { it.id == providerId }?.type) {
    WalletType.Cash -> R.drawable.ic_finance_cash
    WalletType.Bank -> R.drawable.ic_finance_bank
    else -> R.drawable.ic_logo_wallet
}

@Composable
internal fun WalletLogo(providerId: String, modifier: Modifier = Modifier, size: Dp = 36.dp) {
    val brand = walletBrandLogo(providerId)
    val colors = MaterialTheme.colorScheme
    Box(modifier.size(size).clip(RoundedCornerShape(10.dp))
        .background(if (brand != null) Color(0xFFF5F7FA) else colors.secondaryContainer),
        contentAlignment = Alignment.Center) {
        if (brand != null) {
            Image(painterResource(brand), contentDescription = null,
                modifier = Modifier.fillMaxSize().padding(4.dp), contentScale = ContentScale.Fit)
        } else {
            Icon(painterResource(walletFallbackIcon(providerId)), contentDescription = null,
                modifier = Modifier.size(20.dp), tint = colors.onSecondaryContainer)
        }
    }
}
