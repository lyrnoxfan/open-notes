package com.example.privatenotes.feature.notes

/** Most keystrokes are in plain text; skip the regex and match sequence entirely there. */
internal fun editorMediaIds(body: String): Set<String> =
    if ("![" in body) InlineMediaSyntax.ids(body) else emptySet()

/** Only changed text lives in memory. Autosaves do not affect either stack. */
internal class EditorHistory {
    private data class Change(val title: Boolean, val start: Int, val before: String, val after: String) {
        val size get() = before.length + after.length
    }
    data class Result(val title: Boolean, val text: String, val caret: Int)

    private val past = ArrayDeque<Change>()
    private val future = ArrayDeque<Change>()
    private var chars = 0
    val canUndo get() = past.isNotEmpty()
    val canRedo get() = future.isNotEmpty()

    fun clear() {
        past.clear()
        future.clear()
        chars = 0
    }

    fun record(
        title: Boolean,
        before: String,
        after: String,
        mediaChanged: Boolean = !title && editorMediaIds(before) != editorMediaIds(after),
    ) {
        if (before == after) return
        if (mediaChanged) {
            clear()
            return
        }
        while (future.isNotEmpty()) chars -= future.removeLast().size
        val limit = minOf(before.length, after.length)
        var start = 0
        while (start < limit && before[start] == after[start]) start++
        // Two different emoji can share either UTF-16 unit. Keep both patch boundaries
        // outside surrogate pairs so replay never places the caret inside a code point.
        if (start > 0 && start < limit && before[start - 1].isHighSurrogate()) start--
        var tail = 0
        while (tail < limit - start && before[before.lastIndex - tail] == after[after.lastIndex - tail]) tail++
        if (tail > 0 && before[before.length - tail].isLowSurrogate()) tail--
        // An oversized paste invalidates older patches; don't allocate its substrings first.
        if ((before.length - start - tail).toLong() + (after.length - start - tail) > MAX_CHARS) {
            clear()
            return
        }
        val change = Change(title, start, before.substring(start, before.length - tail),
            after.substring(start, after.length - tail))
        past.addLast(change)
        chars += change.size
        while (past.size > 500 || chars > MAX_CHARS) chars -= past.removeFirst().size
    }

    fun step(redo: Boolean, title: String, body: String): Result? {
        val source = if (redo) future else past
        val change = source.removeLastOrNull() ?: return null
        val value = if (change.title) title else body
        val from = if (redo) change.before else change.after
        val to = if (redo) change.after else change.before
        if (!value.startsWith(from, change.start)) {
            clear()
            return null
        }
        (if (redo) past else future).addLast(change)
        return Result(change.title, value.replaceRange(change.start, change.start + from.length, to),
            change.start + to.length)
    }

    private companion object {
        const val MAX_CHARS = 4_000_000
    }
}
