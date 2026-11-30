package com.hemant.myfeed.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.hemant.myfeed.data.Article
import com.hemant.myfeed.data.isBreaking
import com.hemant.myfeed.data.leadSummary
import com.hemant.myfeed.data.timeAgo
import java.time.Instant
import kotlin.random.Random

const val MASTHEAD = "Simply Syndicated"

/** Settings → Colour photographs: every picture keeps its original colours. */
val LocalColorPhotos = compositionLocalOf { false }

private fun speckleTile(size: Int, dots: Int, seed: Int, radius: (Random) -> Float, alpha: (Random) -> Float): ImageBitmap {
    val bitmap = ImageBitmap(size, size)
    val canvas = Canvas(bitmap)
    val paint = Paint()
    val random = Random(seed)
    repeat(dots) {
        paint.color = Color.Black.copy(alpha = alpha(random))
        canvas.drawCircle(Offset(random.nextFloat() * size, random.nextFloat() * size), radius(random), paint)
    }
    return bitmap
}

private val grainTile by lazy { speckleTile(128, 1400, 7, { .3f + it.nextFloat() * .8f }, { it.nextFloat() * .07f }) }
private val halftoneTile by lazy {
    ImageBitmap(6, 6).also { Canvas(it).drawCircle(Offset(3f, 3f), 1.4f, Paint().apply { color = Color.Black }) }
}

/** Newsprint grain behind content, tinted with the ink colour so it works on both editions. */
fun Modifier.paperGrain(ink: Color) = drawWithCache {
    val brush = ShaderBrush(ImageShader(grainTile, TileMode.Repeated, TileMode.Repeated))
    val tint = ColorFilter.tint(ink, BlendMode.SrcIn)
    onDrawBehind { drawRect(brush, colorFilter = tint) }
}

/** Classic 2px + 1px ink rule. */
@Composable
fun DoubleRule(modifier: Modifier = Modifier, color: Color = MaterialTheme.colorScheme.onBackground) {
    Column(modifier.fillMaxWidth()) {
        Box(Modifier.fillMaxWidth().height(2.dp).background(color))
        Spacer(Modifier.height(2.dp))
        Box(Modifier.fillMaxWidth().height(1.dp).background(color))
    }
}

@Composable
fun DashedRule(modifier: Modifier = Modifier) {
    val color = MaterialTheme.colorScheme.outline.copy(alpha = .6f)
    Canvas(modifier.fillMaxWidth().height(1.dp)) {
        drawLine(color, Offset(0f, center.y), Offset(size.width, center.y), 1.dp.toPx(),
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 3.dp.toPx())))
    }
}

@Composable
fun VerticalRule(modifier: Modifier = Modifier) {
    Box(modifier.fillMaxHeight().width(1.dp).background(MaterialTheme.colorScheme.outline.copy(alpha = .6f)))
}

/** Ink rule in the gap left of an item in a column layout; clip the grid so the first column's rule falls outside. */
@Composable
fun Modifier.columnRule(gap: Dp): Modifier {
    val color = MaterialTheme.colorScheme.outline.copy(alpha = .6f)
    return drawBehind {
        val x = -gap.toPx() / 2
        drawLine(color, Offset(x, 0f), Offset(x, size.height), 1.dp.toPx())
    }
}

/** Crimson stamp for BREAKING / LIVE RSS; outlined for quieter labels. */
@Composable
fun Stamp(text: String, modifier: Modifier = Modifier, filled: Boolean = true) {
    val crimson = MaterialTheme.colorScheme.primary
    val shape = RoundedCornerShape(2.dp)
    Text(text.uppercase(), style = MaterialTheme.typography.labelSmall, maxLines = 1,
        color = if (filled) MaterialTheme.colorScheme.onPrimary else crimson,
        modifier = modifier.background(if (filled) crimson else Color.Transparent, shape)
            .border(1.dp, crimson, shape).padding(horizontal = 6.dp, vertical = 2.dp))
}

@Composable
fun Kicker(text: String, modifier: Modifier = Modifier) {
    Text(text.uppercase(), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary,
        maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = modifier)
}

