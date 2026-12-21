package com.rawi.app

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.text.Layout
import android.text.StaticLayout
import android.text.TextDirectionHeuristics
import android.text.TextPaint
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.core.content.res.ResourcesCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

/** يرسم صورة الاقتباس. النص يتصغّر تلقائيًا لحد ما يدخل كله — ممنوع القص. */
object QuoteImage {
    data class CardStyle(val bg: Int, val fg: Int, val accent: Int)

    val styles = listOf(
        CardStyle(0xFFFBF4EA.toInt(), 0xFF221D17.toInt(), 0xFFB4552D.toInt()),
        CardStyle(0xFF1D1914.toInt(), 0xFFF1E8DA.toInt(), 0xFFE0825A.toInt()),
        CardStyle(0xFFB4552D.toInt(), 0xFFFFFDF9.toInt(), 0xFFF3E3D6.toInt()),
        CardStyle(0xFFF3E7D8.toInt(), 0xFF2B241B.toInt(), 0xFF7A8450.toInt())
    )

    private fun fit(p: Paint, text: String, maxW: Float, start: Float) {
        var s = start
        p.textSize = s
        while (p.measureText(text) > maxW && s > 10f) { s -= 2f; p.textSize = s }
    }

    fun render(
        ctx: Context, text: String, title: String, author: String, showSource: Boolean,
        style: CardStyle, round: Boolean, w: Int = 1080, h: Int = 1350
    ): Bitmap {
        val k = w / 1080f
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val bg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = style.bg }
        if (round) c.drawRoundRect(0f, 0f, w.toFloat(), h.toFloat(), 72f * k, 72f * k, bg) else c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), bg)

        val amiri = ResourcesCompat.getFont(ctx, R.font.amiri_regular)
        val amiriB = ResourcesCompat.getFont(ctx, R.font.amiri_bold)
        val plex = ResourcesCompat.getFont(ctx, R.font.plex_medium)
        val margin = 96f * k

        val qp = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = style.accent; typeface = amiriB; textSize = 240f * k; textAlign = Paint.Align.CENTER; alpha = 210 }
        c.drawText("\u201C", w / 2f, margin + 170f * k, qp)

        val top = margin + 190f * k
        val bottom = h - margin - (if (showSource) 150f * k else 0f)
        val availW = (w - 2 * margin).toInt()
        val availH = bottom - top

        val tp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = style.fg; typeface = amiri }
        var size = 76f * k
        var layout: StaticLayout
        while (true) {
            tp.textSize = size
            layout = StaticLayout.Builder.obtain(text, 0, text.length, tp, availW)
                .setAlignment(Layout.Alignment.ALIGN_CENTER).setLineSpacing(0f, 1.35f)
                .setTextDirection(TextDirectionHeuristics.FIRSTSTRONG_RTL).build()
            if (layout.height <= availH || size <= 10f) break
            size -= 2f
        }
        c.save()
        c.translate(margin, top + (availH - layout.height).coerceAtLeast(0f) / 2f)
        layout.draw(c)
        c.restore()

        if (showSource && (title.isNotBlank() || author.isNotBlank())) {
            val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = style.accent }
            c.drawRect(w / 2f - 40f * k, bottom + 24f * k, w / 2f + 40f * k, bottom + 28f * k, line)
            val tpaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = style.fg; typeface = plex; textAlign = Paint.Align.CENTER }
            fit(tpaint, title, availW.toFloat(), 40f * k)
            c.drawText(title, w / 2f, bottom + 82f * k, tpaint)
            if (author.isNotBlank()) {
                val apaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = style.fg; alpha = 170; typeface = plex; textAlign = Paint.Align.CENTER }
                fit(apaint, author, availW.toFloat(), 32f * k)
                c.drawText(author, w / 2f, bottom + 128f * k, apaint)
            }
        }
        return bmp
    }
}

@Composable
fun SwitchRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    val pal = LocalPal.current
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = Ty.body, color = pal.ink, modifier = Modifier.weight(1f))
        Switch(
            checked, onChange,
            colors = SwitchDefaults.colors(
                checkedTrackColor = pal.clay, checkedThumbColor = pal.onClay, checkedBorderColor = pal.clay,
                uncheckedTrackColor = pal.sunken, uncheckedThumbColor = pal.hint, uncheckedBorderColor = pal.hair
            )
        )
    }
}

