package com.rawi.app

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.FileOpen
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun QuotesScreen() {
    val pal = LocalPal.current
    val quotes by Repo.quotes.collectAsState()
    val books by Repo.books.collectAsState()
    var searching by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    var filter by rememberSaveable { mutableStateOf("") }
    var selecting by remember { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }
    val sel = remember { mutableStateListOf<String>() }

    val list = quotes.filter { (filter.isEmpty() || it.bookId == filter) && (query.isBlank() || it.text.contains(query.trim(), true)) }
        .sortedByDescending { it.ts }
    val withQuotes = books.filter { b -> quotes.any { it.bookId == b.meta.id } }

    Column(Modifier.fillMaxSize().background(pal.paper)) {
        Column(Modifier.weight(1f).statusBarsPadding()) {
            if (selecting) {
                Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconBtn(Icons.Rounded.Close, stringResource(R.string.cancel)) { selecting = false; sel.clear() }
                    Text(stringResource(R.string.selected_n, sel.size.toString()), style = Ty.heading, color = pal.ink, modifier = Modifier.weight(1f).padding(horizontal = 8.dp))
                    IconBtn(Icons.Rounded.Delete, stringResource(R.string.delete), tint = pal.coral) {
                        Repo.deleteQuotes(sel.toSet()); sel.clear(); selecting = false
                    }
                }
            } else {
                TopBar(stringResource(R.string.q_title), onBack = { Nav.root(Dest.Library) }) {
                    IconBtn(Icons.Rounded.Search, stringResource(R.string.search)) { searching = !searching; if (!searching) query = "" }
                    if (list.isNotEmpty() || quotes.isNotEmpty()) Pill(stringResource(R.string.select), false) { selecting = true }
                }
            }
            AnimatedVisibility(searching && !selecting) {
                PillField(
                    query, { query = it }, stringResource(R.string.search), Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                    leading = { Icon(Icons.Rounded.Search, null, Modifier.size(18.dp), tint = pal.hint) }
                )
            }
            if (withQuotes.size > 1 && !selecting) {
                Box(Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
                    Pill(withQuotes.firstOrNull { it.meta.id == filter }?.meta?.title ?: stringResource(R.string.all_books), filter.isNotEmpty()) { menu = true }
                    DropdownMenu(menu, { menu = false }, containerColor = pal.card) {
                        DropdownMenuItem(text = { Text(stringResource(R.string.all_books), style = Ty.body, color = pal.ink) }, onClick = { filter = ""; menu = false })
                        withQuotes.forEach { b ->
                            DropdownMenuItem(text = { Text(b.meta.title, style = Ty.body, color = pal.ink, maxLines = 1, overflow = TextOverflow.Ellipsis) }, onClick = { filter = b.meta.id; menu = false })
                        }
                    }
                }
            }
            if (list.isEmpty()) {
                EmptyState(stringResource(R.string.no_quotes), stringResource(R.string.no_quotes_hint), null)
            } else LazyColumn(
                contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(list, key = { it.id }) { q ->
                    val b = books.firstOrNull { it.meta.id == q.bookId }
                    val on = q.id in sel
                    Column(
                        Modifier.fillMaxWidth().clip(CardShape).background(pal.card)
                            .then(if (selecting) Modifier.clickable { if (on) sel.remove(q.id) else sel.add(q.id) } else Modifier)
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(verticalAlignment = Alignment.Top) {
                            if (selecting) Box(
                                Modifier.padding(end = 12.dp, top = 6.dp).size(22.dp).clip(CircleShape)
                                    .background(if (on) pal.clay else pal.card).border(1.5.dp, if (on) pal.clay else pal.hair, CircleShape),
                                contentAlignment = Alignment.Center
                            ) { if (on) Icon(Icons.Rounded.Check, null, Modifier.size(14.dp), tint = pal.onClay) }
                            Text("\u201C", style = Ty.display.copy(fontSize = 44.sp), color = pal.clay.copy(alpha = 0.5f))
                            Text(
                                q.text, style = Ty.body.copy(fontFamily = Amiri, fontSize = 18.sp, lineHeight = 30.sp), color = pal.ink,
                                modifier = Modifier.weight(1f).padding(start = 8.dp)
                            )
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                (b?.meta?.title ?: "") + "  ·  " + stringResource(R.string.page_n, q.page.toString()),
                                style = Ty.caption, color = pal.hint, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f)
                            )
                            if (!selecting) {
                                IconBtn(Icons.Rounded.Share, stringResource(R.string.share), tint = pal.ink2, size = 36) {
                                    Ui.overlay = Overlay.ShareQuote(q.text, q.bookId, q.page, q.ms, false)
                                }
                                if (b != null) IconBtn(Icons.Rounded.FileOpen, stringResource(R.string.open_in_book), tint = pal.ink2, size = 36) {
                                    Nav.push(Dest.Reader(q.bookId, q.page, autoplay = false))
                                }
                                IconBtn(Icons.Rounded.Delete, stringResource(R.string.delete), tint = pal.ink2, size = 36) { Repo.deleteQuotes(setOf(q.id)) }
                            }
                        }
                    }
                }
            }
        }
        BottomBar(2)
    }
}
