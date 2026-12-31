package io.github.wahidalways.takakothay.ui

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.DocumentsContract
import android.util.Log
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.wahidalways.takakothay.MainActivity
import io.github.wahidalways.takakothay.R
import io.github.wahidalways.takakothay.core.Lang
import io.github.wahidalways.takakothay.core.dayMonth
import io.github.wahidalways.takakothay.core.dhakaDate
import io.github.wahidalways.takakothay.core.dhakaTime
import io.github.wahidalways.takakothay.core.lakh
import io.github.wahidalways.takakothay.core.text
import io.github.wahidalways.takakothay.core.toBanglaDigits
import io.github.wahidalways.takakothay.data.BackupFile
import io.github.wahidalways.takakothay.data.BackupProblem
import io.github.wahidalways.takakothay.data.Backups
import io.github.wahidalways.takakothay.data.Copy
import io.github.wahidalways.takakothay.data.Nightly
import io.github.wahidalways.takakothay.data.Photos
import io.github.wahidalways.takakothay.data.Settings
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.time.Instant
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// Backup and restore (R48, R56, flows H2 and H3; design/mockups/09-settings: backup, restore, password).

private const val SHORTEST = 8

@Composable
internal fun BackupPage(data: EntriesData, backups: Backups, nightly: Nightly, store: Settings, texts: EntryTexts, scope: CoroutineScope, nav: Nav) {
    val last = store.lastBackup.collectAsState(null).value
    val locked = store.backupKey.collectAsState("").value
    // Asked again after a change here, and on coming back from the folder picker
    val folder = store.backupFolder.collectAsState(null).value
    val daily = store.backupDaily.collectAsState(null).value
    val google = store.googleCopy.collectAsState(null).value
    // Backed up without a password, which you chose
    val bare = store.backupOpen.collectAsState(null).value
    val withPhotos = store.backupPhotos.collectAsState(false).value
    val on = produceState<Boolean?>(null, locked, folder, daily, bare) { value = nightly.isOn() }.value
    val copies = produceState(emptyList<Copy>(), last, on) { value = nightly.copies() }.value
    // What goes on once you chose whether there's a password, and then once it's typed
    var choosing by rememberSaveable { mutableStateOf<After?>(null) }
    var dropping by rememberSaveable { mutableStateOf(false) }
    var asking by rememberSaveable { mutableStateOf<After?>(null) }
    // Whoever sets the password can open the copy on another phone, with everything in it
    val prove = LocalProve.current
    // A file anyone can open has what's hidden here too, so it takes you, as showing that does
    val reveal = LocalReveal.current.takeIf { bare == true && LocalHasPin.current && LocalSecrets.current.isNotEmpty() }
    var saving by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val (saved, failed, nightFailed) = Triple(stringResource(R.string.backup_saved), stringResource(R.string.backup_failed), stringResource(R.string.night_failed))
    val (changed, renewed, dropped) = Triple(stringResource(R.string.password_changed), stringResource(R.string.password_renewed), stringResource(R.string.password_dropped))
    val photos = produceState<Pair<Int, Long>?>(null) { value = withContext(Dispatchers.IO) { backups.photos().let { all -> all.size to all.sumOf { it.length() } } } }.value
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { to ->
        if (to != null) {
            saving = true
            scope.launch {
                val done = context.backUp(backups, store, to)
                saving = false
                nav.undoable(if (done) saved else failed, {}, null)
            }
        }
    }
    val restore = restorePicker(backups)
    val excel = excelSaver(data, texts, scope, nav)
    val page = rememberCoroutineScope()
    fun copyNow(done: String) {
        saving = true
        scope.launch {
            val made = nightly.run(again = true)
            saving = false
            nav.undoable(if (made) done else nightFailed, {}, null)
        }
    }
    val chooseFolder = folderPicker(store, scope) { copyNow(saved) }
    fun turnOn() = page.launch {
        store.setBackupDaily(true)
        if (backups.key() == null) prove { choosing = After.NIGHT } else if (!nightly.hasFolder()) chooseFolder() else copyNow(saved)
    }

    Page(stringResource(R.string.backup), nav) {
        if (last != null) part("last") {
            val names = copies.take(2).map { it.name } + listOfNotNull((copies.size - 2).takeIf { it > 0 }?.let { stringResource(R.string.backup_older, it.toLong().lakh(lang)) })
            Box(Modifier.semantics { liveRegion = LiveRegionMode.Polite }) {
                Head(
                    if (saving) stringResource(R.string.backup_saving) else if (last == 0L) stringResource(R.string.backup_never) else stringResource(R.string.backup_last, texts.at(last)),
                    (listOf(stringResource(if (on != true) R.string.backup_what else if (ASKS_FOLDER) R.string.backup_night_chosen else R.string.backup_night)) + names).joinToString("\n"),
                )
            }
            Column(Modifier.padding(start = 24.dp, end = 24.dp, top = 8.dp)) {
                MainButton(stringResource(R.string.backup_now), Modifier.fillMaxWidth()) {
                    if (!saving) page.launch { if (backups.key() == null) prove { choosing = After.SAVE } else if (reveal == null) save.launch(Backups.fileName()) else reveal { save.launch(Backups.fileName()) } }
                }
                QuietButton(stringResource(R.string.restore_title), Modifier.fillMaxWidth(), restore)
            }
        }
        card("excel", R.string.excel_head, rows = listOf { Line(stringResource(R.string.excel_file), stringResource(R.string.excel_small), onTap = excel) })
        if (on != null) {
            val canGoogle = on && (google == true || Nightly.canGoogleCopy(context))
            part("automatic") { Head(stringResource(R.string.automatic), listOfNotNull(stringResource(R.string.night_detail), if (canGoogle) stringResource(R.string.google_detail) else null).joinToString("\n\n")) }
            rows("automatic", listOfNotNull(
                // The Google copy is the night's latest, so it stops with it (my call)
                { SwitchRow(stringResource(R.string.night), null, on) { if (it) turnOn() else scope.launch { store.setBackupDaily(false); nightly.setGoogleCopy(false) } } },
                if (canGoogle) ({ SwitchRow(stringResource(R.string.google), stringResource(R.string.google_locked), google == true) { scope.launch { nightly.setGoogleCopy(it); if (it) copyNow(saved) } } }) else null,
                photos?.takeIf { it.first > 0 }?.let { (n, size) ->
                    { SwitchRow(stringResource(R.string.photos_too), pluralStringResource(R.plurals.photos_size, n, n.toLong().lakh(lang), (size / 1_000_000).coerceAtLeast(1).lakh(lang)), withPhotos) { scope.launch { store.setBackupPhotos(it) } } }
                },
            ))
        }
        if (locked.isNullOrEmpty()) card("password", R.string.password_head, rows = listOf { Line(stringResource(R.string.password_set), stringResource(R.string.password_none), onTap = { prove { asking = After.CHANGE } }, icon = R.drawable.ic_lock) })
        // Losing it loses the backups, so this is never behind an "i"
        if (!locked.isNullOrEmpty()) {
            card("password", R.string.password_head, R.string.password_older, rows = listOf(
                { Line(stringResource(R.string.password_change), onTap = { prove { asking = After.CHANGE } }, icon = R.drawable.ic_lock) },
                { Line(stringResource(R.string.password_drop), onTap = { prove { dropping = true } }, icon = R.drawable.ic_close) },
            ))
            item("warning") { PageNote(R.string.password_warning, colours.short) }
        }
    }
    fun goOn(after: After) {
        when (after) {
            After.SAVE -> save.launch(Backups.fileName())
            After.NIGHT -> page.launch { if (nightly.hasFolder()) copyNow(saved) else chooseFolder() }
            // Older copies need the old password, so one with the new starts at once
            After.CHANGE -> page.launch { if (nightly.isOn()) copyNow(renewed) else nav.undoable(changed, {}, null) }
        }
    }
    choosing?.let { after ->
        Sheet({ choosing = null }) { answer ->
            SheetTitle(stringResource(R.string.password_ask))
            Text(stringResource(R.string.password_ask_body), Modifier.padding(top = 4.dp, bottom = 16.dp), colours.ink2, style = MaterialTheme.typography.bodyMedium)
            MainButton(stringResource(R.string.password_without), Modifier.fillMaxWidth()) { answer { choosing = null; page.launch { backups.dropPassword(); goOn(after) } } }
            SecondButton(stringResource(R.string.password_set), Modifier.fillMaxWidth().padding(top = 8.dp)) { answer { choosing = null; asking = after } }
            Text(stringResource(R.string.password_later), Modifier.fillMaxWidth().padding(top = 12.dp), colours.ink3, textAlign = TextAlign.Center, style = MaterialTheme.typography.bodySmall)
        }
    }
    if (dropping) Question(stringResource(R.string.password_drop_ask), { dropping = false }, stringResource(R.string.password_drop_body), R.string.password_drop_yes, R.string.cancel) {
        dropping = false
        scope.launch {
            backups.dropPassword()
            // Said in one place, whether or not a copy could be made
            if (nightly.isOn()) copyNow(dropped) else nav.undoable(dropped, {}, null)
        }
    }
    asking?.let { after ->
        PasswordSheet(stringResource(if (locked.isNullOrEmpty()) R.string.password_choose else R.string.password_change), onClose = { asking = null }) { password ->
            backups.setPassword(password)
            asking = null
            goOn(after)
        }
    }
}

