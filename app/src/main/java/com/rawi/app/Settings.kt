package com.rawi.app

import android.content.Intent
import android.net.Uri
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.os.LocaleListCompat
import com.rawi.core.NameRules

@Composable
private fun Section(title: String, content: @Composable () -> Unit) {
    val pal = LocalPal.current
    Column(
        Modifier.fillMaxWidth().clip(CardShape).background(pal.card).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(title, style = Ty.label, color = pal.ink2)
        content()
    }
}

@Composable
fun SettingsScreen() {
    val pal = LocalPal.current
    val ctx = LocalContext.current
    val s by Repo.settings.collectAsState()
    val profile by Repo.profile.collectAsState()
    val upd by Updater.info.collectAsState()
    val res by Updater.lastResult.collectAsState()
    val cur = AppCompatDelegate.getApplicationLocales().let { if (it.isEmpty) "ar" else it[0]?.language ?: "ar" }

    Column(Modifier.fillMaxSize().background(pal.paper).statusBarsPadding()) {
        TopBar(stringResource(R.string.s_title), onBack = { Nav.pop() })
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                Modifier.fillMaxWidth().clip(CardShape).background(pal.card).clickable { Nav.push(Dest.Profile) }.padding(16.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Avatar(profile, 44.dp, Modifier.shared("avatar"))
                Column(Modifier.weight(1f)) {
                    Text(profile?.name ?: "", style = Ty.body, color = pal.ink, modifier = Modifier.shared("name"))
                    Text(stringResource(R.string.edit_profile), style = Ty.caption, color = pal.ink2)
                }
            }
            Section(stringResource(R.string.appearance)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Pill(stringResource(R.string.theme_light), s.appearance == 0) { Repo.setAppearance(0) }
                    Pill(stringResource(R.string.theme_paper), s.appearance == 1) { Repo.setAppearance(1) }
                    Pill(stringResource(R.string.theme_dark), s.appearance == 2) { Repo.setAppearance(2) }
                }
            }
            Section(stringResource(R.string.language)) {
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("ar" to "العربية", "en" to "English", "es" to "Español", "fr" to "Français", "zh" to "中文").forEach { (tag, name) ->
                        Pill(name, cur == tag) { AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(tag)) }
                    }
                }
            }
            Section(stringResource(R.string.vol_jump)) {
                SwitchRow(stringResource(R.string.vol_jump_sub), s.volumeJump) { Repo.setVolumeJump(it) }
            }
            if (Updater.enabled) Section(stringResource(R.string.check_update)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        when {
                            upd != null -> stringResource(R.string.version_fmt, upd!!.name)
                            res == 1 -> stringResource(R.string.up_to_date)
                            res == 2 -> stringResource(R.string.update_fail)
                            else -> ""
                        }, style = Ty.body, color = pal.ink, modifier = Modifier.weight(1f)
                    )
                    if (upd != null) PrimaryButton(stringResource(R.string.update_btn), Modifier.height(40.dp)) { Updater.install(ctx) }
                    else SoftButton(stringResource(R.string.check_update)) { Updater.check() }
                }
            }
            if (BuildConfig.SUPPORT_URL.isNotBlank()) SoftButton(stringResource(R.string.support), Modifier.fillMaxWidth()) {
                ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(BuildConfig.SUPPORT_URL)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
            if (BuildConfig.FEEDBACK_EMAIL.isNotBlank()) SoftButton(stringResource(R.string.feedback), Modifier.fillMaxWidth()) {
                ctx.startActivity(Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:" + BuildConfig.FEEDBACK_EMAIL)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
            Text(
                stringResource(R.string.version_fmt, BuildConfig.VERSION_NAME), style = Ty.caption, color = pal.hint,
                modifier = Modifier.align(Alignment.CenterHorizontally).padding(vertical = 12.dp)
            )
            Spacer(Modifier.navigationBarsPadding())
        }
    }
}

@Composable
fun ProfileScreen() {
    val pal = LocalPal.current
    val profile = Repo.profile.value
    val draft = remember { AvatarDraft(profile) }
    var name by remember { mutableStateOf(profile?.name ?: "") }
    var showErr by remember { mutableStateOf(false) }
    val err = NameRules.validate(name)

    Column(Modifier.fillMaxSize().background(pal.paper).statusBarsPadding().imePadding()) {
        TopBar(stringResource(R.string.edit_profile), onBack = { Nav.pop() })
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Spacer(Modifier.height(16.dp))
            AvatarEditor(draft, sharedKey = "avatar")
            Spacer(Modifier.height(24.dp))
            PillField(name, { name = it; showErr = false }, stringResource(R.string.name_hint), Modifier.shared("name"), height = 52, error = showErr && err != null)
            if (showErr && err != null) Text(stringResource(nameErrorRes(err)), style = Ty.label, color = pal.coral, modifier = Modifier.padding(top = 8.dp))
        }
        Column(Modifier.navigationBarsPadding().padding(16.dp)) {
            PrimaryButton(stringResource(R.string.save), Modifier.fillMaxWidth(), looksDisabled = err != null) {
                if (err != null) showErr = true
                else { Repo.setProfile(Profile(name.trim(), draft.idx, draft.resolve())); Nav.pop() }
            }
        }
    }
}
