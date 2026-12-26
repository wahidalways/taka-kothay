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
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import io.github.wahidalways.takakothay.R
import io.github.wahidalways.takakothay.core.Money
import io.github.wahidalways.takakothay.sms.withoutBalance
import java.io.File
import java.io.IOException
import java.io.OutputStream
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** The picture's width in pixels, the same from every phone: a chat app shrinks it, and there must be enough left to stay sharp. */
private const val WIDE = 1600

/** Every dp of the picture is this many pixels, so it's 320 dp wide. */
private const val SHARP = 5f

/**
 * An entry's receipt to send or keep (R49, design/mockups/receipt-share-note, A): what you see is what goes out, so amounts
 * you hide go as dots. Always as by day. [name] is the file's, [sms] draws the SMS it came from and [photo] is the one you took, if it has them. Neither goes along until you turn it on (owner, 26 Dec).
 */
@Composable
internal fun ShareSheet(slip: SlipText, name: String, nav: Nav, sms: (@Composable () -> Unit)?, photo: File?, onClose: () -> Unit) = Sheet(onClose) { answer ->
    var withSms by rememberSaveable { mutableStateOf(false) }
    var withPhoto by rememberSaveable { mutableStateOf(false) }
    val taken = if (withPhoto && photo != null) picture(photo, WIDE) else null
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

    FlowRow(Modifier.fillMaxWidth().padding(bottom = 12.dp), Arrangement.SpaceBetween, itemVerticalAlignment = Alignment.CenterVertically) {
        SheetTitle(stringResource(R.string.share_title))
        Segments(listOf(false to stringResource(R.string.share_picture), true to stringResource(R.string.share_pdf)), pdf) { pdf = it }
    }
    Look(false, LocalAccent.current) {
        CompositionLocalProvider(LocalContentColor provides colours.ink) {
            Box(Modifier.fillMaxWidth(), Alignment.Center) {
                Box(Modifier.clip(RoundedCornerShape(12.dp)).shrunk(380.dp).drawWithContent { layer.record { this@drawWithContent.drawContent() }; drawLayer(layer) }) {
                    CompositionLocalProvider(LocalDensity provides Density(SHARP)) { Picture(slip, sms.takeIf { withSms }, taken) }
                }
            }
        }
    }
    if (sms != null) SwitchRow(stringResource(R.string.share_sms), null, withSms, 0.dp) { withSms = it }
    if (sms != null && photo != null) HorizontalDivider(color = colours.rule)
    if (photo != null) SwitchRow(stringResource(R.string.share_photo), null, withPhoto, 0.dp) { withPhoto = it }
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
            Text(stringResource(R.string.share_save), color = colours.accText, fontWeight = FontWeight.Medium)
        }
        MainButton(stringResource(R.string.share_send), each.heightIn(min = 52.dp), send)
    }
    if (largeText) Column(Modifier.padding(top = 8.dp), Arrangement.spacedBy(8.dp)) { Buttons(Modifier.fillMaxWidth()) }
    else Row(Modifier.padding(top = 8.dp), Arrangement.spacedBy(12.dp)) { Buttons(Modifier.weight(1f)) }
}

/** The receipt on your note's colour, with the app's icon and name under it (owner, 25 Dec: design/mockups/icon-colours-note, A). The SMS is a second paper, so the payment stays first. */
@Composable
private fun Picture(slip: SlipText, sms: (@Composable () -> Unit)?, photo: ImageBitmap?) = Column(Modifier.fillMaxWidth().heightIn(min = 400.dp).background(Band.back).waves(), Arrangement.SpaceBetween) {
    Column(Modifier.padding(start = 14.dp, end = 14.dp, top = 24.dp), Arrangement.spacedBy(16.dp)) {
        Slip(slip, plain = true)
        sms?.invoke()
        // Printed on white, as from a photo shop, and all of it: the words on a receipt are what it's for
        if (photo != null) Image(
            photo, null, Modifier.padding(horizontal = 8.dp).shadow(8.dp, RoundedCornerShape(8.dp)).background(Color.White, RoundedCornerShape(8.dp)).padding(7.dp).clip(RoundedCornerShape(4.dp)).fillMaxWidth().aspectRatio(photo.width.toFloat() / photo.height),
            contentScale = ContentScale.FillWidth,
        )
    }
    Column {
        Row(Modifier.fillMaxWidth().padding(vertical = 18.dp), Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally), Alignment.CenterVertically) {
            Box(Modifier.size(40.dp).background(Band.ink, CircleShape), Alignment.Center) {
                Glyph(R.drawable.ic_mark, null, Modifier.size(33.dp).drawWithContent {
                    drawContent()
                    // Over ic_mark's own coin, in its 24ths
                    drawCircle(Band.coin, size.width * 1.85f / 24, Offset(size.width * 13.53f / 24, size.height * 16.51f / 24))
                }, colours.acc)
            }
            Text(stringResource(R.string.name_shown), color = Band.ink, fontSize = 20.sp, fontWeight = FontWeight.Medium)
        }
        SmallPrint()
    }
}

/** The SMS [from] a bank or wallet on paper like the receipt's. What the account held is always dots here: that's yours, not whoever gets this (R49). */
@Composable
internal fun SmsPaper(from: String, body: String, salary: Money?) {
    val shape = RoundedCornerShape(12.dp)
    Column(Modifier.padding(horizontal = 8.dp).fillMaxWidth().shadow(8.dp, shape).clip(shape).then(paper(plain = true)).padding(horizontal = 20.dp, vertical = 16.dp), Arrangement.spacedBy(8.dp)) {
        Text(stringResource(R.string.share_sms_from, whose(from, lang)), color = colours.accText, style = MaterialTheme.typography.bodyMedium)
        SmsText(body.withoutBalance(), salary, MaterialTheme.typography.bodyMedium.copy(lineHeight = 21.sp))
    }
}

/** Laid out [WIDE] pixels wide and shown small enough to see all of it, at most [high]. */
private fun Modifier.shrunk(high: Dp) = layout { inside, room ->
    val whole = inside.measure(Constraints.fixedWidth(WIDE))
    val scale = minOf(room.maxWidth / whole.width.toFloat(), high.toPx() / whole.height)
    layout((whole.width * scale).roundToInt(), (whole.height * scale).roundToInt()) {
        whole.placeWithLayer(0, 0) { scaleX = scale; scaleY = scale; transformOrigin = TransformOrigin(0f, 0f) }
    }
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
internal fun Context.toSend(name: String, write: (OutputStream) -> Unit): Uri {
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
