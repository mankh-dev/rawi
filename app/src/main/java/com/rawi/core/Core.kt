package com.rawi.core

import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.io.File
import java.io.FilterInputStream
import java.io.InputStream
import java.security.MessageDigest
import java.util.zip.ZipException
import java.util.zip.ZipInputStream

/* ───────────── أخطاء الاستيراد (الواجهة تترجمها حسب اللغة) ───────────── */
enum class Err {
    BAD_ZIP, NO_BOOK_JSON, BAD_JSON, FORMAT_FIELD, BAD_ID, NO_TITLE, PAGES_NOT_ARRAY,
    NO_TEXT, MISSING_PART, BAD_SHA, TOO_BIG_EXTRACTED, IO
}

data class Issue(val err: Err, val detail: String = "")

/* ───────────── نموذج الكتاب ───────────── */
data class Part(
    val index: Int, val path: String, val title: String,
    val durationMs: Long, val bytes: Long, val sha256: String
)

data class Mark(val part: Int, val startMs: Long, val page: Int)
data class Chapter(val title: String, val startPage: Int?)

data class BookMeta(
    val id: String, val title: String, val author: String, val narrator: String,
    val totalPages: Int?, val cover: String,
    val chapters: List<Chapter>, val parts: List<Part>, val marks: List<Mark>,
    /** خريطة v2: رقم الصفحة الأصلية ← موضع أول حرف لها في نص فصله. فاضية في كتب v1. */
    val pageChars: Map<Int, Int> = emptyMap(),
    /** توقيتات الكلمات (v2، اختيارية): دقة كلمة-بكلمة بدل التقدير. */
    val wordTimes: List<WordTime> = emptyList()
) {
    val hasAudio: Boolean get() = parts.isNotEmpty()
    val hasCharMap: Boolean get() = pageChars.isNotEmpty()
}

/** كلمة واحدة بتوقيتها: الجزء، البداية والنهاية داخل الجزء، والصفحة وموضع الحرف جوّه نصها. */
data class WordTime(val part: Int, val startMs: Long, val endMs: Long, val page: Int, val char: Int)

data class PageText(val page: Int, val text: String, /** موضع أول حرف من نص الصفحة داخل ملف نصها */ val charStart: Int = 0)

/* ───────────── التحقق من book.json ───────────── */
object RawiValidator {
    private val ID_RE = Regex("^[a-z0-9-]+$")

