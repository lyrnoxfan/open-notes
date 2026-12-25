package com.example.privatenotes.feature.notes

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EditorHistoryTest {
    @Test fun sharedLowSurrogateNeverSplitsTheCaretOnReplay() {
        val history = EditorHistory()
        val before = "前\uD83D\uDE00后"
        val after = "前\uD83E\uDE00后"
        history.record(false, before, after)
        assertEquals(EditorHistory.Result(false, before, 3), history.step(false, "", after))
        assertEquals(EditorHistory.Result(false, after, 3), history.step(true, "", before))
    }

    @Test fun smallEditsToALongDocumentKeepEarlierUndoSteps() {
        val history = EditorHistory()
        val body = "长".repeat(1_000_000)
        history.record(false, body, body + "a")
        history.record(false, body + "a", body + "ab")
        assertEquals(body + "a", history.step(false, "", body + "ab")?.text)
        assertEquals(body, history.step(false, "", body + "a")?.text)
    }

    @Test fun mediaChangeClearsBothBranchesButOrdinaryMarkdownDoesNot() {
        val history = EditorHistory()
        val image = "![image](https://example.com/image.png)"
        history.record(false, "", image)
        history.record(true, "", "title")
        history.step(false, "title", image)
        assertTrue(history.canUndo && history.canRedo)
        history.record(false, image, image + InlineMediaSyntax.reference("id"))
        assertFalse(history.canUndo)
        assertFalse(history.canRedo)
    }
}