@Composable
fun Masthead(compact: Boolean, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(MASTHEAD, style = if (compact) MaterialTheme.typography.displayMedium else MaterialTheme.typography.displayLarge,
            textAlign = TextAlign.Center, maxLines = 1, modifier = Modifier.semantics { heading() })
        Text("TRUTH · INK · INDEPENDENCE", style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

// Luminance with a little extra contrast, warmed towards sepia like an old press photograph.
private val halftoneFilter = run {
    val c = 1.3f
    val offset = -38f
    fun row(tint: Float) = floatArrayOf(.299f * c * tint, .587f * c * tint, .114f * c * tint, 0f, offset * tint)
    ColorFilter.colorMatrix(ColorMatrix(row(1.07f) + row(1f) + row(.88f) + floatArrayOf(0f, 0f, 0f, 1f, 0f)))
}

/** Black-and-white halftone photo with a vignette; slowly drifts unless motion is reduced.
 *  `fit` shows the whole picture at its own shape (comic strips) instead of cropping to the given height.
 *  `color` keeps the original colours with no halftone or vignette (comic strips, or every photo when the reader asks). */
@Composable
fun HalftoneImage(url: String, modifier: Modifier = Modifier, animate: Boolean = false, fit: Boolean = false, color: Boolean = false) {
    val color = color || LocalColorPhotos.current
    val scale = if (animate) rememberInfiniteTransition("photo").animateFloat(1f, 1.08f,
        infiniteRepeatable(tween(12_000, easing = LinearEasing), RepeatMode.Reverse), "drift").value else 1f
    Box(modifier.clipToBounds().background(MaterialTheme.colorScheme.surfaceVariant)
        .border(1.dp, MaterialTheme.colorScheme.onBackground.copy(alpha = .7f))
        .drawWithContent {
            drawContent()
            if (color) return@drawWithContent
            drawRect(ShaderBrush(ImageShader(halftoneTile, TileMode.Repeated, TileMode.Repeated)), alpha = .16f)
            drawRect(Brush.radialGradient(listOf(Color.Transparent, Color.Black.copy(alpha = .38f)),
                center, size.maxDimension * .72f))
        }) {
        AsyncImage(model = url, contentDescription = null, colorFilter = if (color) null else halftoneFilter,
            contentScale = if (fit) ContentScale.FillWidth else ContentScale.Crop,
            modifier = (if (fit) Modifier.fillMaxWidth() else Modifier.fillMaxSize()).graphicsLayer { scaleX = scale; scaleY = scale })
    }
}

/** Paragraph whose first letter drops two lines, with the text wrapping back under it. */
@Composable
fun DropCapText(text: String, modifier: Modifier = Modifier, style: TextStyle = MaterialTheme.typography.bodyLarge,
                color: Color = MaterialTheme.colorScheme.onBackground) {
    if (text.length < 40) { Text(text, modifier, style = style, color = color); return }
    val capStyle = style.copy(fontFamily = BodyFont, fontWeight = FontWeight.Bold,
        fontSize = (style.lineHeight.value * 1.75f).sp, lineHeight = (style.lineHeight.value * 2f).sp)
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val cap = text.take(1)
        val rest = text.drop(1)
        val gap = 6.dp
        val capWidth = remember(cap, capStyle) { measurer.measure(cap, capStyle).size.width } + with(density) { gap.roundToPx() }
        val sideWidth = (constraints.maxWidth - capWidth).coerceAtLeast(1)
        val split = remember(rest, sideWidth, style) {
            val layout = measurer.measure(rest, style, constraints = Constraints(maxWidth = sideWidth))
            if (layout.lineCount > 2) layout.getLineEnd(1) else rest.length
        }
        Column {
            Row {
                Text(cap, style = capStyle, color = color, modifier = Modifier.padding(end = gap))
                Text(rest.take(split).trimEnd(), style = style, color = color)
            }
            if (split < rest.length) Text(rest.drop(split).trimStart(), style = style, color = color)
        }
    }
}

@Composable
fun Byline(article: Article, now: Instant, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text("via ${article.source}", style = MaterialTheme.typography.bodySmall, fontStyle = FontStyle.Italic,
            color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false))
        val age = timeAgo(article.published, now)
        if (age.isNotEmpty()) Text("  ·  $age", style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
    }
}

@Composable
fun LeadStory(article: Article, now: Instant, imageHeight: Dp, animate: Boolean, onOpen: () -> Unit, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth().clickable(onClickLabel = "Read story", onClick = onOpen).padding(vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (isBreaking(article.published, now)) Stamp("Breaking") else Kicker(article.category)
        Text(article.title.uppercase(), style = if (article.title.length > 70) MaterialTheme.typography.headlineMedium
            else MaterialTheme.typography.headlineLarge)
        if (article.image.isNotEmpty()) HalftoneImage(article.image, Modifier.fillMaxWidth().height(imageHeight), animate)
        Byline(article, now)
        if (article.summary.isNotBlank()) DropCapText(leadSummary(article.summary))
    }
}

@Composable
fun StoryCard(article: Article, now: Instant, showImage: Boolean, onOpen: () -> Unit, modifier: Modifier = Modifier) {
    Column(modifier.clickable(onClickLabel = "Read story", onClick = onOpen).padding(vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            if (isBreaking(article.published, now)) Stamp("Breaking")
            Kicker(article.category)
        }
        Text(article.title, style = MaterialTheme.typography.titleLarge, maxLines = 4, overflow = TextOverflow.Ellipsis)
        if (showImage && article.image.isNotEmpty()) HalftoneImage(article.image, Modifier.fillMaxWidth().height(110.dp))
        if (article.summary.isNotBlank()) Text(article.summary, style = MaterialTheme.typography.bodySmall, maxLines = 4,
            overflow = TextOverflow.Ellipsis, color = MaterialTheme.colorScheme.onBackground.copy(alpha = .85f))
        Byline(article, now)
    }
}

/** One line of the News Wire ticker. */
@Composable
fun WireItem(article: Article, now: Instant, onOpen: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClickLabel = "Read story", onClick = onOpen).padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("●", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelSmall,
            modifier = Modifier.padding(top = 3.dp))
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(article.title, style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Byline(article, now)
        }
    }
}
