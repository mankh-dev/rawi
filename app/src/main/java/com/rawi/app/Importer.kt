package com.rawi.app

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.pdf.PdfRenderer
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import com.rawi.core.Err
import com.rawi.core.ImportResult
import com.rawi.core.RawiImporter
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.text.PDFTextStripper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import java.io.ByteArrayOutputStream
import java.io.File
import java.security.MessageDigest

sealed interface ImportUi {
    data object Idle : ImportUi
    data class Working(val name: String, val progress: Float) : ImportUi
    data class Done(val book: com.rawi.core.LoadedBook) : ImportUi
    data class Failed(val errs: List<Err>, val download: Boolean = false) : ImportUi
    data object Scanned : ImportUi
    data object WrongType : ImportUi
    data class Oversize(val uri: Uri, val name: String) : ImportUi
}

/** مسار استيراد واحد: منتقي الملفات، فتح من برّه، المشاركة، وتنزيل «كتب جاهزة» كلهم يعدّون من هنا. */
object ImportController {
    private const val BIG = 300L * 1024 * 1024
    val ui = MutableStateFlow<ImportUi>(ImportUi.Idle)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    fun reset() { ui.value = ImportUi.Idle }
    fun start(uri: Uri, confirmedBig: Boolean = false) { scope.launch { runUri(uri, confirmedBig) } }
    fun startDownload(item: CatItem) { scope.launch { runDownload(item) } }

    private val ctx get() = Repo.ctx

    private fun probe(f: File): Long? = runCatching {
        val r = MediaMetadataRetriever()
        try {
            r.setDataSource(f.path)
            r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()
        } finally { r.release() }
    }.getOrNull()

    private fun nameAndSize(uri: Uri): Pair<String, Long> {
        var name = uri.lastPathSegment?.substringAfterLast('/') ?: "book"
        var size = -1L
        runCatching {
            ctx.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { c ->
                if (c.moveToFirst()) {
                    val ni = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val si = c.getColumnIndex(OpenableColumns.SIZE)
                    if (ni >= 0) c.getString(ni)?.let { name = it }
                    if (si >= 0 && !c.isNull(si)) size = c.getLong(si)
                }
            }
        }
        if (size < 0 && uri.scheme == "file") size = File(uri.path ?: "").length()
        return name to size
    }

    private fun runUri(uri: Uri, confirmedBig: Boolean) {
        val (name, size) = nameAndSize(uri)
        val ext = name.substringAfterLast('.', "").lowercase()
        val mime = ctx.contentResolver.getType(uri)?.lowercase()
        val isPdf = ext == "pdf" || (ext.isEmpty() && mime == "application/pdf")
        val isRawi = ext == "rawi"
        if (!isPdf && !isRawi) { ui.value = ImportUi.WrongType; return }
        if (size > BIG && !confirmedBig) { ui.value = ImportUi.Oversize(uri, name); return }
        val title = name.substringBeforeLast('.')
        ui.value = ImportUi.Working(title, 0f)
        try {
            if (isPdf) importPdf(uri, name, title, size) else importRawi(uri, title, size)
        } catch (e: Exception) {
            ui.value = ImportUi.Failed(listOf(Err.IO))
        }
    }

    private fun importRawi(uri: Uri, title: String, size: Long) {
        val input = ctx.contentResolver.openInputStream(uri) ?: run { ui.value = ImportUi.Failed(listOf(Err.IO)); return }
        val r = input.use { RawiImporter.importZip(it, size, Repo.booksDir, ::probe) { p -> ui.value = ImportUi.Working(title, p) } }
        finish(r, false)
    }

    private fun runDownload(item: CatItem) {
        ui.value = ImportUi.Working(item.title, 0f)
        try {
            val c = Http.open(item.url)
            try {
                if (c.responseCode !in 200..299) { ui.value = ImportUi.Failed(listOf(Err.IO), true); return }
                val r = c.inputStream.use {
                    RawiImporter.importZip(it, c.contentLengthLong, Repo.booksDir, ::probe) { p -> ui.value = ImportUi.Working(item.title, p) }
                }
                finish(r, true)
            } finally { c.disconnect() }
        } catch (e: Exception) { ui.value = ImportUi.Failed(listOf(Err.IO), true) }
    }

    private fun finish(r: ImportResult, download: Boolean) {
        when (r) {
            is ImportResult.Ok -> { Repo.onImported(r.book); ui.value = ImportUi.Done(r.book) }
            is ImportResult.Fail -> ui.value = ImportUi.Failed(r.issues.map { it.err }.distinct(), download)
        }
    }

    /* ───────── PDF نصي: استخراج طبقة النص صفحة صفحة، ورفض الممسوح ───────── */
    private fun importPdf(uri: Uri, name: String, title: String, size: Long) {
        PDFBoxResourceLoader.init(ctx)
        val tmp = File(ctx.cacheDir, "import.pdf")
        try {
            val input = ctx.contentResolver.openInputStream(uri) ?: run { ui.value = ImportUi.Failed(listOf(Err.IO)); return }
            input.use { i ->
                tmp.outputStream().use { o ->
                    val buf = ByteArray(64 * 1024); var done = 0L
                    while (true) {
                        val n = i.read(buf); if (n < 0) break
                        o.write(buf, 0, n); done += n
                        if (size > 0) ui.value = ImportUi.Working(title, 0.3f * done / size)
                    }
                }
            }
            val texts = ArrayList<String>()
            PDDocument.load(tmp).use { doc ->
                val n = doc.numberOfPages
                val st = PDFTextStripper()
                for (p in 1..n) {
                    st.startPage = p; st.endPage = p
                    texts += st.getText(doc).trim()
                    ui.value = ImportUi.Working(title, 0.3f + 0.6f * p / n)
                }
            }
            val n = texts.size
            if (n == 0 || texts.count { it.length >= 20 } * 10 < n) { ui.value = ImportUi.Scanned; return }
            val id = "pdf-" + MessageDigest.getInstance("SHA-256").digest("$name|$size".toByteArray())
                .joinToString("") { "%02x".format(it) }.take(12)
            val book = RawiImporter.writeTextBook(Repo.booksDir, id, title, (1..n).toList(), texts, pdfCover(tmp))
            if (book == null) { ui.value = ImportUi.Failed(listOf(Err.IO)); return }
            Repo.onImported(book)
            ui.value = ImportUi.Done(book)
        } finally { tmp.delete() }
    }

    private fun pdfCover(f: File): ByteArray? = runCatching {
        ParcelFileDescriptor.open(f, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
            PdfRenderer(pfd).use { r ->
                r.openPage(0).use { page ->
                    val w = 1000; val h = 1500
                    val sc = minOf(w.toFloat() / page.width, h.toFloat() / page.height)
                    val pw = (page.width * sc).toInt(); val ph = (page.height * sc).toInt()
                    val pb = Bitmap.createBitmap(pw, ph, Bitmap.Config.ARGB_8888)
                    pb.eraseColor(0xFFFFFFFF.toInt())
                    page.render(pb, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                    val c = Canvas(out)
                    c.drawColor(0xFFF3E7D8.toInt())
                    c.drawBitmap(pb, (w - pw) / 2f, (h - ph) / 2f, null)
                    ByteArrayOutputStream().also { out.compress(Bitmap.CompressFormat.JPEG, 85, it) }.toByteArray()
                }
            }
        }
    }.getOrNull()
}
