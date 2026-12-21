package com.rawi.app

import android.Manifest
import android.content.ClipboardManager
import android.content.Context
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.media.AudioManager
import android.os.Build
import android.view.KeyEvent
import android.view.WindowManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Brush
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.FormatQuote
import androidx.compose.material.icons.rounded.Forward10
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Replay10
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalTextToolbar
import androidx.compose.ui.platform.TextToolbar
import androidx.compose.ui.platform.TextToolbarStatus
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import androidx.core.view.WindowCompat
import com.rawi.core.BookStore
import com.rawi.core.CharSync
import com.rawi.core.WordMap
import com.rawi.core.LoadedBook
import com.rawi.core.PageText
import com.rawi.core.SyncMap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.withContext
import java.util.Locale
import java.util.UUID
import kotlinx.coroutines.launch
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.Bookmark

/** شريط الأدوات العائم لتحديد النص: هايلايت / اقتباس / نسخ / مشاركة بدل قائمة النظام. */
class SelToolbar : TextToolbar {
    var rect by mutableStateOf<Rect?>(null)
    var copy: (() -> Unit)? = null
    override val status: TextToolbarStatus get() = if (rect != null) TextToolbarStatus.Shown else TextToolbarStatus.Hidden
    override fun hide() { rect = null }
    override fun showMenu(
        rect: Rect, onCopyRequested: (() -> Unit)?, onPasteRequested: (() -> Unit)?,
        onCutRequested: (() -> Unit)?, onSelectAllRequested: (() -> Unit)?
    ) { this.rect = rect; copy = onCopyRequested }
}

@Composable
fun ReaderScreen(d: Dest.Reader) {
    val books by Repo.books.collectAsState()
    val book = books.firstOrNull { it.meta.id == d.id }
    if (book == null) {
        LaunchedEffect(Unit) { if (Nav.stack.lastOrNull() == d) Nav.pop() }
        return
    }
    val states by Repo.states.collectAsState()
    val settings by Repo.settings.collectAsState()
    val prefs = (states[book.meta.id] ?: BookState()).prefs
    val pal = palFor(if (prefs.theme >= 0) prefs.theme else settings.appearance)
    val pages by produceState<List<Pair<PageText, Int>>?>(null, book) { value = withContext(Dispatchers.IO) { BookStore.loadPages(book) } }

    CompositionLocalProvider(LocalPal provides pal) {
        Box(Modifier.fillMaxSize().background(pal.paper)) {
            val p = pages
            if (p != null && p.isNotEmpty()) ReaderBody(d, book, p)
        }
    }
}