    /** entries = مسارات كل ملفات الحزمة (بشرطة مائلة /) */
    fun parse(json: String, entries: Set<String>): Pair<BookMeta?, List<Issue>> {
        val issues = mutableListOf<Issue>()
        val o = try {
            JSONObject(json)
        } catch (e: JSONException) {
            return null to listOf(Issue(Err.BAD_JSON, e.message ?: ""))
        }
        if (o.has("format")) issues += Issue(Err.FORMAT_FIELD)
        val id = o.optString("id", "")
        if (!ID_RE.matches(id)) issues += Issue(Err.BAD_ID, id)
        val title = o.optString("title", "").trim()
        if (title.isEmpty()) issues += Issue(Err.NO_TITLE)
        if (o.has("pages") && o.get("pages") !is JSONArray) issues += Issue(Err.PAGES_NOT_ARRAY)

        val totalPages = when (val tp = o.opt("total_pages")) {
            is Number -> tp.toInt()
            is String -> tp.trim().toIntOrNull()
            else -> null
        }?.takeIf { it > 0 }

        val chapters = mutableListOf<Chapter>()
        o.optJSONArray("chapters")?.let { arr ->
            for (i in 0 until arr.length()) {
                when (val c = arr.opt(i)) {
                    is String -> chapters += Chapter(c, null)
                    is JSONObject -> chapters += Chapter(
                        c.optString("title", ""),
                        if (c.has("start_page")) c.optInt("start_page") else null
                    )
                }
            }
        }

        val parts = mutableListOf<Part>()
        o.optJSONArray("parts")?.let { arr ->
            for (i in 0 until arr.length()) {
                val p = arr.optJSONObject(i) ?: continue
                val fn = p.optString("filename", "")
                val path = if (fn.startsWith("audio/")) fn else "audio/$fn"
                parts += Part(
                    p.optInt("index", i + 1), path, p.optString("title", ""),
                    p.optLong("duration_ms", 0), p.optLong("bytes", 0), p.optString("sha256", "")
                )
                if (fn.isEmpty() || path !in entries) issues += Issue(Err.MISSING_PART, path)
            }
        }
        parts.sortBy { it.index }

        fun readMarks(arr: JSONArray?): List<Mark> {
            val out = mutableListOf<Mark>()
            if (arr != null) for (i in 0 until arr.length()) {
                val m = arr.optJSONObject(i) ?: continue
                if (!m.has("page")) continue
                out += Mark(m.optInt("part", 1), m.optLong("start_ms", 0), m.optInt("page"))
            }
            return out
        }

        // v2: خريطة الحروف. اختيارية تمامًا — أي شكل غير مفهوم بيتجاهل والكتاب يفضل يفتح.
        val pageChars = LinkedHashMap<Int, Int>()
        when (val pc = o.opt("page_chars")) {
            is JSONArray -> for (i in 0 until pc.length()) {
                val pair = pc.optJSONArray(i) ?: continue
                if (pair.length() < 2) continue
                val pg = pair.optInt(0, -1); val ch = pair.optInt(1, -1)
                if (pg > 0 && ch >= 0) pageChars[pg] = ch
            }
            is JSONObject -> for (k in pc.keys()) {
                val pg = k.trim().toIntOrNull() ?: continue
                val ch = pc.optInt(k, -1)
                if (pg > 0 && ch >= 0) pageChars[pg] = ch
            }
        }

        // v2: توقيتات الكلمات. اختيارية، وأي عنصر مش مفهوم بيتجاهل.
        val wordTimes = mutableListOf<WordTime>()
        o.optJSONArray("word_times")?.let { arr ->
            for (i in 0 until arr.length()) {
                val grp = arr.optJSONObject(i) ?: continue
                val part = grp.optInt("part", 1)
                val ws = grp.optJSONArray("words") ?: continue
                for (k in 0 until ws.length()) {
                    val w = ws.optJSONArray(k) ?: continue
                    if (w.length() < 4) continue
                    val st = w.optLong(0, -1); val en = w.optLong(1, -1)
                    val pg = w.optInt(2, -1); val ch = w.optInt(3, -1)
                    if (st >= 0 && en >= st && pg > 0 && ch >= 0) wordTimes += WordTime(part, st, en, pg, ch)
                }
            }
        }

        var marks = readMarks(o.optJSONArray("marks"))
        if (marks.isEmpty()) marks = readMarks(o.optJSONArray("pages"))

        // قاعدة 1: لا كتاب صوت فقط — لازم نص
        if (entries.none { it.startsWith("text/") && it.endsWith(".txt") }) issues += Issue(Err.NO_TEXT)

        if (issues.isNotEmpty()) return null to issues
        return BookMeta(
            id, title, o.optString("author", ""), o.optString("narrator", ""),
            totalPages, o.optString("cover", "cover.jpg"), chapters, parts, marks, pageChars, wordTimes
        ) to emptyList()
    }
}

/* ───────────── تقسيم النص إلى صفحات ───────────── */
object TextPages {
    private val MARK = Regex("^\\s*\\[\\[page:(\\d+)]]\\s*$")

    /** لو مفيش علامات [[page:N]] الملف كله صفحة واحدة رقمها fallbackPage (لا تخمين ترقيم). */
    fun parse(text: String, fallbackPage: Int): List<PageText> {
        val t = text.replace("\r\n", "\n")
        val out = mutableListOf<PageText>()
        var cur: Int? = null
        var curStart = 0
        val sb = StringBuilder()
        fun flush() {
            val c = cur ?: return
            out += PageText(c, sb.toString().trim(), curStart)
        }
        var pos = 0
        for (line in t.split("\n")) {
            val m = MARK.matchEntire(line)
            if (m != null) {
                if (cur != null) { flush(); sb.setLength(0) }
                cur = m.groupValues[1].toInt()
                curStart = pos + line.length + 1 // أول حرف بعد سطر العلامة
            } else {
                sb.append(line).append('\n')
            }
            pos += line.length + 1
        }
        if (cur == null) return listOf(PageText(fallbackPage, t.trim(), 0))
        flush()
        return out
    }
}

