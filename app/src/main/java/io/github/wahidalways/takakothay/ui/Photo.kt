package io.github.wahidalways.takakothay.ui

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Log
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.navigation3.runtime.NavKey
import io.github.wahidalways.takakothay.R
import io.github.wahidalways.takakothay.container
import io.github.wahidalways.takakothay.core.Money
import io.github.wahidalways.takakothay.core.again
import io.github.wahidalways.takakothay.core.text
import io.github.wahidalways.takakothay.data.AppDb
import io.github.wahidalways.takakothay.data.Photos
import io.github.wahidalways.takakothay.data.Secret
import io.github.wahidalways.takakothay.data.pick
import io.github.wahidalways.takakothay.sms.Sender
import java.io.File
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable

// A receipt's photo on an entry, if you want one (R41, design/mockups/before-release-note): a small copy only this app sees.

/** The photo of one entry, all over the screen. */
@Serializable
data class PhotoPlace(val entry: Long) : NavKey

/** How a photo is added: by the phone's own camera app, or from the gallery. The app needs no permission for either. */
internal class PhotoAdder(val camera: () -> Unit, val gallery: () -> Unit)

/** Where the camera puts its photo. Only one at a time, and it goes once it's kept. */
private fun Context.fromCamera() = File(cacheDir, "camera/photo.jpg")

@Composable
internal fun photoAdder(db: AppDb, entry: Long, nav: Nav): PhotoAdder {
    val context = LocalContext.current
    val (kept, failed, none) = Triple(stringResource(R.string.photo_kept), stringResource(R.string.photo_failed), stringResource(R.string.photo_no_camera))
    // In the app's own scope: a big photo takes a moment, and the page may be gone by then
    fun keep(from: Uri) = context.container.scope.launch {
        val name = try {
            Photos(context.filesDir).keep(context.contentResolver, from)
        } catch (e: IOException) {
            Log.w("TakaKothay", "photo: ${e.javaClass.name}")
            null
        } catch (e: SecurityException) {
            null
        }
        context.fromCamera().delete()
        if (name == null) nav.undoable(failed, {}, null) else nav.undoable(kept, { db.dao().setPhoto(entry, name) }) { db.dao().setPhoto(entry, "") }
    }
    val take = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { if (it) keep(Uri.fromFile(context.fromCamera())) }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { if (it != null) keep(it) }
    return PhotoAdder({
        val to = context.fromCamera().apply { parentFile?.mkdirs() }
        try {
            take.launch(FileProvider.getUriForFile(context, "${context.packageName}.receipt", to))
        } catch (e: ActivityNotFoundException) {
            nav.undoable(none, {}, null)
        }
    }) { pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
}

/** Where the photo comes from. */
@Composable
internal fun PhotoSheet(add: PhotoAdder, onClose: () -> Unit) = Sheet(onClose) { answer ->
    SheetTitle(stringResource(R.string.receipt_photo))
    Text(stringResource(R.string.photo_note), Modifier.padding(top = 4.dp, bottom = 8.dp), colours.ink2, style = MaterialTheme.typography.bodyMedium)
    listOf(Triple(R.drawable.ic_camera, R.string.photo_take, add.camera), Triple(R.drawable.ic_picture, R.string.photo_pick, add.gallery)).forEachIndexed { i, (icon, text, act) ->
        if (i > 0) HorizontalDivider(color = colours.rule)
        Row(Modifier.fillMaxWidth().rowTap(Modifier.clickable(role = Role.Button) { answer { onClose(); act() } }).heightIn(min = 56.dp), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) {
            Glyph(icon, null, Modifier.size(24.dp), colours.accText)
            Text(stringResource(text))
        }
    }
}

/** The photo as big as [side] needs, off the main thread. */
@Composable
private fun picture(file: File, side: Int): ImageBitmap? = produceState<ImageBitmap?>(null, file) {
    value = withContext(Dispatchers.IO) {
        val size = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, size)
        val less = generateSequence(1) { it * 2 }.first { maxOf(size.outWidth, size.outHeight) / (it * 2) < side }
        BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply { inSampleSize = less })?.asImageBitmap()
    }
}.value

