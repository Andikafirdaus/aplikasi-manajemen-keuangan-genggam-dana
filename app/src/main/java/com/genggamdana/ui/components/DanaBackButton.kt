package com.genggamdana.ui.components

import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import com.genggamdana.R

@Composable
fun DanaBackButton(onBack: () -> Unit, enabled: Boolean = true) {
    IconButton(onClick = onBack, enabled = enabled) {
        Icon(painterResource(R.drawable.ic_arrow_back), contentDescription = stringResource(R.string.tx_back))
    }
}
