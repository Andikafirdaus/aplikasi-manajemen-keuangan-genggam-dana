package com.genggamdana.ui.components

import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

internal enum class SkeletonLayout { Dashboard, History, Statistics }

@Composable
internal fun FinanceSkeleton(layout: SkeletonLayout, modifier: Modifier = Modifier) {
    val transition = rememberInfiniteTransition(label = "skeleton")
    val phase by transition.animateFloat(-1f, 2f, infiniteRepeatable(tween(1400, easing = LinearEasing)), label = "shimmer")
    val shade = MaterialTheme.colorScheme.surfaceVariant
    val highlight = MaterialTheme.colorScheme.surface
    @Composable fun Block(mod: Modifier) {
        Box(mod.background(Brush.linearGradient(listOf(shade, highlight, shade),
            start = Offset(phase * 600f - 210f, 0f), end = Offset(phase * 600f + 210f, 180f)), MaterialTheme.shapes.medium))
    }
    Column(modifier.fillMaxWidth().semantics { contentDescription = "Memuat data" }, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (layout == SkeletonLayout.Dashboard) Block(Modifier.fillMaxWidth().height(144.dp))
        if (layout != SkeletonLayout.History) Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            repeat(2) { Block(Modifier.weight(1f).height(72.dp)) }
        }
        if (layout == SkeletonLayout.Statistics) Block(Modifier.fillMaxWidth().height(152.dp))
        repeat(4) {
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
                Block(Modifier.size(36.dp))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Block(Modifier.fillMaxWidth(.7f).height(12.dp))
                    Block(Modifier.fillMaxWidth(.45f).height(10.dp))
                }
                Block(Modifier.width(72.dp).height(14.dp))
            }
        }
    }
}
