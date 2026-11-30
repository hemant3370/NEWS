package com.hemant.myfeed.ui

import android.content.ActivityNotFoundException
import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.browser.customtabs.CustomTabsIntent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridScope
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.foundation.lazy.staggeredgrid.items
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withLink
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.content.edit
import androidx.core.net.toUri
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.hemant.myfeed.READING_PREFERENCES
import com.hemant.myfeed.REDUCE_MOTION
import com.hemant.myfeed.data.Article
import com.hemant.myfeed.data.Feed
import com.hemant.myfeed.data.SourceError
import com.hemant.myfeed.data.filterArticles
import com.hemant.myfeed.data.firstNewsCategory
import com.hemant.myfeed.data.isComics
import com.hemant.myfeed.data.TOP_STORIES
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

private const val FRONT = "Front Page"
private const val COMICS = "Comics"
private const val FEEDS = "Feeds"
private const val SAVED = "Saved"
private const val SETTINGS = "Settings"
private val allTabs = listOf(FRONT to "▤", COMICS to "☺\uFE0E", FEEDS to "☰", SAVED to "❏", SETTINGS to "⚙︎")

/** Everything the front page needs from the app, so portrait and spread layouts share one source. */
private class Edition(
    val state: NewsState, val topics: Map<String, List<Feed>>, val articles: List<Article>, val now: Instant,
    val locale: Locale, val animate: Boolean, val query: String, val searchOpen: Boolean,
    val onQuery: (String) -> Unit, val onSearchOpen: (Boolean) -> Unit,
    val onTopic: (String) -> Unit, val onRefresh: () -> Unit, val onRead: (Article) -> Unit,
) {
    /** Front-page section links: Top Stories first, then each news section. */
    val sections = listOf(TOP_STORIES) + topics.keys.filterNot(::isComics)
}

