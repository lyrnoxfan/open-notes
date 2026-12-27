package com.example.privatenotes.feature.notes

import androidx.compose.foundation.layout.Box
import androidx.compose.material3.SnackbarHostState
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.example.privatenotes.ui.components.TagFilterRow
import com.example.privatenotes.ui.theme.PrivateNotesTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w320dp-h560dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class NoteLayoutTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun emptyLibraryHasOneReachableCreateActionAtLargeFontScale() {
        var created = 0
        compose.setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, 2f)) {
                PrivateNotesTheme {
                    NoteListContent(
                        state = NoteListUiState(isLoading = false), snackbarHostState = SnackbarHostState(),
                        onCreateNote = { created++ }, onOpenNote = {}, onOpenTrash = {}, onOpenSettings = {},
                        onQueryChange = {}, onTagSelected = {}, onClearFilters = {}, onDeleteNote = {},
                        onToggleSelected = {}, onStartSelection = {}, onSelectAll = {},
                        onClearSelection = {}, onDeleteSelected = {},
                    )
                }
            }
        }
        compose.onAllNodesWithTag(NoteListTags.CREATE).assertCountEquals(1)
        compose.onNodeWithTag(NoteListTags.CREATE).performScrollTo().assertHeightIsAtLeast(48.dp).performClick()
        compose.runOnIdle { assertEquals(1, created) }
    }

    @Test
    fun allChipResetsOnlyTheTag() {
        var chosen: String? = "旅行"
        compose.setContent {
            PrivateNotesTheme {
                TagFilterRow(listOf("旅行", "工作"), chosen, { chosen = it })
            }
        }
        compose.onNodeWithText("全部").performClick()
        compose.runOnIdle { assertNull(chosen) }
    }

    @Test
    fun longTagsDoNotPushTypingOrMediaActionsOffScreen() {
        val tags = List(15) { "长标签".repeat(10) + it }
        val state = NoteEditorUiState(title = "会议", content = "正文", isLoaded = true, pendingTags = tags)
        compose.setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, 2f)) {
                PrivateNotesTheme {
                    Box(Modifier.size(320.dp, 480.dp)) {
                        EditorContent(
                            state = state, onTitleChange = {}, onContentChange = {}, onTogglePreview = {},
                            onDelete = {}, onAddTag = {}, onRemoveTag = {}, onBack = {},
                            mediaContent = { _, _ -> MediaAttachments(state, {}, {}) },
                        )
                    }
                }
            }
        }
        compose.onNodeWithTag(EditorTags.CONTENT).assertHeightIsAtLeast(100.dp)
        compose.onNodeWithTag("add_video").assertIsDisplayed()
        compose.onNodeWithText("添加标签").assertIsDisplayed()
    }

    @Test
    fun readerCanScrollPastLongHeading() {
        val state = NoteEditorUiState(
            title = "标题".repeat(60), content = "正文", isLoaded = true,
            pendingTags = listOf("随笔"), isPreview = true,
        )
        compose.setContent {
            PrivateNotesTheme {
                Box(Modifier.size(320.dp, 320.dp)) {
                    EditorContent(
                        state = state, onTitleChange = {}, onContentChange = {}, onTogglePreview = {},
                        onDelete = {}, onAddTag = {}, onRemoveTag = {}, onBack = {},
                    )
                }
            }
        }
        compose.onNodeWithText("#随笔").performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag(EditorTags.PREVIEW).assertHeightIsAtLeast(100.dp)
    }
}
