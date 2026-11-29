package com.hemant.myfeed.ui

import android.content.ActivityNotFoundException
import android.content.Intent
import androidx.core.net.toUri
import androidx.core.content.edit
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.hemant.myfeed.data.Article
import com.hemant.myfeed.data.feeds
import com.hemant.myfeed.data.filterArticles
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.format.DateTimeFormatter

@Composable
fun NewsApp(model: NewsViewModel = viewModel()) {
    val state by model.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val locale = LocalLocale.current.platformLocale
    val preferences = remember { context.getSharedPreferences("reading_preferences", 0) }
    var theme by rememberSaveable { mutableStateOf(preferences.getString("theme", "System") ?: "System") }
    var reduceMotion by rememberSaveable { mutableStateOf(preferences.getBoolean("reduce_motion", false)) }
    var tab by rememberSaveable { mutableStateOf("Today") }
    var query by rememberSaveable { mutableStateOf("") }
    var compactSearch by rememberSaveable { mutableStateOf(false) }
    var settings by rememberSaveable { mutableStateOf(false) }
    var savedReaderUrl by rememberSaveable { mutableStateOf<String?>(null) }
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val open: (Article) -> Unit = { article ->
        try { context.startActivity(Intent(Intent.ACTION_VIEW, article.url.toUri())) }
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
    BackHandler(savedReaderUrl != null || tab != "Today") {
        if (savedReaderUrl != null) savedReaderUrl = null else tab = "Today"
    }
    NewsTheme(theme) {
        Scaffold(containerColor = MaterialTheme.colorScheme.background,
            snackbarHost = { SnackbarHost(snackbar) },
            bottomBar = {
                NavigationBar(containerColor = MaterialTheme.colorScheme.background, tonalElevation = 0.dp) {
                    listOf("Today" to "◉", "Explore" to "◎", "Saved" to "▤").forEach { (label, glyph) ->
                        NavigationBarItem(selected = tab == label, onClick = {
                            tab = label; query = ""; savedReaderUrl = null
                        }, icon = { Text(glyph, style = MaterialTheme.typography.titleLarge, modifier = Modifier.clearAndSetSemantics {}) }, label = { Text(label) })
                    }
                }
            }) { insets ->
            BoxWithConstraints(Modifier.fillMaxSize().padding(insets)) {
                val wide = maxWidth >= 840.dp
                val compact = maxHeight < 600.dp
                Row(Modifier.fillMaxSize().widthIn(max = 1240.dp).align(Alignment.TopCenter).padding(horizontal = if (wide) 32.dp else 20.dp),
                    horizontalArrangement = Arrangement.spacedBy(32.dp)) {
                    if (wide) Column(Modifier.width(220.dp).verticalScroll(rememberScrollState()).padding(top = 24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        if (compact) Text("Topics", style = MaterialTheme.typography.titleLarge)
                        else {
                            Text("A little perspective.\nEvery day.", style = MaterialTheme.typography.headlineMedium)
                            Text("Choose a topic, turn a page, and make room for what matters.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        HorizontalDivider()
                        feeds.forEach { feed ->
                            TextButton(onClick = { model.load(feed.category); tab = "Today"; query = "" }) { Text(feed.category) }
                        }
                    }
                    Column(Modifier.weight(1f).fillMaxHeight()) {
                        Row(Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 16.dp), verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween) {
                            Column {
                                Text("NEWS", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Black)
                                if (!compact) Text(LocalDate.now().format(DateTimeFormatter.ofPattern("EEEE, d MMMM", locale)).uppercase(),
                                    style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Row {
                                if (compact) TextButton(onClick = { compactSearch = !compactSearch }) {
                                    Text(if (compactSearch) "Close search" else "Search")
                                }
                                TextButton(onClick = { settings = true }) { Text("Aa  ·  Settings") }
                            }
                        }
                        when (tab) {
                            "Explore" -> ExploreScreen { category -> model.load(category); query = ""; tab = "Today" }
                            else -> {
                                val savedMode = tab == "Saved"
                                if (!compact) {
                                    Text(if (savedMode) "Your reading list." else "Your daily perspective.", style = MaterialTheme.typography.headlineMedium)
                                    Text(if (savedMode) "Good stories, kept close." else "Stay curious. One story at a time.",
                                        color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp, bottom = 12.dp))
                                }
                                if (!compact || compactSearch) OutlinedTextField(value = query, onValueChange = { query = it }, singleLine = true,
                                    label = { Text(if (savedMode) "Search saved stories" else "Search this edition") },
                                    shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth(),
                                    trailingIcon = { if (query.isNotEmpty()) TextButton(onClick = { query = "" }) { Text("Clear") } })
                                if (!savedMode) {
                                    if (!compact) LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 8.dp)) {
                                        items(feeds, key = { it.category }) { feed ->
                                            FilterChip(selected = state.category == feed.category, onClick = { model.load(feed.category) },
                                                label = { Text(feed.category) })
                                        }
                                    }
                                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text(if (state.cached) "OFFLINE EDITION" else "${state.category.uppercase()} / BBC",
                                            style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                                        TextButton(onClick = { model.load() }, enabled = !state.loading) { Text(if (state.loading) "Updating…" else "Refresh ↻") }
                                    }
                                } else Spacer(Modifier.height(16.dp))
                                if (state.message != null && !savedMode) {
                                    Text(state.message!!, style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(bottom = 8.dp))
                                }
                                val articles = filterArticles(if (savedMode) state.saved else state.articles, query)
                                when {
                                    state.loading && articles.isEmpty() && !savedMode -> Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                                        CircularProgressIndicator(Modifier.size(32.dp))
                                    }
                                    articles.isEmpty() -> EmptyState(
                                        title = if (query.isNotBlank()) "No matching stories" else if (savedMode) "A space for your favorites" else "Your edition is on its way",
                                        body = if (query.isNotBlank()) "Try a different word or clear your search." else if (savedMode)
                                            "Tap Save story on any article to keep its summary here, even offline." else "Connect to the internet to load the latest stories.",
                                        action = if (query.isNotBlank()) "Clear search" else if (savedMode) "Discover stories" else "Try again",
                                        onAction = { if (query.isNotBlank()) query = "" else if (savedMode) tab = "Today" else model.load() },
                                        modifier = Modifier.weight(1f))
                                    savedMode && savedReaderUrl == null -> LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.weight(1f)) {
                                        items(articles, key = { it.url }) { article ->
                                            Surface(shape = RoundedCornerShape(20.dp), modifier = Modifier.fillMaxWidth().clickable { savedReaderUrl = article.url }) {
                                                Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                                    Text(article.category.uppercase(), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                                                    Text(article.title, style = MaterialTheme.typography.titleLarge)
                                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                                        TextButton(onClick = { savedReaderUrl = article.url }) { Text("Read story →") }
                                                        TextButton(onClick = { model.toggleSaved(article) }) { Text("Remove") }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                    else -> {
                                        if (savedMode) TextButton(onClick = { savedReaderUrl = null }) { Text("← Reading list") }
                                        val ordered = if (savedMode) articles.sortedBy { if (it.url == savedReaderUrl) 0 else 1 } else articles
                                        // New searches/topics start a fresh edition; refreshes preserve pager identity.
                                        key(state.category, query, savedMode, savedReaderUrl) {
                                            PageFlipReader(ordered, state.saved.map { it.url }.toSet(), reduceMotion,
                                                model::toggleSaved, open, share, Modifier.weight(1f))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        if (settings) AlertDialog(onDismissRequest = { settings = false },
            title = { Text("Make yourself at home") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Appearance", style = MaterialTheme.typography.titleMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("System", "Light", "Dark").forEach { mode ->
                            FilterChip(selected = theme == mode, onClick = {
                                theme = mode; preferences.edit { putString("theme", mode) }
                            }, label = { Text(mode) })
                        }
                    }
                    HorizontalDivider()
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("Reduce motion", style = MaterialTheme.typography.titleMedium)
                            Text("Use a simple slide instead of the 3D page turn.", style = MaterialTheme.typography.bodySmall)
                        }
                        Switch(modifier = Modifier.semantics { contentDescription = "Reduce motion" }, checked = reduceMotion, onCheckedChange = {
                            reduceMotion = it; preferences.edit { putBoolean("reduce_motion", it) }
                        })
                    }
                    Text("Swipe left or right to turn pages. Previous and Next work without gestures. Scroll a story to read more.", style = MaterialTheme.typography.bodySmall)
                    Text("Headlines and summaries from BBC RSS feeds. Full articles open on the publisher’s website.", style = MaterialTheme.typography.bodySmall)
                }
            }, confirmButton = { TextButton(onClick = { settings = false }) { Text("Done") } })
    }
}

@Composable
private fun ExploreScreen(onSelect: (String) -> Unit) {
    LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp), contentPadding = PaddingValues(bottom = 16.dp)) {
        item {
            Text("Follow your curiosity.", style = MaterialTheme.typography.headlineLarge)
            Text("A wider world, a fresh perspective.", color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(vertical = 12.dp))
        }
        items(feeds, key = { it.category }) { feed ->
            Surface(shape = RoundedCornerShape(20.dp), modifier = Modifier.fillMaxWidth().clickable { onSelect(feed.category) }) {
                Column {
                    EditorialArt(feed.category, feeds.indexOf(feed), Modifier.fillMaxWidth().height(120.dp))
                    Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 16.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(feed.source, style = MaterialTheme.typography.labelLarge)
                        Text("Explore →", color = MaterialTheme.colorScheme.primary)
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyState(title: String, body: String, action: String, onAction: () -> Unit, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth().padding(24.dp), verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally) {
        Text(title, style = MaterialTheme.typography.titleLarge)
        Spacer(Modifier.height(12.dp))
        Text(body, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(16.dp))
        OutlinedButton(onClick = onAction) { Text(action) }
    }
}
