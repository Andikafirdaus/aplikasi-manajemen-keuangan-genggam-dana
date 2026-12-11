package com.genggamdana.ui.screens.login

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.genggamdana.R
import com.genggamdana.ui.theme.GenggamDanaTheme
import com.genggamdana.ui.theme.Navy

/**
 * Navy rounded-square logo card with a simple wallet vector illustration.
 * Placeholder identity artwork for the login screen; the navy surface stays
 * consistent in light and dark mode.
 */
@Composable
fun LoginLogo(modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier.size(88.dp),
        shape = MaterialTheme.shapes.extraLarge,
        color = Navy,
        contentColor = Color.White,
        tonalElevation = 0.dp,
        shadowElevation = 0.dp
    ) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_logo_wallet),
                contentDescription = stringResource(R.string.login_logo_description),
                modifier = Modifier.size(48.dp),
                tint = Color.Unspecified
            )
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun LoginLogoPreview() {
    GenggamDanaTheme(darkTheme = false) {
        LoginLogo()
    }
}
