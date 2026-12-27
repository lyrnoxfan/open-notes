package com.example.privatenotes.feature.trash

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.SearchOff
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.privatenotes.R
import com.example.privatenotes.data.local.NoteEntity
import com.example.privatenotes.data.repository.NoteRepository
import com.example.privatenotes.feature.notes.SearchField
import com.example.privatenotes.feature.notes.plainExcerpt
import com.example.privatenotes.feature.notes.highlighted
import com.example.privatenotes.ui.components.EmptyPage
import com.example.privatenotes.ui.components.NoteOutlinedButton
import com.example.privatenotes.ui.components.readingWidth
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.ceil

/**
 * Trash (§8): shows when each note was deleted and how long is left, with restore and
 * permanent deletion behind a confirmation.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TrashScreen(
    viewModel: TrashViewModel,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val query by viewModel.query.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val context = LocalContext.current
    LaunchedEffect(viewModel) {
        viewModel.notices.collect { snackbar.showSnackbar(context.getString(it)) }
    }

    LaunchedEffect(Unit) { viewModel.purgeExpired() }

    TrashContent(
        notes = state.notes,
        query = query,
        onQueryChange = viewModel::search,
        onRestoreAll = viewModel::restoreAll,
        snackbar = snackbar,
        isLoading = state.isLoading || query != state.query,
        errorMessage = if (state.loadFailed) stringResource(R.string.trash_load_failed) else null,
        onRestore = viewModel::restore,
        onDeleteForever = viewModel::permanentlyDelete,
        onBack = onBack,
        modifier = modifier,
    )
}

/**
 * The trash as a pure function of its state, so the three branches can be previewed without a
 * database.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun TrashContent(
    notes: List<NoteEntity>,
    isLoading: Boolean,
    errorMessage: String?,
    onRestore: (String) -> Unit,
    onDeleteForever: (String) -> Unit,
    query: String = "",
    onQueryChange: (String) -> Unit = {},
    onRestoreAll: (List<String>) -> Unit = {},
    snackbar: SnackbarHostState = remember { SnackbarHostState() },
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var pendingDeletion by remember(notes, query) { mutableStateOf<NoteEntity?>(null) }

    var restoreIds by remember(notes, query) { mutableStateOf<List<String>?>(null) }
    restoreIds?.let { ids ->
        AlertDialog(
            onDismissRequest = { restoreIds = null },
            title = { Text(stringResource(R.string.trash_restore_confirm, ids.size)) },
            text = { Text(stringResource(R.string.trash_restore_hint)) },
            confirmButton = {
                TextButton(onClick = {
                    restoreIds = null
                    onRestoreAll(ids)
                }) { Text(stringResource(R.string.trash_restore)) }
            },
            dismissButton = {
                TextButton(onClick = { restoreIds = null }) { Text(stringResource(R.string.trash_cancel)) }
            },
        )
    }

    pendingDeletion?.let { note ->
        AlertDialog(
            onDismissRequest = { pendingDeletion = null },
            title = { Text(stringResource(R.string.trash_confirm_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        text = note.title.ifBlank { plainExcerpt(note.content) }
                            .ifBlank { stringResource(R.string.note_untitled) },
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Text(stringResource(R.string.trash_confirm_body))
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeleteForever(note.id)
                        pendingDeletion = null
                    },
                ) {
                    Text(
                        text = stringResource(R.string.trash_confirm_action),
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeletion = null }) {
                    Text(stringResource(R.string.trash_cancel))
                }
            },
        )
    }

    Scaffold(
        modifier = modifier,
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                            contentDescription = stringResource(R.string.trash_back),
                        )
                    }
                },
                title = {
                    Text(
                        text = stringResource(R.string.trash_title),
                        style = MaterialTheme.typography.headlineSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    titleContentColor = MaterialTheme.colorScheme.onBackground,
                    navigationIconContentColor = MaterialTheme.colorScheme.onBackground,
                ),
            )
        },
        containerColor = MaterialTheme.colorScheme.background,
    ) { innerPadding ->
        Box(Modifier.fillMaxSize().padding(innerPadding), contentAlignment = Alignment.TopCenter) {
            Column(Modifier.readingWidth()) {
                SearchField(query, onQueryChange, testTag = "trash_search")
                Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                    when {
                        isLoading -> CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                        errorMessage != null -> Text(
                            text = errorMessage,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.padding(32.dp),
                        )
                        notes.isEmpty() && query.isNotBlank() -> EmptyPage(
                            badge = Icons.Outlined.SearchOff,
                            title = stringResource(R.string.trash_no_results),
                            detail = stringResource(R.string.trash_no_results_hint),
                        ) {
                            NoteOutlinedButton(onClick = { onQueryChange("") }) {
                                Text(stringResource(R.string.note_list_clear_search))
                            }
                        }
                        notes.isEmpty() -> EmptyPage(
                            badge = Icons.Outlined.DeleteOutline,
                            title = stringResource(R.string.trash_empty_title),
                            detail = stringResource(R.string.trash_empty_hint),
                        )
                        else -> LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(vertical = 8.dp),
                        ) {
                            item {
                                FlowRow(
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(
                                        text = stringResource(R.string.trash_count, notes.size),
                                        modifier = Modifier.padding(vertical = 14.dp),
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    if (notes.size > 1) {
                                        TextButton(onClick = { restoreIds = notes.map { it.id } }) {
                                            Text(stringResource(
                                                if (query.isBlank()) R.string.trash_restore_all else R.string.trash_restore_results,
                                            ))
                                        }
                                    }
                                }
                            }
                            items(notes, key = { it.id }) { note ->
                                TrashRow(
                                    query = query,
                                    note = note,
                                    onRestore = { onRestore(note.id) },
                                    onDeleteForever = { pendingDeletion = note },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TrashRow(
    query: String,
    note: NoteEntity,
    onRestore: () -> Unit,
    onDeleteForever: () -> Unit,
) {
    val deletedAt = note.deletedAt ?: return
    val now = System.currentTimeMillis()
    val remainingDays = remainingDays(deletedAt, now)

    Column(modifier = Modifier.fillMaxWidth()
        .padding(horizontal = 16.dp, vertical = 6.dp)
        .background(MaterialTheme.colorScheme.surface, MaterialTheme.shapes.large)
        .padding(20.dp)) {
        Text(
            text = highlighted(note.title.ifBlank { stringResource(R.string.note_untitled) }, query),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onBackground,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        val excerpt = remember(note.content, query) { plainExcerpt(note.content, query) }
        if (excerpt.isNotBlank()) {
            Text(
                text = highlighted(excerpt, query),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 6.dp),
            )
        }
        FlowRow(
            modifier = Modifier.padding(top = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            val urgent = remainingDays <= 3
            val colors = MaterialTheme.colorScheme
            Text(
                text = if (remainingDays <= 0) stringResource(R.string.trash_cleanup_today)
                    else stringResource(R.string.trash_remaining_days, remainingDays),
                style = MaterialTheme.typography.labelSmall,
                color = if (urgent) colors.onErrorContainer else colors.onPrimaryContainer,
                modifier = Modifier.background(
                    if (urgent) colors.errorContainer else colors.primaryContainer,
                    MaterialTheme.shapes.small,
                ).padding(horizontal = 8.dp, vertical = 4.dp),
            )
            Text(
                text = stringResource(R.string.trash_deleted_at, formatTimestamp(deletedAt)),
                style = MaterialTheme.typography.labelSmall,
                color = colors.onSurfaceVariant,
                modifier = Modifier.padding(vertical = 4.dp),
            )
        }
        FlowRow(
            modifier = Modifier.padding(top = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            TextButton(
                onClick = onRestore,
                contentPadding = PaddingValues(horizontal = 0.dp, vertical = 6.dp),
            ) {
                Text(
                    text = stringResource(R.string.trash_restore),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            TextButton(
                onClick = onDeleteForever,
                contentPadding = PaddingValues(horizontal = 0.dp, vertical = 6.dp),
            ) {
                Text(
                    text = stringResource(R.string.trash_delete_forever),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.error,
                )
            }
        }
    }
}

/** Whole days left before automatic cleanup; never negative. */
internal fun remainingDays(deletedAtMillis: Long, nowMillis: Long): Int {
    val expiresAt = deletedAtMillis + NoteRepository.TRASH_RETENTION_MILLIS
    val remaining = expiresAt - nowMillis
    if (remaining <= 0) return 0
    return ceil(remaining / (24.0 * 60 * 60 * 1000)).toInt()
}

private val trashTimestampFormatter: DateTimeFormatter =
    DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")

private fun formatTimestamp(epochMillis: Long): String =
    trashTimestampFormatter.format(Instant.ofEpochMilli(epochMillis).atZone(ZoneId.systemDefault()))