private fun fmtSpeed(v: Float): String = String.format(Locale.US, "%.2f", v).trimEnd('0').trimEnd('.') + "×"

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ReaderBody(d: Dest.Reader, book: LoadedBook, pages: List<Pair<PageText, Int>>) {
    val pal = LocalPal.current
    val ctx = LocalContext.current
    val act = ctx.findActivity()
    val view = androidx.compose.ui.platform.LocalView.current
    val id = book.meta.id
    val hasAudio = book.meta.hasAudio
    val states by Repo.states.collectAsState()
    val settings by Repo.settings.collectAsState()
    val st = states[id] ?: BookState()
    val prefs = st.prefs
    val sync = remember(book) { SyncMap(book.meta.parts, book.durations, book.meta.marks) }
    val wordMap = remember(book) { WordMap(book.meta.parts, book.durations, book.meta.wordTimes) }
    val pageIdx = remember(pages) { HashMap<Int, Int>().also { m -> pages.forEachIndexed { i, (p, _) -> m.putIfAbsent(p.page, i) } } }
    val startPage = d.page ?: st.lastPage
    val startIdx = remember { pageIdx[startPage] ?: pages.indexOfFirst { it.first.page >= startPage }.takeIf { it >= 0 } ?: 0 }
    val pager = rememberPagerState(startIdx) { pages.size }
    val uiScope = rememberCoroutineScope()
    val ps by Audio.state.collectAsState()
    val mine = ps.bookId == id

    fun upd(f: (ReaderPrefs) -> ReaderPrefs) = Repo.update(id) { it.copy(prefs = f(it.prefs)) }

    var chrome by remember { mutableStateOf(true) }
    var focus by remember { mutableStateOf(false) }
    var tick by remember { mutableIntStateOf(0) }
    var sheet by remember { mutableIntStateOf(0) } // 0 لا شيء · 1 إعدادات النص · 2 المزامنة · 3 العلامات
    var autoTarget by remember { mutableIntStateOf(-1) }
    var syncPage by remember { mutableIntStateOf(-1) }
    var syncChar by remember { mutableIntStateOf(-1) }
    val tb = remember { SelToolbar() }

    // الشريط يختفي لوحده بعد مدة قصيرة
    LaunchedEffect(chrome, tick, sheet) { if (chrome && sheet == 0) { delay(3500); chrome = false } }

    // فتح الكتاب + تحميل الصوت
    LaunchedEffect(Unit) {
        Repo.touchOpened(id)
        if (hasAudio) {
            if (Audio.bookId == id && d.page == null) { if (d.autoplay && !Audio.exo.isPlaying) Audio.exo.play() }
            else {
                val start = if (d.page != null) sync.msAtPage(d.page) ?: st.lastMs else st.lastMs
                Audio.load(book, start, d.autoplay)
            }
            Audio.setSpeed(prefs.speed)
        }
    }

    // إذن الإشعارات لمشغّل الخلفية (أندرويد 13+)
    val notif = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    LaunchedEffect(Unit) {
        if (hasAudio && Build.VERSION.SDK_INT >= 33 &&
            ctx.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) notif.launch(Manifest.permission.POST_NOTIFICATIONS)
    }

    // قلب الصفحة مع الصوت
    val autoTurn by rememberUpdatedState(prefs.autoTurn)
    LaunchedEffect(sync, pages) {
        Audio.state.collect { s ->
            // مزامنة الحرف: الصفحة الأصلية اللي الصوت فيها ← نسبة التقدّم ← موضع الحرف جوّه نصها.
            if (s.bookId == id) {
                // الدقة أولًا: لو الملف فيه توقيتات كلمات، بناخد الكلمة بالظبط.
                val exact = wordMap.at(s.globalMs)
                if (exact != null) {
                    val txt = pages.firstOrNull { it.first.page == exact.first }?.first?.text
                    if (txt != null && txt.isNotEmpty()) {
                        syncPage = exact.first
                        syncChar = exact.second.coerceIn(0, txt.length - 1)
                    }
                } else if (sync.hasMarks) {
                    // مفيش توقيتات: تقدير بنسبة الحروف جوّه الصفحة.
                    val pg = sync.pageAt(s.globalMs)
                    if (pg != null) {
                        val txt = pages.firstOrNull { it.first.page == pg }?.first?.text
                        if (txt != null && txt.isNotEmpty()) {
                            val frac = CharSync.fraction(sync.msAtPage(pg) ?: 0L, sync.msAtNextPage(pg), s.globalMs)
                            syncPage = pg
                            syncChar = (frac * txt.length).toInt().coerceIn(0, txt.length - 1)
                        }
                    }
                }
            }
            if (s.bookId == id && s.playing && autoTurn && sync.hasMarks) {
                val pg = sync.pageAt(s.globalMs) ?: return@collect
                val idx = pageIdx[pg] ?: return@collect
                if (idx != pager.currentPage && !pager.isScrollInProgress) {
                    autoTarget = idx
                    pager.animateScrollToPage(idx, animationSpec = tween(D2, easing = Standard))
                }
            }
        }
    }
    // تقليب يدوي: نحفظ الصفحة ونرحّل الصوت لبداية الصفحة
    LaunchedEffect(pager) {
        snapshotFlow { pager.settledPage }.drop(1).collect { idx ->
            val pg = pages[idx].first.page
            Repo.update(id) { it.copy(lastPage = pg) }
            if (autoTarget == idx) autoTarget = -1
            else if (hasAudio && sync.hasMarks && Audio.bookId == id) sync.msAtPage(pg)?.let { Audio.seek(it) }
        }
    }

    // أزرار الصوت: قفز 10 ثواني أو تحكم في الصوت، والقارئ في المقدمة فقط
    DisposableEffect(hasAudio, settings.volumeJump) {
        val am = ctx.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        Ui.volumeHandler = if (!hasAudio) null else { key ->
            val up = key == KeyEvent.KEYCODE_VOLUME_UP
            if (settings.volumeJump) Audio.skip(if (up) 10_000L else -10_000L)
            else {
                am.adjustStreamVolume(AudioManager.STREAM_MUSIC, if (up) AudioManager.ADJUST_RAISE else AudioManager.ADJUST_LOWER, 0)
                Ui.showHud(am.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() / am.getStreamMaxVolume(AudioManager.STREAM_MUSIC))
            }
            true
        }
        onDispose { Ui.volumeHandler = null }
    }
    // السطوع وقفل التدوير
    DisposableEffect(prefs.brightness) {
        val w = act?.window
        if (w != null) { val lp = w.attributes; lp.screenBrightness = if (prefs.brightness < 0) WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE else prefs.brightness; w.attributes = lp }
        onDispose {
            if (w != null) { val lp = w.attributes; lp.screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE; w.attributes = lp }
        }
    }
    // قفل شاشة القراءة: منع التدوير + منع إطفاء الشاشة وهو بيقرأ.
    DisposableEffect(prefs.lockRot) {
        act?.requestedOrientation = if (prefs.lockRot) ActivityInfo.SCREEN_ORIENTATION_LOCKED else ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        val w = act?.window
        if (prefs.lockRot) w?.addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        else w?.clearFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        onDispose {
            act?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            w?.clearFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }
    // لون أيقونات شريط الحالة حسب ثيم القراءة
    DisposableEffect(pal.dark) {
        val w = act?.window
        if (w != null) { val c = WindowCompat.getInsetsController(w, view); c.isAppearanceLightStatusBars = !pal.dark; c.isAppearanceLightNavigationBars = !pal.dark }
        onDispose {
            if (w != null) {
                val dark = palFor(Repo.settings.value.appearance).dark
                val c = WindowCompat.getInsetsController(w, view); c.isAppearanceLightStatusBars = !dark; c.isAppearanceLightNavigationBars = !dark
            }
        }
    }

    fun curPage() = pages[pager.currentPage.coerceIn(0, pages.size - 1)].first.page
    fun grab(): String? {
        val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        val prev = cm.primaryClip
        tb.copy?.invoke()
        val t = cm.primaryClip?.getItemAt(0)?.coerceToText(ctx)?.toString()?.trim()
        if (prev != null) runCatching { cm.setPrimaryClip(prev) }
        return t?.takeIf { it.isNotEmpty() }
    }

    Box(Modifier.fillMaxSize()) {
        CompositionLocalProvider(LocalTextToolbar provides tb) {
            HorizontalPager(
                pager, Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures(onTap = { chrome = !chrome; tick++ }) },
                beyondViewportPageCount = 1
            ) { i ->
                ReaderPage(
                    pages[i].first, prefs, st.highlights, pal, hasAudio,
                    if (pages[i].first.page == syncPage) syncChar else -1,
                )
            }
        }

        // القائمة العائمة لتحديد النص
        val r = tb.rect
        if (r != null) {
            Popup(
                popupPositionProvider = object : PopupPositionProvider {
                    override fun calculatePosition(anchorBounds: IntRect, windowSize: IntSize, layoutDirection: LayoutDirection, popupContentSize: IntSize): IntOffset {
                        val x = (anchorBounds.left + r.center.x - popupContentSize.width / 2f).toInt().coerceIn(8, (windowSize.width - popupContentSize.width - 8).coerceAtLeast(8))
                        val y = (anchorBounds.top + r.top - popupContentSize.height - 16f).toInt().coerceAtLeast(anchorBounds.top + 24)
                        return IntOffset(x, y)
                    }
                },
                onDismissRequest = { tb.hide() }, properties = PopupProperties(focusable = false)
            ) {
                Row(
                    Modifier.shadow(8.dp, PillShape).clip(PillShape).background(pal.card).padding(horizontal = 6.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    SelBtn(Icons.Rounded.Brush, stringResource(R.string.r_highlight)) {
                        grab()?.let { Repo.addHighlight(id, curPage(), it); Ui.toast(ctx.getString(R.string.hl_saved)) }; tb.hide()
                    }
                    SelBtn(Icons.Rounded.FormatQuote, stringResource(R.string.r_quote)) {
                        grab()?.let {
                            Repo.addQuote(Quote(UUID.randomUUID().toString(), id, curPage(), it, System.currentTimeMillis(), if (mine) Audio.globalMs() else null))
                            Ui.toast(ctx.getString(R.string.quote_saved))
                        }; tb.hide()
                    }
                    SelBtn(Icons.Rounded.ContentCopy, stringResource(R.string.copy)) {
                        tb.copy?.invoke(); Ui.toast(ctx.getString(R.string.copied)); tb.hide()
                    }
                    SelBtn(Icons.Rounded.Share, stringResource(R.string.share)) {
                        grab()?.let { Ui.overlay = Overlay.ShareQuote(it, id, curPage(), if (mine) Audio.globalMs() else null, true) }; tb.hide()
                    }
                }
            }
        }

        // الشريط العلوي
        AnimatedVisibility(
            chrome && !focus, Modifier.align(Alignment.TopCenter),
            enter = fadeIn(tween(D1)) + slideInVertically(tween(D2, easing = Standard)) { -it },
            exit = fadeOut(tween(D1)) + slideOutVertically(tween(D2, easing = Standard)) { -it }
        ) {
            Row(
                Modifier.fillMaxWidth().background(pal.paper.copy(alpha = 0.96f)).statusBarsPadding().padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconBtn(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.back)) { Nav.pop() }
                Text(book.meta.title, style = Ty.label, color = pal.ink, maxLines = 1, modifier = Modifier.weight(1f).padding(horizontal = 8.dp))
                IconBtn(
                    if (st.bookmarks.any { it.page == curPage() }) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                    stringResource(R.string.bookmarks),
                    tint = if (st.bookmarks.any { it.page == curPage() }) pal.clay else pal.ink,
                    active = st.bookmarks.any { it.page == curPage() },
                ) { Repo.toggleBookmark(book.meta.id, curPage(), if (mine) ps.globalMs else st.lastMs) }
                IconBtn(Icons.Rounded.TextFields, stringResource(R.string.text_settings)) { sheet = 1 }
                IconBtn(Icons.Rounded.Fullscreen, stringResource(R.string.focus_mode)) { focus = true; chrome = false }
            }
        }

        // وضع التركيز: زرار صغير أعلى اليسار يرجّع الأدوات
        if (focus) {
            val left = if (androidx.compose.ui.platform.LocalLayoutDirection.current == LayoutDirection.Rtl) Alignment.TopEnd else Alignment.TopStart
            Box(Modifier.align(left).statusBarsPadding().padding(8.dp)) {
                IconBtn(Icons.Rounded.Lock, stringResource(R.string.show_tools), tint = pal.hint) { focus = false; chrome = true; tick++ }
            }
        }

        // أدوات الصوت
        AnimatedVisibility(
            hasAudio && !focus, Modifier.align(Alignment.BottomCenter),
            enter = fadeIn(tween(D2)) + slideInVertically(tween(D2, easing = Standard)) { it },
            exit = fadeOut(tween(D1)) + slideOutVertically(tween(D2, easing = Standard)) { it }
        ) {
            Transport(book, sync, ps, mine, chrome, prefs, st.lastMs, ::upd, { sheet = 2 }) { tick++ }
        }
    }

    when (sheet) {
        3 -> RawiSheet({ sheet = 0 }) {
            BookmarksPanel(
                marks = st.bookmarks,
                onOpen = { m ->
                    sync.msAtPage(m.page)?.let { Audio.seek(it) }
                    val target = pages.indexOfFirst { it.first.page == m.page }
                    if (target >= 0) uiScope.launch { pager.animateScrollToPage(target) }
                    sheet = 0
                },
                onRemove = { m -> Repo.removeBookmark(book.meta.id, m.page) },
            )
        }
        1 -> TextQuickBar(prefs, ::upd, onMore = { sheet = 4 }, onClose = { sheet = 0 })
        4 -> RawiSheet({ sheet = 0 }) { TextSettings(prefs, ::upd) }
        2 -> RawiSheet({ sheet = 0 }) {
            SwitchRow(stringResource(R.string.auto_turn), prefs.autoTurn) { v -> upd { it.copy(autoTurn = v) } }
            SoftButton(stringResource(R.string.sync_now), Modifier.fillMaxWidth(), Icons.Rounded.Sync) {
                sync.msAtPage(curPage())?.let { Audio.seek(it) }; sheet = 0
            }
        }
    }
}