@Composable
fun NewsApp(model: NewsViewModel = viewModel()) {
    val state by model.state.collectAsStateWithLifecycle()
    val topics = state.feeds.groupBy { it.category }
    val context = LocalContext.current
    val locale = LocalLocale.current.platformLocale
    val preferences = remember { context.getSharedPreferences(READING_PREFERENCES, 0) }
    var theme by rememberSaveable { mutableStateOf(preferences.getString("theme", "System") ?: "System") }
    var reduceMotion by rememberSaveable { mutableStateOf(preferences.getBoolean(REDUCE_MOTION, false)) }
    var colorPhotos by rememberSaveable { mutableStateOf(preferences.getBoolean("color_photos", false)) }
    var tab by rememberSaveable { mutableStateOf(FRONT) }
    var query by rememberSaveable { mutableStateOf("") }
    var searchOpen by rememberSaveable { mutableStateOf(false) }
    var readerUrl by rememberSaveable { mutableStateOf<String?>(null) }
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val now = remember(state.articles) { Instant.now() }
    val open: (Article) -> Unit = { article ->
        // Custom Tab: in-app browser; falls back to a regular browser when none supports it.
        try { CustomTabsIntent.Builder().setShowTitle(true).build().launchUrl(context, article.url.toUri()) }
        catch (_: ActivityNotFoundException) { scope.launch { snackbar.showSnackbar("No browser is installed to open this story.") } }
    }
    val share: (Article) -> Unit = { article ->
        try {
            context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, "${article.title}\n${article.url}")
            }, "Share story"))
        } catch (_: ActivityNotFoundException) { scope.launch { snackbar.showSnackbar("No sharing apps are available.") } }
    }
    val selectTab: (String) -> Unit = { tab = it; query = ""; searchOpen = false; readerUrl = null }
    val comics = topics.keys.firstOrNull(::isComics)
    val tabs = allTabs.filter { it.first != COMICS || comics != null }
    var newsCategory by rememberSaveable { mutableStateOf<String?>(null) }
    // Comics share the view model's one open section: switch to it on the Comics tab and back to news elsewhere.
    LaunchedEffect(tab, comics) {
        if (comics == null) return@LaunchedEffect
        val current = model.state.value.category
        if (tab == COMICS && current != comics) { newsCategory = current; model.load(comics) }
        else if (tab != COMICS && current == comics) model.load(newsCategory?.takeIf { it in topics || it == TOP_STORIES } ?: firstNewsCategory(state.feeds))
    }
    BackHandler(readerUrl != null || tab != FRONT) { if (readerUrl != null) readerUrl = null else selectTab(FRONT) }

    NewsTheme(theme) { CompositionLocalProvider(LocalColorPhotos provides colorPhotos) {
        val colors = MaterialTheme.colorScheme
        BoxWithConstraints(Modifier.fillMaxSize().background(colors.background).paperGrain(colors.onBackground)) {
            val spread = maxWidth >= 700.dp && maxWidth > maxHeight
            // Transparent so the paper grain shows; content colour must be set or text falls back to black.
            Scaffold(containerColor = Color.Transparent, contentColor = colors.onBackground, snackbarHost = { SnackbarHost(snackbar) },
                bottomBar = { if (!spread) IndexTabs(tabs, tab, selectTab) }) { insets ->
                Row(Modifier.fillMaxSize().padding(insets).consumeWindowInsets(insets)) {
                    if (spread) SideRail(tabs, tab, selectTab)
                    Box(Modifier.weight(1f).fillMaxHeight()) {
                        val source = if (tab == SAVED) state.saved else state.articles
                        val articles = filterArticles(source, query)
                        val reading = readerUrl?.let { url -> articles.indexOfFirst { it.url == url } }?.takeIf { it >= 0 }
                        val edition = Edition(state, topics, articles, now, locale, !reduceMotion, query, searchOpen,
                            onQuery = { query = it }, onSearchOpen = { searchOpen = it; if (!it) query = "" },
                            onTopic = { model.load(it); selectTab(FRONT) }, onRefresh = { model.load() },
                            onRead = { readerUrl = it.url })
                        when {
                            reading != null -> ReaderPage(articles, reading, state.saved.map { it.url }.toSet(), reduceMotion,
                                backLabel = when (tab) { SAVED -> "Reading list"; COMICS -> "Comics"; else -> "Front page" },
                                onBack = { readerUrl = null }, onSave = model::toggleSaved, onOpen = open, onShare = share)
                            tab == COMICS -> ComicsPage(edition, if (spread) 2 else 1)
                            tab == FEEDS -> FeedsPage(topics.filterKeys { !isComics(it) }, state.category, state.source, if (spread) 3 else 1,
                                onSelect = { topic, source -> model.load(topic, source); selectTab(FRONT) },
                                state.customSources, onAdd = model::addSource, onRemove = model::removeSource)
                            tab == SAVED -> SavedPage(edition, spread, onRemove = model::toggleSaved, onDiscover = { selectTab(FRONT) })
                            tab == SETTINGS -> SettingsPage(theme, reduceMotion, colorPhotos,
                                onTheme = { theme = it; preferences.edit { putString("theme", it) } },
                                onReduceMotion = { reduceMotion = it; preferences.edit { putBoolean(REDUCE_MOTION, it) } },
                                onColorPhotos = { colorPhotos = it; preferences.edit { putBoolean("color_photos", it) } })
                            spread -> SpreadFrontPage(edition)
                            else -> PortraitFrontPage(edition)
                        }
                    }
                }
            }
        }
    } }
}

