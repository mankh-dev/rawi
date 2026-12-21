package com.rawi.app

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.core.content.FileProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

object Http {
    fun open(url: String): HttpURLConnection {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 15000; c.readTimeout = 30000; c.instanceFollowRedirects = true
        c.setRequestProperty("User-Agent", "Rawi/" + BuildConfig.VERSION_NAME)
        return c
    }

    fun getBytes(url: String): ByteArray {
        val c = open(url)
        try {
            if (c.responseCode !in 200..299) throw IOException("HTTP " + c.responseCode)
            return c.inputStream.use { it.readBytes() }
        } finally { c.disconnect() }
    }

    fun resolve(base: String, rel: String): String = runCatching { URL(URL(base), rel).toString() }.getOrDefault(rel)
}

/* ───────── كتالوج «كتب جاهزة» — مصدره ملف JSON ثابت مستضاف ───────── */
data class CatItem(
    val id: String, val title: String, val author: String, val category: String,
    val cover: String?, val url: String, val verified: Boolean
)

object Catalog {
    val items = MutableStateFlow<List<CatItem>?>(null)
    val failed = MutableStateFlow(false)
    /** مفيش اتصال بالإنترنت دلوقتي — بيتفرّق عن «الكتالوج فشل» في الرسالة. */
    val offline = MutableStateFlow(false)
    val loading = MutableStateFlow(false)

    suspend fun load() {
        if (loading.value) return
        loading.value = true; failed.value = false
        offline.value = !connected()
        try {
            val base = BuildConfig.CATALOG_URL
            val remote = if (base.isBlank()) emptyList() else {
                runCatching { parse(base, Http.getBytes(base).toString(Charsets.UTF_8)) }.getOrDefault(emptyList())
            }
            // الكتالوج المحلي جوّه التطبيق: بيمنع الشاشة الفاضية لو الريموت وقع أو رجّع صفحة مش JSON.
            val list = remote.ifEmpty { bundled() }
            items.value = list
            failed.value = list.isEmpty()
        } catch (e: Exception) {
            val list = bundled()
            items.value = list
            failed.value = list.isEmpty()
        } finally { loading.value = false }
    }

    /** هل فيه شبكة فعلاً؟ بنسأل النظام مش بنفترض. */
    private fun connected(): Boolean = runCatching {
        val cm = Repo.ctx.getSystemService(Context.CONNECTIVITY_SERVICE) as android.net.ConnectivityManager
        val net = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(net) ?: return false
        caps.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }.getOrDefault(false)

    /** books.json اللي جوه assets: نفس السكيما بالظبط، وبيتقرا لما الريموت يفشل. */
    private fun bundled(): List<CatItem> = runCatching {
        val text = Repo.ctx.assets.open("books.json").bufferedReader().use { it.readText() }
        parse("file:///android_asset/", text)
    }.getOrDefault(emptyList())

    private fun JSONObject.s(vararg keys: String): String {
        for (k in keys) { val v = optString(k, ""); if (v.isNotBlank() && v != "null") return v }
        return ""
    }

    private fun parse(base: String, text: String): List<CatItem> {
        val t = text.trim()
        val arr = if (t.startsWith("[")) JSONArray(t) else {
            val o = JSONObject(t)
            o.optJSONArray("books") ?: o.optJSONArray("items") ?: o.optJSONArray("data") ?: JSONArray()
        }
        val out = ArrayList<CatItem>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val url = o.s("url", "download", "file", "rawi", "link")
            val title = o.s("title", "name")
            if (url.isBlank() || title.isBlank()) continue
            val verified = listOf("verified", "approved", "certified", "official").any { o.optBoolean(it, false) } ||
                o.s("badge") == "معتمد"
            out += CatItem(
                o.s("id", "slug").ifBlank { url.hashCode().toString() }, title, o.s("author", "writer"),
                o.s("category", "cat", "tag", "genre"),
                o.s("cover", "image", "thumbnail").takeIf { it.isNotBlank() }?.let { Http.resolve(base, it) },
                Http.resolve(base, url), verified
            )
        }
        return out
    }
}

/* ───────── التحديث (version.json) ───────── */
data class UpdateInfo(val code: Int, val name: String, val features: String, val apkUrl: String)

object Updater {
    val enabled: Boolean get() = BuildConfig.UPDATE_URL.isNotBlank()
    val info = MutableStateFlow<UpdateInfo?>(null)
    /** 0 لم يُفحص · 1 على آخر إصدار · 2 فشل الاتصال */
    val lastResult = MutableStateFlow(0)
    val downloading = MutableStateFlow<Float?>(null)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    fun check() {
        if (!enabled) return
        scope.launch {
            try {
                val o = JSONObject(Http.getBytes(BuildConfig.UPDATE_URL).toString(Charsets.UTF_8))
                val code = o.optInt("versionCode", o.optInt("version_code", 0))
                val apk = o.optString("apk_url", o.optString("apkUrl", ""))
                if (code > BuildConfig.VERSION_CODE && apk.isNotBlank()) {
                    info.value = UpdateInfo(
                        code, o.optString("versionName", o.optString("version_name", code.toString())),
                        o.optString("features", ""), Http.resolve(BuildConfig.UPDATE_URL, apk)
                    )
                    lastResult.value = 0
                } else { info.value = null; lastResult.value = 1 }
            } catch (e: Exception) { lastResult.value = 2 }
        }
    }

    /** ينزّل الـ APK ثم يفتح مثبّت النظام (بموافقة المستخدم). */
    fun install(ctx: Context) {
        val u = info.value ?: return
        val pm = ctx.packageManager
        if (!pm.canRequestPackageInstalls()) {
            ctx.startActivity(
                Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + ctx.packageName))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
            return
        }
        if (downloading.value != null) return
        scope.launch {
            try {
                downloading.value = 0f
                val dir = File(ctx.cacheDir, "updates").also { it.mkdirs() }
                val f = File(dir, "rawi.apk")
                val c = Http.open(u.apkUrl)
                val total = c.contentLengthLong
                c.inputStream.use { i ->
                    f.outputStream().use { o ->
                        val buf = ByteArray(64 * 1024); var done = 0L
                        while (true) {
                            val n = i.read(buf); if (n < 0) break
                            o.write(buf, 0, n); done += n
                            if (total > 0) downloading.value = (done.toFloat() / total).coerceIn(0f, 1f)
                        }
                    }
                }
                val uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".files", f)
                ctx.startActivity(
                    Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/vnd.android.package-archive")
                        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            } catch (e: Exception) { lastResult.value = 2 }
            finally { downloading.value = null }
        }
    }
}
