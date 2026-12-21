package com.rawi.app

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.KeyEvent
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat

class MainActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // العربية أولًا: لو المستخدم لم يختر لغة بعد، نثبّت العربية
        if (AppCompatDelegate.getApplicationLocales().isEmpty) {
            AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags("ar"))
        }
        enableEdgeToEdge()
        if (Nav.stack.isEmpty()) Nav.stack.add(if (Repo.profile.value == null) Dest.Welcome else Dest.Library)
        handleIntent(intent)
        setContent { RawiTheme { RawiRoot() } }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    override fun onResume() {
        super.onResume()
        Updater.check()
    }

    private fun handleIntent(i: Intent?) {
        val uri: Uri? = when (i?.action) {
            Intent.ACTION_VIEW -> i.data
            Intent.ACTION_SEND ->
                if (Build.VERSION.SDK_INT >= 33) i.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
                else @Suppress("DEPRECATION") i.getParcelableExtra(Intent.EXTRA_STREAM)
            else -> null
        }
        if (uri == null) return
        i?.action = null // لا نعيد المعالجة عند تدوير الشاشة
        ImportController.start(uri)
        if (Repo.profile.value == null) Nav.pendingAdd = true
        else if (Nav.stack.lastOrNull() != Dest.Add) Nav.push(Dest.Add)
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        if (keyCode == KeyEvent.KEYCODE_VOLUME_UP || keyCode == KeyEvent.KEYCODE_VOLUME_DOWN) {
            if (Ui.volumeHandler?.invoke(keyCode) == true) return true
        }
        return super.onKeyDown(keyCode, event)
    }
}
