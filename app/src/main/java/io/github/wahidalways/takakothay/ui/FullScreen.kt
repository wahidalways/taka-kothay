package io.github.wahidalways.takakothay.ui

import android.view.Window
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat

/** Whether the phone's clock and bottom bar are hidden (Q11). */
internal val LocalFull = staticCompositionLocalOf { false }

/** Hides the phone's own bars, or brings them back. A swipe from the edge shows them for a moment. */
internal fun Window.hideBars(hide: Boolean) = WindowCompat.getInsetsController(this, decorView).run {
    systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
    if (hide) hide(WindowInsetsCompat.Type.systemBars()) else show(WindowInsetsCompat.Type.systemBars())
}

/** A sheet or a dialog is a window of its own, and would bring the bars back. */
@Composable
internal fun StayFull() {
    val window = (LocalView.current.parent as? DialogWindowProvider)?.window
    // Not a LaunchedEffect: that runs once the window shows, and the bars would flash
    if (LocalFull.current && window != null) DisposableEffect(window) { window.hideBars(true); onDispose {} }
}

/** Room for the status bar, and for the camera when that bar is hidden. */
@Composable
internal fun Modifier.belowCamera(): Modifier = windowInsetsPadding(WindowInsets.statusBars.union(WindowInsets.displayCutout).only(WindowInsetsSides.Top))
