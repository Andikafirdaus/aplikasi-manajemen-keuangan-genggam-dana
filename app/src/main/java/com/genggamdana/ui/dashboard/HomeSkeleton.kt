package com.genggamdana.ui.dashboard

import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

@Composable
internal fun HomeSkeleton(modifier: Modifier = Modifier) {
    val palette = homeColors()
    val transition = rememberInfiniteTransition(label = "Beranda skeleton")
    val phase by transition.animateFloat(-1f, 2f, infiniteRepeatable(tween(1400, easing = LinearEasing)), label = "shimmer")
    @Composable fun Placeholder(mod: Modifier) {
        Box(mod.background(Brush.linearGradient(listOf(palette.track, palette.surface, palette.track),
            start = Offset(phase * 520f, 0f), end = Offset(phase * 520f + 320f, 150f)), RoundedCornerShape(8.dp)))
    }
    @Composable fun Rows(titleWidth: Int, rows: Int, rowHeight: Int) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Placeholder(Modifier.width(titleWidth.dp).height(20.dp))
            HomeCard {
                repeat(rows) { index ->
                    if (index > 0) HomeDivider()
                    Row(Modifier.fillMaxWidth().height(rowHeight.dp).padding(horizontal = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Placeholder(Modifier.size(36.dp))
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Placeholder(Modifier.fillMaxWidth(.7f).height(12.dp))
                            Placeholder(Modifier.fillMaxWidth(.55f).height(10.dp))
                        }
                        Placeholder(Modifier.width(65.dp).height(14.dp))
                    }
                }
            }
        }
    }
    Column(modifier.fillMaxWidth().semantics { contentDescription = "Memuat Beranda" }, verticalArrangement = Arrangement.spacedBy(20.dp)) {
        HomeCard {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Placeholder(Modifier.width(76.dp).height(16.dp))
                Placeholder(Modifier.fillMaxWidth(.65f).height(34.dp))
                HomeDivider()
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    repeat(2) { Placeholder(Modifier.weight(1f).height(33.dp)) }
                }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            repeat(2) { index ->
                HomeCard(Modifier.weight(1f)) {
                    Row(Modifier.padding(12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Placeholder(Modifier.size(28.dp))
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                            Placeholder(Modifier.fillMaxWidth(if (index == 0) .8f else 1f).height(15.dp))
                            Placeholder(Modifier.fillMaxWidth().height(20.dp))
                            Placeholder(Modifier.fillMaxWidth(.55f).height(10.dp))
                        }
                    }
                }
            }
        }
        Rows(110, 3, 56)
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Placeholder(Modifier.width(145.dp).height(20.dp))
            HomeCard {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Placeholder(Modifier.fillMaxWidth(.7f).height(22.dp))
                    Placeholder(Modifier.fillMaxWidth().height(6.dp))
                    Placeholder(Modifier.fillMaxWidth(.48f).height(18.dp))
                }
            }
        }
        Rows(145, 4, 60)
    }
}
