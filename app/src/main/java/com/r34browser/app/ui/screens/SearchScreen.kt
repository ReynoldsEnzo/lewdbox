package com.r34browser.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.InputChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.r34browser.app.data.local.SavedSearchEntity
import com.r34browser.app.data.local.SearchHistoryEntity
import com.r34browser.app.data.model.TagSuggestion

private val QUICK_FILTER_TAGS = listOf(
    "score:>=100" to "Score 100+",
    "score:>=500" to "Score 500+",
    "video" to "Video",
    "animated" to "Animated",
    "sound" to "With Sound",
    "highres" to "High-Res",
    "sort:score:desc" to "Top Score",
    "-ai_generated" to "No AI"
)

private val REDGIFS_QUICK_TAGS = listOf(
    "Amateur" to "Amateur",
    "Big Ass" to "Big Ass",
    "Blonde" to "Blonde",
    "Hentai" to "Hentai",
    "3D" to "3D",
    "POV" to "POV",
    "Blowjob" to "Blowjob",
    "MILF" to "MILF"
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SearchScreen(
    activeSourceLabel: String,
    useUnderscoreTags: Boolean,
    isRedGifsSource: Boolean = false,
    initialTags: List<String>,
    suggestions: List<TagSuggestion>,
    isLoadingSuggestions: Boolean,
    savedSearches: List<SavedSearchEntity>,
    searchHistory: List<SearchHistoryEntity>,
    onQueryInputChange: (String) -> Unit,
    onExecuteSearch: (List<String>) -> Unit,
    onSaveSearch: (String) -> Unit,
    onDeleteSavedSearch: (Long) -> Unit,
    onDeleteHistoryItem: (String) -> Unit,
    onClearHistory: () -> Unit,
    onBack: () -> Unit
) {
    val selectedTags = remember { mutableStateListOf<String>().apply { addAll(initialTags) } }
    var inputText by remember { mutableStateOf("") }

    LaunchedEffect(inputText) {
        onQueryInputChange(inputText)
    }

    fun addTagToken(raw: String, exclude: Boolean = false) {
        val trimmed = raw.trim()
        val clean = if (useUnderscoreTags) trimmed.replace(" ", "_") else trimmed.replace("_", " ")
        if (clean.isBlank()) return
        val base = clean.removePrefix("-")
        val token = if (useUnderscoreTags && (exclude || clean.startsWith("-"))) "-$base" else base
        selectedTags.removeAll { it.removePrefix("-").equals(base, ignoreCase = true) }
        selectedTags.add(token)
        inputText = ""
    }

    fun toggleTagPolarity(tag: String) {
        if (!useUnderscoreTags) return
        val idx = selectedTags.indexOf(tag)
        if (idx >= 0) {
            selectedTags[idx] = if (tag.startsWith("-")) tag.removePrefix("-") else "-$tag"
        }
    }

    fun submitSearch() {
        if (inputText.isNotBlank()) {
            if (useUnderscoreTags) {
                inputText.trim().split(Regex("\\s+")).forEach { token ->
                    if (token.isNotBlank() && selectedTags.none { it.equals(token, ignoreCase = true) }) {
                        selectedTags.add(token)
                    }
                }
            } else {
                val phrase = inputText.trim()
                if (phrase.isNotBlank() && selectedTags.none { it.equals(phrase, ignoreCase = true) }) {
                    selectedTags.add(phrase)
                }
            }
            inputText = ""
        }
        onExecuteSearch(selectedTags.toList())
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        // Top bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
            }
            Text(
                text = "Search · $activeSourceLabel",
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.weight(1f)
            )
            if (selectedTags.isNotEmpty()) {
                IconButton(onClick = { onSaveSearch(selectedTags.joinToString(" ")) }) {
                    Icon(
                        imageVector = Icons.Default.BookmarkBorder,
                        contentDescription = "Save search",
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }
            Button(
                onClick = { submitSearch() },
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                shape = RoundedCornerShape(12.dp)
            ) {
                Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Go")
            }
        }

        // Input box
        OutlinedTextField(
            value = inputText,
            onValueChange = { inputText = it },
            placeholder = {
                Text(
                    if (useUnderscoreTags) {
                        "Type a tag for $activeSourceLabel (e.g. zelda, animated)..."
                    } else {
                        "Search in $activeSourceLabel (e.g. amateur, big ass, 3d)..."
                    }
                )
            },
            singleLine = true,
            leadingIcon = {
                Icon(Icons.Default.Search, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            },
            trailingIcon = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (isLoadingSuggestions) {
                        CircularProgressIndicator(
                            modifier = Modifier
                                .size(18.dp)
                                .padding(end = 4.dp),
                            strokeWidth = 2.dp
                        )
                    }
                    if (inputText.isNotBlank()) {
                        IconButton(onClick = { addTagToken(inputText, exclude = false) }) {
                            Icon(Icons.Default.Add, contentDescription = "Add tag")
                        }
                        IconButton(onClick = { inputText = "" }) {
                            Icon(Icons.Default.Close, contentDescription = "Clear")
                        }
                    }
                }
            },
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.None,
                autoCorrectEnabled = false,
                keyboardType = KeyboardType.Ascii,
                imeAction = ImeAction.Search
            ),
            keyboardActions = KeyboardActions(onSearch = { submitSearch() }),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp)
        )

        // Selected tag chips
        if (selectedTags.isNotEmpty()) {
            Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (useUnderscoreTags) {
                            "Active tags in $activeSourceLabel (tap to include/exclude)"
                        } else {
                            "Active search terms in $activeSourceLabel"
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    TextButton(onClick = { selectedTags.clear() }) {
                        Text("Clear all", fontSize = 12.sp)
                    }
                }
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    selectedTags.forEach { tag ->
                        val isExcluded = tag.startsWith("-")
                        InputChip(
                            selected = true,
                            onClick = { toggleTagPolarity(tag) },
                            label = { Text(tag, fontWeight = FontWeight.Medium) },
                            trailingIcon = {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = "Remove",
                                    modifier = Modifier
                                        .size(16.dp)
                                        .clickable { selectedTags.remove(tag) }
                                )
                            },
                            colors = InputChipDefaults.inputChipColors(
                                selectedContainerColor = if (isExcluded) {
                                    MaterialTheme.colorScheme.errorContainer
                                } else {
                                    MaterialTheme.colorScheme.primaryContainer
                                },
                                selectedLabelColor = if (isExcluded) {
                                    MaterialTheme.colorScheme.onErrorContainer
                                } else {
                                    MaterialTheme.colorScheme.onPrimaryContainer
                                }
                            )
                        )
                    }
                }
            }
        }

        // Scrollable suggestions OR quick filters + saved + history
        LazyColumn(
            contentPadding = PaddingValues(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            if (inputText.trim().length >= 2 && suggestions.isNotEmpty()) {
                item {
                    Text(
                        text = "Tag Suggestions",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(bottom = 4.dp)
                    )
                }
                items(suggestions, key = { it.value }) { suggestion ->
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { addTagToken(suggestion.value, exclude = false) }
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = suggestion.value,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                                suggestion.count?.let { cnt ->
                                    Text(
                                        text = "$cnt posts",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            if (useUnderscoreTags) {
                                IconButton(
                                    onClick = { addTagToken(suggestion.value, exclude = true) },
                                    modifier = Modifier.size(34.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Remove,
                                        contentDescription = "Exclude",
                                        tint = MaterialTheme.colorScheme.error
                                    )
                                }
                            }
                            IconButton(
                                onClick = { addTagToken(suggestion.value, exclude = false) },
                                modifier = Modifier.size(34.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Add,
                                    contentDescription = "Include",
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }
            } else {
                // Quick filter chips (tailored per source)
                val quickList = when {
                    isRedGifsSource -> REDGIFS_QUICK_TAGS
                    useUnderscoreTags -> QUICK_FILTER_TAGS
                    else -> emptyList()
                }
                if (quickList.isNotEmpty()) {
                    item {
                        Text(
                            text = if (isRedGifsSource) "Popular on RedGIFs" else "Quick Filters",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Spacer(Modifier.height(6.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            quickList.forEach { (tagValue, label) ->
                                AssistChip(
                                    onClick = {
                                        if (isRedGifsSource) {
                                            addTagToken(tagValue, exclude = false)
                                            submitSearch()
                                        } else {
                                            addTagToken(tagValue, exclude = false)
                                        }
                                    },
                                    label = { Text(label, fontSize = 12.sp) }
                                )
                            }
                        }
                    }
                }

                // Saved searches
                if (savedSearches.isNotEmpty()) {
                    item {
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = "Saved Searches",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    items(savedSearches, key = { "saved_${it.id}" }) { saved ->
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surface,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    onExecuteSearch(saved.query.split(Regex("\\s+")).filter { it.isNotBlank() })
                                }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Bookmark,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(10.dp))
                                Text(
                                    text = saved.query,
                                    style = MaterialTheme.typography.bodyMedium,
                                    modifier = Modifier.weight(1f)
                                )
                                IconButton(
                                    onClick = { onDeleteSavedSearch(saved.id) },
                                    modifier = Modifier.size(30.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Delete,
                                        contentDescription = "Delete",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                // Recent search history
                if (searchHistory.isNotEmpty()) {
                    item {
                        Spacer(Modifier.height(8.dp))
                        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
                        Spacer(Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Recent Searches",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            TextButton(onClick = onClearHistory) {
                                Text("Clear", fontSize = 12.sp)
                            }
                        }
                    }
                    items(searchHistory, key = { "hist_${it.query}" }) { item ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    onExecuteSearch(item.query.split(Regex("\\s+")).filter { it.isNotBlank() })
                                }
                                .padding(horizontal = 6.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.History,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(10.dp))
                            Text(
                                text = item.query,
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(
                                onClick = { onDeleteHistoryItem(item.query) },
                                modifier = Modifier.size(28.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = "Delete",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
