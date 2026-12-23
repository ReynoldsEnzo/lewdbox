package com.r34browser.app.ui

import com.r34browser.app.data.model.DoujinDetail
import com.r34browser.app.data.model.DoujinSummary
import com.r34browser.app.data.model.FormatFilter
import com.r34browser.app.data.model.MediaFilter
import com.r34browser.app.data.model.Post
import com.r34browser.app.data.model.SortMode

data class ExploreUiState(
    val queryTags: List<String> = emptyList(),
    val sortMode: SortMode = SortMode.TOP_SCORE,
    val mediaFilter: MediaFilter = MediaFilter.ALL,
    val formatFilter: FormatFilter = FormatFilter.ALL,
    val isCrossSearch: Boolean = false,
    val posts: List<Post> = emptyList(),
    val currentPage: Int = 0,
    val isLoading: Boolean = false,
    val isLoadingMore: Boolean = false,
    val isRefreshing: Boolean = false,
    val endReached: Boolean = false,
    val errorMessage: String? = null,
    val needsApiAuth: Boolean = false
) {
    val displayQuery: String
        get() = queryTags.joinToString(" ")

    val visiblePosts: List<Post>
        get() = if (formatFilter == FormatFilter.ALL) posts else posts.filter { it.matchesFormatFilter(formatFilter) }
}

data class ReelsUiState(
    val videos: List<Post> = emptyList(),
    val title: String = "Video Reels",
    val isCustomPlaylist: Boolean = false,
    val currentPage: Int = 0,
    val isLoading: Boolean = false,
    val isLoadingMore: Boolean = false,
    val endReached: Boolean = false,
    val errorMessage: String? = null
)

data class DoujinBrowseState(
    val query: String = "",
    val items: List<DoujinSummary> = emptyList(),
    val currentPage: Int = 0,
    val isLoading: Boolean = false,
    val isLoadingMore: Boolean = false,
    val isRefreshing: Boolean = false,
    val endReached: Boolean = false,
    val errorMessage: String? = null,
    val cloudflareUrl: String? = null
)

data class DoujinReaderUiState(
    val summary: DoujinSummary? = null,
    val detail: DoujinDetail? = null,
    val initialPage: Int = 0,
    val isLoading: Boolean = false,
    val errorMessage: String? = null,
    val cloudflareUrl: String? = null
)

enum class PinVerifyResult {
    MATCHED_REAL,
    MATCHED_DECOY,
    WRONG_PIN,
    LOCKED_OUT
}

data class ViewerContext(
    val posts: List<Post> = emptyList(),
    val initialIndex: Int = 0,
    val sourceTitle: String = "Explore",
    val canLoadMoreFromExplore: Boolean = false
)