/** Masthead, date line with the live stamp and the Editions / Feeds menu, section links and search. */
@Composable
private fun EditionHeader(edition: Edition, compact: Boolean) {
    val state = edition.state
    var menu by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Masthead(compact)
        DoubleRule()
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(LocalDate.now().format(DateTimeFormatter.ofPattern("EEE, d MMM yyyy", edition.locale)),
                style = MaterialTheme.typography.bodySmall, maxLines = 2, modifier = Modifier.weight(1f))
            when {
                state.loading -> Stamp("Updating…", filled = false, modifier = Modifier.semantics {
                    progressBarRangeInfo = ProgressBarRangeInfo.Indeterminate
                })
                state.cached -> Stamp("Offline edition", filled = false)
                else -> Stamp("Live RSS")
            }
            Box {
                Text("EDITIONS / FEEDS ▾", style = MaterialTheme.typography.labelSmall, maxLines = 1,
                    modifier = Modifier.clickable(enabled = state.catalogReady, onClickLabel = "Open editions menu") { menu = true }
                        .background(MaterialTheme.colorScheme.surfaceContainerHighest, RoundedCornerShape(2.dp))
                        .padding(horizontal = 8.dp, vertical = 6.dp))
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    edition.sections.forEach { category ->
                        DropdownMenuItem(text = { Text(category) }, onClick = { menu = false; edition.onTopic(category) },
                            trailingIcon = { if (category == state.category) Text("✓") })
                    }
                    HorizontalDivider()
                    DropdownMenuItem(text = { Text("Refresh edition") }, enabled = !state.loading,
                        onClick = { menu = false; edition.onRefresh() })
                    DropdownMenuItem(text = { Text(if (edition.searchOpen) "Close search" else "Search this edition") },
                        onClick = { menu = false; edition.onSearchOpen(!edition.searchOpen) })
                }
            }
        }
        LazyRow(verticalAlignment = Alignment.CenterVertically) {
            itemsIndexed(edition.sections, key = { _, it -> it }) { index, category ->
                if (index > 0) Text("·", color = MaterialTheme.colorScheme.onSurfaceVariant)
                val selected = category == state.category
                Text(category, style = MaterialTheme.typography.titleSmall,
                    color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onBackground,
                    textDecoration = if (selected) TextDecoration.Underline else null,
                    modifier = Modifier.selectable(selected, enabled = state.catalogReady, role = Role.Tab) { edition.onTopic(category) }
                        .heightIn(min = 48.dp).wrapContentHeight().padding(horizontal = 10.dp))
            }
            if (!state.catalogReady) {
                items(3, key = { "category-placeholder:$it" }) { index ->
                    Spacer(Modifier.padding(horizontal = 10.dp).width(if (index == 1) 56.dp else 40.dp)
                        .height(6.dp).background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)))
                }
            }
        }
        state.source?.let { source ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Only $source", style = MaterialTheme.typography.bodySmall, fontStyle = FontStyle.Italic, maxLines = 1,
                    overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                TextButton(onClick = { edition.onTopic(state.category) },
                    modifier = Modifier.semantics { contentDescription = "Read all of ${state.category}" }) { Text("Whole section") }
            }
        }
        if (edition.searchOpen || edition.query.isNotEmpty()) OutlinedTextField(value = edition.query, onValueChange = edition.onQuery,
            singleLine = true, label = { Text("Search this edition") }, shape = RoundedCornerShape(2.dp),
            modifier = Modifier.fillMaxWidth(),
            trailingIcon = { TextButton(onClick = { edition.onSearchOpen(false) }) { Text("Close") } })
        DoubleRule()
        state.message?.let { Text(it, style = MaterialTheme.typography.bodySmall, fontStyle = FontStyle.Italic,
            color = MaterialTheme.colorScheme.onSurfaceVariant) }
    }
}

/** Shown in place of stories while the first load runs or when nothing matches. */
@Composable
private fun EditionStatus(edition: Edition) {
    if (edition.state.loading) Box(Modifier.fillMaxWidth().padding(48.dp), contentAlignment = Alignment.Center) {
        CircularProgressIndicator(Modifier.size(32.dp))
    } else {
        val searching = edition.query.isNotBlank()
        EmptyState(if (searching) "No matching stories" else "The presses are quiet",
            if (searching) "Try a different word or clear your search." else "Connect to the internet to load the latest stories.",
            if (searching) "Clear search" else "Try again",
            onAction = { if (searching) edition.onQuery("") else edition.onRefresh() })
    }
}

private val columnGap = 20.dp