/* ───────────── مزامنة الصوت والصفحات ───────────── */
class SyncMap(parts: List<Part>, durations: List<Long>, marks: List<Mark>) {
    private val partPos = parts.withIndex().associate { it.value.index to it.index }
    val starts: LongArray = LongArray(parts.size).also { s ->
        var acc = 0L
        for (i in parts.indices) { s[i] = acc; acc += durations.getOrElse(i) { 0L } }
    }
    val total: Long = if (parts.isEmpty()) 0 else starts.last() + durations.getOrElse(parts.size - 1) { 0L }
    private val points: List<Pair<Long, Int>> = marks.mapNotNull { m ->
        val pos = partPos[m.part] ?: return@mapNotNull null
        (starts[pos] + m.startMs) to m.page
    }.sortedBy { it.first }

    val hasMarks get() = points.isNotEmpty()

    fun pageAt(globalMs: Long): Int? {
        if (points.isEmpty()) return null
        var res = points.first().second
        for (p in points) { if (p.first <= globalMs) res = p.second else break }
        return res
    }

    /** أول لحظة صوتية لصفحة معيّنة، أو لأقرب صفحة سابقة لها. */
    fun msAtPage(page: Int): Long? {
        if (points.isEmpty()) return null
        points.firstOrNull { it.second == page }?.let { return it.first }
        return points.filter { it.second <= page }.maxByOrNull { it.second }?.first ?: points.first().first
    }

    /** أول لحظة صوتية لصفحة بعد P — لازمة لحساب نسبة التقدّم داخل الصفحة. */
    fun msAtNextPage(page: Int): Long? = points.firstOrNull { it.second > page }?.first

    fun globalMs(partIndex: Int, localMs: Long): Long = (starts.getOrElse(partIndex) { 0L }) + localMs

    /** (موضع الجزء في القائمة، الزمن داخل الجزء) */
    fun locate(globalMs: Long): Pair<Int, Long> {
        var idx = 0
        for (i in starts.indices) if (starts[i] <= globalMs) idx = i
        return idx to (globalMs - starts.getOrElse(idx) { 0L }).coerceAtLeast(0)
    }
}

/* ───────────── توقيتات الكلمات (v2) ───────────── */
/** لو الملف جاي بتوقيتات كلمة-بكلمة، دي بتدّي (الصفحة، موضع الحرف) على طول من غير أي تقدير. */
class WordMap(parts: List<Part>, durations: List<Long>, words: List<WordTime>) {
    private val partPos = parts.withIndex().associate { it.value.index to it.index }
    private val starts = LongArray(parts.size).also { s ->
        var acc = 0L
        for (i in parts.indices) { s[i] = acc; acc += durations.getOrElse(i) { 0L } }
    }
    private data class W(val from: Long, val to: Long, val page: Int, val char: Int)
    private val ws: List<W> = words.mapNotNull { w ->
        val pos = partPos[w.part] ?: return@mapNotNull null
        W(starts.getOrElse(pos) { 0L } + w.startMs, starts.getOrElse(pos) { 0L } + w.endMs, w.page, w.char)
    }.sortedBy { it.from }

    val isEmpty: Boolean get() = ws.isEmpty()
    val size: Int get() = ws.size

    /** (الصفحة، موضع الحرف) للكلمة اللي الوقت جوّاها، أو أقرب كلمة قبل الوقت ده. */
    fun at(globalMs: Long): Pair<Int, Int>? {
        if (ws.isEmpty()) return null
        var lo = 0; var hi = ws.size - 1; var found = -1
        while (lo <= hi) {
            val mid = (lo + hi) / 2
            if (ws[mid].from <= globalMs) { found = mid; lo = mid + 1 } else hi = mid - 1
        }
        val w = ws[if (found >= 0) found else 0]
        return w.page to w.char
    }
}

/* ───────────── مزامنة الحرف داخل الصفحة ───────────── */
/** يحوّل تقدّم الصوت جوّه الصفحة إلى موضع حرف، ويطلّع منه الفقرة والكلمة. حساب مباشر، صفر توكنز. */
object CharSync {
    private fun isBoundary(c: Char) = c.isWhitespace() || c in "،.,؛;:!?؟\"'«»()[]"

