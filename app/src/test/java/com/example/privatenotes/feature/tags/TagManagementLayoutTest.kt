package com.example.privatenotes.feature.tags

import androidx.compose.material3.SnackbarHostState
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import com.example.privatenotes.data.local.TagUsage
import com.example.privatenotes.ui.theme.PrivateNotesTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class TagManagementLayoutTest {
    @get:Rule val compose = createComposeRule()
    private val tags = listOf(
        TagUsage("1", "旅行", 0),
        TagUsage("2", "旅行计划", 3),
        TagUsage("3", "Work Life", 4),
    )

    @Test
    fun filteringAndSortingKeepStableIdentities() {
        assertEquals(listOf("3", "2", "1"), filterTags(tags, "", false, true).map { it.id })
        assertEquals("3", filterTags(tags, " work ", false, false).single().id)
        assertEquals("1", filterTags(tags, "旅行", true, true).single().id)
    }

    @Test
    fun searchingUnusedTagsStillWarnsBeforeMergingWithHiddenTag() {
        var confirmed = ""
        compose.setContent {
            PrivateNotesTheme {
                TagManagementContent(
                    state = TagManagementUiState(tags = tags, isLoading = false),
                    onBack = {}, onRename = { id, name, _ -> confirmed = "$id/$name" },
                    onDelete = {}, snackbarHostState = SnackbarHostState(),
                )
            }
        }
        compose.onNodeWithTag("tag_search").performTextInput("旅行")
        compose.onNodeWithTag("tag_search").performImeAction()
        compose.onNodeWithText("未使用").performClick()
        compose.onNodeWithText("旅行计划").assertDoesNotExist()
        compose.onNodeWithTag(TagManagementTags.RENAME).performClick()
        compose.onNodeWithTag(TagManagementTags.NAME_INPUT).performTextReplacement("  Work   Life ")
        compose.onNodeWithText("已存在同名标签", substring = true).assertIsDisplayed()
        compose.onNodeWithText("确定").performClick()
        compose.runOnIdle { assertEquals("1/Work Life", confirmed) }
    }
}
