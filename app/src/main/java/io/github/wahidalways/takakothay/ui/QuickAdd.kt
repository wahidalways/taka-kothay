package io.github.wahidalways.takakothay.ui

import android.annotation.SuppressLint
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import android.util.Log
import android.view.Gravity
import android.view.MotionEvent
import android.view.WindowManager
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.IconButton
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import io.github.wahidalways.takakothay.AppContainer
import io.github.wahidalways.takakothay.MainActivity
import io.github.wahidalways.takakothay.R
import io.github.wahidalways.takakothay.container
import io.github.wahidalways.takakothay.core.CountAs
import io.github.wahidalways.takakothay.core.Money
import io.github.wahidalways.takakothay.data.MadeEntry
import io.github.wahidalways.takakothay.data.addCash
import io.github.wahidalways.takakothay.data.setDeleted
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.dropWhile
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Writing a spend over the home screen or any app (design/mockups/widget-note). It asks for no PIN, so it shows nothing you
 * have, and never says a spend is too much either: trying amounts would tell. Home says that once you open the app.
 */
class QuickAdd : AppCompatActivity() {
    private var box by mutableStateOf<AppContainer?>(null)
    private var undo: UndoBar? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        lifecycleScope.launch {
            val c = withContext(Dispatchers.IO) {
                try {
                    applicationContext.container.takeIf { it.settings.setupDone() }
                } catch (e: Exception) {
                    Log.w("TakaKothay", "not opened: ${e.javaClass.name}")
                    null
                }
            }
            // The app itself begins the setup, or says what's wrong
            if (c == null) {
                startActivity(Intent(this@QuickAdd, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                finish()
            } else {
                undo = UndoBar(c.scope)
                box = c
            }
        }
        setContent {
            val c = box ?: return@setContent
            val theme = c.settings.theme.collectAsState(null).value ?: return@setContent
            val accent = c.settings.accent.collectAsState(null).value ?: return@setContent
            val black = c.settings.pureBlack.collectAsState(null).value ?: return@setContent
            val data = c.entries.collectAsState().value ?: return@setContent
            Look(isDark(theme), accent, black) {
                var saved by rememberSaveable { mutableStateOf(false) }
                if (!saved) QuickSheet(data, rememberTexts(data, c.senders), c, ::save) { done -> if (done) { shrink(); saved = true } else finish() }
                else undo?.let { bar ->
                    SnackbarHost(bar.host, Modifier.navigationBarsPadding()) { Snackbar(it, shape = RoundedCornerShape(8.dp), containerColor = colours.inv, contentColor = colours.onInv, actionColor = colours.accInv) }
                    LaunchedEffect(Unit) {
                        snapshotFlow { bar.host.currentSnackbarData }.dropWhile { it == null }.first { it == null }
                        finish()
                    }
                }
            }
        }
    }

    private fun save(c: AppContainer, minor: Long, category: Long?, said: String) {
        val now = System.currentTimeMillis()
        val redraw: () -> Unit = { c.scope.launch { applicationContext.redrawWidgets() } }
        var id = 0L
        undo?.run(said, getString(R.string.undo), {
            try {
                id = c.db.addCash(MadeEntry(CountAs.SPENT, minor, "", category, null, now), now)
            } catch (e: Exception) {
                finish() // or it would stay here, unseen, over the screen
                throw e
            }
            redraw()
        }) {
            c.db.setDeleted(id, System.currentTimeMillis())
            redraw()
        }
    }

    /** Only as big as the Undo bar now, so nothing unseen lies over the rest of the screen. A tap there ends it. */
    private fun shrink() = window.run {
        addFlags(WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH or WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE)
        setGravity(Gravity.BOTTOM)
        setLayout(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.WRAP_CONTENT)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (event.action == MotionEvent.ACTION_OUTSIDE) finish()
        return super.onTouchEvent(event)
    }

    override fun onStop() {
        super.onStop()
        if (!isChangingConfigurations) finish()
    }

    override fun onDestroy() {
        undo?.host?.currentSnackbarData?.dismiss()
        super.onDestroy()
    }
}

/** How much, and what for. [onClose] gets whether it was saved. */
@Composable
private fun QuickSheet(data: EntriesData, texts: EntryTexts, c: AppContainer, onSave: (AppContainer, Long, Long?, String) -> Unit, onClose: (Boolean) -> Unit) {
    val tiles = remember(data.categories) { data.byUse() }
    var minor by rememberSaveable { mutableStateOf(0L) }
    var category by rememberSaveable { mutableStateOf<Long?>(null) }
    var choosing by rememberSaveable { mutableStateOf(false) }
    var missing by rememberSaveable { mutableStateOf(false) }
    var saved by rememberSaveable { mutableStateOf(false) }
    val said = stringResource(R.string.quick_saved, listOfNotNull(Money(minor).exact(lang), category?.let(texts::category)).joinToString(" "))
    Sheet({ onClose(saved) }, held = minor != 0L, leave = saved, window = choosing, foot = {
        if (missing) Missing()
        NumberPad({ minor = typeOn(minor, it); missing = false }, { minor = typeOn(minor, null) }, ready = minor > 0) {
            if (minor == 0L) missing = true
            else if (!saved) {
                saved = true
                onSave(c, minor, category, said)
            }
        }
    }, head = { answer ->
        NoteTop(0) {
            Row(Modifier.fillMaxWidth().padding(start = 24.dp, end = 12.dp, top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.quick_ask), Modifier.weight(1f).semantics { heading() }, Band.ink, fontSize = 18.sp, lineHeight = 24.sp, fontWeight = FontWeight.Medium)
                IconButton({ answer { onClose(false) } }) { Glyph(R.drawable.ic_close, stringResource(R.string.close_it), Modifier.size(22.dp), Band.ink) }
            }
            Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp).heightIn(min = 88.dp).semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }, verticalAlignment = Alignment.CenterVertically) { TypedOnNote(minor) }
        }
    }) {
        // The three you use most, with the one you picked under More among them
        val shown = remember(tiles, category) { tiles.take(3).let { top -> if (category == null || top.any { it.id == category }) top else top.dropLast(1) + tiles.filter { it.id == category } } }
        Row(Modifier.padding(top = 12.dp)) { KindTiles(shown + null, category, texts, { category = if (it == category) null else it }) { choosing = true } }
    }
    if (choosing) CategorySheet(data, texts, c.db, category, onClose = { choosing = false }) { choosing = false; category = it }
}

/** The button in the panel you pull down from the top. With the phone locked it asks to unlock it first (07 section 9). */
class QuickTile : TileService() {
    override fun onStartListening() {
        val words = ContextCompat.getContextForLanguage(this)
        qsTile?.run {
            label = words.getString(R.string.quick_add)
            if (Build.VERSION.SDK_INT >= 29) subtitle = words.getString(R.string.app_name)
            state = Tile.STATE_ACTIVE
            updateTile()
        }
    }

    // From Android 14 the phone asks to be unlocked by itself, and there unlockAndRun can forget what to run
    override fun onClick() = if (Build.VERSION.SDK_INT < 34 && isLocked) unlockAndRun(::open) else open()

    @SuppressLint("StartActivityAndCollapseDeprecated") // the only way there is before Android 14
    private fun open() {
        val intent = Intent(this, QuickAdd::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (Build.VERSION.SDK_INT >= 34) startActivityAndCollapse(opening(intent))
        else @Suppress("DEPRECATION") startActivityAndCollapse(intent)
    }
}
