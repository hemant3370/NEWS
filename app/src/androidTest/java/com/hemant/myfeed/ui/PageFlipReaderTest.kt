package com.hemant.myfeed.ui

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import com.hemant.myfeed.data.Article
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class PageFlipReaderTest {
    @get:Rule val compose = createComposeRule()
    private val stories = List(3) { Article("Story $it", "Summary $it", "https://example.com/$it", "World", "Example", "") }

    @Test fun nextAndPreviousRespectBoundaries() {
        compose.setContent { NewsTheme { PageFlipReader(stories, emptySet(), false, {}, {}, {}, Modifier.fillMaxSize()) } }
        compose.onNodeWithText("← Previous").assertIsNotEnabled()
        compose.onNodeWithText("Next →").performClick()
        compose.onNodeWithContentDescription("Story 2 of 3").assertExists()
        compose.onNodeWithText("Next →").performClick()
        compose.onNodeWithText("Next →").assertIsNotEnabled()
        compose.onNodeWithText("← Previous").performClick()
        compose.onNodeWithContentDescription("Story 2 of 3").assertExists()
    }

    @Test fun swipeTurnsPageAndSaveTargetsVisibleArticle() {
        var saved: Article? = null
        compose.setContent { NewsTheme { PageFlipReader(stories, emptySet(), false, { saved = it }, {}, {}, Modifier.fillMaxSize()) } }
        compose.onNodeWithTag("storyPager").performTouchInput { swipeLeft() }
        compose.waitForIdle()
        compose.onNodeWithContentDescription("Story 2 of 3").assertExists()
        compose.onNodeWithTag("save:https://example.com/1")
            .performScrollTo().performClick()
        assertEquals(stories[1], saved)
    }

    @Test fun reducedMotionKeepsButtonNavigation() {
        compose.setContent { NewsTheme { PageFlipReader(stories, emptySet(), true, {}, {}, {}, Modifier.fillMaxSize()) } }
        compose.onNodeWithText("Next →").performClick()
        compose.onNodeWithContentDescription("Story 2 of 3").assertExists()
    }
}
