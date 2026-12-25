package io.github.wahidalways.takakothay.ui

import android.app.Activity
import android.view.MotionEvent
import android.view.MotionEvent.ACTION_CANCEL
import android.view.MotionEvent.ACTION_DOWN
import android.view.MotionEvent.ACTION_MOVE
import android.view.MotionEvent.ACTION_UP
import android.view.Window
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class FullScreenTest {
    @Test
    fun `Q11 only a swipe in from a side goes back, and the page gets every other touch`() {
        val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        val wide = activity.window.decorView.width.toFloat()
        val got = mutableListOf<Int>()
        var backs = 0
        val swipe = SideSwipe(activity.window, object : Window.Callback by activity {
            override fun dispatchTouchEvent(e: MotionEvent): Boolean { got += e.actionMasked; return true }
        })
        fun touch(vararg at: Pair<Float, Float>): Pair<Int, List<Int>> {
            backs = 0
            got.clear()
            swipe.left = 30
            swipe.right = 30
            at.forEachIndexed { i, (x, y) -> MotionEvent.obtain(0, i * 20L, if (i == 0) ACTION_DOWN else if (i == at.lastIndex) ACTION_UP else ACTION_MOVE, x, y, 0).let { swipe.dispatchTouchEvent(it); it.recycle() } }
            return backs to got.toList()
        }
        val through = listOf(ACTION_DOWN, ACTION_MOVE, ACTION_UP)
        assertEquals("off, it's Android's", 0 to through, touch(5f to 200f, 150f to 200f, 200f to 200f))
        swipe.back = { backs++ }
        assertEquals(1 to listOf(ACTION_DOWN, ACTION_CANCEL), touch(5f to 200f, 150f to 200f, 200f to 200f))
        assertEquals("from the right too", 1 to listOf(ACTION_DOWN, ACTION_CANCEL), touch(wide - 5 to 200f, wide - 150 to 200f, wide - 200 to 200f))
        assertEquals("brought back to the side, it's called off", 0 to listOf(ACTION_DOWN, ACTION_CANCEL), touch(5f to 200f, 150f to 200f, 10f to 200f))
        assertEquals("a scroll", 0 to through, touch(5f to 200f, 8f to 100f, 200f to 10f))
        assertEquals("a tap", 0 to through, touch(5f to 200f, 6f to 200f, 6f to 200f))
        assertEquals("a swipe in the middle", 0 to through, touch(100f to 200f, 200f to 200f, 280f to 200f))
    }
}
