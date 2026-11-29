package com.hemant.myfeed.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.hemant.myfeed.data.Article
import com.hemant.myfeed.data.NewsRepository
import com.hemant.myfeed.data.feeds
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

data class NewsState(
    val category: String = "Headlines",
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

    init { load("Headlines") }

    fun load(category: String = state.value.category) {
        val feed = feeds.firstOrNull { it.category == category } ?: return
        feedJob?.cancel()
        feedJob = viewModelScope.launch {
            mutableState.update {
                it.copy(category = category, articles = if (it.category == category) it.articles else emptyList(),
                    loading = true, message = null, cached = false)
            }
            val cached = repository.cached(category)
            if (cached.isNotEmpty()) mutableState.update { it.copy(articles = cached, cached = true) }
            try {
                val fresh = repository.fetch(feed)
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
