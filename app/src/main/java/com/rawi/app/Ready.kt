package com.rawi.app

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

@Composable
fun TopBar(title: String, onBack: () -> Unit, actions: @Composable () -> Unit = {}) {
    val pal = LocalPal.current
    Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        IconBtn(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.back), onClick = onBack)
        Text(title, style = Ty.title, color = pal.ink, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f).padding(horizontal = 8.dp))
        actions()
    }
}

@Composable
fun ReadyScreen() {
    val pal = LocalPal.current
    val items by Catalog.items.collectAsState()
    val failed by Catalog.failed.collectAsState()
    val offline by Catalog.offline.collectAsState()
    val loading by Catalog.loading.collectAsState()
    val books by Repo.books.collectAsState()
    val scope = rememberCoroutineScope()
    var query by rememberSaveable { mutableStateOf("") }
    var cat by rememberSaveable { mutableStateOf("") }

    LaunchedEffect(Unit) { if (Catalog.items.value == null) Catalog.load() }

    Column(Modifier.fillMaxSize().background(pal.paper).statusBarsPadding()) {
        TopBar(stringResource(R.string.ready_title2), onBack = { Nav.pop() })
        PillField(
            query, { query = it }, stringResource(R.string.search_hint), Modifier.padding(horizontal = 16.dp),
            leading = { Icon(Icons.Rounded.Search, null, Modifier.size(18.dp), tint = pal.hint) }
        )
        Spacer(Modifier.height(12.dp))
        val list = items
        when {
            loading && list == null -> LinearProgressIndicator(Modifier.fillMaxWidth().padding(24.dp), color = pal.clay, trackColor = pal.sunken)
            offline && list.isNullOrEmpty() -> Column(
                Modifier.fillMaxSize().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center
            ) {
                Text(stringResource(R.string.offline_title), style = Ty.body, color = pal.ink)
                Spacer(Modifier.height(6.dp))
                Text(stringResource(R.string.offline_sub), style = Ty.caption, color = pal.ink2)
                Spacer(Modifier.height(16.dp))
                SoftButton(stringResource(R.string.retry)) { scope.launch { Catalog.load() } }
            }
            failed && list == null -> Column(
                Modifier.fillMaxSize().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center
            ) {
                Text(stringResource(R.string.catalog_fail), style = Ty.body, color = pal.ink2)
                Spacer(Modifier.height(16.dp))
                SoftButton(stringResource(R.string.retry)) { scope.launch { Catalog.load() } }
            }
            list != null && list.isEmpty() -> Column(
                Modifier.fillMaxSize().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center
            ) {
                Text(stringResource(R.string.catalog_empty), style = Ty.body, color = pal.ink2)
                Spacer(Modifier.height(16.dp))
                SoftButton(stringResource(R.string.retry)) { scope.launch { Catalog.load() } }
            }
            list != null -> {
                val cats = list.map { it.category }.filter { it.isNotBlank() }.distinct()
                if (cats.isNotEmpty()) {
                    LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        item { Pill(stringResource(R.string.all_cat), cat.isEmpty()) { cat = "" } }
                        items(cats) { c -> Pill(c, cat == c) { cat = c } }
                    }
                    Spacer(Modifier.height(12.dp))
                }
                val q = query.trim()
                val shown = list.filter {
                    (cat.isEmpty() || it.category == cat) && (q.isEmpty() || it.title.contains(q, true) || it.author.contains(q, true))
                }
                if (shown.isEmpty()) EmptyState(stringResource(R.string.no_results), "", null)
                else LazyColumn(contentPadding = PaddingValues(16.dp, 0.dp, 16.dp, 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(shown, key = { it.id }) { r ->
                        val inLib = books.any { it.meta.id == r.id || it.meta.title == r.title }
                        Row(
                            Modifier.fillMaxWidth().clip(CardShape).background(pal.card)
                                .clickable { Nav.push(Dest.Details(r.id, true)) }.padding(12.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically
                        ) {
                            RemoteCover(r.cover, r.title, Modifier.width(56.dp))
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(r.title, style = Ty.body.copy(fontFamily = Amiri), color = pal.ink, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                if (r.author.isNotBlank()) Text(r.author, style = Ty.caption, color = pal.ink2, maxLines = 1)
                                if (r.verified) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Icon(Icons.Rounded.Verified, null, Modifier.size(14.dp), tint = pal.clay)
                                    Text(stringResource(R.string.badge_ok), style = Ty.caption, color = pal.clay)
                                }
                            }
                            if (inLib) Text(stringResource(R.string.in_library), style = Ty.caption, color = pal.hint)
                            else IconBtn(Icons.Rounded.Download, stringResource(R.string.download), tint = pal.clay) {
                                ImportController.startDownload(r); Nav.push(Dest.Add)
                            }
                        }
                    }
                }
            }
        }
    }
}