/** Unprinted story slots keep the front page's structure visible while the edition loads. */
@Composable
private fun BlankStorySlot(imageHeight: Dp, lead: Boolean = false) {
    val colors = MaterialTheme.colorScheme
    val rule = colors.outlineVariant.copy(alpha = 0.55f)
    val lineHeight = if (lead) 14.dp else 8.dp
    Column(
        Modifier.fillMaxWidth().padding(vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(if (lead) 10.dp else 6.dp),
    ) {
        Spacer(Modifier.width(40.dp).height(6.dp).background(rule))
        Spacer(Modifier.fillMaxWidth(0.86f).height(lineHeight).background(rule))
        Spacer(Modifier.fillMaxWidth(0.62f).height(lineHeight).background(rule))
        Box(Modifier.fillMaxWidth().height(imageHeight)
            .background(colors.surfaceVariant.copy(alpha = 0.40f))
            .border(1.dp, rule))
        Spacer(Modifier.fillMaxWidth(0.73f).height(5.dp).background(rule))
    }
}

private fun LazyStaggeredGridScope.blankStoryColumns(count: Int) {
    items(count, key = { "blank-story:$it" }) {
        Column(Modifier.columnRule(columnGap)) {
            BlankStorySlot(110.dp)
            DashedRule()
        }
    }
}

/** Staggered newspaper columns with ink rules between them; every story shows its photo when the feed has one. */
private fun LazyStaggeredGridScope.storyColumns(stories: List<Article>, edition: Edition) {
    items(stories, key = { it.url }) { article ->
        Column(Modifier.columnRule(columnGap)) {
            StoryCard(article, edition.now, showImage = true, onOpen = { edition.onRead(article) })
            DashedRule()
        }
    }
}

/** Single-column broadsheet: masthead, lead story, then staggered two-column stories. */
@Composable
private fun PortraitFrontPage(edition: Edition) {
    val articles = frontPageOrder(edition.articles)
    // Padding outside the grid and clipping to it hide the column rule beside the first column.
    LazyVerticalStaggeredGrid(StaggeredGridCells.Fixed(2), Modifier.fillMaxSize().widthIn(max = 720.dp).padding(horizontal = 16.dp).clipToBounds(),
        contentPadding = PaddingValues(vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(columnGap)) {
        item(key = "edition-header", span = StaggeredGridItemSpan.FullLine) { EditionHeader(edition, compact = false) }
        if (articles.isEmpty()) {
            if (edition.state.loading && edition.query.isBlank()) {
                item(key = "blank-lead", span = StaggeredGridItemSpan.FullLine) {
                    Column {
                        BlankStorySlot(220.dp, lead = true)
                        DoubleRule()
                    }
                }
                blankStoryColumns(4)
            } else {
                item(span = StaggeredGridItemSpan.FullLine) { EditionStatus(edition) }
            }
            return@LazyVerticalStaggeredGrid
        }
        item(key = "lead:${articles[0].url}", span = StaggeredGridItemSpan.FullLine) {
            Column {
                LeadStory(articles[0], edition.now, 220.dp, edition.animate, onOpen = { edition.onRead(articles[0]) })
                DoubleRule()
            }
        }
        storyColumns(articles.drop(1), edition)
        item(span = StaggeredGridItemSpan.FullLine) { Text("“News is the first rough draft of history.”", style = MaterialTheme.typography.bodyMedium,
            fontStyle = FontStyle.Italic, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(24.dp)) }
    }
}

/** Open newspaper: lead story and News Wire on the left page, staggered three columns on the right, a fold between. */
@Composable
private fun SpreadFrontPage(edition: Edition) {
    val articles = frontPageOrder(edition.articles)
    val wire = articles.drop(1).take(6)
    val rest = articles.drop(1 + wire.size)
    val ink = MaterialTheme.colorScheme.onBackground
    Row(Modifier.fillMaxSize().padding(12.dp).border(1.dp, ink).padding(3.dp).border(2.dp, ink)) {
        LazyColumn(Modifier.weight(1f).fillMaxHeight(), contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp)) {
            item(key = "edition-header") { EditionHeader(edition, compact = true) }
            if (articles.isEmpty()) {
                item {
                    if (edition.state.loading && edition.query.isBlank()) BlankStorySlot(200.dp, lead = true)
                    else EditionStatus(edition)
                }
                return@LazyColumn
            }
            item(key = "lead:${articles[0].url}") {
                LeadStory(articles[0], edition.now, 200.dp, edition.animate, onOpen = { edition.onRead(articles[0]) })
            }
            if (wire.isNotEmpty()) item {
                DoubleRule()
                Text("NEWS WIRE", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 10.dp).semantics { heading() })
            }
            items(wire, key = { "wire:${it.url}" }) { WireItem(it, edition.now) { edition.onRead(it) }; DashedRule() }
        }
        // Centre fold.
        Box(Modifier.width(20.dp).fillMaxHeight().background(Brush.horizontalGradient(
            listOf(Color.Transparent, Color.Black.copy(alpha = .16f), Color.Transparent))))
        LazyVerticalStaggeredGrid(StaggeredGridCells.Fixed(3), Modifier.weight(1.35f).fillMaxHeight().padding(horizontal = 16.dp).clipToBounds(),
            contentPadding = PaddingValues(vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(columnGap)) {
            item(span = StaggeredGridItemSpan.FullLine) {
                Column {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text("NEWS  ✦  A BROADER VIEW", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.weight(1f))
                        Text("No. ${LocalDate.now().dayOfYear}", style = MaterialTheme.typography.bodySmall, fontStyle = FontStyle.Italic)
                    }
                    Text(edition.state.category.uppercase() + "  ·  " + (if (edition.state.category == TOP_STORIES) "Every source, shuffled"
                        else edition.topics[edition.state.category].orEmpty().joinToString(" · ") { it.source }), style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, modifier = Modifier.padding(vertical = 6.dp))
                    DoubleRule()
                }
            }
            if (articles.isEmpty() && edition.state.loading && edition.query.isBlank()) blankStoryColumns(6)
            else storyColumns(rest, edition)
        }
    }
}

