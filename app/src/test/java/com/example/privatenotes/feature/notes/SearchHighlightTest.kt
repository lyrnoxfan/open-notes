package com.example.privatenotes.feature.notes

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.SpanStyle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SearchHighlightTest {
    private val style = SpanStyle(background = Color.Green)

    @Test
    fun marksLiteralMatchesWithoutChangingDisplayedText() {
        val text = "杭州a%_杭州A%_"
        val result = highlightMatches(text, "杭州A%_", style)
        assertEquals(text, result.text)
        assertEquals(listOf(0 to 5, 5 to 10), result.spanStyles.map { it.start to it.end })
    }

    @Test
    fun emptyAndAbsentQueriesHaveNoDecoration() {
        for (term in listOf("", " ", "杭州", "很长的搜索条件")) {
            assertTrue(highlightMatches("西湖", term, style).spanStyles.isEmpty())
        }
    }
}
