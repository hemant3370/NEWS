package com.hemant.myfeed.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.hemant.myfeed.data.Article
import com.hemant.myfeed.data.NewsRepository
import com.hemant.myfeed.data.Feed
import com.hemant.myfeed.data.defaultFeeds
import com.hemant.myfeed.data.firstNewsCategory
import com.hemant.myfeed.data.feedsFor
import com.hemant.myfeed.data.TOP_STORIES
import com.hemant.myfeed.data.forCountry
import android.telephony.TelephonyManager
import java.util.Locale
import com.hemant.myfeed.data.parseFeeds
import com.hemant.myfeed.data.SourceCheck
import com.hemant.myfeed.data.SourceError
import com.hemant.myfeed.data.mergeSources
import com.hemant.myfeed.data.validateCustomSource
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.FirebaseDatabase
import com.google.firebase.database.ValueEventListener
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull

data class NewsState(
    val feeds: List<Feed> = emptyList(),
    val catalogReady: Boolean = false,
    /** One publisher within `category`, picked from Feeds; null reads the whole section. */
    val source: String? = null,
    val category: String = TOP_STORIES,
    val articles: List<Article> = emptyList(),
    val saved: List<Article> = emptyList(),
    val customSources: List<Feed> = emptyList(),
    val loading: Boolean = true,
    val cached: Boolean = false,
    val message: String? = null,
)

class NewsViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = NewsRepository(application)
    private val mutableState = MutableStateFlow(NewsState())
    val state = mutableState.asStateFlow()
    private var feedJob: Job? = null
    private val bookmarkMutex = Mutex()
    private val sourceMutex = Mutex()
    private var remoteFeeds = defaultFeeds
    private val catalogReceived = CompletableDeferred<Unit>()
    private val bookmarksReady = viewModelScope.launch {
        mutableState.update { it.copy(saved = repository.saved()) }
    }

    // Mobile network, then SIM, then the phone's region setting; none needs a permission or leaves the device.
    private val country = application.getSystemService(TelephonyManager::class.java)
        ?.let { phone -> phone.networkCountryIso.ifBlank { phone.simCountryIso } }
        .orEmpty().ifBlank { Locale.getDefault().country }

    private val database = FirebaseDatabase.getInstance().apply {
        // Keeps the last list for offline launches; throws if a previous view model already enabled it.
        runCatching { setPersistenceEnabled(true) }
    }
    private val feedsRef = database.reference
    private val feedListener = object : ValueEventListener {
        override fun onDataChange(snapshot: DataSnapshot) {
            val tree = snapshot.children.associate { topic ->
                topic.key.orEmpty() to topic.children.associate { it.key.orEmpty() to it.value }
            }
            remoteFeeds = forCountry(parseFeeds(tree), country).ifEmpty { defaultFeeds }
            if (state.value.catalogReady) applyFeeds(mergeSources(remoteFeeds, state.value.customSources))
            catalogReceived.complete(Unit)
        }

        override fun onCancelled(error: DatabaseError) {
            catalogReceived.complete(Unit)
        }
    }

    private val sourcesReady = viewModelScope.launch {
        val custom = repository.customSources()
        mutableState.update { it.copy(customSources = custom) }
    }

    init {
        // Firebase can deliver its persisted catalog before the network responds. Wait for that
        // first snapshot before presenting a section list or starting the initial edition.
        val auth = FirebaseAuth.getInstance()
        if (auth.currentUser != null) {
            feedsRef.addValueEventListener(feedListener)
        } else {
            auth.signInAnonymously()
                .addOnSuccessListener {
                    viewModelScope.launch { feedsRef.addValueEventListener(feedListener) }
                }
                .addOnFailureListener { catalogReceived.complete(Unit) }
        }
        viewModelScope.launch {
            sourcesReady.join()
            withTimeoutOrNull(4_000L) { catalogReceived.await() }
            applyFeeds(mergeSources(remoteFeeds, state.value.customSources))
        }
    }

    override fun onCleared() = feedsRef.removeEventListener(feedListener)

    private fun applyFeeds(next: List<Feed>) {
        val old = state.value
        if (old.catalogReady && next == old.feeds) return
        mutableState.update { it.copy(feeds = next, catalogReady = true) }
        val current = feedsFor(old.category, next, old.source)
        // Reload when the open topic or source was removed or its feeds changed.
        if (feedsFor(old.category, next).isEmpty()) load(firstNewsCategory(next))
        else if (current.isEmpty()) load(old.category)
        else if (!old.catalogReady || current != feedsFor(old.category, old.feeds, old.source)) load(old.category, old.source)
    }

    /** Validates, then test-fetches the feed so only sources that return stories are kept; null on success. */
    suspend fun addSource(name: String, url: String, section: String): SourceError? {
        val feed = when (val check = validateCustomSource(name, url, section, state.value.feeds)) {
            is SourceCheck.Invalid -> return check.error
            is SourceCheck.Valid -> check.feed
        }
        try {
            repository.fetch(feed)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            return SourceError.fromFetchError(error)
        }
        sourcesReady.join()
        return sourceMutex.withLock {
            // The list may have changed during the fetch.
            if (state.value.feeds.any { it.url.equals(feed.url, ignoreCase = true) }) SourceError.DUPLICATE_URL
            else saveSources(state.value.customSources + feed)
        }
    }

    fun removeSource(feed: Feed) {
        viewModelScope.launch {
            sourcesReady.join()
            sourceMutex.withLock {
                saveSources(state.value.customSources - feed)?.let { error -> mutableState.update { it.copy(message = error.message) } }
            }
        }
    }

    private suspend fun saveSources(next: List<Feed>): SourceError? {
        try {
            repository.saveCustomSources(next)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            return SourceError.SAVE_FAILED
        }
        mutableState.update { it.copy(customSources = next) }
        if (state.value.catalogReady) applyFeeds(mergeSources(remoteFeeds, next))
        return null
    }

    /** Opens a section, or one source in it. With no arguments, refreshes what is open. */
    fun load(category: String? = null, source: String? = null) {
        val pick = if (category == null) state.value.source else source
        val section = category ?: state.value.category
        val topic = feedsFor(section, state.value.feeds, pick).ifEmpty { return }
        // A source gets its own cache file; source names may contain characters a file name can't.
        val key = pick?.let { "$section~" + it.replace('/', '-').replace('\\', '-') } ?: section
        feedJob?.cancel()
        feedJob = viewModelScope.launch {
            mutableState.update {
                it.copy(category = section, source = pick,
                    articles = if (it.category == section && it.source == pick) it.articles else emptyList(),
                    loading = true, message = null, cached = false)
            }
            val cached = repository.cached(key)
            if (cached.isNotEmpty()) mutableState.update { it.copy(articles = cached, cached = true) }
            try {
                val fresh = repository.fetchTopic(topic, key, mix = section == TOP_STORIES && pick == null)
                mutableState.update { it.copy(articles = fresh, loading = false, cached = false) }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                mutableState.update { it.copy(loading = false, cached = it.articles.isNotEmpty(),
                    message = if (it.articles.isEmpty()) "Couldn’t load the news. Check your connection and try again."
                    else "You’re reading an offline copy. Refresh when you’re back online.") }
            }
        }
    }

    fun toggleSaved(article: Article) {
        viewModelScope.launch {
            bookmarksReady.join()
            bookmarkMutex.withLock {
                val old = state.value.saved
                val next = if (old.any { it.url == article.url }) old.filterNot { it.url == article.url }
                    else listOf(article) + old
                try {
                    repository.saveBookmarks(next)
                    mutableState.update { it.copy(saved = next) }
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    mutableState.update { it.copy(message = "Couldn’t save this change. Please try again.") }
                }
            }
        }
    }
}