/** Leads with the first of the top six stories that has a photograph. */
private fun frontPageOrder(articles: List<Article>): List<Article> {
    val lead = articles.take(6).indexOfFirst { it.image.isNotEmpty() }
    return if (lead <= 0) articles else listOf(articles[lead]) + articles.filterIndexed { index, _ -> index != lead }
}

@Composable
private fun ReaderPage(articles: List<Article>, start: Int, savedUrls: Set<String>, reduceMotion: Boolean, backLabel: String,
                       onBack: () -> Unit, onSave: (Article) -> Unit, onOpen: (Article) -> Unit, onShare: (Article) -> Unit) {
    Column(Modifier.fillMaxSize().widthIn(max = 900.dp).padding(horizontal = 16.dp, vertical = 8.dp)) {
        TextButton(onClick = onBack) { Text("← $backLabel") }
        // A new starting story builds a fresh pager; refreshes keep the reader where it is.
        key(articles.getOrNull(start)?.url) {
            PageFlipReader(articles, savedUrls, reduceMotion, onSave, onOpen, onShare, Modifier.weight(1f), initialPage = start)
        }
    }
}

@Composable
private fun PageTitle(title: String) {
    Column(Modifier.fillMaxWidth().padding(top = 16.dp, bottom = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(title, style = MaterialTheme.typography.displayMedium, textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().semantics { heading() })
        DoubleRule()
    }
}

/** The funny pages: each strip shown whole, one or two columns. */
@Composable
private fun ComicsPage(edition: Edition, columns: Int) {
    LazyColumn(Modifier.fillMaxSize().widthIn(max = if (columns > 1) 1100.dp else 720.dp),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp)) {
        item {
            PageTitle("The Funny Pages")
            edition.topics[edition.state.category]?.let { strips ->
                Text(strips.joinToString(" · ") { it.source }, style = MaterialTheme.typography.labelSmall, textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp))
            }
        }
        // Until the switch to Comics lands, the open section is still a news one.
        if (!isComics(edition.state.category)) return@LazyColumn
        if (edition.articles.isEmpty()) { item { EditionStatus(edition) }; return@LazyColumn }
        items(edition.articles.chunked(columns), key = { row -> row.joinToString { it.url } }) { row ->
            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
                repeat(columns) { column ->
                    if (column > 0) VerticalRule(Modifier.padding(vertical = 12.dp))
                    val strip = row.getOrNull(column)
                    if (strip == null) Spacer(Modifier.weight(1f))
                    else Column(Modifier.weight(1f).clickable(onClickLabel = "Read strip") { edition.onRead(strip) }
                        .padding(horizontal = if (columns > 1) 10.dp else 0.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(strip.title, style = MaterialTheme.typography.titleLarge)
                        if (strip.image.isNotEmpty()) HalftoneImage(strip.image, Modifier.fillMaxWidth(), fit = true, color = true)
                        Byline(strip, edition.now)
                    }
                }
            }
            DashedRule()
        }
    }
}

