package com.example.privatenotes.ui.theme

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.example.privatenotes.data.ReadingSize
import com.example.privatenotes.data.SharedPreferencesNoteSettings
import com.example.privatenotes.data.ThemeMode
import com.example.privatenotes.feature.backup.ThemePicker
import com.example.privatenotes.feature.notes.ReadingSizeMenu
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class AppearanceTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun readerMenuPersistsSizeAndLeavesThemeAlone() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val preferences = context.getSharedPreferences(SharedPreferencesNoteSettings.PREFS_NAME, 0)
        preferences.edit().putString("reading_size", "unknown").commit()
        val settings = SharedPreferencesNoteSettings(context)
        val theme = settings.themeMode.value
        compose.setContent {
            PrivateNotesTheme { ReadingSizeMenu(settings.readingSize.value, settings::setReadingSize) }
        }
        compose.onNodeWithContentDescription("阅读字号").performClick()
        compose.onNodeWithText("标准").assertIsSelected()
        compose.onNodeWithText("大号").performClick()
        compose.runOnIdle {
            val restored = SharedPreferencesNoteSettings(context)
            assertEquals(ReadingSize.LARGE, restored.readingSize.value)
            assertEquals(theme, restored.themeMode.value)
        }
        settings.setReadingSize(ReadingSize.NORMAL)
    }

    @Test
    fun followsSystemUnlessOverridden() {
        for (systemDark in listOf(false, true)) {
            assertEquals(systemDark, ThemeMode.SYSTEM.isDark(systemDark))
            assertTrue(ThemeMode.DARK.isDark(systemDark))
            assertFalse(ThemeMode.LIGHT.isDark(systemDark))
        }
    }

    @Test
    fun themeSurvivesReopeningSettingsAndUnknownValuesFollowSystem() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val preferences = context.getSharedPreferences(SharedPreferencesNoteSettings.PREFS_NAME, 0)
        preferences.edit().putString("theme", "unknown").commit()
        val settings = SharedPreferencesNoteSettings(context)
        assertEquals(ThemeMode.SYSTEM, settings.themeMode.value)
        settings.setThemeMode(ThemeMode.DARK)
        assertEquals(ThemeMode.DARK, settings.themeMode.value)
        assertEquals(ThemeMode.DARK, SharedPreferencesNoteSettings(context).themeMode.value)
        settings.setThemeMode(ThemeMode.SYSTEM)
    }

    @Test
    fun pickerUpdatesSelectionWithoutLeavingSettings() {
        compose.setContent {
            var mode by remember { mutableStateOf(ThemeMode.SYSTEM) }
            PrivateNotesTheme(darkTheme = mode.isDark(false)) {
                ThemePicker(mode) { mode = it }
            }
        }
        compose.onNodeWithText("跟随系统").assertIsSelected()
        compose.onNodeWithText("深色").performClick().assertIsSelected()
        compose.onNodeWithText("浅色").performClick().assertIsSelected()
    }

    @Test
    fun tagLabelsAndSearchMatchesHaveReadableContrast() {
        val labels = (lightTags + darkTags).map { it.surface to it.ink }
        for ((surface, ink) in labels + listOf(lightHighlight, darkHighlight)) {
            val a = surface.luminance()
            val b = ink.luminance()
            assertTrue((maxOf(a, b) + .05f) / (minOf(a, b) + .05f) >= 4.5f)
        }
    }
}
