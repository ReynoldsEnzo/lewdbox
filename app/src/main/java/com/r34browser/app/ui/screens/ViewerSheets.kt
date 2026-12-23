package com.r34browser.app.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.r34browser.app.data.local.CollectionEntity
import com.r34browser.app.data.model.BooruSource
import com.r34browser.app.data.model.Post
import com.r34browser.app.data.model.PostComment
import com.r34browser.app.data.model.PostNote
import com.r34browser.app.data.model.TagCategory
import kotlinx.coroutines.flow.Flow

internal fun tagCategoryColors(cat: TagCategory): Pair<Color, Color> = when (cat) {
    TagCategory.ARTIST -> Color(0xFF3A2013) to Color(0xFFFDBA74)
    TagCategory.COPYRIGHT -> Color(0xFF2B1B3D) to Color(0xFFD8B4FE)
    TagCategory.CHARACTER -> Color(0xFF123020) to Color(0xFF86EFAC)
    TagCategory.META -> Color(0xFF15283F) to Color(0xFF93C5FD)
    TagCategory.GENERAL -> Color(0xFF1D242E) to Color(0xFFE2E8F0)
}

@Composable
internal fun ViewerActionButton(
    icon: ImageVector,
    label: String,
    tint: Color,
    onClick: () -> Unit
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp)
    ) {
        Icon(imageVector = icon, contentDescription = label, tint = tint, modifier = Modifier.size(24.dp))
        Spacer(Modifier.height(3.dp))
        Text(label, color = Color.White, fontSize = 11.sp)
    }
}

@Composable
internal fun ViewerCollectionDialog(
    post: Post,
    collections: List<CollectionEntity>,
    observeCollectionIdsForPost: (String) -> Flow<Set<Long>>,
    onTogglePostInCollection: (Post, Long, Boolean) -> Unit,
    onCreateCollection: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val postCollectionIds by remember(post.postKey) {
        observeCollectionIdsForPost(post.postKey)
    }.collectAsState(initial = emptySet())
    var newColName by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add to Collection") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (collections.isEmpty()) {
                    Text(
                        "No collections created yet. Create one below:",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    collections.forEach { col ->
                        val checked = postCollectionIds.contains(col.id)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onTogglePostInCollection(post, col.id, checked) }
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(
                                checked = checked,
                                onCheckedChange = { onTogglePostInCollection(post, col.id, checked) }
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(col.name, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    OutlinedTextField(
                        value = newColName,
                        onValueChange = { newColName = it },
                        placeholder = { Text("New collection...") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(
                        onClick = {
                            if (newColName.isNotBlank()) {
                                onCreateCollection(newColName)
                                newColName = ""
                            }
                        }
                    ) {
                        Icon(Icons.Default.Add, contentDescription = "Create")
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun ViewerDetailsBottomSheet(
    post: Post,
    comments: List<PostComment>,
    notes: List<PostNote>,
    tagCategoryCache: Map<String, TagCategory>,
    isLoadingComments: Boolean,
    onSearchTag: (String) -> Unit,
    onSelectTag: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val sortedTags = remember(post.tags, tagCategoryCache) {
        post.tags.sortedWith(
            compareBy<String> { (tagCategoryCache[it] ?: TagCategory.GENERAL).sortOrder }
                .thenBy { it }
        )
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        LazyColumn(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
        ) {
            item {
                Text(text = "Post #${post.id}", style = MaterialTheme.typography.titleLarge)
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Score: ${post.score}  •  ${post.width}×${post.height}  •  Type: ${post.mediaType.name}" +
                        if (post.hasSound) "  •  Sound" else "",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary
                )
                if (post.owner.isNotBlank()) {
                    Text(
                        text = "Posted by: ${post.owner}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (post.source.isNotBlank()) {
                    Text(
                        text = "Source: ${post.source}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.tertiary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .padding(top = 4.dp)
                            .clickable {
                                if (post.source.startsWith("http")) {
                                    runCatching {
                                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(post.source)))
                                    }
                                }
                            }
                    )
                }

                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (post.parentId > 0L) {
                        OutlinedButton(
                            onClick = {
                                onDismiss()
                                onSearchTag("parent:${post.parentId}")
                            },
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Icon(Icons.Default.Link, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Series / Parent #${post.parentId}", fontSize = 12.sp)
                        }
                    } else {
                        OutlinedButton(
                            onClick = {
                                onDismiss()
                                onSearchTag("parent:${post.id}")
                            },
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Icon(Icons.Default.Link, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("View related variations", fontSize = 12.sp)
                        }
                    }
                }
            }

            item {
                HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "Tags (${post.tags.size}) — tap a tag for actions",
                    style = MaterialTheme.typography.titleMedium
                )
                Spacer(Modifier.height(6.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    listOf(
                        TagCategory.ARTIST,
                        TagCategory.COPYRIGHT,
                        TagCategory.CHARACTER,
                        TagCategory.META
                    ).forEach { cat ->
                        val (_, fg) = tagCategoryColors(cat)
                        Text(
                            text = "● ${cat.label}",
                            color = fg,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    sortedTags.forEach { tag ->
                        val cat = tagCategoryCache[tag] ?: TagCategory.GENERAL
                        val (bg, fg) = tagCategoryColors(cat)
                        AssistChip(
                            onClick = { onSelectTag(tag) },
                            label = { Text(tag, fontSize = 12.sp, color = fg) },
                            colors = AssistChipDefaults.assistChipColors(containerColor = bg),
                            border = BorderStroke(1.dp, fg.copy(alpha = 0.25f))
                        )
                    }
                }
            }

            if (notes.isNotEmpty()) {
                item {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "Translations / Danbooru Notes (${notes.size})",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                items(notes, key = { "note_${it.id}" }) { note ->
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = note.body,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }
            }

            item {
                HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                Spacer(Modifier.height(8.dp))
                Text(text = "Comments (${comments.size})", style = MaterialTheme.typography.titleMedium)
            }

            if (isLoadingComments) {
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(24.dp))
                    }
                }
            } else if (comments.isEmpty()) {
                item {
                    Text(
                        text = "No comments on this post.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(bottom = 16.dp)
                    )
                }
            } else {
                items(comments, key = { it.id }) { comment ->
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = comment.creator,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = comment.createdAt,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Spacer(Modifier.height(4.dp))
                            Text(text = comment.body, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }

            item { Spacer(Modifier.height(20.dp)) }
        }
    }
}

@Composable
internal fun ViewerTagActionDialog(
    tag: String,
    booruSource: BooruSource,
    onSearchTag: (String) -> Unit,
    onAddTagToSearch: (String) -> Unit,
    onFollowCreator: (BooruSource, String, String) -> Unit,
    onBlacklistTag: (String) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(tag) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                TagActionOption(Icons.Default.Search, "Search this tag") {
                    onDismiss()
                    onSearchTag(tag)
                }
                TagActionOption(Icons.Default.Add, "Add to current search") {
                    onDismiss()
                    onAddTagToSearch(tag)
                }
                TagActionOption(Icons.Default.Remove, "Exclude from search (-$tag)") {
                    onDismiss()
                    onAddTagToSearch("-$tag")
                }
                TagActionOption(Icons.Default.PersonAdd, "Follow this tag / artist") {
                    onDismiss()
                    onFollowCreator(booruSource, tag, tag)
                }
                TagActionOption(Icons.Default.Block, "Add to global blacklist") {
                    onDismiss()
                    onBlacklistTag(tag)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )
}

@Composable
private fun TagActionOption(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(12.dp))
        Text(label, style = MaterialTheme.typography.bodyMedium)
    }
}