@Composable
private fun FeedsPage(topics: Map<String, List<Feed>>, current: String, currentSource: String?, columns: Int,
                      onSelect: (String, String?) -> Unit,
                      custom: List<Feed>, onAdd: suspend (String, String, String) -> SourceError?, onRemove: (Feed) -> Unit) {
    var adding by rememberSaveable { mutableStateOf(false) }
    if (adding) AddSourceDialog(topics.keys.toList(), onAdd, onDismiss = { adding = false })
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp)) {
        item { PageTitle("The Sections") }
        items(topics.entries.chunked(columns), key = { row -> row.joinToString { it.key } }) { row ->
            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
                repeat(columns) { column ->
                    if (column > 0) VerticalRule(Modifier.padding(vertical = 12.dp))
                    val topic = row.getOrNull(column)
                    if (topic == null) Spacer(Modifier.weight(1f))
                    else Column(Modifier.weight(1f).selectable(topic.key == current, role = Role.Button) { onSelect(topic.key, null) }
                        .semantics {
                            customActions = topic.value.map { feed ->
                                CustomAccessibilityAction("Read only ${feed.source}") { onSelect(topic.key, feed.source); true }
                            }
                        }
                        .padding(horizontal = if (columns > 1) 12.dp else 0.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(topic.key.uppercase(), style = MaterialTheme.typography.headlineMedium)
                            if (topic.key == current) Stamp("Reading")
                        }
                        SourceLinks(topic.value, if (topic.key == current) currentSource else null) { onSelect(topic.key, it) }
                        Text("${topic.value.size} ${if (topic.value.size == 1) "source" else "sources"}  ·  Read section →",
                            style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                    }
                }
            }
            DashedRule()
        }
        item { YourSources(custom, onRemove, onAdd = { adding = true }) }
    }
}

/** "BBC · NYT · TOI" with each name reading only that source; the open one is underlined. */
@Composable
private fun SourceLinks(feeds: List<Feed>, reading: String?, onSource: (String) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val text = buildAnnotatedString {
        feeds.forEachIndexed { index, feed ->
            if (index > 0) append(" · ")
            val open = feed.source == reading
            withLink(LinkAnnotation.Clickable(feed.url, TextLinkStyles(SpanStyle(color = if (open) colors.primary else colors.onSurfaceVariant,
                textDecoration = if (open) TextDecoration.Underline else null))) { onSource(feed.source) }) { append(feed.source) }
        }
    }
    Text(text, style = MaterialTheme.typography.bodyMedium, fontStyle = FontStyle.Italic, color = colors.onSurfaceVariant)
}

/** The reader's own sources, with removal; they sit beside the database catalog in every section list. */
@Composable
private fun YourSources(custom: List<Feed>, onRemove: (Feed) -> Unit, onAdd: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(top = 20.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("YOUR SOURCES", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.semantics { heading() })
        if (custom.isEmpty()) Text("Add any RSS or Atom feed. It joins the section you choose and Top Stories.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        custom.forEach { feed ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(feed.source, style = MaterialTheme.typography.titleMedium)
                    Text("${feed.category}  ·  ${feed.url}", style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.MiddleEllipsis)
                }
                TextButton(onClick = { onRemove(feed) }, modifier = Modifier.semantics {
                    contentDescription = "Remove ${feed.source} from ${feed.category}" }) { Text("Remove") }
            }
            DashedRule()
        }
        OutlinedButton(onClick = onAdd, shape = RoundedCornerShape(2.dp)) { Text("+ Add a source") }
    }
}

