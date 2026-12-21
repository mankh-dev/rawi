import com.rawi.core.*
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.security.MessageDigest
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

var pass = 0; var fail = 0
fun check(name: String, cond: Boolean, extra: String = "") {
    if (cond) { pass++; println("PASS  $name") } else { fail++; println("FAIL  $name  $extra") }
}
fun sha(b: ByteArray) = MessageDigest.getInstance("SHA-256").digest(b).joinToString("") { "%02x".format(it) }

fun zip(files: Map<String, ByteArray>): ByteArray {
    val bo = ByteArrayOutputStream()
    ZipOutputStream(bo).use { z -> files.forEach { (n, b) -> z.putNextEntry(ZipEntry(n)); z.write(b); z.closeEntry() } }
    return bo.toByteArray()
}

val a1 = ByteArray(5000) { (it % 251).toByte() }
val a2 = ByteArray(3000) { (it % 241).toByte() }

fun goodJson(mod: JSONObject.() -> Unit = {}): JSONObject = JSONObject()
    .put("id", "test-book-1").put("title", "كتاب تجريبي").put("author", "مؤلف").put("narrator", "راوٍ")
    .put("language", "ar").put("total_pages", 6).put("cover", "cover.jpg")
    .put("chapters", JSONArray().put("الفصل الأول").put("الفصل الثاني"))
    .put("parts", JSONArray()
        .put(JSONObject().put("index", 1).put("filename", "01.ogg").put("title", "ج1").put("duration_ms", 600000).put("bytes", a1.size).put("sha256", sha(a1)))
        .put(JSONObject().put("index", 2).put("filename", "02.ogg").put("title", "ج2").put("duration_ms", 300000).put("bytes", a2.size).put("sha256", sha(a2))))
    .put("marks", JSONArray()
        .put(JSONObject().put("part", 1).put("start_ms", 0).put("page", 1))
        .put(JSONObject().put("part", 1).put("start_ms", 200000).put("page", 2))
        .put(JSONObject().put("part", 1).put("start_ms", 400000).put("page", 3))
        .put(JSONObject().put("part", 2).put("start_ms", 0).put("page", 4))
        .put(JSONObject().put("part", 2).put("start_ms", 100000).put("page", 5))
        .put(JSONObject().put("part", 2).put("start_ms", 200000).put("page", 6)))
    .apply(mod)

fun pack(json: JSONObject, withText: Boolean = true, withAudio: Boolean = true, a1b: ByteArray = a1): ByteArray {
    val m = linkedMapOf<String, ByteArray>("book.json" to json.toString().toByteArray(), "cover.jpg" to ByteArray(10) { 1 })
    if (withAudio) { m["audio/01.ogg"] = a1b; m["audio/02.ogg"] = a2 }
    if (withText) {
        m["text/01.txt"] = "[[page:1]]\nالصفحة الأولى\n\nفقرة\n[[page:2]]\nالصفحة الثانية\n[[page:3]]\nثالثة".toByteArray()
        m["text/02.txt"] = "[[page:4]]\nرابعة\n[[page:5]]\nخامسة\n[[page:6]]\nسادسة".toByteArray()
    }
    return zip(m)
}

fun run(root: File, bytes: ByteArray, prog: MutableList<Float> = mutableListOf()) =
    RawiImporter.importZip(ByteArrayInputStream(bytes), bytes.size.toLong(), root, { f -> if (f.name == "01.ogg") 601_000L else if (f.name == "02.ogg") 299_500L else null }) { prog += it }

fun issues(r: ImportResult) = (r as? ImportResult.Fail)?.issues?.map { it.err } ?: emptyList()

