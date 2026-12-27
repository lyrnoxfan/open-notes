package com.example.privatenotes

import android.graphics.Color
import android.os.Bundle
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.privatenotes.security.AppLockState
import com.example.privatenotes.security.SecureWindow
import com.example.privatenotes.ui.AppRoot
import com.example.privatenotes.ui.theme.PrivateNotesTheme
import kotlinx.coroutines.launch

/**
 * FragmentActivity rather than ComponentActivity: `BiometricPrompt` is constructed against a
 * FragmentActivity, and the app lock is not optional plumbing (§6.2).
 */
class MainActivity : FragmentActivity() {

    private lateinit var container: AppContainer

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        // §6.2: screenshots and the recents preview never show note content. Applied before the
        // first frame so no window is ever unsecure, including the lock screen itself.
        SecureWindow.apply(this)

        container = (application as PrivateNotesApp).container

        setContent {
            val theme by container.noteSettings.themeMode.collectAsStateWithLifecycle()
            val dark = theme.isDark(isSystemInDarkTheme())
            LaunchedEffect(dark) {
                // System bar icons must follow the chosen palette even when it overrides Android.
                enableEdgeToEdge(
                    statusBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) { dark },
                    navigationBarStyle = SystemBarStyle.auto(0xE6FFFFFF.toInt(), 0x80141C19.toInt()) { dark },
                )
            }
            PrivateNotesTheme(darkTheme = dark) {
                // With adjustResize the keyboard arrives as an animated inset instead of the
                // system panning the whole window - panning is what exposed the bottom of the
                // document whenever the IME opened. Consuming the inset here keeps the focused
                // cursor on screen on every screen with a text field.
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .imePadding(),
                ) {
                    AppRoot(container = container)
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        // Returning to the foreground is the reliable moment to catch up; Android owes the app
        // no execution time at exit (§9.4).
        container.applicationScope.launch {
            // The lock may be showing; a backup run must not reopen the database behind it.
            if (container.appLock.state.value == AppLockState.Unlocked) {
                runCatching { container.backupScheduler.onAppForeground() }
            }
        }
    }
}
