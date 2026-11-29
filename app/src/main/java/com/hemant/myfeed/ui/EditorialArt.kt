package com.hemant.myfeed.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp

/** Local vector artwork: a deliberate editorial cover, never a fake news photograph. */
@Composable
fun EditorialArt(category: String, index: Int, modifier: Modifier = Modifier) {
    val palettes = listOf(Color(0xFF5C5346), Color(0xFF3E3A33), Color(0xFF6E4B3A), Color(0xFF4B4A3F))
    val base = palettes[index % palettes.size]
    Box(modifier.background(base)) {
        Canvas(Modifier.fillMaxSize()) {
            val radius = size.height * .75f
            val center = Offset(size.width * .78f, size.height * .52f)
            drawCircle(Color(0xFFE5DDAC).copy(alpha = .16f), radius, center)
            drawCircle(Color(0xFFE5DDAC).copy(alpha = .65f), radius * .78f, center, style = Stroke(1.5.dp.toPx()))
            for (factor in listOf(.25f, .50f)) {
                drawOval(Color.White.copy(alpha = .25f),
                    topLeft = Offset(center.x - radius * factor, center.y - radius * .78f),
                    size = Size(radius * factor * 2, radius * 1.56f), style = Stroke(1.dp.toPx()))
            }
            for (dy in listOf(-.35f, 0f, .35f)) {
                drawLine(Color.White.copy(alpha = .23f),
                    Offset(center.x - radius * .69f, center.y + radius * dy),
                    Offset(center.x + radius * .69f, center.y + radius * dy), strokeWidth = 1.dp.toPx())
            }
            drawCircle(Color(0xFFF0D28B), 7.dp.toPx(), Offset(center.x - radius * .35f, center.y - radius * .3f))
        }
        Column(Modifier.align(Alignment.BottomStart).padding(24.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("THE BIG PICTURE", style = MaterialTheme.typography.labelSmall, color = Color(0xFFE8DEB7))
            Text(category, style = MaterialTheme.typography.headlineLarge, color = Color.White)
        }
    }
}
