package com.hemant.myfeed.ui

import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.text.style.TextOverflow
import com.hemant.myfeed.data.Article
import com.hemant.myfeed.data.isComics
import kotlinx.coroutines.launch
import kotlin.math.absoluteValue

/** Gesture position drives the hinge, so reversing or cancelling a swipe reverses the flip. */
@Composable
fun PageFlipReader(
    articles: List<Article>, savedUrls: Set<String>, reduceMotion: Boolean,
    onSave: (Article) -> Unit, onOpen: (Article) -> Unit, onShare: (Article) -> Unit,
    modifier: Modifier = Modifier, initialPage: Int = 0,
) {
    if (articles.isEmpty()) return
    val pager = rememberPagerState(initialPage = initialPage.coerceIn(0, articles.lastIndex), pageCount = { articles.size })
    val scope = rememberCoroutineScope()
    val direction = if (LocalLayoutDirection.current == LayoutDirection.Rtl) -1f else 1f
    Column(modifier) {
        HorizontalPager(
            state = pager, key = { articles[it].url }, beyondViewportPageCount = 1,
            modifier = Modifier.weight(1f).fillMaxWidth().testTag("storyPager"),
        ) { page ->
            Box(Modifier.fillMaxSize().zIndex(if (page == pager.currentPage) 1f else 0f).graphicsLayer {
                val offset = ((pager.currentPage - page) + pager.currentPageOffsetFraction).coerceIn(-1f, 1f)
                val amount = offset.absoluteValue
                if (!reduceMotion) {
                    // Cancel the pager translation and turn each sheet around its book edge.
                    translationX = offset * size.width * direction
                    rotationY = -90f * offset * direction
                    transformOrigin = TransformOrigin(if (offset * direction >= 0f) 0f else 1f, .5f)
                    cameraDistance = 18 * density
                    alpha = if (amount >= .999f) 0f else 1f
                    clip = true
                    shape = RoundedCornerShape(4.dp)
                }
            }.drawWithContent {
                drawContent()
                val amount = ((pager.currentPage - page) + pager.currentPageOffsetFraction).absoluteValue.coerceIn(0f, 1f)
                if (!reduceMotion) drawRect(Brush.horizontalGradient(listOf(
                    Color.Black.copy(alpha = amount * .24f), Color.Transparent,
                    Color.Black.copy(alpha = amount * .10f))))
            }.padding(horizontal = 4.dp)) {
                StorySheet(articles[page], page, savedUrls.contains(articles[page].url), onSave, onOpen, onShare)
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween) {
            TextButton(enabled = pager.currentPage > 0 && !pager.isScrollInProgress, onClick = {
                scope.launch {
                    if (reduceMotion) pager.scrollToPage(pager.currentPage - 1)
                    else pager.animateScrollToPage(pager.currentPage - 1, animationSpec = tween(480))
                }
            }) { Text("← Previous") }
            Text("${pager.currentPage + 1} / ${articles.size}", style = MaterialTheme.typography.labelMedium,
                modifier = Modifier.semantics { contentDescription = "Story ${pager.currentPage + 1} of ${articles.size}" })
            TextButton(enabled = pager.currentPage < articles.lastIndex && !pager.isScrollInProgress, onClick = {
                scope.launch {
                    if (reduceMotion) pager.scrollToPage(pager.currentPage + 1)
                    else pager.animateScrollToPage(pager.currentPage + 1, animationSpec = tween(480))
                }
            }) { Text("Next →") }
        }
    }
}

@Composable
private fun StorySheet(article: Article, index: Int, saved: Boolean, onSave: (Article) -> Unit,
                       onOpen: (Article) -> Unit, onShare: (Article) -> Unit) {
    val colors = MaterialTheme.colorScheme
    Surface(shape = RoundedCornerShape(4.dp), color = colors.background, border = BorderStroke(1.dp, colors.outline),
        modifier = Modifier.fillMaxSize()) {
        BoxWithConstraints(Modifier.paperGrain(colors.onBackground)) {
            val compact = maxHeight < 250.dp
            Column {
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                if (!compact) {
                    if (article.image.isNotEmpty()) HalftoneImage(article.image, Modifier.fillMaxWidth().height(190.dp), color = isComics(article.category))
                    else EditorialArt(article.category, index, Modifier.fillMaxWidth().height(150.dp))
                }
                Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Kicker(article.category)
                        Text("/", color = colors.outline)
                        Text(article.source, style = MaterialTheme.typography.labelMedium)
                    }
                    Text(article.title.uppercase(), style = MaterialTheme.typography.headlineMedium)
                    DoubleRule()
                    if (article.summary.isBlank()) Text("Read the full story at ${article.source}.", style = MaterialTheme.typography.bodyLarge)
                    else DropCapText(article.summary)
                    if (article.published.isNotBlank()) Text(article.published, style = MaterialTheme.typography.bodySmall,
                        fontStyle = FontStyle.Italic, color = colors.onSurfaceVariant)
                    Button(onClick = { onOpen(article) }, shape = RoundedCornerShape(2.dp), modifier = Modifier.fillMaxWidth()) {
                        Text("READ FULL STORY  ↗")
                    }
                }
            }
            // Save and Share stay on the sheet's bottom edge, however long the story is.
            HorizontalDivider(color = colors.outline)
            Row(Modifier.fillMaxWidth().background(colors.background).padding(horizontal = 24.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val haptics = LocalHapticFeedback.current
                // Filled once saved, so the state reads at a glance.
                OutlinedButton(onClick = {
                    haptics.performHapticFeedback(if (saved) HapticFeedbackType.SegmentTick else HapticFeedbackType.Confirm)
                    onSave(article)
                }, shape = RoundedCornerShape(2.dp),
                    colors = if (saved) ButtonDefaults.buttonColors() else ButtonDefaults.outlinedButtonColors(),
                    border = BorderStroke(1.dp, if (saved) colors.primary else colors.outline),
                    modifier = Modifier.testTag("save:${article.url}").semantics {
                        contentDescription = if (saved) "Saved. Remove from saved stories" else "Save story"
                    }) { Text(if (saved) "✓ Saved" else "+ Save story") }
                if (saved) Text("In your Saved tab", style = MaterialTheme.typography.bodySmall, fontStyle = FontStyle.Italic,
                    color = colors.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                else Spacer(Modifier.weight(1f))
                TextButton(onClick = { onShare(article) }) { Text("Share ↗") }
            }
            }
        }
    }
}