@Composable
private fun SelBtn(icon: ImageVector, label: String, onClick: () -> Unit) {
    val pal = LocalPal.current
    Row(
        Modifier.clip(PillShape).clickable(onClick = onClick).padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Icon(icon, null, Modifier.size(16.dp), tint = pal.clay)
        Text(label, style = Ty.caption, color = pal.ink, maxLines = 1)
    }
}

@Composable
private fun ReaderPage(
    p: PageText, prefs: ReaderPrefs, hls: List<Highlight>, pal: Pal, hasAudio: Boolean,
    syncChar: Int = -1,
) {
    val family = if (prefs.readingFont) Amiri else Plex
    val ann = remember(p, hls, pal, syncChar) {
        buildAnnotatedString {
            append(p.text)
            // مزامنة الصوت: الفقرة اللي بتتقرأ بلمسة خفيفة، والكلمة اللي عليها الدور بلمسة أقوى.
            if (syncChar >= 0) {
                CharSync.paragraphAt(p.text, syncChar)?.let { r ->
                    if (r.first < p.text.length) {
                        addStyle(SpanStyle(background = pal.clay.copy(alpha = 0.13f)), r.first, (r.last + 1).coerceAtMost(p.text.length))
                    }
                }
                CharSync.wordAt(p.text, syncChar)?.let { r ->
                    if (r.first < p.text.length) {
                        addStyle(
                            SpanStyle(background = pal.clay.copy(alpha = 0.34f), fontWeight = FontWeight.Medium),
                            r.first, (r.last + 1).coerceAtMost(p.text.length),
                        )
                    }
                }
            }
            hls.filter { it.page == p.page && it.text.isNotEmpty() }.forEach { h ->
                var i = p.text.indexOf(h.text)
                while (i >= 0) {
                    addStyle(SpanStyle(background = pal.clay.copy(alpha = 0.28f)), i, i + h.text.length)
                    i = p.text.indexOf(h.text, i + h.text.length)
                }
            }
        }
    }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).statusBarsPadding()
            .padding(start = prefs.margin.dp, end = prefs.margin.dp, top = 64.dp, bottom = if (hasAudio) 170.dp else 56.dp)
    ) {
        SelectionContainer {
            Text(
                ann,
                style = TextStyle(
                    fontFamily = family, fontSize = prefs.fontSp.sp, lineHeight = (prefs.fontSp * prefs.lineH).sp,
                    fontWeight = FontWeight(prefs.weight), color = pal.ink, textDirection = TextDirection.Content
                )
            )
        }
        Spacer(Modifier.height(24.dp))
        Text(stringResource(R.string.page_n, p.page.toString()), style = Ty.caption, color = pal.hint, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
    }
}

