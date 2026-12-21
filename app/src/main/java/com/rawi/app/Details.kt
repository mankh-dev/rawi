package com.rawi.app

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rawi.core.BookStore
import com.rawi.core.LoadedBook
import com.rawi.core.PageText
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Favorite

@Composable
fun durationText(ms: Long): String {
    val h = ms / 3_600_000; val m = (ms % 3_600_000) / 60_000
    val hu = stringResource(R.string.h_unit); val mu = stringResource(R.string.m_unit)
    return buildString {
        if (h > 0) append(h).append(' ').append(hu)
        if (m > 0 || h == 0L) { if (isNotEmpty()) append(' '); append(maxOf(m, if (h == 0L) 1L else 0L)).append(' ').append(mu) }
    }
}

@Composable
fun DetailsScreen(d: Dest.Details) {
    if (d.catalog) { CatalogDetails(d); return }
    val pal = LocalPal.current
    val books by Repo.books.collectAsState()
    val states by Repo.states.collectAsState()
    val quotes by Repo.quotes.collectAsState()
    val book = books.firstOrNull { it.meta.id == d.id }
    if (book == null) {
        LaunchedEffect(Unit) { if (Nav.stack.lastOrNull() == d) Nav.pop() }
        return
    }
    val id = book.meta.id
    val st = states[id] ?: BookState()
    var confirm by remember { mutableStateOf(false) }
    val pages by produceState<List<Pair<PageText, Int>>?>(null, book) { value = withContext(Dispatchers.IO) { BookStore.loadPages(book) } }
    val starts = pages?.let { BookStore.chapterStartPages(book, it) }
    val bookQuotes = quotes.filter { it.bookId == id }.sortedBy { it.ts }

    Column(Modifier.fillMaxSize().background(pal.paper)) {
        Column(Modifier.weight(1f).statusBarsPadding().verticalScroll(rememberScrollState())) {
            TopBar("", onBack = { Nav.pop() }, actions = {
                // المفضلة: قلب في الشريط العلوي، والحالة محفوظة مع الكتاب.
                IconBtn(
                    if (st.favorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                    stringResource(R.string.favorite),
                    tint = if (st.favorite) pal.coral else pal.ink2,
                    active = st.favorite,
                ) { Repo.toggleFavorite(id) }
            })
            Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                BookCover(book, Modifier.width(180.dp).shared("cover-$id"), w = 700)
                Spacer(Modifier.height(10.dp))
                // المدة وعدد الصفحات — مقيسة من الملف
                val info = buildList {
                    if (book.meta.hasAudio && book.totalMs > 0) add(durationText(book.totalMs))
                    val pc = book.meta.totalPages ?: book.pageCount.takeIf { it > 0 }
                    if (pc != null) add(stringResource(R.string.pages_n, pc.toString()))
                }
                if (info.isNotEmpty()) Text(info.joinToString("  ·  "), style = Ty.label, color = pal.ink2)
                Spacer(Modifier.height(16.dp))
                Text(book.meta.title, style = Ty.display, color = pal.ink, textAlign = TextAlign.Center, modifier = Modifier.shared("title-$id"))
                if (book.meta.author.isNotBlank()) {
                    Spacer(Modifier.height(4.dp))
                    Text(book.meta.author, style = Ty.body, color = pal.ink2, textAlign = TextAlign.Center)
                }
            }

            if (book.meta.chapters.isNotEmpty()) {
                Spacer(Modifier.height(20.dp))
                Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.d_chapters_h), style = Ty.label, color = pal.ink2, modifier = Modifier.padding(horizontal = 8.dp))
                    book.meta.chapters.forEachIndexed { i, c ->
                        val sp = starts?.getOrNull(i)
                        Row(
                            Modifier.fillMaxWidth().clip(CardShape).background(pal.card).padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(c.title, style = Ty.body, color = pal.ink, modifier = Modifier.weight(1f))
                            if (sp != null) Pill(stringResource(R.string.start), false) {
                                Nav.push(Dest.Reader(id, sp, autoplay = book.meta.hasAudio))
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(24.dp))
            Column(Modifier.padding(horizontal = 24.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (st.rating > 0) {
                    Row(Modifier.clickable { Ui.overlay = Overlay.Rating(id) }, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        for (i in 1..5) Icon(if (i <= st.rating) Icons.Rounded.Star else Icons.Rounded.StarBorder, null, Modifier.size(24.dp), tint = if (i <= st.rating) pal.clay else pal.hint)
                    }
                    if (st.review.isNotBlank()) Text(st.review, style = Ty.body, color = pal.ink2)
                } else {
                    Text(stringResource(R.string.no_rating), style = Ty.label, color = pal.hint)
                    SoftButton(stringResource(R.string.finished_btn)) { Ui.overlay = Overlay.Rating(id) }
                }
            }

            Spacer(Modifier.height(24.dp))
            Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.quotes_h), style = Ty.label, color = pal.ink2, modifier = Modifier.padding(horizontal = 8.dp))
                if (bookQuotes.isEmpty()) Text(stringResource(R.string.no_quotes), style = Ty.body, color = pal.hint, modifier = Modifier.padding(horizontal = 8.dp))
                bookQuotes.forEach { q ->
                    Row(Modifier.fillMaxWidth().clip(CardShape).background(pal.card).padding(12.dp), verticalAlignment = Alignment.Top) {
                        Text("\u201C", style = Ty.display.copy(fontSize = 44.sp), color = pal.clay.copy(alpha = 0.5f))
                        Column(Modifier.weight(1f).padding(horizontal = 8.dp)) {
                            Text(q.text, style = Ty.body.copy(fontFamily = Amiri, fontSize = 17.sp, lineHeight = 28.sp), color = pal.ink)
                            Text(stringResource(R.string.page_n, q.page.toString()), style = Ty.caption, color = pal.hint)
                        }
                        IconBtn(Icons.Rounded.Delete, stringResource(R.string.delete), tint = pal.hint) { Repo.deleteQuotes(setOf(q.id)) }
                    }
                }
            }

            Spacer(Modifier.height(24.dp))
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                TextButton(onClick = { confirm = true }) { Text(stringResource(R.string.delete_book), style = Ty.label, color = pal.coral) }
            }
            Spacer(Modifier.height(24.dp))
        }
        Box(Modifier.fillMaxWidth().background(pal.paper).navigationBarsPadding().padding(16.dp)) {
            PrimaryButton(
                stringResource(if (book.meta.hasAudio) R.string.listen else R.string.read), Modifier.fillMaxWidth()
            ) { Nav.push(Dest.Reader(id, null, autoplay = book.meta.hasAudio)) }
        }
    }

    if (confirm) AlertDialog(
        onDismissRequest = { confirm = false }, containerColor = pal.card,
        title = { Text(stringResource(R.string.del_title), style = Ty.heading, color = pal.ink) },
        text = { Text(stringResource(R.string.del_body), style = Ty.body, color = pal.ink2) },
        confirmButton = {
            TextButton(onClick = { confirm = false; Nav.pop(); Repo.deleteBook(id) }) { Text(stringResource(R.string.delete), color = pal.coral) }
        },
        dismissButton = { TextButton(onClick = { confirm = false }) { Text(stringResource(R.string.cancel), color = pal.ink2) } }
    )
}

