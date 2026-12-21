package com.rawi.app

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.FileOpen
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.rawi.core.Err
import kotlinx.coroutines.delay

fun copyPrompt(ctx: Context) {
    val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    cm.setPrimaryClip(ClipData.newPlainText("rawi-prompt", ConversionPrompt.TEXT))
    Ui.toast(ctx.getString(R.string.copied))
}

fun sharePrompt(ctx: Context) {
    val text = ConversionPrompt.TEXT + if (BuildConfig.APP_LINK.isNotBlank()) "\n\n" + BuildConfig.APP_LINK else ""
    val i = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
    ctx.startActivity(Intent.createChooser(i, null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RawiSheet(onDismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    val pal = LocalPal.current
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = pal.card, contentColor = pal.ink, shape = SheetShape) {
        Column(Modifier.padding(horizontal = 24.dp).padding(bottom = 24.dp).navigationBarsPadding(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            content()
        }
    }
}

@Composable
fun errText(e: Err): String = stringResource(
    when (e) {
        Err.BAD_ZIP -> R.string.e_zip
        Err.NO_BOOK_JSON -> R.string.e_nojson
        Err.BAD_JSON -> R.string.e_json
        Err.FORMAT_FIELD -> R.string.e_format
        Err.BAD_ID -> R.string.e_id
        Err.NO_TITLE -> R.string.e_title
        Err.PAGES_NOT_ARRAY -> R.string.e_pages
        Err.NO_TEXT -> R.string.e_notext
        Err.MISSING_PART -> R.string.e_part
        Err.BAD_SHA -> R.string.e_sha
        Err.TOO_BIG_EXTRACTED -> R.string.e_big
        Err.IO -> R.string.e_io
    }
)

@Composable
fun AddScreen() {
    val pal = LocalPal.current
    val ctx = LocalContext.current
    val ui by ImportController.ui.collectAsState()
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { u ->
        if (u != null) ImportController.start(u)
    }
    BackHandler(enabled = ui is ImportUi.Working) { /* لا نترك الاستيراد في نصه */ }

    Column(Modifier.fillMaxSize().background(pal.paper).statusBarsPadding()) {
        TopBar(stringResource(R.string.add_title), onBack = { ImportController.reset(); Nav.pop() })
        when (val u = ui) {
            is ImportUi.Working -> WorkingPanel(u)
            is ImportUi.Done -> SuccessPanel(u)
            else -> {
                Column(Modifier.fillMaxSize().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    Column(
                        Modifier.fillMaxWidth().clip(CardShape).background(pal.card)
                            .clickable { picker.launch(arrayOf("application/pdf", "application/octet-stream", "application/zip", "application/x-rawi")) }
                            .padding(vertical = 40.dp, horizontal = 24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            Modifier.size(64.dp).clip(CircleShape).background(pal.clay.copy(alpha = 0.12f)),
                            contentAlignment = Alignment.Center
                        ) { Icon(Icons.Rounded.FileOpen, null, Modifier.size(30.dp), tint = pal.clay) }
                        Text(stringResource(R.string.pick_file), style = Ty.heading, color = pal.ink)
                        Text(stringResource(R.string.pick_sub), style = Ty.label, color = pal.ink2)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        SoftButton(stringResource(R.string.copy_prompt), Modifier.weight(1f), Icons.Rounded.ContentCopy) { copyPrompt(ctx) }
                        SoftButton(stringResource(R.string.share_prompt), Modifier.weight(1f), Icons.Rounded.Share) { sharePrompt(ctx) }
                    }
                }
                when (u) {
                    ImportUi.WrongType -> RawiSheet({ ImportController.reset() }) {
                        Text(stringResource(R.string.wrong_type), style = Ty.heading, color = pal.ink)
                        PrimaryButton(stringResource(R.string.ok), Modifier.fillMaxWidth()) { ImportController.reset() }
                    }
                    ImportUi.Scanned -> RawiSheet({ ImportController.reset() }) {
                        Text(stringResource(R.string.scanned_title), style = Ty.heading, color = pal.ink)
                        Text(stringResource(R.string.scanned_body), style = Ty.body, color = pal.ink2)
                        PrimaryButton(stringResource(R.string.copy_prompt), Modifier.fillMaxWidth()) { copyPrompt(ctx); ImportController.reset() }
                        SoftButton(stringResource(R.string.ok), Modifier.fillMaxWidth()) { ImportController.reset() }
                    }
                    is ImportUi.Oversize -> RawiSheet({ ImportController.reset() }) {
                        Text(stringResource(R.string.big_title), style = Ty.heading, color = pal.ink)
                        Text(stringResource(R.string.big_body), style = Ty.body, color = pal.ink2)
                        PrimaryButton(stringResource(R.string.cont), Modifier.fillMaxWidth()) { ImportController.start(u.uri, confirmedBig = true) }
                        SoftButton(stringResource(R.string.cancel), Modifier.fillMaxWidth()) { ImportController.reset() }
                    }
                    is ImportUi.Failed -> RawiSheet({ ImportController.reset() }) {
                        if (u.download) Text(stringResource(R.string.dl_failed), style = Ty.heading, color = pal.ink)
                        u.errs.forEach { e -> Text(errText(e), style = if (u.download) Ty.body else Ty.heading, color = if (u.download) pal.ink2 else pal.ink) }
                        if (!u.download) PrimaryButton(stringResource(R.string.copy_prompt), Modifier.fillMaxWidth()) { copyPrompt(ctx); ImportController.reset() }
                        SoftButton(stringResource(R.string.ok), Modifier.fillMaxWidth()) { ImportController.reset() }
                    }
                    else -> {}
                }
            }
        }
    }
}

@Composable
private fun WorkingPanel(u: ImportUi.Working) {
    val pal = LocalPal.current
    val p by animateFloatAsState(u.progress, tween(D2, easing = Standard), label = "p")
    Column(
        Modifier.fillMaxSize().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center
    ) {
        Icon(Icons.Rounded.FileOpen, null, Modifier.size(48.dp), tint = pal.clay)
        Spacer(Modifier.height(16.dp))
        Text(u.name, style = Ty.heading, color = pal.ink, maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
        Spacer(Modifier.height(20.dp))
        LinearProgressIndicator(progress = { p }, modifier = Modifier.fillMaxWidth().height(4.dp).clip(PillShape), color = pal.clay, trackColor = pal.sunken)
        Spacer(Modifier.height(12.dp))
        Text(stringResource(R.string.importing), style = Ty.label, color = pal.ink2)
    }
}

/** علامة صح تترسم (400ms) — مرسومة بالكانفس بدل ملف Lottie خارجي. */
@Composable
fun CheckMark(size: Int = 72) {
    val pal = LocalPal.current
    val t = remember { Animatable(0f) }
    LaunchedEffect(Unit) { t.animateTo(1f, tween(D3, easing = Standard)) }
    Canvas(Modifier.size(size.dp)) {
        val w = this.size.width
        val st = Stroke(w * 0.07f, cap = StrokeCap.Round)
        drawArc(pal.clay, -90f, 360f * minOf(1f, t.value * 1.6f), false, Offset(w * 0.04f, w * 0.04f), Size(w * 0.92f, w * 0.92f), style = st)
        val a = Offset(w * 0.28f, w * 0.52f); val b = Offset(w * 0.44f, w * 0.68f); val c = Offset(w * 0.74f, w * 0.34f)
        val k = ((t.value - 0.35f) / 0.65f).coerceIn(0f, 1f)
        if (k > 0f) {
            val first = minOf(1f, k * 2f)
            drawLine(pal.clay, a, Offset(a.x + (b.x - a.x) * first, a.y + (b.y - a.y) * first), st.width, StrokeCap.Round)
            if (k > 0.5f) {
                val s2 = (k - 0.5f) * 2f
                drawLine(pal.clay, b, Offset(b.x + (c.x - b.x) * s2, b.y + (c.y - b.y) * s2), st.width, StrokeCap.Round)
            }
        }
    }
}

@Composable
private fun SuccessPanel(u: ImportUi.Done) {
    val pal = LocalPal.current
    LaunchedEffect(u.book.meta.id) {
        delay(1100)
        ImportController.reset()
        Nav.root(Dest.Library)
    }
    Column(Modifier.fillMaxSize().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        CheckMark()
        Spacer(Modifier.height(20.dp))
        BookCover(u.book, Modifier.width(120.dp).shared("cover-" + u.book.meta.id))
        Spacer(Modifier.height(12.dp))
        Text(
            u.book.meta.title, style = Ty.heading, color = pal.ink, textAlign = TextAlign.Center, maxLines = 2,
            overflow = TextOverflow.Ellipsis, modifier = Modifier.shared("title-" + u.book.meta.id)
        )
        Spacer(Modifier.height(4.dp))
        Text(stringResource(R.string.import_done), style = Ty.label, color = pal.ink2)
    }
}
