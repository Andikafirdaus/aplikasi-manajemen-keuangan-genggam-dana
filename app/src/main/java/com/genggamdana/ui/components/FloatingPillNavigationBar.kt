package com.genggamdana.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.genggamdana.ui.navigation.MainDestination
import com.genggamdana.ui.theme.DanaSpacing
import com.genggamdana.ui.theme.Navy
import com.genggamdana.ui.theme.NavySelected

@Composable
fun FloatingPillNavigationBar(
    selectedDestination: MainDestination,
    onDestinationSelected: (MainDestination) -> Unit,
    modifier: Modifier = Modifier,
    destinations: List<MainDestination> = MainDestination.entries,
    tagPrefix: String = "nav_",
    homeLabel: String? = null
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = DanaSpacing.Large, vertical = DanaSpacing.Small),
        shape = RoundedCornerShape(50),
        color = Navy,
        contentColor = Color.White,
        shadowElevation = 4.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(6.dp)
                .selectableGroup(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            destinations.forEach { destination ->
                PillNavigationItem(
                    destination = destination,
                    selected = selectedDestination == destination,
                    onClick = { onDestinationSelected(destination) },
                    modifier = Modifier.weight(1f),
                    tagPrefix = tagPrefix,
                    homeLabel = homeLabel
                )
            }
        }
    }
}

@Composable
private fun PillNavigationItem(
    destination: MainDestination,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier,
    tagPrefix: String,
    homeLabel: String?
) {
    val isAdd = destination == MainDestination.Add
    val shape = RoundedCornerShape(28.dp)

    Column(
        modifier = modifier
            .testTag(tagPrefix + destination.name)
            .clip(shape)
            .background(if (selected) NavySelected else Color.Transparent)
            .selectable(
                selected = selected,
                onClick = onClick,
                role = Role.Tab
            )
            .heightIn(min = 64.dp)
            .padding(horizontal = 2.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(DanaSpacing.ExtraSmall)
    ) {
        Box(
            modifier = if (isAdd) {
                Modifier.size(34.dp).background(Color.White, CircleShape)
            } else {
                Modifier.size(34.dp)
            },
            contentAlignment = Alignment.Center
        ) {
            Icon(
                painter = painterResource(destination.iconRes),
                contentDescription = null,
                modifier = Modifier.size(23.dp),
                tint = if (isAdd) Navy else Color.White
            )
        }
        Text(
            text = if (destination == MainDestination.Home && homeLabel != null) homeLabel else stringResource(destination.labelRes),
            color = Color.White,
            style = MaterialTheme.typography.labelSmall,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}