    /** حدود الفقرات: سطرين متتاليين فاضيين يفصلوا بين فقرتين. */
    fun paragraphs(text: String): List<IntRange> {
        val out = mutableListOf<IntRange>()
        var start = 0
        var i = 0
        val n = text.length
        while (i < n) {
            if (text[i] == '\n') {
                var j = i
                while (j < n && text[j] == '\n') j++
                if (j - i >= 2) {
                    if (i > start) out += start until i
                    start = j
                }
                i = j
            } else i++
        }
        if (start < n) out += start until n
        return out
    }

    // كاش لآخر نص: تقسيم الفقرات بيتحسب مرة لكل صفحة بدل كل تكة صوت (القارئ خيط واحد).
    private var cachedText: String? = null
    private var cachedParas: List<IntRange> = emptyList()

    private fun paras(text: String): List<IntRange> {
        if (text === cachedText) return cachedParas
        val p = paragraphs(text)
        cachedText = text
        cachedParas = p
        return p
    }

    fun paragraphAt(text: String, idx: Int): IntRange? {
        if (text.isEmpty()) return null
        val i = idx.coerceIn(0, text.length - 1)
        val ps = paras(text)
        return ps.firstOrNull { i in it } ?: ps.lastOrNull()
    }

    /** الكلمة اللي فيها الحرف، أو أقرب كلمة ليه لو الحرف نفسه مسافة أو ترقيم. */
    fun wordAt(text: String, idx: Int): IntRange? {
        if (text.isEmpty()) return null
        var i = idx.coerceIn(0, text.length - 1)
        if (isBoundary(text[i])) {
            var k = i
            while (k < text.length && isBoundary(text[k])) k++
            if (k >= text.length) {
                k = i
                while (k >= 0 && isBoundary(text[k])) k--
                if (k < 0) return null
            }
            i = k
        }
        var a = i
        var b = i
        while (a > 0 && !isBoundary(text[a - 1])) a--
        while (b < text.length - 1 && !isBoundary(text[b + 1])) b++
        return a..b
    }

    /** نسبة التقدّم داخل الصفحة (0..1) من لحظة صوتية وبداية الصفحة واللي بعدها. */
    fun fraction(pageStartMs: Long, nextPageStartMs: Long?, ms: Long): Float {
        if (nextPageStartMs == null || nextPageStartMs <= pageStartMs) return 0f
        return ((ms - pageStartMs).toFloat() / (nextPageStartMs - pageStartMs).toFloat()).coerceIn(0f, 1f)
    }
}

/* ───────────── قواعد الاسم ───────────── */
enum class NameError { EMPTY, DIGITS, SYMBOLS, TOO_LONG }

object NameRules {
    fun validate(raw: String): NameError? {
        val s = raw.trim()
        if (s.isEmpty()) return NameError.EMPTY
        if (s.length > 30) return NameError.TOO_LONG
        if (s.any { it.isDigit() }) return NameError.DIGITS
        if (s.any { !(it.isLetter() || it == ' ' || it == '.' || it == '_' || it == '-' || isMark(it)) })
            return NameError.SYMBOLS
        return null
    }

    // التشكيل العربي (فتحة/ضمة...) علامات وليست رموزًا
    private fun isMark(c: Char) = Character.getType(c).let {
        it == Character.NON_SPACING_MARK.toInt() || it == Character.COMBINING_SPACING_MARK.toInt()
    }
}

/* ───────────── أدوات ───────────── */
class CountingInputStream(i: InputStream) : FilterInputStream(i) {
    var count = 0L; private set
    override fun read(): Int = super.read().also { if (it >= 0) count++ }
    override fun read(b: ByteArray, off: Int, len: Int): Int = super.read(b, off, len).also { if (it > 0) count += it }
}

fun sha256Of(f: File): String {
    val md = MessageDigest.getInstance("SHA-256")
    f.inputStream().use { i -> val b = ByteArray(64 * 1024); while (true) { val n = i.read(b); if (n < 0) break; md.update(b, 0, n) } }
    return md.digest().joinToString("") { "%02x".format(it) }
}

fun File.relEntries(): Set<String> =
    walkTopDown().filter { it.isFile }.map { it.relativeTo(this).path.replace(File.separatorChar, '/') }.toSet()

