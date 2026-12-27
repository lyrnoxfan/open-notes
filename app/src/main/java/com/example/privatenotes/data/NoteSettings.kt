package com.example.privatenotes.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class ThemeMode {
    SYSTEM, LIGHT, DARK;

    fun isDark(systemDark: Boolean): Boolean = when (this) {
        SYSTEM -> systemDark
        LIGHT -> false
        DARK -> true
    }
}

enum class ReadingSize(val scale: Float) { SMALL(15f / 17f), NORMAL(1f), LARGE(20f / 17f) }

enum class NoteOrder { UPDATED, CREATED, OLDEST }

/**
 * Plain app preferences that are neither secrets nor backup configuration.
 *
 * An interface, like [com.example.privatenotes.security.AppLockSettings]: the list screen reads
 * the trash switch reactively, and tests drive the ViewModels with an in-memory fake instead of
 * a SharedPreferences file.
 */
interface NoteSettings {

    val themeMode: StateFlow<ThemeMode>
    fun setThemeMode(mode: ThemeMode)

    val readingSize: StateFlow<ReadingSize>
    fun setReadingSize(size: ReadingSize)

    var listOrder: NoteOrder

    /**
     * Whether deleting a note moves it to the 30-day trash (§8). Off means delete is immediate
     * and permanent; the trash screen is hidden and existing trash rows still expire on time.
     */
    val trashEnabled: StateFlow<Boolean>

    fun setTrashEnabled(enabled: Boolean)
}

/** SharedPreferences-backed [NoteSettings]; this file holds only user preferences. */
class SharedPreferencesNoteSettings(context: Context) : NoteSettings {

    private val prefs = context.applicationContext
        .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _themeMode = MutableStateFlow(
        prefs.getString(KEY_THEME, null).let { saved ->
            ThemeMode.entries.firstOrNull { it.name == saved } ?: ThemeMode.SYSTEM
        },
    )
    override val themeMode = _themeMode.asStateFlow()

    override fun setThemeMode(mode: ThemeMode) {
        prefs.edit().putString(KEY_THEME, mode.name).apply()
        _themeMode.value = mode
    }

    private val _readingSize = MutableStateFlow(
        prefs.getString(KEY_READING_SIZE, null).let { saved ->
            ReadingSize.entries.firstOrNull { it.name == saved } ?: ReadingSize.NORMAL
        },
    )
    override val readingSize = _readingSize.asStateFlow()

    override fun setReadingSize(size: ReadingSize) {
        prefs.edit().putString(KEY_READING_SIZE, size.name).apply()
        _readingSize.value = size
    }

    override var listOrder: NoteOrder
        get() {
            val saved = prefs.getString(KEY_LIST_ORDER, null)
            return NoteOrder.entries.firstOrNull { it.name == saved } ?: NoteOrder.UPDATED
        }
        set(value) { prefs.edit().putString(KEY_LIST_ORDER, value.name).apply() }

    private val _trashEnabled = MutableStateFlow(readTrashEnabled())
    override val trashEnabled: StateFlow<Boolean> = _trashEnabled.asStateFlow()

    override fun setTrashEnabled(enabled: Boolean) {
        synchronized(this) {
            prefs.edit().putBoolean(KEY_TRASH_ENABLED, enabled).commit()
            _trashEnabled.value = enabled
        }
    }

    private fun readTrashEnabled(): Boolean =
        prefs.getBoolean(KEY_TRASH_ENABLED, DEFAULT_TRASH_ENABLED)

    companion object {
        const val PREFS_NAME = "private_notes_settings"

        /** The trash is §8's default behaviour; turning it off is the deliberate choice. */
        const val DEFAULT_TRASH_ENABLED = true

        private const val KEY_TRASH_ENABLED = "trash_enabled"
        private const val KEY_READING_SIZE = "reading_size"
        private const val KEY_THEME = "theme"
        private const val KEY_LIST_ORDER = "list_order"
    }
}
