package com.example.privatenotes.feature.notes

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Pending
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.input.TextFieldDecorator
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.withFrameNanos
import kotlinx.coroutines.flow.drop
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.Undo
import androidx.compose.material.icons.automirrored.outlined.Redo
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material3.Surface
import androidx.compose.material3.HorizontalDivider
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.MutableIntState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.privatenotes.R
import com.example.privatenotes.data.ReadingSize
import com.example.privatenotes.data.repository.TagRepository
import com.example.privatenotes.ui.components.ContentMaxWidth
import com.example.privatenotes.ui.theme.tagColors

/** Preserve the picker insertion point across activity recreation while the system picker is open. */
@Composable
internal fun rememberMediaInsertionOffset(initial: Int): MutableIntState =
    rememberSaveable { mutableIntStateOf(initial) }

/**
 * Note editor.
 *
 * There is no save button: the text is persisted by the debounce pipeline in
 * [NoteEditorViewModel], and leaving the screen or backgrounding the app forces a final write.
 * The status line reflects what the database actually did.
 *
 * Edit and preview share one string held by the ViewModel, so switching between them can neither
 * lose text nor lose uncommitted input; the caret lives here and survives the switch (§7.2).
 *
 * Both modes share the same horizontal gutters. The reading size is applied only to the
 * preview, so changing it leaves the editable buffer and cursor geometry alone.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NoteEditorScreen(
    viewModel: NoteEditorViewModel,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    appLock: com.example.privatenotes.security.AppLock? = null,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val readingSize by viewModel.readingSize.collectAsStateWithLifecycle()
    val insertionOffset = rememberMediaInsertionOffset(state.content.length)
    val imagePicker = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.OpenDocument()) { uri ->
        appLock?.endSystemUi()
        uri?.let { viewModel.importMedia(it, false, insertionOffset.intValue) }
    }
    val videoPicker = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.OpenDocument()) { uri ->
        appLock?.endSystemUi()
        uri?.let { viewModel.importMedia(it, true, insertionOffset.intValue) }
    }
    LaunchedEffect(state.isDeleted) {
        if (state.isDeleted) onBack()
    }

    EditorContent(
        state = state,
        readingSize = readingSize,
        onReadingSizeChange = viewModel::setReadingSize,
        onTitleChange = viewModel::onTitleChange,
        onContentChange = viewModel::onContentChange,
        onTogglePreview = viewModel::togglePreview,
        onDelete = viewModel::deleteNote,
        onAddTag = viewModel::addTag,
        onRemoveTag = viewModel::removeTag,
        onBack = onBack,
        onFlush = viewModel::flushInBackground,
        onHistory = viewModel::stepHistory,
        onRemoveMedia = viewModel::removeMedia,
        viewModelMediaImagePreview = viewModel::mediaImagePreview,
        viewModelMediaVideoSource = viewModel::mediaVideoSource,
        mediaContent = { bodyText, caretOffset ->
            MediaAttachments(state,
            onImage = {
                insertionOffset.intValue = caretOffset
                viewModel.onContentChange(bodyText)
                appLock?.beginSystemUi()
                try { imagePicker.launch(arrayOf("image/jpeg", "image/png", "image/webp", "image/gif")) }
                catch (_: Exception) { appLock?.endSystemUi() }
            },
            onVideo = {
                insertionOffset.intValue = caretOffset
                viewModel.onContentChange(bodyText)
                appLock?.beginSystemUi()
                try { videoPicker.launch(arrayOf("video/mp4", "video/webm", "video/3gpp")) }
                catch (_: Exception) { appLock?.endSystemUi() }
            })
        },
        modifier = modifier,
    )
}

/**
 * The editor as a pure function of its state, so every combination can be previewed: empty,
 * long, preview mode, saving, failed.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun EditorContent(
    state: NoteEditorUiState,
    onTitleChange: (String) -> Unit,
    onContentChange: (String) -> Unit,
    onTogglePreview: () -> Unit,
    onDelete: () -> Unit,
    onAddTag: (String) -> Unit,
    onRemoveTag: (EditorTag) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    readingSize: ReadingSize = ReadingSize.NORMAL,
    onReadingSizeChange: (ReadingSize) -> Unit = {},
    onFlush: () -> Unit = {},
    onHistory: (Boolean) -> EditorHistory.Result? = { null },
    mediaContent: @Composable (String, Int) -> Unit = { _, _ -> },
    onRemoveMedia: (com.example.privatenotes.data.media.NoteMediaEntity) -> Unit = {},
    viewModelMediaImagePreview: suspend (com.example.privatenotes.data.media.NoteMediaEntity) -> android.graphics.Bitmap = { error("媒体预览不可用") },
    viewModelMediaVideoSource: suspend (com.example.privatenotes.data.media.NoteMediaEntity) -> android.media.MediaDataSource = { error("媒体预览不可用") },
) {
    var menuOpen by remember { mutableStateOf(false) }
    var tagDialogOpen by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }

    // A failed save is easy to miss when the status line is not being watched: buzz once so the
    // failure is felt, not just seen.
    val haptic = LocalHapticFeedback.current
    LaunchedEffect(state.saveStatus) {
        if (state.saveStatus is SaveStatus.Failed) {
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        }
    }

    // One editing buffer owns text, selection and IME composition, independent of Room's
    // asynchronous String snapshots. The state-based field exposes its real scroll state and
    // does not issue the legacy field's stale selection-at-focus bring-into-view request.
    // The ViewModel owns the draft. Saving a second copy of a long document and the
    // field's undo stack in the Activity Bundle can exceed the Binder transaction limit.
    val bodyState = rememberSaveable(saver = Saver<TextFieldState, IntArray>(
        save = { intArrayOf(it.selection.start, it.selection.end) },
        restore = { TextFieldState(state.content, TextRange(it[0], it[1])) },
    )) { TextFieldState(state.content, TextRange.Zero) }
    fun stepHistory(redo: Boolean) {
        // Drain input before changing direction, even if snapshotFlow hasn't resumed yet.
        onContentChange(bodyState.text.toString())
        val change = onHistory(redo) ?: return
        if (!change.title) bodyState.edit {
            replace(0, length, change.text)
            selection = TextRange(change.caret)
        }
    }
    val currentOnContentChange by rememberUpdatedState(onContentChange)
    LaunchedEffect(bodyState) {
        snapshotFlow { bodyState.text.toString() }.drop(1).collect { currentOnContentChange(it) }
    }
    // Load once. Saved String echoes must never replace a newer editing buffer or reset its
    // selection/composition; edits flow out of TextFieldState, not back into it on each save.
    var bodyLoaded by remember { mutableStateOf(state.isLoaded) }
    // Keep the same native input connection after deleting the last embedded object.
    var richBody by remember { mutableStateOf(false) }
    if (!richBody) {
        val text = bodyState.text.toString()
        if (remember(text) { editorMediaIds(text).isNotEmpty() }) richBody = true
    }
    LaunchedEffect(state.isLoaded) {
        if (state.isLoaded && !bodyLoaded) {
            bodyState.edit {
                replace(0, length, state.content)
                selection = TextRange.Zero
            }
            bodyLoaded = true
        }
    }
    LaunchedEffect(state.bodyMutationRevision, bodyLoaded) {
        if (bodyLoaded && bodyState.text.toString() != state.content) {
            bodyState.edit {
                replace(0, length, state.content)
                selection = TextRange(state.content.length)
            }
        }
    }
    androidx.activity.compose.BackHandler {
        if (!state.mediaBusy) {
            onContentChange(bodyState.text.toString())
            onBack()
        }
    }
    // Lifecycle saves must sample the actual buffer BEFORE flushing the ViewModel. Otherwise
    // an immediate background/exit can outrun snapshotFlow's final keystroke delivery.
    val lifecycleOwner = LocalLifecycleOwner.current
    val currentOnFlush by rememberUpdatedState(onFlush)
    DisposableEffect(lifecycleOwner, bodyState) {
        fun flushBuffer() {
            if (bodyLoaded) currentOnContentChange(bodyState.text.toString())
            currentOnFlush()
        }
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) flushBuffer()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            flushBuffer()
        }
    }

    if (tagDialogOpen) {
        TagDialog(
            onDismiss = { tagDialogOpen = false },
            onConfirm = { name ->
                onAddTag(name)
                tagDialogOpen = false
            },
        )
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text(stringResource(R.string.editor_delete_confirm_title)) },
            text = { Text(stringResource(R.string.editor_delete_confirm_body)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    onContentChange(bodyState.text.toString())
                    onDelete()
                }) {
                    Text(
                        text = stringResource(R.string.editor_delete),
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }) {
                    Text(stringResource(R.string.dialog_cancel))
                }
            },
        )
    }

    // At large accessibility font scales, the title, tag editor and media actions can consume
    // the entire resized window when the IME opens. Keep the active writing surface measurable:
    // these secondary controls return as soon as the keyboard is dismissed.
    val imeVisible = WindowInsets.ime.getBottom(LocalDensity.current) > 0
    var bodyFocused by remember { mutableStateOf(false) }
    val bodyImeVisible = imeVisible && bodyFocused

    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(enabled = !state.mediaBusy, onClick = {
                        onContentChange(bodyState.text.toString())
                        onBack()
                    }) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                            contentDescription = stringResource(R.string.editor_back),
                        )
                    }
                },
                title = {
                    SaveIndicator(state.saveStatus, !state.mediaBusy) {
                        onContentChange(bodyState.text.toString())
                        onFlush()
                    }
                },
                actions = {
                    if (state.isPreview) {
                        ReadingSizeMenu(readingSize, onReadingSizeChange)
                    } else Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    ) {
                        Row {
                            IconButton(enabled = state.canUndo && !state.mediaBusy, onClick = { stepHistory(false) }) {
                                Icon(Icons.AutoMirrored.Outlined.Undo, stringResource(R.string.editor_undo), Modifier.size(21.dp))
                            }
                            IconButton(enabled = state.canRedo && !state.mediaBusy, onClick = { stepHistory(true) }) {
                                Icon(Icons.AutoMirrored.Outlined.Redo, stringResource(R.string.editor_redo), Modifier.size(21.dp))
                            }
                        }
                    }
                    IconButton(onClick = {
                        onContentChange(bodyState.text.toString())
                        onTogglePreview()
                    }) {
                        Icon(
                            imageVector = if (state.isPreview) Icons.Outlined.Edit else Icons.Outlined.Visibility,
                            contentDescription = stringResource(
                                if (state.isPreview) R.string.editor_edit else R.string.editor_preview,
                            ),
                            tint = if (state.isPreview) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onBackground
                            },
                        )
                    }
                    IconButton(onClick = { menuOpen = true }) {
                        Icon(
                            imageVector = Icons.Outlined.MoreVert,
                            contentDescription = stringResource(R.string.editor_more),
                        )
                    }
                    DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = stringResource(R.string.editor_delete),
                                    color = MaterialTheme.colorScheme.error,
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Outlined.DeleteOutline,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.error,
                                )
                            },
                            onClick = {
                                menuOpen = false
                                if (state.trashEnabled) {
                                    onContentChange(bodyState.text.toString())
                                    onDelete()
                                } else {
                                    // The trash is off: this delete is permanent and irreversible.
                                    confirmDelete = true
                                }
                            },
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    navigationIconContentColor = MaterialTheme.colorScheme.onBackground,
                    actionIconContentColor = MaterialTheme.colorScheme.onBackground,
                ),
            )
        },
        containerColor = MaterialTheme.colorScheme.background,
    ) { innerPadding ->
        Box(modifier = Modifier.fillMaxSize().padding(innerPadding), contentAlignment = Alignment.TopCenter) {
            Column(
                modifier = Modifier
                    .widthIn(max = ContentMaxWidth)
                    .fillMaxSize()
                    .padding(horizontal = 24.dp),
            ) {
                if (!state.isPreview) {
                    if (!bodyImeVisible) {
                        EditorTitle(
                            title = state.title,
                            onTitleChange = onTitleChange,
                            enabled = !state.mediaBusy,
                        )
                    }
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        if (bodyImeVisible) {
                            Spacer(Modifier.weight(1f))
                        } else {
                            TagEditorRow(
                                tags = state.tags,
                                onAdd = { tagDialogOpen = true },
                                onRemove = onRemoveTag,
                                modifier = Modifier.weight(1f),
                            )
                        }
                        mediaContent(bodyState.text.toString(), bodyState.selection.end)
                    }
                    if (state.mediaBusy) LinearProgressIndicator(Modifier.fillMaxWidth())
                    state.mediaError?.let {
                        Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall,
                            maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                    HorizontalDivider(Modifier.padding(top = 4.dp, bottom = 12.dp), color = MaterialTheme.colorScheme.outlineVariant)
                }

                Box(modifier = Modifier.fillMaxWidth().weight(1f)) {
                    Crossfade(
                        targetState = state.isPreview,
                        animationSpec = tween(durationMillis = MOTION_MS),
                        label = "editor-preview",
                    ) { preview ->
                        if (preview) {
                            InlineMediaPreview(
                                body = state.content,
                                textScale = readingSize.scale,
                                header = { ReadingHeader(state.title, state.tags, state.saveStatus) },
                                media = state.media,
                                imagePreview = viewModelMediaImagePreview,
                                videoSource = viewModelMediaVideoSource,
                                onRemove = { item -> onContentChange(bodyState.text.toString()); onRemoveMedia(item) },
                                modifier = Modifier.fillMaxSize().testTag(EditorTags.PREVIEW),
                            )
                        } else {
                            if (!richBody) {
                                EditorBody(state = bodyState, onFocusChanged = { bodyFocused = it }, enabled = !state.mediaBusy)
                            } else {
                                InlineMediaEditor(
                                    state = bodyState,
                                    enabled = !state.mediaBusy,
                                    media = state.media,
                                    imagePreview = viewModelMediaImagePreview,
                                    videoSource = viewModelMediaVideoSource,
                                    onRemove = { item -> onContentChange(bodyState.text.toString()); onRemoveMedia(item) },
                                    onFocusChanged = { bodyFocused = it },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/** The top bar can leave less than 64dp for status on a narrow device. */
