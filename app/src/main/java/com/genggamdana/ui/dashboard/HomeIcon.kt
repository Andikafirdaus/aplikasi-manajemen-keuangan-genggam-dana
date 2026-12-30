package com.genggamdana.ui.dashboard

import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

// Local 24-unit line icons; no emoji, network assets, or changes to the shared icon catalog.
private val iconPaths = mapOf(
    "refresh" to "M20 10A8 8 0 1 0 20 14 M20 4V10H14",
    "income" to "M18 6L6 18 M6 9V18H15",
    "expense" to "M6 18L18 6 M9 6H18V15",
)

@Composable
internal fun HomeIcon(id: String, tint: Color, label: String? = null) {
    val path = remember(id) { PathParser().parsePathString(iconPaths.getValue(id)).toPath() }
    Canvas(Modifier.size(20.dp).then(if (label == null) Modifier else Modifier.semantics { contentDescription = label })) {
        scale(size.width / 24f, size.height / 24f, pivot = androidx.compose.ui.geometry.Offset.Zero) {
            drawPath(path, tint, style = Stroke(width = 1.9f, cap = androidx.compose.ui.graphics.StrokeCap.Round,
                join = androidx.compose.ui.graphics.StrokeJoin.Round))
        }
    }
}

@Composable
internal fun HomeCategoryIcon(type: String, category: String = type, size: Dp = 36.dp) {
    val palette = homeColors()
    val (tint, background) = when (type) {
        "income" -> palette.income to palette.incomeBackground
        "expense" -> palette.expense to palette.expenseBackground
        else -> palette.action to palette.transferBackground
    }
    Box(Modifier.size(size).background(background, RoundedCornerShape(10.dp)), contentAlignment = Alignment.Center) {
        if (category == type && type in setOf("income", "expense")) HomeIcon(type, tint)
        else com.genggamdana.ui.components.CategoryVector(type, category, tint, Modifier.size(20.dp))
    }
}
