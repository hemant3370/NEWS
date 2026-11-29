package com.hemant.myfeed.ui

import androidx.compose.animation.core.tween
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.hemant.myfeed.data.Article
import kotlinx.coroutines.launch
import kotlin.math.absoluteValue

/** Gesture position drives the hinge, so reversing or cancelling a swipe reverses the flip. */
@Composable
fun PageFlipReader(
    articles: List<Article>, savedUrls: Set<String>, reduceMotion: Boolean,
    onSave: (Article) -> Unit, onOpen: (Article) -> Unit, onShare: (Article) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (articles.isEmpty()) return
    val pager = rememberPagerState(pageCount = { articles.size })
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
                    shape = RoundedCornerShape(24.dp)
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
    Surface(shape = RoundedCornerShape(24.dp), tonalElevation = 1.dp, modifier = Modifier.fillMaxSize()) {
        BoxWithConstraints {
            val compact = maxHeight < 250.dp
            Column(Modifier.verticalScroll(rememberScrollState())) {
                if (!compact) EditorialArt(article.category, index, Modifier.fillMaxWidth().height(150.dp))
                Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(article.category.uppercase(), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                        Text("/", color = MaterialTheme.colorScheme.outline)
                        Text(article.source, style = MaterialTheme.typography.labelMedium)
                    }
                    Text(article.title, style = MaterialTheme.typography.headlineMedium)
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Text(article.summary.ifBlank { "Read the full story at ${article.source}." }, style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (article.published.isNotBlank()) Text(article.published, style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Button(onClick = { onOpen(article) }, modifier = Modifier.fillMaxWidth()) { Text("Read full story  ↗") }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        OutlinedButton(onClick = { onSave(article) }, modifier = Modifier.testTag("save:${article.url}").semantics {
                            contentDescription = if (saved) "Remove saved story" else "Save story"
                        }) { Text(if (saved) "✓ Saved" else "+ Save story") }
                        TextButton(onClick = { onShare(article) }) { Text("Share ↗") }
                    }
                }
            }
        }
    }
}
