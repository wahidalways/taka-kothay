package io.github.wahidalways.takakothay.ui

import android.graphics.Rect
import android.os.Build
import android.view.KeyboardShortcutGroup
import android.view.Menu
import android.view.MotionEvent
import android.view.ViewConfiguration
import android.view.Window
import androidx.activity.ComponentDialog
import androidx.annotation.RequiresApi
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
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import kotlin.math.abs

/** Whether the phone's clock and bottom bar are hidden (Q11). */
internal val LocalFull = staticCompositionLocalOf { false }

/** Hides the phone's own bars, or brings them back. A swipe from the top or bottom shows them for a moment, and one from a side goes [back]. */
internal fun Window.hideBars(hide: Boolean, back: () -> Unit) {
    if (Build.VERSION.SDK_INT >= 29 && (hide || callback is SideSwipe)) (callback as? SideSwipe ?: SideSwipe(this, callback).also { callback = it }).let { it.back = back.takeIf { hide }; it.claim() }
    bars(hide)
}

private fun Window.bars(hide: Boolean) = WindowCompat.getInsetsController(this, decorView).run {
    systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
    if (hide) hide(WindowInsetsCompat.Type.systemBars()) else show(WindowInsetsCompat.Type.systemBars())
}

/** A sheet or a dialog is a window of its own, and would bring the bars back. */
@Composable
internal fun StayFull() {
    val window = (LocalView.current.parent as? DialogWindowProvider)?.window
    // Not a LaunchedEffect: that runs once the window shows, and the bars would flash
    if (LocalFull.current && window != null) DisposableEffect(window) {
        // Its own way back: the composition's can be the page's under it
        (window.callback as? ComponentDialog)?.let { window.hideBars(true, it.onBackPressedDispatcher::onBackPressed) }
        onDispose {}
    }
}

/**
 * The swipe back, by the app itself in full screen. Android shows its hidden bars for 2 seconds at each swipe from a side
 * (DisplayPolicy.onSwipeFromLeft), unless the app claims that edge, and then Android's own swipe back is off there. Only as
 * wide as the phone's own, so with buttons instead of swipes it does nothing.
 */
@RequiresApi(29)
internal class SideSwipe(private val window: Window, private val inner: Window.Callback) : Window.Callback by inner {
    /** Empty while not in full screen. */
    var back: (() -> Unit)? = null
    internal var left = 0
    internal var right = 0
    private var from = 0
    private var mine = false
    private var x = 0f
    private var y = 0f
    private val view get() = window.decorView

    init { view.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> claim() } }

    fun claim() {
        val sides = ViewCompat.getRootWindowInsets(view)?.getInsets(WindowInsetsCompat.Type.systemGestures())
        left = sides?.left ?: 0
        right = sides?.right ?: 0
        val (w, h) = view.width to view.height
        view.systemGestureExclusionRects = if (back == null) emptyList() else listOf(Rect(0, 0, left, h), Rect(w - right, 0, w, h)).filter { it.width() > 0 }
    }

    override fun dispatchTouchEvent(e: MotionEvent): Boolean {
        if (e.actionMasked == MotionEvent.ACTION_DOWN) {
            mine = false
            x = e.x
            y = e.y
            from = if (back == null) 0 else if (x < left) 1 else if (x >= view.width - right) -1 else 0
        }
        if (from == 0) return inner.dispatchTouchEvent(e)
        val inward = (e.x - x) * from
        if (!mine) {
            val slop = ViewConfiguration.get(view.context).scaledTouchSlop
            // A second finger, or a scroll that began at the side
            if (e.pointerCount > 1 || abs(e.y - y) > slop && abs(e.y - y) > inward) from = 0
            else if (e.actionMasked == MotionEvent.ACTION_MOVE && inward > slop) {
                mine = true
                // What's under the finger lets go of it
                MotionEvent.obtain(e).run { action = MotionEvent.ACTION_CANCEL; inner.dispatchTouchEvent(this); recycle() }
            }
            if (!mine) return inner.dispatchTouchEvent(e)
        }
        if (e.actionMasked == MotionEvent.ACTION_UP && inward > 32 * view.resources.displayMetrics.density) goBack()
        return true
    }

    /** The keyboard goes first, as with the phone's own. */
    private fun goBack() {
        val keyboard = WindowInsetsCompat.Type.ime()
        if (ViewCompat.getRootWindowInsets(view)?.isVisible(keyboard) == true) WindowCompat.getInsetsController(window, view).hide(keyboard) else back?.invoke()
    }

    // Kotlin's by leaves out what the interface has a body for
    override fun onProvideKeyboardShortcuts(data: MutableList<KeyboardShortcutGroup>?, menu: Menu?, deviceId: Int) = inner.onProvideKeyboardShortcuts(data, menu, deviceId)
    override fun onPointerCaptureChanged(hasCapture: Boolean) = inner.onPointerCaptureChanged(hasCapture)
}

/** Room for the status bar, and for the camera when that bar is hidden. */
@Composable
internal fun Modifier.belowCamera(): Modifier = windowInsetsPadding(WindowInsets.statusBars.union(WindowInsets.displayCutout).only(WindowInsetsSides.Top))