@Composable
private fun SaveIndicator(status: SaveStatus, enabled: Boolean, retry: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val label = status.label()
    val retryable = status is SaveStatus.Failed && status.retryable
    val color = when (status) {
        is SaveStatus.Saved -> colors.primary
        is SaveStatus.Failed -> colors.error
        else -> colors.onSurfaceVariant
    }
    val icon = when (status) {
        is SaveStatus.Saved -> Icons.Outlined.Check
        is SaveStatus.Failed -> Icons.Outlined.ErrorOutline
        SaveStatus.Saving -> Icons.Outlined.Pending
        SaveStatus.Pending -> Icons.Outlined.Schedule
        SaveStatus.Idle -> return
    }
    BoxWithConstraints {
        val scale = LocalDensity.current.fontScale
        val modifier = Modifier.testTag(EditorTags.STATUS)
        when {
            retryable -> {
                val action = stringResource(R.string.editor_retry_save)
                if (maxWidth < 120.dp * scale) {
                    IconButton(onClick = retry, enabled = enabled, modifier = modifier) {
                        Icon(icon, action, tint = color)
                    }
                } else {
                    TextButton(onClick = retry, enabled = enabled, modifier = modifier) {
                        Text(action, color = color, maxLines = 1)
                    }
                }
            }
            maxWidth < 56.dp * scale -> Icon(icon, label, modifier.size(22.dp), tint = color)
            else -> Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                if (this@BoxWithConstraints.maxWidth >= 80.dp * scale) Icon(icon, null, Modifier.size(16.dp), tint = color)
                Text(label, modifier, style = MaterialTheme.typography.labelSmall, color = color,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun EditorTitle(title: String, onTitleChange: (String) -> Unit, enabled: Boolean) {
    val titleStyle = MaterialTheme.typography.headlineMedium
    // No alpha on the placeholder: at 70% the ink drops under 4.5:1 in dark mode.
    val placeholderColor = MaterialTheme.colorScheme.onSurfaceVariant

    BasicTextField(
        value = title,
        enabled = enabled,
        onValueChange = onTitleChange,
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp, bottom = 4.dp)
            .testTag(EditorTags.TITLE),
        textStyle = titleStyle.copy(color = MaterialTheme.colorScheme.onBackground),
        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
        singleLine = true,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
        decorationBox = { inner ->
            if (title.isEmpty()) {
                Text(
                    text = stringResource(R.string.editor_title_hint),
                    style = titleStyle,
                    color = placeholderColor,
                )
            }
            inner()
        },
    )
}

@Composable
private fun EditorBody(state: TextFieldState, onFocusChanged: (Boolean) -> Unit, enabled: Boolean) {
    val bodyStyle: TextStyle = MaterialTheme.typography.bodyLarge
    val placeholderColor = MaterialTheme.colorScheme.onSurfaceVariant

    val scroll = rememberScrollState()
    var focused by remember { mutableStateOf(false) }
    var viewportHeight by remember { mutableStateOf(0) }
    var layout by remember { mutableStateOf<androidx.compose.ui.text.TextLayoutResult?>(null) }

    // The native field follows edits/selection changes. A keyboard-only resize can leave the
    // logical selection unchanged; correct only that geometry event, using the SAME native
    // scroll state. Never key this on focus or drag: reading a long note must remain scrollable
    // independently of its old caret. A frame lets the tap selection and new measure settle.
    LaunchedEffect(viewportHeight) {
        if (!focused || viewportHeight <= 0) return@LaunchedEffect
        withFrameNanos { }
        val result = layout ?: return@LaunchedEffect
        val caret = result.getCursorRect(state.selection.end.coerceIn(0, state.text.length))
        val top = scroll.value.toFloat()
        val correction = when {
            caret.bottom > top + viewportHeight -> caret.bottom - (top + viewportHeight)
            caret.top < top -> caret.top - top
            else -> 0f
        }
        if (correction != 0f) scroll.scrollTo((scroll.value + correction).toInt())
    }

    BasicTextField(
        state = state,
        enabled = enabled,
        scrollState = scroll,
        onTextLayout = { getResult -> layout = getResult() },
        modifier = Modifier
            .fillMaxSize()
            .onFocusChanged {
                focused = it.isFocused
                onFocusChanged(it.isFocused)
            }
            .onSizeChanged { viewportHeight = it.height }
            .testTag(EditorTags.CONTENT),
        textStyle = bodyStyle.copy(color = MaterialTheme.colorScheme.onBackground),
        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
        decorator = TextFieldDecorator { inner ->
            if (state.text.isEmpty()) {
                Text(
                    text = stringResource(R.string.editor_content_hint),
                    style = bodyStyle,
                    color = placeholderColor,
                )
            }
            inner()
        },
    )
}

/** Scroll the heading with the article so long titles never displace the whole body. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ReadingHeader(title: String, tags: List<EditorTag>, status: SaveStatus) {
    val colors = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth().padding(top = 12.dp)) {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(Icons.AutoMirrored.Outlined.MenuBook, null, Modifier.size(18.dp), tint = colors.primary)
                Text(stringResource(R.string.editor_reading), style = MaterialTheme.typography.labelMedium,
                    color = colors.primary)
            }
            if (status is SaveStatus.Saved) {
                Text(stringResource(R.string.reader_updated, formatListTimestamp(status.atMillis)),
                    style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant)
            }
        }
        if (title.isNotBlank()) {
            Text(title, style = MaterialTheme.typography.headlineLarge, modifier = Modifier.padding(top = 12.dp))
        }
        if (tags.isNotEmpty()) {
            FlowRow(
                modifier = Modifier.padding(top = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                tags.forEach { tag ->
                    val tint = tagColors(tag.name)
                    Text("#${tag.name}", style = MaterialTheme.typography.labelMedium, color = tint.ink,
                        modifier = Modifier.background(tint.surface, MaterialTheme.shapes.small)
                            .padding(horizontal = 10.dp, vertical = 4.dp))
                }
            }
        }
        HorizontalDivider(Modifier.padding(vertical = 20.dp), color = colors.outlineVariant)
    }
}

/** Keep all tags reachable without adding a new line for every long label. */
@Composable
private fun TagEditorRow(
    tags: List<EditorTag>,
    onAdd: () -> Unit,
    onRemove: (EditorTag) -> Unit,
    modifier: Modifier,
) {
    LazyRow(modifier, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            TagPill(stringResource(R.string.editor_add_tag), onAdd, adding = true)
        }
        items(tags) { tag -> TagPill(tag.name, { onRemove(tag) }, adding = false) }
    }
}

@Composable
private fun TagPill(text: String, onClick: () -> Unit, adding: Boolean) {
    val colors = MaterialTheme.colorScheme
    val tag = tagColors(text)
    Row(
        modifier = Modifier
            .heightIn(min = 48.dp)
            .then(if (adding) Modifier.testTag(EditorTags.ADD_TAG) else Modifier)
            .clickable(onClick = onClick)
            .padding(vertical = 6.dp)
            .clip(CircleShape)
            .background(if (adding) colors.primaryContainer else tag.surface)
            .padding(horizontal = 9.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (adding) Icon(Icons.Outlined.Add, null, Modifier.size(16.dp), tint = colors.primary)
        Text(text, style = MaterialTheme.typography.labelMedium,
            color = if (adding) colors.onPrimaryContainer else tag.ink)
        if (!adding) {
            Icon(Icons.Outlined.Close, stringResource(R.string.editor_remove_tag, text), Modifier.size(16.dp), tint = tag.ink)
        }
    }
}

@Composable
private fun TagDialog(onDismiss: () -> Unit, onConfirm: (String) -> Unit) {
    var name by remember { mutableStateOf("") }
    val cleaned = TagRepository.cleanName(name)
    val tooLong = cleaned.length > TagRepository.MAX_NAME_LENGTH
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.editor_add_tag)) },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                singleLine = true,
                placeholder = { Text(stringResource(R.string.editor_tag_hint)) },
                isError = tooLong,
                supportingText = { Text("${cleaned.length} / ${TagRepository.MAX_NAME_LENGTH}") },
                modifier = Modifier.testTag(EditorTags.TAG_INPUT),
            )
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirm(cleaned) },
                enabled = cleaned.isNotEmpty() && !tooLong,
            ) {
                Text(stringResource(R.string.dialog_confirm))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.dialog_cancel)) }
        },
    )
}

/** Stable handles for instrumented UI tests. */
object EditorTags {
    const val TITLE = "editor_title"
    const val CONTENT = "editor_content"
    const val PREVIEW = "editor_preview"
    const val STATUS = "editor_status"
    const val ADD_TAG = "editor_add_tag"
    const val TAG_INPUT = "editor_tag_input"
}

/** design.md §7: two motion durations, nothing else. */
internal const val MOTION_MS = 150

@Composable
private fun SaveStatus.label(): String = when (this) {
    SaveStatus.Idle -> ""
    SaveStatus.Pending -> stringResource(R.string.editor_status_pending)
    SaveStatus.Saving -> stringResource(R.string.editor_status_saving)
    is SaveStatus.Saved -> stringResource(R.string.editor_status_saved)
    is SaveStatus.Failed -> stringResource(R.string.editor_status_failed, this.message)
}
