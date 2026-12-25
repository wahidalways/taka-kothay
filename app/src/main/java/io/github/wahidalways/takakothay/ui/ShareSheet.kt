package io.github.wahidalways.takakothay.ui

import android.content.ClipData
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Rect
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.provider.MediaStore.MediaColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.RequiresApi
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.OutlinedButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import io.github.wahidalways.takakothay.R
import java.io.File
import java.io.IOException
import java.io.OutputStream
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * An entry's receipt to send or keep (R49, design/mockups/receipt-note-6): what you see is what goes out, so amounts you
 * hide go as dots. Always on light paper. [name] is the file's, and [sms] draws the SMS it came from, if it has one.
 */
@Composable
internal fun ShareSheet(slip: SlipText, name: String, nav: Nav, sms: (@Composable () -> Unit)?, onClose: () -> Unit) = Sheet(onClose) { answer ->
    var withSms by rememberSaveable { mutableStateOf(false) }
    var pdf by rememberSaveable { mutableStateOf(false) }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val layer = rememberGraphicsLayer()
    val failed = stringResource(R.string.share_failed)
    val saved = stringResource(if (Build.VERSION.SDK_INT < 29) R.string.share_saved else if (pdf) R.string.saved_downloads else R.string.saved_pictures)
    val (type, file) = if (pdf) "application/pdf" to "$name.pdf" else "image/png" to "$name.png"
    fun make(act: suspend (Bitmap) -> Unit) {
        scope.launch {
            try {
                act(layer.toImageBitmap().asAndroidBitmap().copy(Bitmap.Config.ARGB_8888, false))
            } catch (_: IOException) {
                answer { onClose(); nav.undoable(failed, {}, null) }
            }
        }
    }
    val done = { answer { onClose(); nav.undoable(saved, {}, null) } }
    val choose = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(type)) { to ->
        if (to != null) make { picture ->
            withContext(Dispatchers.IO) { (context.contentResolver.openOutputStream(to, "w") ?: throw IOException("no stream")).use { picture.write(pdf, it) } }
            done()
        }
    }

    SheetTitle(stringResource(R.string.share_title), Modifier.padding(bottom = 12.dp))
    Look(false, LocalAccent.current) {
        CompositionLocalProvider(LocalContentColor provides colours.ink) {
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).drawWithContent { layer.record { this@drawWithContent.drawContent() }; drawLayer(layer) }
                    .background(colours.axis).padding(horizontal = 4.dp, vertical = 16.dp),
                Arrangement.spacedBy(12.dp),
            ) {
                Slip(slip, thread = true)
                if (withSms && sms != null) Box(Modifier.padding(horizontal = 8.dp)) { sms() }
            }
        }
    }
    if (sms != null) SwitchRow(stringResource(R.string.share_sms), null, withSms, 0.dp) { withSms = it }
    Row(Modifier.fillMaxWidth().heightIn(min = 56.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
        Text(stringResource(R.string.type), Modifier.weight(1f))
        Segments(listOf(false to stringResource(R.string.share_picture), true to stringResource(R.string.share_pdf)), pdf) { pdf = it }
    }
    val save = {
        if (Build.VERSION.SDK_INT < 29) choose.launch(file) else make { picture ->
            withContext(Dispatchers.IO) { context.keep(file, type, pdf) { picture.write(pdf, it) } }
            done()
        }
    }
    val send = {
        make { picture ->
            val uri = withContext(Dispatchers.IO) { context.toSend(file) { picture.write(pdf, it) } }
            context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType(type).putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION).apply { clipData = ClipData.newRawUri(null, uri) }, null))
            answer(onClose)
        }
    }
    @Composable
    fun Buttons(each: Modifier) {
        OutlinedButton(save, each.heightIn(min = 52.dp), shape = RoundedCornerShape(12.dp)) {
            Glyph(R.drawable.ic_save, null, Modifier.padding(end = 8.dp).size(20.dp), colours.accText)
            Text(stringResource(R.string.share_save), color = colours.accText, fontWeight = FontWeight.Medium)
        }
        MainButton(stringResource(R.string.share_send), R.drawable.ic_share, each, send)
    }
    if (largeText) Column(Modifier.padding(top = 8.dp), Arrangement.spacedBy(8.dp)) { Buttons(Modifier.fillMaxWidth()) }
    else Row(Modifier.padding(top = 8.dp), Arrangement.spacedBy(12.dp)) { Buttons(Modifier.weight(1f)) }
}

/** As a picture, or a [pdf] of one page just its size. */
private fun Bitmap.write(pdf: Boolean, to: OutputStream) {
    if (!pdf) return if (compress(Bitmap.CompressFormat.PNG, 100, to)) Unit else throw IOException("not written")
    val doc = PdfDocument()
    try {
        // In points, as wide as A5
        val (wide, high) = 420 to (420f * height / width).roundToInt()
        val page = doc.startPage(PdfDocument.PageInfo.Builder(wide, high, 1).create())
        page.canvas.drawBitmap(this, null, Rect(0, 0, wide, high), null)
        doc.finishPage(page)
        doc.writeTo(to)
    } finally {
        doc.close()
    }
}

/** The one receipt being sent, in the only folder another app can be handed (res/xml/shared). The one before it goes. */
private fun Context.toSend(name: String, write: (OutputStream) -> Unit): Uri {
    val folder = File(cacheDir, "receipt").apply { deleteRecursively(); mkdirs() }
    val file = File(folder, name)
    file.outputStream().use(write)
    return FileProvider.getUriForFile(this, "$packageName.receipt", file)
}

/** Kept where Gallery or Downloads finds it. Android shows other apps nothing until it's whole. */
@RequiresApi(29)
private fun Context.keep(name: String, type: String, pdf: Boolean, write: (OutputStream) -> Unit) {
    val new = ContentValues().apply {
        put(MediaColumns.DISPLAY_NAME, name)
        put(MediaColumns.MIME_TYPE, type)
        put(MediaColumns.RELATIVE_PATH, if (pdf) "Download/Taka Kothay" else "Pictures/Taka Kothay")
        put(MediaColumns.IS_PENDING, 1)
    }
    val uri = contentResolver.insert(if (pdf) MediaStore.Downloads.EXTERNAL_CONTENT_URI else MediaStore.Images.Media.EXTERNAL_CONTENT_URI, new) ?: throw IOException("no file")
    try {
        (contentResolver.openOutputStream(uri, "w") ?: throw IOException("no stream")).use(write)
        if (contentResolver.update(uri, ContentValues().apply { put(MediaColumns.IS_PENDING, 0) }, null, null) == 0) throw IOException("not kept")
    } catch (e: IOException) {
        contentResolver.delete(uri, null, null)
        throw e
    }
}