@Composable
private fun CatalogDetails(d: Dest.Details) {
    val pal = LocalPal.current
    val items by Catalog.items.collectAsState()
    val books by Repo.books.collectAsState()
    val item = items?.firstOrNull { x -> x.id == d.id }
    if (item == null) {
        LaunchedEffect(Unit) { if (Nav.stack.lastOrNull() == d) Nav.pop() }
        return
    }
    val inLib = books.any { b -> b.meta.id == item.id || b.meta.title == item.title }
    Column(Modifier.fillMaxSize().background(pal.paper).statusBarsPadding()) {
        TopBar("", onBack = { Nav.pop() })
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            RemoteCover(item.cover, item.title, Modifier.width(180.dp))
            Spacer(Modifier.height(16.dp))
            Text(item.title, style = Ty.display, color = pal.ink, textAlign = TextAlign.Center)
            if (item.author.isNotBlank()) Text(item.author, style = Ty.body, color = pal.ink2, textAlign = TextAlign.Center)
            if (item.verified) {
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Icon(Icons.Rounded.Verified, null, Modifier.size(16.dp), tint = pal.clay)
                    Text(stringResource(R.string.badge_ok), style = Ty.label, color = pal.clay)
                }
            }
        }
        Box(Modifier.fillMaxWidth().navigationBarsPadding().padding(16.dp)) {
            if (inLib) Text(stringResource(R.string.in_library), style = Ty.body, color = pal.hint, modifier = Modifier.align(Alignment.Center))
            else PrimaryButton(stringResource(R.string.download), Modifier.fillMaxWidth()) {
                ImportController.startDownload(item); Nav.push(Dest.Add)
            }
        }
    }
}