@Composable
private fun AddSourceDialog(sections: List<String>, onAdd: suspend (String, String, String) -> SourceError?, onDismiss: () -> Unit) {
    var name by rememberSaveable { mutableStateOf("") }
    var url by rememberSaveable { mutableStateOf("") }
    var section by rememberSaveable { mutableStateOf("") }
    var error by remember { mutableStateOf<SourceError?>(null) }
    var checking by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    AlertDialog(
        onDismissRequest = { if (!checking) onDismiss() },
        title = { Text("Add a source") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(name, { name = it; error = null }, label = { Text("Name") }, singleLine = true, enabled = !checking,
                    modifier = Modifier.fillMaxWidth())
                OutlinedTextField(url, { url = it; error = null }, label = { Text("Feed address") }, singleLine = true, enabled = !checking,
                    placeholder = { Text("https://example.com/rss.xml") },
                    supportingText = { Text("The address of an RSS or Atom feed, not the website’s home page.") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, autoCorrectEnabled = false),
                    modifier = Modifier.fillMaxWidth())
                OutlinedTextField(section, { section = it; error = null }, label = { Text("Section") }, singleLine = true, enabled = !checking,
                    supportingText = { Text("Pick a section or type a new one.") }, modifier = Modifier.fillMaxWidth())
                if (sections.isNotEmpty()) LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(sections) { topic ->
                        FilterChip(selected = section == topic, enabled = !checking,
                            onClick = { section = topic; error = null }, label = { Text(topic) })
                    }
                }
                error?.let { Text(it.message, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }) }
            }
        },
        confirmButton = {
            if (checking) CircularProgressIndicator(Modifier.size(24.dp).semantics { contentDescription = "Checking feed" })
            else TextButton(enabled = name.isNotBlank() && url.isNotBlank() && section.isNotBlank(), onClick = {
                scope.launch {
                    checking = true
                    error = onAdd(name, url, section)
                    checking = false
                    if (error == null) onDismiss()
                }
            }) { Text("Add") }
        },
        dismissButton = { TextButton(enabled = !checking, onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun SavedPage(edition: Edition, wide: Boolean, onRemove: (Article) -> Unit, onDiscover: () -> Unit) {
    val articles = edition.articles
    LazyColumn(Modifier.fillMaxSize().widthIn(max = if (wide) 1100.dp else 720.dp),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp)) {
        item {
            PageTitle("Your Reading List")
            if (edition.state.saved.isNotEmpty()) OutlinedTextField(value = edition.query, onValueChange = edition.onQuery, singleLine = true,
                label = { Text("Search saved stories") }, shape = RoundedCornerShape(2.dp), modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp))
        }
        if (articles.isEmpty()) item {
            val searching = edition.query.isNotBlank()
            EmptyState(if (searching) "No matching stories" else "Nothing clipped yet",
                if (searching) "Try a different word or clear your search." else "Tap Save story on any article to keep it here, even offline.",
                if (searching) "Clear search" else "Read the front page",
                onAction = { if (searching) edition.onQuery("") else onDiscover() })
        }
        items(articles.chunked(if (wide) 2 else 1), key = { row -> row.joinToString { it.url } }) { row ->
            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
                row.forEachIndexed { index, article ->
                    if (index > 0) VerticalRule(Modifier.padding(vertical = 12.dp))
                    Column(Modifier.weight(1f).padding(horizontal = if (wide) 10.dp else 0.dp)) {
                        StoryCard(article, edition.now, showImage = true, onOpen = { edition.onRead(article) })
                        TextButton(onClick = { onRemove(article) }, modifier = Modifier.semantics {
                            contentDescription = "Remove ${article.title} from reading list" }) { Text("Remove") }
                    }
                }
                if (row.size == 1 && wide) Spacer(Modifier.weight(1f))
            }
            DashedRule()
        }
    }
}

