package com.rawi.app

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.animateColorAsState
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.ui.draw.drawBehind
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FormatQuote
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.rawi.core.LoadedBook

@Composable
fun LibraryScreen() {
    val pal = LocalPal.current
    val books by Repo.books.collectAsState()
    val states by Repo.states.collectAsState()
    val profile by Repo.profile.collectAsState()
    val upd by Updater.info.collectAsState()
    val cat by Catalog.items.collectAsState()
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var searching by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    val end = if (LocalLayoutDirection.current == LayoutDirection.Rtl) -1 else 1

    LaunchedEffect(searching) { if (searching && Catalog.items.value == null) Catalog.load() }

    fun order(b: LoadedBook): Long = states[b.meta.id]?.let { maxOf(it.openedAt, it.addedAt) } ?: 0L
    // ثلاث رفوف: اللي بيتقرأ دلوقتي (اتفتح)، اللي لسه ما اتفتحش، واللي خلص.
    val reading = books.filter { states[it.meta.id]?.finished != true && (states[it.meta.id]?.openedAt ?: 0L) > 0L }.sortedByDescending(::order)
    val wish = books.filter { states[it.meta.id]?.finished != true && (states[it.meta.id]?.openedAt ?: 0L) == 0L }.sortedByDescending(::order)
    val done = books.filter { states[it.meta.id]?.finished == true }.sortedByDescending(::order)
    val favs = books.filter { states[it.meta.id]?.favorite == true }.sortedByDescending(::order)

    Column(Modifier.fillMaxSize().background(pal.paper)) {
        Column(Modifier.weight(1f).statusBarsPadding()) {
            AnimatedContent(
                searching, label = "header",
                transitionSpec = { (fadeIn(tween(D2, easing = Standard)) + expandHorizontally(tween(D2, easing = Standard))) togetherWith fadeOut(tween(D1)) }
            ) { s ->
                if (!s) {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Spacer(Modifier.weight(1f))
                        IconBtn(Icons.Rounded.Search, stringResource(R.string.search)) { searching = true }
                        SoftButton(stringResource(R.string.ready_books), icon = Icons.AutoMirrored.Rounded.MenuBook) { Nav.push(Dest.Ready) }
                        IconBtn(Icons.Rounded.Settings, stringResource(R.string.settings)) { Nav.push(Dest.Settings) }
                        // الحساب في الطرف الشمال (آخر الصف في RTL): الاسم وجنبه صورته.
                        Row(
                            Modifier.clip(PillShape).clickable { Nav.push(Dest.Profile) },
                            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                profile?.name ?: "", style = Ty.body.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.Medium), color = pal.ink,
                                maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.shared("name")
                            )
                            Avatar(profile, 40.dp, Modifier.shared("avatar"))
                        }
                    }
                } else {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        PillField(
                            query, { query = it }, stringResource(R.string.search_hint), Modifier.weight(1f),
                            leading = { Icon(Icons.Rounded.Search, null, Modifier.size(18.dp), tint = pal.hint) }
                        )
                        IconBtn(Icons.Rounded.Close, stringResource(R.string.close)) { searching = false; query = "" }
                    }
                }
            }

            AnimatedVisibility(upd != null, enter = fadeIn(tween(D2)) + expandVertically(tween(D2)), exit = fadeOut(tween(D1)) + shrinkVertically(tween(D2))) {
                upd?.let { UpdateBanner(it) }
            }

            if (searching && query.isNotBlank()) {
                val q = query.trim()
                val local = books.filter { it.meta.title.contains(q, true) || it.meta.author.contains(q, true) }
                val ids = books.map { it.meta.id }.toSet()
                val remote = cat.orEmpty().filter { it.id !in ids && (it.title.contains(q, true) || it.author.contains(q, true)) }
                if (local.isEmpty() && remote.isEmpty()) {
                    EmptyState(stringResource(R.string.no_results), "", null)
                } else LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    val rows = local.chunked(3)
                    items(rows.size) { ri ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            rows[ri].forEach { b -> Box(Modifier.weight(1f)) { BookItem(b) } }
                            repeat(3 - rows[ri].size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                    if (remote.isNotEmpty()) {
                        item { Text(stringResource(R.string.suggest_ready), style = Ty.label, color = pal.ink2) }
                        items(remote.size) { i ->
                            val r = remote[i]
                            Row(
                                Modifier.fillMaxWidth().clip(CardShape).background(pal.card).clickable { Nav.push(Dest.Details(r.id, true)) }.padding(12.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically
                            ) {
                                RemoteCover(r.cover, r.title, Modifier.width(48.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(r.title, style = Ty.body, color = pal.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(r.author, style = Ty.caption, color = pal.ink2, maxLines = 1)
                                }
                            }
                        }
                    }
                }
            } else {
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Pill(stringResource(R.string.tab_reading), tab == 0, Modifier.weight(1f)) { tab = 0 }
                    Pill(stringResource(R.string.tab_wish), tab == 1, Modifier.weight(1f)) { tab = 1 }
                    Pill(stringResource(R.string.tab_done), tab == 2, Modifier.weight(1f)) { tab = 2 }
                    Pill(stringResource(R.string.tab_fav), tab == 3, Modifier.weight(1f)) { tab = 3 }
                }
                AnimatedContent(
                    tab, label = "tabs", modifier = Modifier.weight(1f),
                    transitionSpec = {
                        val s = if (targetState > initialState) end else -end
                        (slideInHorizontally(tween(D2, easing = Standard)) { s * it } + fadeIn(tween(D1))) togetherWith
                            (slideOutHorizontally(tween(D2, easing = Standard)) { -s * it } + fadeOut(tween(D1)))
                    }
                ) { t ->
                    val list = when (t) { 0 -> reading; 1 -> wish; 2 -> done; else -> favs }
                    if (list.isEmpty()) {
                        if (t == 2) EmptyState(stringResource(R.string.nothing_done), "", null)
                        else if (t == 3) EmptyState(stringResource(R.string.fav_empty), stringResource(R.string.fav_empty_sub), null)
                        else EmptyState(stringResource(R.string.empty_title), stringResource(R.string.empty_sub), stringResource(R.string.empty_btn)) { Nav.push(Dest.Add) }
                    } else {
                        val last = if (t == 0) list.firstOrNull { (states[it.meta.id]?.openedAt ?: 0L) > 0L } else null
                        BookGrid(list.filter { it !== last }, last)
                    }
                }
            }
        }
        BottomBar(0)
    }
}