/* ───────────── كتاب محمّل من المجلد ───────────── */
data class LoadedBook(val meta: BookMeta, val dir: File, val durations: List<Long>, val pageCount: Int) {
    val totalMs: Long get() = durations.sum()
    /** موضع أول حرف لصفحة أصلية: من خريطة v2 لو موجودة، وإلا بيتحسب من علامات النص. */
    fun charOf(page: Int, pages: List<Pair<PageText, Int>>): Int? =
        meta.pageChars[page] ?: pages.firstOrNull { it.first.page == page }?.first?.charStart

    val textFiles: List<File>
        get() = File(dir, "text").listFiles { f -> f.name.endsWith(".txt") }?.sortedBy { it.name } ?: emptyList()
}

object BookStore {
    fun load(dir: File): LoadedBook? {
        val bj = File(dir, "book.json").takeIf { it.isFile } ?: return null
        val (meta, issues) = RawiValidator.parse(bj.readText(Charsets.UTF_8), dir.relEntries())
        if (meta == null || issues.isNotEmpty()) return null
        var durations = meta.parts.map { it.durationMs }
        var pages = 0
        File(dir, "measured.json").takeIf { it.isFile }?.let { f ->
            runCatching {
                val m = JSONObject(f.readText())
                val a = m.optJSONArray("durations")
                if (a != null && a.length() == meta.parts.size) durations = List(a.length()) { a.getLong(it) }
                pages = m.optInt("pages", 0)
            }
        }
        return LoadedBook(meta, dir, durations, pages)
    }

    /** كل صفحات الكتاب بالترتيب، وكل صفحة معها فهرس ملف الفصل. */
    fun loadPages(b: LoadedBook): List<Pair<PageText, Int>> {
        val out = mutableListOf<Pair<PageText, Int>>()
        var nextFallback = 1
        b.textFiles.forEachIndexed { fi, f ->
            val ps = TextPages.parse(f.readText(Charsets.UTF_8), nextFallback)
            ps.forEach { out += it to fi }
            nextFallback = (ps.maxOfOrNull { it.page } ?: nextFallback) + 1
        }
        return out
    }

    /** أول صفحة لكل ملف نصي (لربط الفصول النصّية البحتة بملفات الفصول). */
    fun chapterStartPages(b: LoadedBook, pages: List<Pair<PageText, Int>>): List<Int?> {
        val firstOfFile = HashMap<Int, Int>()
        pages.forEach { (p, fi) -> firstOfFile.putIfAbsent(fi, p.page) }
        return b.meta.chapters.mapIndexed { i, c -> c.startPage ?: firstOfFile[i] }
    }
}

/* ───────────── استيراد حزمة .rawi (قراءة متدفقة) ───────────── */
sealed class ImportResult {
    data class Ok(val book: LoadedBook) : ImportResult()
    data class Fail(val issues: List<Issue>) : ImportResult()
}

object RawiImporter {
    private const val MAX_EXTRACTED = 4L * 1024 * 1024 * 1024

