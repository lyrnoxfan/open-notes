package com.example.privatenotes.feature.notes

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString

/** Highlight only the displayed text. Never modify a note or parse a search as a pattern. */
@Composable
internal fun highlighted(text: String, query: String): AnnotatedString {
    val colors = MaterialTheme.colorScheme
    return remember(text, query, colors.primary, colors.onPrimary) {
        highlightMatches(text, query.trim(), SpanStyle(color = colors.onPrimary, background = colors.primary))
    }
}

internal fun highlightMatches(text: String, term: String, style: SpanStyle): AnnotatedString {
    if (term.isBlank() || term.length > text.length) return AnnotatedString(text)
    return buildAnnotatedString {
        append(text)
        var from = 0
        while (from <= text.length - term.length) {
            val start = text.indexOf(term, from, ignoreCase = true)
            if (start < 0) break
            from = start + term.length
            addStyle(style, start, from)
        }
    }
}