/** Under the entry's tiles. The small picture stays away while amounts are hidden, as it can show one. */
@Composable
internal fun PhotoRow(file: File, away: Boolean, onTap: () -> Unit) {
    val shape = RoundedCornerShape(12.dp)
    val hidden = away || Secret.ALL in LocalSecrets.current
    Row(
        Modifier.padding(start = 20.dp, end = 20.dp, top = 12.dp).fillMaxWidth().clip(shape).border(1.dp, colours.rule2, shape).clickable(role = Role.Button, onClick = onTap).padding(12.dp),
        Arrangement.spacedBy(14.dp), Alignment.CenterVertically,
    ) {
        val small = if (hidden) null else picture(file, 200)
        if (small != null) Image(small, null, Modifier.size(48.dp, 60.dp).clip(RoundedCornerShape(4.dp)), contentScale = ContentScale.Crop)
        else Box(Modifier.size(48.dp, 60.dp).clip(RoundedCornerShape(4.dp)).background(colours.raised), Alignment.Center) { Glyph(R.drawable.ic_picture, null, Modifier.size(22.dp), colours.accText) }
        Column(Modifier.weight(1f), Arrangement.spacedBy(2.dp)) {
            Text(stringResource(R.string.receipt_photo), fontWeight = FontWeight.Medium)
            Text(stringResource(R.string.photo_open), color = colours.ink3, style = MaterialTheme.typography.bodySmall)
        }
        Glyph(R.drawable.ic_right, null, Modifier.size(16.dp), colours.ink3)
    }
}

/** All of it on black. Two fingers make it bigger, as the words on a receipt are small. */
@Composable
fun PhotoScreen(data: EntriesData, place: PhotoPlace, senders: Map<String, Sender>, db: AppDb, nav: Nav) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val e = data.lines.firstOrNull { it.id == place.entry }
    val texts = rememberTexts(data, senders)
    val found = produceState<Pair<String, File?>?>(null, place, data) {
        val name = db.dao().entry(place.entry)?.takeIf { it.deletedAt == null }?.photoFile.orEmpty()
        value = name to withContext(Dispatchers.IO) { Photos(context.filesDir).file(name) }
    }.value
    // Gone, or hidden again since
    val gone = found != null && found.second == null || e != null && texts.away(e)
    LaunchedEffect(gone) { if (gone) nav.gone(place) }
    val deleted = stringResource(R.string.photo_deleted)
    Column(Modifier.fillMaxSize().background(Color.Black)) {
        NoteBar(e?.let { texts.title(it) + ", " + Money(it.amountMinor, it.currency).exact(lang) } ?: stringResource(R.string.receipt_photo), null, nav, false, {}) {
            val file = found?.second ?: return@NoteBar
            IconButton({
                scope.launch {
                    val uri = withContext(Dispatchers.IO) { context.toSend("TakaKothay-${e?.day ?: "receipt"}.jpg") { to -> file.inputStream().use { it.copyTo(to) } } }
                    context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("image/jpeg").putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION).apply { clipData = ClipData.newRawUri(null, uri) }, null))
                }
            }) { Glyph(R.drawable.ic_share, stringResource(R.string.share), Modifier.size(24.dp), Band.ink) }
            IconButton({ nav.undoable(deleted, { db.dao().setPhoto(place.entry, "") }) { db.dao().setPhoto(place.entry, found.first) } }) { Glyph(R.drawable.ic_trash, stringResource(R.string.delete), Modifier.size(24.dp), Band.ink) }
        }
        val whole = found?.second?.takeIf { !gone }?.let { picture(it, 1600) }
        if (whole != null) {
            var zoom by remember { mutableFloatStateOf(1f) }
            var at by remember { mutableStateOf(Offset.Zero) }
            Image(
                whole, stringResource(R.string.receipt_photo),
                Modifier.weight(1f).fillMaxWidth().clipToBounds().pointerInput(Unit) {
                    detectTransformGestures { _, pan, by, _ ->
                        zoom = (zoom * by).coerceIn(1f, 5f)
                        val (x, y) = size.width * (zoom - 1) / 2 to size.height * (zoom - 1) / 2
                        at = (at + pan).let { Offset(it.x.coerceIn(-x, x), it.y.coerceIn(-y, y)) }
                    }
                }.graphicsLayer { scaleX = zoom; scaleY = zoom; translationX = at.x; translationY = at.y }.navigationBarsPadding(),
            )
        }
    }
}