@Composable
private fun Transport(
    book: LoadedBook, sync: SyncMap, ps: PState, mine: Boolean, expanded: Boolean, prefs: ReaderPrefs, lastMs: Long,
    upd: ((ReaderPrefs) -> ReaderPrefs) -> Unit, onSync: () -> Unit, onTouch: () -> Unit
) {
    val pal = LocalPal.current
    val ctx = LocalContext.current
    val total = sync.total.coerceAtLeast(1L)
    val pos = if (mine) ps.globalMs else lastMs
    var drag by remember { mutableStateOf<Float?>(null) }

    Column(
        Modifier.fillMaxWidth().padding(12.dp).navigationBarsPadding()
            .shadow(10.dp, CardShape, ambientColor = pal.ink.copy(alpha = 0.12f), spotColor = pal.ink.copy(alpha = 0.12f))
            .clip(CardShape).background(pal.card).padding(horizontal = 12.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        AnimatedVisibility(expanded) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(fmtTime(((drag ?: (pos.toFloat() / total)) * total).toLong()), style = Ty.caption, color = pal.ink2)
                Slider(
                    value = drag ?: (pos.toFloat() / total).coerceIn(0f, 1f),
                    onValueChange = { drag = it; onTouch() },
                    onValueChangeFinished = { drag?.let { Audio.seek((it * total).toLong()) }; drag = null },
                    modifier = Modifier.weight(1f).padding(horizontal = 8.dp),
                    colors = SliderDefaults.colors(thumbColor = pal.clay, activeTrackColor = pal.clay, inactiveTrackColor = pal.hair)
                )
                Text(fmtTime(total), style = Ty.caption, color = pal.ink2)
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(20.dp)) {
            IconBtn(Icons.Rounded.Replay10, stringResource(R.string.back10), size = 48) { Audio.skip(-10_000); onTouch() }
            Box(
                Modifier.size(56.dp).clip(CircleShape).background(pal.coral).clickable {
                    if (!mine) Audio.load(book, lastMs, true) else Audio.toggle(); onTouch()
                },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    if (mine && ps.playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    stringResource(if (mine && ps.playing) R.string.pause else R.string.play), Modifier.size(30.dp), tint = pal.onClay
                )
            }
            IconBtn(Icons.Rounded.Forward10, stringResource(R.string.fwd10), size = 48) { Audio.skip(10_000); onTouch() }
        }
        AnimatedVisibility(expanded) {
            Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                var spOpen by remember { mutableStateOf(false) }
                Box {
                    Pill(fmtSpeed(if (mine) ps.speed else prefs.speed), false) { spOpen = true; onTouch() }
                    DropdownMenu(spOpen, { spOpen = false }, containerColor = pal.card) {
                        listOf(0.75f, 1f, 1.25f, 1.5f, 1.75f, 2f).forEach { v ->
                            DropdownMenuItem(
                                text = { Text(fmtSpeed(v), style = Ty.body, color = pal.ink) },
                                onClick = { Audio.setSpeed(v); upd { it.copy(speed = v) }; spOpen = false }
                            )
                        }
                    }
                }
                var slOpen by remember { mutableStateOf(false) }
                Box {
                    IconBtn(Icons.Rounded.Bedtime, stringResource(R.string.sleep), tint = if (ps.sleepEndAt > 0) pal.clay else pal.ink2) { slOpen = true; onTouch() }
                    DropdownMenu(slOpen, { slOpen = false }, containerColor = pal.card) {
                        listOf(5, 15, 30, 60).forEach { m ->
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.min_fmt, m.toString()), style = Ty.body, color = pal.ink) },
                                onClick = { Audio.setSleep(m); slOpen = false }
                            )
                        }
                        if (ps.sleepEndAt > 0) DropdownMenuItem(
                            text = { Text(stringResource(R.string.sleep_off), style = Ty.body, color = pal.coral) },
                            onClick = { Audio.setSleep(0); slOpen = false }
                        )
                    }
                }
                var volOpen by remember { mutableStateOf(false) }
                Box {
                    IconBtn(Icons.Rounded.VolumeUp, stringResource(R.string.volume), tint = pal.ink2) { volOpen = true; onTouch() }
                    DropdownMenu(volOpen, { volOpen = false }, containerColor = pal.card) {
                        val am = ctx.getSystemService(Context.AUDIO_SERVICE) as AudioManager
                        val max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
                        var v by remember { mutableFloatStateOf(am.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat()) }
                        Slider(
                            v, { v = it; am.setStreamVolume(AudioManager.STREAM_MUSIC, it.toInt(), 0) }, Modifier.padding(horizontal = 16.dp).size(width = 180.dp, height = 40.dp),
                            valueRange = 0f..max.toFloat(),
                            colors = SliderDefaults.colors(thumbColor = pal.clay, activeTrackColor = pal.clay, inactiveTrackColor = pal.hair)
                        )
                    }
                }
                IconBtn(Icons.Rounded.Sync, stringResource(R.string.sync_opts), tint = pal.ink2) { onSync(); onTouch() }
            }
        }
    }
}