@Composable
private fun SettingsPage(theme: String, reduceMotion: Boolean, colorPhotos: Boolean, onTheme: (String) -> Unit,
                         onReduceMotion: (Boolean) -> Unit, onColorPhotos: (Boolean) -> Unit) {
    Column(Modifier.fillMaxSize().widthIn(max = 720.dp).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)) {
        PageTitle("Settings")
        Text("EDITION", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("System" to "System", "Light" to "Morning paper", "Dark" to "Night edition").forEach { (mode, label) ->
                FilterChip(selected = theme == mode, onClick = { onTheme(mode) }, label = { Text(label) })
            }
        }
        DashedRule()
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Reduce motion", style = MaterialTheme.typography.titleMedium)
                Text("Use a simple slide instead of the 3D page turn, and keep photographs still.", style = MaterialTheme.typography.bodySmall)
            }
            Switch(modifier = Modifier.semantics { contentDescription = "Reduce motion" }, checked = reduceMotion, onCheckedChange = onReduceMotion)
        }
        DashedRule()
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Colour photographs", style = MaterialTheme.typography.titleMedium)
                Text("Show every picture in its original colours instead of black-and-white newsprint.", style = MaterialTheme.typography.bodySmall)
            }
            Switch(modifier = Modifier.semantics { contentDescription = "Colour photographs" }, checked = colorPhotos, onCheckedChange = onColorPhotos)
        }
        DashedRule()
        Text("Swipe left or right to turn pages. Previous and Next work without gestures. Scroll a story to read more.",
            style = MaterialTheme.typography.bodySmall)
        Text("Headlines and summaries from publisher RSS feeds. Full articles open on the publisher’s website.",
            style = MaterialTheme.typography.bodySmall)
        Text("Typefaces: UnifrakturMaguntia, Oswald and Libre Baskerville, under the SIL Open Font License.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** Bottom navigation styled as newspaper index tabs. */
@Composable
private fun IndexTabs(tabs: List<Pair<String, String>>, selected: String, onSelect: (String) -> Unit) {
    val colors = MaterialTheme.colorScheme
    Column(Modifier.background(colors.surfaceContainer).windowInsetsPadding(WindowInsets.navigationBars)) {
        DoubleRule(color = colors.outline)
        Row(Modifier.fillMaxWidth().height(64.dp)) {
            tabs.forEach { (label, glyph) ->
                val active = selected == label
                Column(Modifier.weight(1f).fillMaxHeight().selectable(active, role = Role.Tab) { onSelect(label) }
                    .background(if (active) colors.surfaceContainerHighest else Color.Transparent),
                    horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(Modifier.fillMaxWidth().height(3.dp).background(if (active) colors.primary else Color.Transparent))
                    Spacer(Modifier.weight(1f))
                    Text(glyph, style = MaterialTheme.typography.titleLarge, color = if (active) colors.primary else colors.onBackground,
                        modifier = Modifier.clearAndSetSemantics {})
                    Text(label.uppercase(), style = MaterialTheme.typography.labelSmall, maxLines = 1,
                        color = if (active) colors.primary else colors.onBackground)
                    Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

/** Landscape navigation: vintage filing tabs down the left edge. */
@Composable
private fun SideRail(tabs: List<Pair<String, String>>, selected: String, onSelect: (String) -> Unit) {
    val colors = MaterialTheme.colorScheme
    Column(Modifier.width(88.dp).fillMaxHeight().background(colors.surfaceContainer).verticalScroll(rememberScrollState())
        .padding(vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)) {
        tabs.forEach { (label, glyph) ->
            val active = selected == label
            Column(Modifier.fillMaxWidth().padding(end = 8.dp)
                .background(if (active) colors.primary else colors.surfaceContainerHighest, RoundedCornerShape(topEnd = 8.dp, bottomEnd = 8.dp))
                .selectable(active, role = Role.Tab) { onSelect(label) }.padding(vertical = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally) {
                val ink = if (active) colors.onPrimary else colors.onBackground
                Text(glyph, style = MaterialTheme.typography.titleLarge, color = ink, modifier = Modifier.clearAndSetSemantics {})
                Text(label.uppercase(), style = MaterialTheme.typography.labelSmall, color = ink, textAlign = TextAlign.Center)
            }
        }
    }
}

@Composable
private fun EmptyState(title: String, body: String, action: String, onAction: () -> Unit, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth().padding(24.dp), verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally) {
        Text(title.uppercase(), style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
        Spacer(Modifier.height(12.dp))
        Text(body, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
        Spacer(Modifier.height(16.dp))
        OutlinedButton(onClick = onAction, shape = RoundedCornerShape(2.dp)) { Text(action) }
    }
}