@Composable
private fun BookGrid(list: List<LoadedBook>, last: LoadedBook?) {
    LazyVerticalGrid(
        GridCells.Fixed(3), Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(16.dp, 16.dp, 16.dp, 32.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        if (last != null) item(span = { GridItemSpan(maxLineSpan) }) { LastBookCard(last) }
        items(list, key = { it.meta.id }) { b -> BookItem(b) }
    }
}

@Composable
private fun BookItem(b: LoadedBook) {
    val pal = LocalPal.current
    val state = Repo.states.collectAsState().value[b.meta.id]
    // تقدّم الكتاب: صفحة القارئ من إجمالي الصفحات، وبلا شريط للكتاب اللي ما اتفتحش.
    val progress = if ((state?.openedAt ?: 0L) > 0L && b.pageCount > 0) {
        ((state?.lastPage ?: 1).toFloat() / b.pageCount.toFloat()).coerceIn(0f, 1f)
    } else 0f
    Column(Modifier.clickable { Nav.push(Dest.Details(b.meta.id)) }) {
        BookCover(b, Modifier.fillMaxWidth().shared("cover-" + b.meta.id))
        if (progress > 0f) {
            Spacer(Modifier.height(5.dp))
            Box(
                Modifier.fillMaxWidth(0.92f).height(3.dp).clip(RoundedCornerShape(50)).background(pal.hair)
            ) {
                Box(
                    Modifier.fillMaxWidth(progress).fillMaxHeight().align(Alignment.CenterEnd)
                        .clip(RoundedCornerShape(50)).background(pal.clay)
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            b.meta.title, style = Ty.label, color = pal.ink, maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.shared("title-" + b.meta.id)
        )
    }
}

/** كارت آخر كتاب: الغلاف يبرز عن حدّ الكارت، شريط تقدّم رفيع بلا أرقام. */
@Composable
private fun LastBookCard(b: LoadedBook) {
    val pal = LocalPal.current
    Box(Modifier.fillMaxWidth().padding(top = 28.dp, bottom = 8.dp)) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 128.dp)
                .shadow(10.dp, CardShape, ambientColor = pal.ink.copy(alpha = 0.10f), spotColor = pal.ink.copy(alpha = 0.10f))
                .clip(CardShape).background(pal.card).clickable { Nav.push(Dest.Details(b.meta.id)) }.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Spacer(Modifier.width(112.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(b.meta.title, style = Ty.heading, color = pal.ink, maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (b.meta.author.isNotBlank()) Text(b.meta.author, style = Ty.label, color = pal.ink2, maxLines = 1)
                LinearProgressIndicator(
                    progress = { Repo.progress(b) },
                    modifier = Modifier.fillMaxWidth().height(3.dp).clip(PillShape), color = pal.clay, trackColor = pal.sunken
                )
                Spacer(Modifier.height(2.dp))
                PrimaryButton(stringResource(R.string.cont), Modifier.height(40.dp)) {
                    Nav.push(Dest.Reader(b.meta.id, null, autoplay = b.meta.hasAudio))
                }
            }
        }
        BookCover(
            b, Modifier.align(Alignment.TopStart).padding(start = 16.dp).offset(y = (-20).dp).width(96.dp)
                .shadow(6.dp, CoverShape).shared("cover-" + b.meta.id)
        )
    }
}

@Composable
private fun UpdateBanner(u: UpdateInfo) {
    val pal = LocalPal.current
    val ctx = LocalContext.current
    val progress by Updater.downloading.collectAsState()
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp).clip(CardShape).background(pal.clayLight).padding(14.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(Modifier.size(40.dp).clip(CircleShape).background(pal.clay), contentAlignment = Alignment.Center) {
            Icon(Icons.AutoMirrored.Rounded.MenuBook, null, Modifier.size(20.dp), tint = pal.onClay)
        }
        Column(Modifier.weight(1f)) {
            Text(stringResource(R.string.update_new) + " · " + stringResource(R.string.version_fmt, u.name), style = Ty.label, color = pal.ink)
            if (u.features.isNotBlank()) Text(u.features, style = Ty.caption, color = pal.ink2, maxLines = 2, overflow = TextOverflow.Ellipsis)
            progress?.let {
                Spacer(Modifier.height(6.dp))
                LinearProgressIndicator(progress = { it }, modifier = Modifier.fillMaxWidth().height(3.dp).clip(PillShape), color = pal.clay, trackColor = pal.paper)
            }
        }
        PrimaryButton(stringResource(R.string.update_btn), Modifier.height(40.dp)) { Updater.install(ctx) }
    }
}

/** active: 0 مكتبتي · 2 اقتباساتي. الزرار الأوسط (إضافة كتب) يفتح شاشة الإضافة. */
@Composable
fun BottomBar(active: Int) {
    val pal = LocalPal.current
    // نافيبار بفيل زجاجي: نفس ألوان الشريط، بس شفاف شوية فاللي تحته يبان، وبخط hair من فوق.
    Box(
        Modifier.fillMaxWidth()
            .background(
                androidx.compose.ui.graphics.Brush.verticalGradient(
                    listOf(pal.card.copy(alpha = 0.82f), pal.card.copy(alpha = 0.94f))
                )
            )
            .drawBehind {
                drawLine(pal.hair, Offset(0f, 0f), Offset(size.width, 0f), 1.dp.toPx())
            }
            .navigationBarsPadding().height(64.dp)
    ) {
        Row(Modifier.fillMaxSize()) {
            BarItem(Icons.AutoMirrored.Rounded.MenuBook, stringResource(R.string.my_library), active == 0, Modifier.weight(1f)) {
                if (active != 0) Nav.root(Dest.Library)
            }
            Spacer(Modifier.weight(1f))
            BarItem(Icons.Rounded.FormatQuote, stringResource(R.string.my_quotes), active == 2, Modifier.weight(1f)) {
                if (active != 2) Nav.root(Dest.Quotes)
            }
        }
        Column(
            Modifier.align(Alignment.TopCenter).offset(y = (-18).dp), horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                Modifier.size(56.dp).shadow(8.dp, CircleShape).clip(CircleShape).background(pal.coral)
                    .clickable { Nav.push(Dest.Add) },
                contentAlignment = Alignment.Center
            ) { Icon(Icons.Rounded.Add, stringResource(R.string.add_books), Modifier.size(28.dp), tint = pal.onClay) }
        }
        Text(
            stringResource(R.string.add_books), style = Ty.caption, color = pal.ink2,
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 6.dp), maxLines = 1
        )
    }
}

@Composable
private fun BarItem(icon: ImageVector, label: String, on: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val pal = LocalPal.current
    // التاب النشط: حباية طين خفيفة ورا الأيقونة، والأيقونة بتكبر شوية بنطة زنبركية.
    val bg by animateColorAsState(
        if (on) pal.clay.copy(alpha = 0.14f) else Color.Transparent,
        tween(220), label = "barBg"
    )
    val scale by animateFloatAsState(
        if (on) 1.08f else 1f,
        spring(dampingRatio = 0.55f, stiffness = 520f), label = "barScale"
    )
    Column(
        modifier.fillMaxSize().clickable(onClick = onClick), horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            Modifier.size(width = 46.dp, height = 28.dp).clip(RoundedCornerShape(50)).background(bg),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, null, Modifier.size(24.dp).scale(scale), tint = if (on) pal.clay else pal.hint)
        }
        Spacer(Modifier.height(2.dp))
        Text(
            label, style = Ty.caption, color = if (on) pal.clay else pal.hint, maxLines = 1,
            modifier = Modifier.alpha(if (on) 1f else 0.85f)
        )
    }
}