fun shareImage(ctx: Context, bmp: Bitmap) {
    val dir = File(ctx.cacheDir, "share").also { it.mkdirs() }
    val f = File(dir, "quote.png")
    f.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    val uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".files", f)
    val i = Intent(Intent.ACTION_SEND).setType("image/png").putExtra(Intent.EXTRA_STREAM, uri)
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    ctx.startActivity(Intent.createChooser(i, null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
}

@Composable
fun ShareQuoteOverlay(o: Overlay.ShareQuote) {
    val pal = LocalPal.current
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val book = Repo.books.value.firstOrNull { it.meta.id == o.bookId }
    val title = book?.meta?.title ?: ""
    val author = book?.meta?.author ?: ""
    var showSource by remember { mutableStateOf(true) }
    var styleIdx by remember { mutableIntStateOf(0) }
    var round by remember { mutableStateOf(true) }
    var save by remember { mutableStateOf(o.offerSave) }

    val preview by produceState<Bitmap?>(null, o.text, showSource, styleIdx, round) {
        value = withContext(Dispatchers.Default) {
            QuoteImage.render(ctx, o.text, title, author, showSource && book != null, QuoteImage.styles[styleIdx], round, 540, 675)
        }
    }
    Column(
        Modifier.padding(16.dp).fillMaxWidth().clip(CardShape).background(pal.card)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {}
            .padding(16.dp).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.share_quote), style = Ty.heading, color = pal.ink, modifier = Modifier.weight(1f))
            IconBtn(Icons.Rounded.Close, stringResource(R.string.close)) { Ui.overlay = null }
        }
        Box(Modifier.fillMaxWidth(0.62f).align(Alignment.CenterHorizontally).aspectRatio(4f / 5f).clip(CoverShape).background(pal.sunken)) {
            preview?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxWidth()) }
        }
        if (book != null) SwitchRow(stringResource(R.string.show_source), showSource) { showSource = it }
        Text(stringResource(R.string.card_color), style = Ty.label, color = pal.ink2)
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            QuoteImage.styles.forEachIndexed { i, s ->
                Box(
                    Modifier.size(36.dp).clip(CircleShape).background(Color(s.bg))
                        .border(if (i == styleIdx) 3.dp else 1.dp, if (i == styleIdx) pal.clay else pal.hair, CircleShape)
                        .clickable { styleIdx = i }
                )
            }
        }
        Text(stringResource(R.string.card_shape), style = Ty.label, color = pal.ink2)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Pill(stringResource(R.string.shape_round), round) { round = true }
            Pill(stringResource(R.string.shape_square), !round) { round = false }
        }
        if (o.offerSave && o.bookId != null) SwitchRow(stringResource(R.string.add_quote_q), save) { save = it }
        PrimaryButton(stringResource(R.string.share), Modifier.fillMaxWidth()) {
            scope.launch {
                val bmp = withContext(Dispatchers.Default) {
                    QuoteImage.render(ctx, o.text, title, author, showSource && book != null, QuoteImage.styles[styleIdx], round)
                }
                withContext(Dispatchers.IO) { shareImage(ctx, bmp) }
                if (save && o.offerSave && o.bookId != null) {
                    Repo.addQuote(Quote(UUID.randomUUID().toString(), o.bookId, o.page ?: 1, o.text, System.currentTimeMillis(), o.ms))
                }
                Ui.overlay = null
            }
        }
    }
}

@Composable
fun RatingOverlay(o: Overlay.Rating) {
    val pal = LocalPal.current
    val book = Repo.books.value.firstOrNull { it.meta.id == o.bookId }
    val st = Repo.state(o.bookId)
    var stars by remember { mutableIntStateOf(st.rating) }
    var review by remember { mutableStateOf(st.review) }
    var done by remember { mutableStateOf(true) }
    var pop by remember { mutableIntStateOf(0) }
    LaunchedEffect(pop) { if (pop > 0) { delay(180); pop = 0 } }

    Column(
        Modifier.padding(24.dp).fillMaxWidth().clip(CardShape).background(pal.card)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {}
            .padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.rate_title), style = Ty.heading, color = pal.ink, modifier = Modifier.weight(1f))
            IconBtn(Icons.Rounded.Close, stringResource(R.string.close)) { Ui.overlay = null }
        }
        if (book != null) BookCover(book, Modifier.width(96.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            for (i in 1..5) {
                val sc by animateFloatAsState(if (pop == i) 1.3f else 1f, tween(D1, easing = Standard), label = "star")
                Box(
                    Modifier.size(44.dp).graphicsLayer { scaleX = sc; scaleY = sc }.clip(CircleShape)
                        .clickable { stars = i; pop = i },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        if (i <= stars) Icons.Rounded.Star else Icons.Rounded.StarBorder, null, Modifier.size(34.dp),
                        tint = if (i <= stars) pal.clay else pal.hint
                    )
                }
            }
        }
        PillField(review, { review = it }, stringResource(R.string.rate_hint), height = 96, singleLine = false)
        SwitchRow(stringResource(R.string.add_to_done), done) { done = it }
        PrimaryButton(stringResource(R.string.save), Modifier.fillMaxWidth()) {
            Repo.update(o.bookId) { it.copy(rating = stars, review = review.trim(), finished = if (done) true else it.finished) }
            Ui.overlay = null
        }
    }
}