private enum class After { SAVE, NIGHT, CHANGE }

/** Android 10 and newer let the app write to Documents/Taka Kothay by itself. */
private val ASKS_FOLDER = Build.VERSION.SDK_INT < 29

/** Call what it gives to choose where the nightly copies go, on Android 8 and 9. */
@Composable
private fun folderPicker(store: Settings, scope: CoroutineScope, onChosen: () -> Unit): () -> Unit {
    val resolver = LocalContext.current.contentResolver
    val pick = rememberLauncherForActivityResult(PhoneFolder) { folder ->
        if (folder != null) scope.launch(Dispatchers.Main) {
            resolver.takePersistableUriPermission(folder, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
            store.setBackupFolder(folder.toString())
            onChosen()
        }
    }
    return { pick.launch(DocumentsContract.buildDocumentUri("com.android.externalstorage.documents", "primary:")) }
}

/** Opens at the phone's own storage: Android 8 hides it behind a menu, and starts on an empty Recent page. Its Documents folder may not exist. */
private object PhoneFolder : ActivityResultContracts.OpenDocumentTree() {
    override fun createIntent(context: Context, input: Uri?) = super.createIntent(context, input).putExtra("android.content.extra.SHOW_ADVANCED", true)
}

/** False, with nothing left behind, when it couldn't be saved. */
private suspend fun Context.backUp(backups: Backups, store: Settings, to: Uri): Boolean {
    var at = 0L
    val done = writeWhole(to) { at = backups.make(backups.key() ?: throw IOException("no key"), it) }
    if (done) store.setLastBackup(at)
    return done
}

/** Writes all of [to], or leaves nothing and gives false. */
internal suspend fun Context.writeWhole(to: Uri, write: suspend (OutputStream) -> Unit): Boolean = withContext(Dispatchers.IO) {
    try {
        (contentResolver.openOutputStream(to, "wt") ?: throw IOException("no stream")).use { write(it) }
        true
    } catch (e: Exception) {
        Log.w("TakaKothay", "saving: ${e.javaClass.name}")
        // Half a file would look like a whole one
        runCatching { DocumentsContract.deleteDocument(contentResolver, to) }
        false
    }
}

@Composable
private fun PasswordSheet(title: String, onClose: () -> Unit, onDone: suspend (String) -> Unit) = Sheet(onClose, held = true) {
    val draft = remember { NewPassword() }
    val scope = rememberCoroutineScope()
    SheetTitle(title)
    Text(stringResource(R.string.password_warning), Modifier.padding(top = 4.dp), colours.ink2, style = MaterialTheme.typography.bodyMedium)
    PasswordFields(draft)
    MainButton(stringResource(if (draft.busy) R.string.wait else R.string.save), Modifier.fillMaxWidth().padding(top = 20.dp)) {
        if (draft.ready()) scope.launch { onDone(draft.one) }
    }
}

/** A password typed twice. Not kept when the screen turns: it's never written down. */
private class NewPassword {
    var one by mutableStateOf("")
    var two by mutableStateOf("")
    var problem by mutableStateOf<Int?>(null)
    var busy by mutableStateOf(false)

    /** True once: from then on it's [busy]. */
    fun ready(): Boolean {
        if (busy) return false
        problem = if (one.length < SHORTEST) R.string.password_short else if (one != two) R.string.password_differs else null
        busy = problem == null
        return busy
    }
}

@Composable
private fun PasswordFields(draft: NewPassword) {
    Field(R.string.password_new) { Well { Typing(draft.one, stringResource(R.string.password_least), { draft.one = it; draft.problem = null }, password = true) } }
    Field(R.string.password_again) { Well { Typing(draft.two, "", { draft.two = it; draft.problem = null }, password = true) } }
    Problem(draft.problem)
}

@Composable
private fun Problem(@StringRes text: Int?) {
    if (text != null) Text(stringResource(text), Modifier.padding(top = 12.dp).semantics { liveRegion = LiveRegionMode.Polite }, style = MaterialTheme.typography.bodyMedium)
}

/** Call what it gives to pick a backup; the sheet that asks its password follows (flow H3). [found], the Google copy on a new install, is offered by itself. */
@Composable
fun restorePicker(backups: Backups, found: File? = null): () -> Unit {
    var picked by rememberSaveable { mutableStateOf(found?.takeIf { it.exists() }?.let(Uri::fromFile)) }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { picked = it }
    picked?.let { RestoreSheet(backups, it, it.scheme == "file") { picked = null } }
    // Any kind: file apps don't know what a .tkb is
    return { pick.launch(arrayOf("*/*")) }
}

@Composable
private fun RestoreSheet(backups: Backups, from: Uri, fromGoogle: Boolean, onClose: () -> Unit) = Sheet(onClose) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var password by remember { mutableStateOf("") }
    var problem by remember { mutableStateOf<Int?>(null) }
    var busy by remember { mutableStateOf(false) }
    // Entries you added that aren't in the file, once it's open
    var lost by remember { mutableStateOf<Int?>(null) }
    suspend fun <T> file(use: suspend (InputStream) -> T): T? = withContext(Dispatchers.IO) {
        try {
            (context.contentResolver.openInputStream(from) ?: throw IOException("no stream")).use { use(it) }
        } catch (e: BackupProblem) {
            problem = when (e.why) {
                BackupProblem.Why.NOT_A_BACKUP -> R.string.restore_not_one
                BackupProblem.Why.NEWER_APP -> R.string.restore_newer
                BackupProblem.Why.WRONG_PASSWORD -> R.string.restore_wrong
                BackupProblem.Why.DAMAGED -> R.string.restore_damaged
            }
            null
        } catch (e: Exception) {
            // Only the error's kind, as anywhere
            Log.w("TakaKothay", "restore: ${e.javaClass.name}")
            problem = R.string.restore_unread
            null
        }
    }
    val open = produceState<Boolean?>(null) { value = file { BackupFile.isOpen(it) } }.value
    suspend fun restore() = try {
        backups.restore(password.takeIf { open == false })
        context.startAgain()
    } catch (e: IOException) {
        problem = R.string.restore_unread
        busy = false
    }
    val madeAt = produceState<Long?>(null) { value = file { BackupFile.madeAt(it) } }.value

    SheetTitle(stringResource(if (fromGoogle) R.string.restore_found else R.string.restore_title))
    val gone = lost
    if (gone != null) {
        Text(pluralStringResource(R.plurals.restore_lost, gone, gone.toLong().lakh(lang)), Modifier.padding(top = 8.dp), colours.ink2, style = MaterialTheme.typography.bodyMedium)
        Problem(problem)
        MainButton(stringResource(R.string.restore_anyway), Modifier.fillMaxWidth().padding(top = 20.dp)) { if (!busy) { busy = true; scope.launch { restore() } } }
        QuietButton(stringResource(R.string.cancel), Modifier.fillMaxWidth().padding(top = 4.dp), onClose)
        return@Sheet
    }
    if (madeAt != null) {
        Text(stringResource(R.string.restore_from, Instant.ofEpochMilli(madeAt).let { it.dhakaDate().dayMonth(lang) + " " + (if (lang == Lang.BN) it.dhakaDate().year.toString().toBanglaDigits() else it.dhakaDate().year) + ", " + it.dhakaTime().text(lang) }), Modifier.padding(top = 8.dp), style = MaterialTheme.typography.bodyMedium)
        Text(stringResource(if (fromGoogle) R.string.restore_found_body else R.string.restore_body), Modifier.padding(top = 4.dp), colours.ink2, style = MaterialTheme.typography.bodyMedium)
        if (open == false) Field(R.string.password) { Well { Typing(password, "", { password = it; problem = null }, password = true) } }
    }
    Problem(problem)
    if (madeAt != null) MainButton(stringResource(if (busy) R.string.wait else R.string.restore), Modifier.fillMaxWidth().padding(top = 20.dp)) {
        if ((open == true || password.isNotEmpty()) && !busy) {
            busy = true
            scope.launch {
                val missing = file { backups.open(it, password) }
                if (missing == 0) restore() else { lost = missing; busy = false }
            }
        }
    }
}

/** The database can only change places while nothing has it open, so the app starts anew. */
private fun Context.startAgain() {
    startActivity(Intent.makeRestartActivityTask(ComponentName(this, MainActivity::class.java)))
    Runtime.getRuntime().exit(0)
}