@Composable
private fun LabeledSlider(label: String, value: Float, range: ClosedFloatingPointRange<Float>, onChange: (Float) -> Unit) {
    val pal = LocalPal.current
    Column {
        Text(label, style = Ty.label, color = pal.ink2)
        Slider(
            value, onChange, valueRange = range,
            colors = SliderDefaults.colors(thumbColor = pal.clay, activeTrackColor = pal.clay, inactiveTrackColor = pal.hair)
        )
    }
}

/** إعدادات النص على الصفحة نفسها: شريط صغير تحت، والصفحة فوقه بتتغيّر فورًا من غير معاينة منفصلة. */
@Composable
private fun TextQuickBar(
    prefs: ReaderPrefs,
    upd: ((ReaderPrefs) -> ReaderPrefs) -> Unit,
    onMore: () -> Unit,
    onClose: () -> Unit,
) {
    val pal = LocalPal.current
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp).padding(bottom = 16.dp)
                .navigationBarsPadding()
                .shadow(12.dp, CardShape, ambientColor = pal.ink.copy(alpha = 0.16f), spotColor = pal.ink.copy(alpha = 0.16f))
                .clip(CardShape).background(pal.card).padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.text_settings), style = Ty.label, color = pal.ink2, modifier = Modifier.weight(1f))
                IconBtn(Icons.Rounded.Close, stringResource(R.string.close), tint = pal.hint, size = 34) { onClose() }
            }
            LabeledSlider(stringResource(R.string.font_size), prefs.fontSp, 14f..34f) { v -> upd { it.copy(fontSp = v) } }
            LabeledSlider(stringResource(R.string.line_h), prefs.lineH, 1.4f..2.1f) { v -> upd { it.copy(lineH = v) } }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Pill(stringResource(R.string.font_reading), prefs.readingFont) { upd { it.copy(readingFont = true) } }
                Pill(stringResource(R.string.font_ui), !prefs.readingFont) { upd { it.copy(readingFont = false) } }
                Spacer(Modifier.weight(1f))
                Pill(stringResource(R.string.more), false) { onMore() }
            }
        }
    }
}