fun main() {
    val root = File.createTempFile("rawi", "").also { it.delete(); it.mkdirs() }

    // 1) حزمة سليمة
    val prog = mutableListOf<Float>()
    val r1 = run(root, pack(goodJson()), prog)
    check("valid package imports", r1 is ImportResult.Ok, r1.toString())
    val book = (r1 as ImportResult.Ok).book
    check("durations are MEASURED (probe wins over json)", book.durations == listOf(601_000L, 299_500L), book.durations.toString())
    check("page count measured from text markers = 6", book.pageCount == 6, "${book.pageCount}")
    check("book.json kept unmodified on disk", File(book.dir, "book.json").readText().contains("\"duration_ms\":600000"))
    check("progress is monotonic & ends at 1", prog.zipWithNext().all { (a, b) -> b >= a } && prog.last() == 1f, prog.toString())
    check("no .tmp leftovers", root.listFiles()!!.none { it.name.startsWith(".tmp") })

    // 2) الصفحات والفصول
    val pages = BookStore.loadPages(book)
    check("6 pages loaded in order", pages.map { it.first.page } == listOf(1, 2, 3, 4, 5, 6), pages.map { it.first.page }.toString())
    check("page 1 text exact", pages[0].first.text == "الصفحة الأولى\n\nفقرة", pages[0].first.text)
    val cs = BookStore.chapterStartPages(book, pages)
    check("string chapters map to first page of their text file", cs == listOf(1, 4), cs.toString())

    // 3) المزامنة
    val sm = SyncMap(book.meta.parts, book.durations, book.meta.marks)
    check("pageAt 0 = 1", sm.pageAt(0) == 1)
    check("pageAt 450000 = 3", sm.pageAt(450_000) == 3)
    check("pageAt in part 2 (601000+150000) = 5", sm.pageAt(601_000 + 150_000) == 5, "${sm.pageAt(751_000)}")
    check("msAtPage 4 = start of part 2", sm.msAtPage(4) == 601_000L, "${sm.msAtPage(4)}")
    check("locate(global) -> part 2 local 1000", sm.locate(602_000) == (1 to 1000L), "${sm.locate(602_000)}")
    check("total = sum of measured", sm.total == 900_500L)

    // 4) حزم معطوبة — لازم ترفض بالسبب الصحيح
    check("audio-only rejected (NO_TEXT)", Err.NO_TEXT in issues(run(root, pack(goodJson(), withText = false))))
    check("'format' field rejected", Err.FORMAT_FIELD in issues(run(root, pack(goodJson { put("format", "x") }))))
    check("pages as number rejected", Err.PAGES_NOT_ARRAY in issues(run(root, pack(goodJson { put("pages", 12) }))))
    check("uppercase id rejected", Err.BAD_ID in issues(run(root, pack(goodJson { put("id", "Book_1") }))))
    check("empty title rejected", Err.NO_TITLE in issues(run(root, pack(goodJson { put("title", "  ") }))))
    check("missing audio part rejected", Err.MISSING_PART in issues(run(root, pack(goodJson(), withAudio = false))))
    check("wrong sha256 rejected", Err.BAD_SHA in issues(run(root, pack(goodJson(), a1b = ByteArray(5000) { 9 }))))
    check("zip-slip rejected", Err.BAD_ZIP in issues(run(root, zip(mapOf("../evil.txt" to ByteArray(3), "book.json" to ByteArray(1))))))
    check("evil file not written outside root", !File(root.parentFile, "evil.txt").exists())
    check("non-zip bytes rejected (no book.json)", issues(run(root, ByteArray(200) { 7 })).isNotEmpty())
    check("invalid JSON rejected", Err.BAD_JSON in issues(run(root, zip(mapOf("book.json" to "{oops".toByteArray(), "text/01.txt" to ByteArray(1))))))

    // 5) pages تُقرأ فقط لو marks فاضية
    val withPagesOnly = goodJson { put("marks", JSONArray()); put("pages", JSONArray().put(JSONObject().put("part", 1).put("start_ms", 0).put("page", 1)).put(JSONObject().put("part", 1).put("start_ms", 1000).put("page", 2))) }
    val r5 = run(root, pack(withPagesOnly)) as ImportResult.Ok
    check("pages[] used when marks empty", r5.book.meta.marks.size == 2)

    // 6) PDF/نص بلا صوت
    val tb = RawiImporter.writeTextBook(root, "pdf-abc123", "ملف نصي", listOf(1, 2, 3), listOf("ا", "ب", "ج"), null)
    check("text-only book written and reloaded", tb != null && !tb.meta.hasAudio && tb.pageCount == 3)
    check("text-only has no audio => no sync", tb != null && !SyncMap(tb.meta.parts, tb.durations, tb.meta.marks).hasMarks)

    // 7) تقسيم النص
    check("no markers => single page w/ fallback number", TextPages.parse("نص بلا علامات", 9) == listOf(PageText(9, "نص بلا علامات")))
    check("CRLF markers", TextPages.parse("[[page:7]]\r\nأ\r\n[[page:8]]\r\nب", 1).map { it.page } == listOf(7, 8))

    // 8) الاسم
    fun n(s: String) = NameRules.validate(s)
    check("name ok (arabic)", n("عبدالرحمن") == null)
    check("name ok (two words, dot, underscore, dash)", n("محمد علي.س_ي-م") == null)
    check("name ok (with tashkeel)", n("عَلِي") == null)
    check("empty name", n("  ") == NameError.EMPTY)
    check("latin digit rejected", n("Ali1") == NameError.DIGITS)
    check("arabic-indic digit rejected", n("علي٣") == NameError.DIGITS)
    check("symbol rejected", n("علي!") == NameError.SYMBOLS)
    check("emoji rejected", n("علي😀") == NameError.SYMBOLS)

    println("\n$pass passed, $fail failed")
    root.deleteRecursively()
    if (fail > 0) System.exit(1)
}