    /** probe = قياس مدة ملف صوت فعليًا (MediaMetadataRetriever على أندرويد). */
    fun importZip(
        input: InputStream, totalBytes: Long, root: File,
        probe: (File) -> Long?, onProgress: (Float) -> Unit
    ): ImportResult {
        root.mkdirs()
        val tmp = File(root, ".tmp-" + System.nanoTime()).also { it.mkdirs() }
        var ok = false
        try {
            val counting = CountingInputStream(input)
            val zin = ZipInputStream(counting)
            val canon = tmp.canonicalPath + File.separator
            var extracted = 0L
            while (true) {
                val e = try { zin.nextEntry } catch (ex: ZipException) {
                    return ImportResult.Fail(listOf(Issue(Err.BAD_ZIP, ex.message ?: "")))
                } ?: break
                if (e.isDirectory) continue
                val name = e.name.replace('\\', '/').trimStart('/')
                val out = File(tmp, name)
                if (!out.canonicalPath.startsWith(canon)) return ImportResult.Fail(listOf(Issue(Err.BAD_ZIP, name)))
                out.parentFile?.mkdirs()
                out.outputStream().use { os ->
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        val n = zin.read(buf); if (n < 0) break
                        os.write(buf, 0, n); extracted += n
                        if (extracted > MAX_EXTRACTED) return ImportResult.Fail(listOf(Issue(Err.TOO_BIG_EXTRACTED)))
                    }
                }
                if (totalBytes > 0) onProgress((counting.count.toFloat() / totalBytes).coerceIn(0f, 0.9f))
            }

            val bj = File(tmp, "book.json")
            if (!bj.isFile) return ImportResult.Fail(listOf(Issue(Err.NO_BOOK_JSON)))
            val entries = tmp.relEntries()
            val (meta, issues) = RawiValidator.parse(bj.readText(Charsets.UTF_8), entries)
            if (meta == null) return ImportResult.Fail(issues)

            // تحقق sha256 (لو مكتوب) وقياس المدة الفعلية
            val durations = mutableListOf<Long>()
            for (p in meta.parts) {
                val f = File(tmp, p.path)
                if (p.sha256.isNotBlank() && !sha256Of(f).equals(p.sha256.trim(), ignoreCase = true))
                    return ImportResult.Fail(listOf(Issue(Err.BAD_SHA, p.path)))
                durations += probe(f)?.takeIf { it > 0 } ?: p.durationMs
            }
            onProgress(0.97f)

            val pagesMeasured = run {
                var next = 1; var mx = 0
                File(tmp, "text").listFiles { f -> f.name.endsWith(".txt") }?.sortedBy { it.name }?.forEach { f ->
                    val ps = TextPages.parse(f.readText(Charsets.UTF_8), next)
                    mx = maxOf(mx, ps.maxOfOrNull { it.page } ?: 0); next = mx + 1
                }
                mx
            }
            File(tmp, "measured.json").writeText(
                JSONObject().put("durations", JSONArray(durations)).put("pages", pagesMeasured).toString()
            )

            val dest = File(root, meta.id)
            if (dest.exists()) dest.deleteRecursively()
            if (!tmp.renameTo(dest)) { tmp.copyRecursively(dest, true); tmp.deleteRecursively() }
            ok = true
            onProgress(1f)
            val loaded = BookStore.load(dest) ?: return ImportResult.Fail(listOf(Issue(Err.IO)))
            return ImportResult.Ok(loaded)
        } catch (e: java.io.IOException) {
            return ImportResult.Fail(listOf(Issue(Err.IO, e.message ?: "")))
        } finally {
            if (!ok) tmp.deleteRecursively()
        }
    }

    /** كتاب نصي (من PDF مثلًا): pages = نص كل صفحة بالترتيب، أرقامها من الملف نفسه. */
    fun writeTextBook(
        root: File, id: String, title: String, pageNumbers: List<Int>, pageTexts: List<String>, cover: ByteArray?
    ): LoadedBook? {
        val tmp = File(root, ".tmp-" + System.nanoTime()).also { it.mkdirs() }
        try {
            File(tmp, "text").mkdirs()
            val sb = StringBuilder()
            for (i in pageTexts.indices) sb.append("[[page:").append(pageNumbers[i]).append("]]\n").append(pageTexts[i]).append("\n\n")
            val fullText = sb.toString()
            File(tmp, "text/01.txt").writeText(fullText, Charsets.UTF_8)
            val charPairs = JSONArray()
            TextPages.parse(fullText, pageNumbers.firstOrNull() ?: 1).forEach { p ->
                charPairs.put(JSONArray().put(p.page).put(p.charStart))
            }
            if (cover != null) File(tmp, "cover.jpg").writeBytes(cover)
            File(tmp, "book.json").writeText(
                JSONObject().put("id", id).put("title", title).put("author", "").put("language", "ar")
                    .put("total_pages", pageTexts.size).put("cover", "cover.jpg")
                    .put("chapters", JSONArray()).put("parts", JSONArray()).put("marks", JSONArray())
                    .put("page_chars", charPairs).toString(),
                Charsets.UTF_8
            )
            File(tmp, "measured.json").writeText(
                JSONObject().put("durations", JSONArray()).put("pages", pageNumbers.maxOrNull() ?: 0).toString()
            )
            val dest = File(root, id)
            if (dest.exists()) dest.deleteRecursively()
            if (!tmp.renameTo(dest)) { tmp.copyRecursively(dest, true); tmp.deleteRecursively() }
            return BookStore.load(dest)
        } finally { if (tmp.exists()) tmp.deleteRecursively() }
    }
}