@Composable
private fun TextSettings(prefs: ReaderPrefs, upd: ((ReaderPrefs) -> ReaderPrefs) -> Unit) {
    val pal = LocalPal.current
    Text(stringResource(R.string.text_settings), style = Ty.heading, color = pal.ink)
    Column(Modifier.verticalScroll(rememberScrollState())) {
        LabeledSlider(stringResource(R.string.font_size), prefs.fontSp, 14f..34f) { v -> upd { it.copy(fontSp = v) } }
        Text(stringResource(R.string.font_weight), style = Ty.label, color = pal.ink2)
        Row(Modifier.padding(vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(400, 500, 600, 700).forEach { w -> Pill(w.toString(), prefs.weight == w) { upd { it.copy(weight = w) } } }
        }
        LabeledSlider(stringResource(R.string.line_h), prefs.lineH, 1.4f..2.1f) { v -> upd { it.copy(lineH = v) } }
        LabeledSlider(stringResource(R.string.margin), prefs.margin, 12f..48f) { v -> upd { it.copy(margin = v) } }
        Row(Modifier.padding(vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Pill(stringResource(R.string.font_reading), prefs.readingFont) { upd { it.copy(readingFont = true) } }
            Pill(stringResource(R.string.font_ui), !prefs.readingFont) { upd { it.copy(readingFont = false) } }
        }
        Text(stringResource(R.string.brightness), style = Ty.label, color = pal.ink2)
        Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Pill(stringResource(R.string.auto), prefs.brightness < 0) { upd { it.copy(brightness = -1f) } }
            Slider(
                if (prefs.brightness < 0) 0.5f else prefs.brightness, { v -> upd { it.copy(brightness = v) } }, Modifier.weight(1f),
                valueRange = 0.05f..1f,
                colors = SliderDefaults.colors(thumbColor = pal.clay, activeTrackColor = pal.clay, inactiveTrackColor = pal.hair)
            )
        }
        Text(stringResource(R.string.theme), style = Ty.label, color = pal.ink2)
        Row(Modifier.padding(vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Pill(stringResource(R.string.auto), prefs.theme < 0) { upd { it.copy(theme = -1) } }
            Pill(stringResource(R.string.theme_light), prefs.theme == 0) { upd { it.copy(theme = 0) } }
            Pill(stringResource(R.string.theme_paper), prefs.theme == 1) { upd { it.copy(theme = 1) } }
            Pill(stringResource(R.string.theme_dark), prefs.theme == 2) { upd { it.copy(theme = 2) } }
        }
        SwitchRow(stringResource(R.string.lock_rot), prefs.lockRot) { v -> upd { it.copy(lockRot = v) } }
    }
}

/** قائمة العلامات: صفحة + تاريخ، والضغط بينقلك، والضغط على × بيشيلها. */
@Composable
internal fun BookmarksPanel(
    marks: List<Bookmark>,
    onOpen: (Bookmark) -> Unit,
    onRemove: (Bookmark) -> Unit,
) {
    val pal = LocalPal.current
    Text(stringResource(R.string.bookmarks), style = Ty.label, color = pal.ink)
    Spacer(Modifier.height(8.dp))
    if (marks.isEmpty()) {
        Text(stringResource(R.string.bookmarks_empty), style = Ty.body, color = pal.ink2)
        return
    }
    marks.forEach { m ->
        Row(
            Modifier.fillMaxWidth().clip(CardShape).clickable { onOpen(m) }.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(Icons.Rounded.Bookmark, null, Modifier.size(18.dp), tint = pal.clay)
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.page_fmt, m.page.toString()), style = Ty.body, color = pal.ink)
                if (m.note.isNotBlank()) Text(m.note, style = Ty.caption, color = pal.ink2, maxLines = 1)
            }
            IconBtn(Icons.Rounded.Close, stringResource(R.string.delete), tint = pal.hint) { onRemove(m) }
        }
    }
}
