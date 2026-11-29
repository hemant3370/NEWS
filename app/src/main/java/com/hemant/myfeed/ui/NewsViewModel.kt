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
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.FirebaseDatabase
import com.google.firebase.database.ValueEventListener
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

data class NewsState(
    val feeds: List<Feed> = defaultFeeds,
    val category: String = TOP_STORIES,
    val articles: List<Article> = emptyList(),
    val saved: List<Article> = emptyList(),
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
            applyFeeds(forCountry(parseFeeds(tree), country))
        }
        override fun onCancelled(error: DatabaseError) = Unit // Keep the current list.
    }

    init {
        // Start with the built-in list, then switch to the database list once signed in.
        load(firstNewsCategory(state.value.feeds))
        val auth = FirebaseAuth.getInstance()
        if (auth.currentUser != null) feedsRef.addValueEventListener(feedListener)
        else auth.signInAnonymously().addOnSuccessListener { feedsRef.addValueEventListener(feedListener) }
    }

    override fun onCleared() = feedsRef.removeEventListener(feedListener)

    private fun applyFeeds(next: List<Feed>) {
        val old = state.value
        if (next == old.feeds) return
        mutableState.update { it.copy(feeds = next) }
        val current = feedsFor(old.category, next)
        // Reload when the open topic was removed or its sources changed.
        if (current.isEmpty()) load(firstNewsCategory(next))
        else if (current != feedsFor(old.category, old.feeds)) load(old.category)
    }

    fun load(category: String = state.value.category) {
        val topic = feedsFor(category, state.value.feeds).ifEmpty { return }
        feedJob?.cancel()
        feedJob = viewModelScope.launch {
            mutableState.update {
                it.copy(category = category, articles = if (it.category == category) it.articles else emptyList(),
                    loading = true, message = null, cached = false)
            }
            val cached = repository.cached(category)
            if (cached.isNotEmpty()) mutableState.update { it.copy(articles = cached, cached = true) }
            try {
                val fresh = repository.fetchTopic(topic, category, mix = category == TOP_STORIES)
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
