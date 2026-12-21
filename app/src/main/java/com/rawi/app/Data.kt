package com.rawi.app

import android.content.Context
import android.graphics.Bitmap
import com.rawi.core.BookStore
import com.rawi.core.LoadedBook
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean

data class Profile(val name: String, val avatarIdx: Int, val avatarFile: String?)
data class AppSettings(val appearance: Int = 1, val volumeJump: Boolean = false)

/** إعدادات القارئ — تُحفظ لكل كتاب على حدة. theme=-1 يعني يتبع مظهر التطبيق، brightness=-1 يعني تلقائي. */
data class ReaderPrefs(
    val fontSp: Float = 19f, val weight: Int = 400, val lineH: Float = 1.7f, val margin: Float = 24f,
    val readingFont: Boolean = true, val brightness: Float = -1f, val theme: Int = -1,
    val lockRot: Boolean = false, val autoTurn: Boolean = true, val speed: Float = 1f
)

data class Highlight(val page: Int, val text: String)

data class BookState(
    val lastMs: Long = 0, val lastPage: Int = 1, val rating: Int = 0, val review: String = "",
    val finished: Boolean = false, val openedAt: Long = 0, val addedAt: Long = 0,
    val prefs: ReaderPrefs = ReaderPrefs(), val highlights: List<Highlight> = emptyList(),
    /** علامات القارئ: صفحة + وقت في الصوت + وقت الحفظ، وبتتحفظ مع حالة الكتاب. */
    val bookmarks: List<Bookmark> = emptyList(),
    /** رف المفضلة: علامة القلب على الكتاب. */
    val favorite: Boolean = false,
)

data class Bookmark(val page: Int, val ms: Long = 0L, val ts: Long = 0L, val note: String = "")

data class Quote(val id: String, val bookId: String, val page: Int, val text: String, val ts: Long, val ms: Long?)

object Repo {
    lateinit var ctx: Context
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    val profile = MutableStateFlow<Profile?>(null)
    val settings = MutableStateFlow(AppSettings())
    val books = MutableStateFlow<List<LoadedBook>>(emptyList())
    val states = MutableStateFlow<Map<String, BookState>>(emptyMap())
    val quotes = MutableStateFlow<List<Quote>>(emptyList())

    val booksDir: File get() = File(ctx.filesDir, "books")
    private val stateFile: File get() = File(ctx.filesDir, "state.json")
    private val scheduled = AtomicBoolean(false)

    fun init(c: Context) {
        ctx = c.applicationContext
        load()
        reloadBooks()
    }

    fun reloadBooks() {
        books.value = booksDir.listFiles { f -> f.isDirectory && !f.name.startsWith(".") }
            ?.mapNotNull { BookStore.load(it) }.orEmpty()
    }

    fun state(id: String): BookState = states.value[id] ?: BookState()

    fun update(id: String, f: (BookState) -> BookState) {
        states.update { it + (id to f(it[id] ?: BookState())) }
        persist()
    }

    fun onImported(b: LoadedBook) {
        reloadBooks()
        update(b.meta.id) { if (it.addedAt == 0L) it.copy(addedAt = System.currentTimeMillis()) else it }
    }

    fun touchOpened(id: String) = update(id) { it.copy(openedAt = System.currentTimeMillis()) }

    fun progress(b: LoadedBook): Float {
        val s = state(b.meta.id)
        return if (b.meta.hasAudio && b.totalMs > 0) (s.lastMs.toFloat() / b.totalMs).coerceIn(0f, 1f)
        else if (b.pageCount > 0) (s.lastPage.toFloat() / b.pageCount).coerceIn(0f, 1f) else 0f
    }

    fun deleteBook(id: String) {
        if (Audio.bookId == id) Audio.stop()
        File(booksDir, id).deleteRecursively()
        states.update { it - id }
        quotes.update { q -> q.filter { it.bookId != id } }
        reloadBooks()
        persist()
    }

    fun setProfile(p: Profile) { profile.value = p; persist() }
    fun setAppearance(i: Int) { settings.update { it.copy(appearance = i) }; persist() }
    fun setVolumeJump(b: Boolean) { settings.update { it.copy(volumeJump = b) }; persist() }

    fun saveAvatar(bmp: Bitmap): String {
        val old = profile.value?.avatarFile
        val name = "avatar_${System.currentTimeMillis()}.jpg"
        File(ctx.filesDir, name).outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 90, it) }
        if (old != null) File(ctx.filesDir, old).delete()
        return name
    }

    fun addQuote(q: Quote) { quotes.update { it + q }; persist() }
    fun deleteQuotes(ids: Set<String>) { quotes.update { l -> l.filter { it.id !in ids } }; persist() }
    /** علامة على الصفحة الحالية: لو موجودة على نفس الصفحة بتتشال، وإلا بتتضاف. */
    fun toggleBookmark(id: String, page: Int, ms: Long) = update(id) { s ->
        val existing = s.bookmarks.firstOrNull { it.page == page }
        if (existing != null) s.copy(bookmarks = s.bookmarks - existing)
        else s.copy(bookmarks = (s.bookmarks + Bookmark(page, ms, System.currentTimeMillis())).sortedBy { it.page })
    }

    fun removeBookmark(id: String, page: Int) = update(id) { s ->
        s.copy(bookmarks = s.bookmarks.filterNot { it.page == page })
    }

    fun toggleFavorite(id: String) = update(id) { s -> s.copy(favorite = !s.favorite) }

    fun addHighlight(id: String, page: Int, text: String) =
        update(id) { s -> if (s.highlights.any { it.page == page && it.text == text }) s else s.copy(highlights = s.highlights + Highlight(page, text)) }

    /* ───────── الحفظ ───────── */
    fun persist() {
        if (!scheduled.compareAndSet(false, true)) return
        scope.launch {
            delay(250)
            scheduled.set(false)
            runCatching { write() }
        }
    }

    private fun write() {
        val o = JSONObject()
        profile.value?.let { o.put("profile", JSONObject().put("name", it.name).put("avatarIdx", it.avatarIdx).put("avatarFile", it.avatarFile ?: JSONObject.NULL)) }
        o.put("settings", JSONObject().put("appearance", settings.value.appearance).put("volumeJump", settings.value.volumeJump))
        val st = JSONObject()
        states.value.forEach { (id, s) ->
            st.put(id, JSONObject()
                .put("lastMs", s.lastMs).put("lastPage", s.lastPage).put("rating", s.rating).put("review", s.review)
                .put("finished", s.finished).put("openedAt", s.openedAt).put("addedAt", s.addedAt)
                .put("prefs", JSONObject()
                    .put("fontSp", s.prefs.fontSp.toDouble()).put("weight", s.prefs.weight).put("lineH", s.prefs.lineH.toDouble())
                    .put("margin", s.prefs.margin.toDouble()).put("readingFont", s.prefs.readingFont)
                    .put("brightness", s.prefs.brightness.toDouble()).put("theme", s.prefs.theme)
                    .put("lockRot", s.prefs.lockRot).put("autoTurn", s.prefs.autoTurn).put("speed", s.prefs.speed.toDouble()))
                .put("highlights", JSONArray(s.highlights.map { JSONObject().put("page", it.page).put("text", it.text) }))
                .put("favorite", s.favorite)
                .put("bookmarks", JSONArray(s.bookmarks.map {
                    JSONObject().put("page", it.page).put("ms", it.ms).put("ts", it.ts).put("note", it.note)
                })))
        }
        o.put("states", st)
        o.put("quotes", JSONArray(quotes.value.map {
            JSONObject().put("id", it.id).put("bookId", it.bookId).put("page", it.page).put("text", it.text)
                .put("ts", it.ts).put("ms", it.ms ?: JSONObject.NULL)
        }))
        val tmp = File(ctx.filesDir, "state.json.tmp")
        tmp.writeText(o.toString(), Charsets.UTF_8)
        tmp.renameTo(stateFile)
    }

    private fun load() {
        val f = stateFile.takeIf { it.isFile } ?: return
        runCatching {
            val o = JSONObject(f.readText(Charsets.UTF_8))
            o.optJSONObject("profile")?.let {
                profile.value = Profile(it.optString("name"), it.optInt("avatarIdx"), if (it.isNull("avatarFile")) null else it.optString("avatarFile"))
            }
            o.optJSONObject("settings")?.let { settings.value = AppSettings(it.optInt("appearance", 1), it.optBoolean("volumeJump", false)) }
            val m = HashMap<String, BookState>()
            o.optJSONObject("states")?.let { st ->
                st.keys().forEach { id ->
                    val s = st.getJSONObject(id)
                    val p = s.optJSONObject("prefs")
                    val d = ReaderPrefs()
                    val prefs = if (p == null) d else ReaderPrefs(
                        p.optDouble("fontSp", d.fontSp.toDouble()).toFloat(), p.optInt("weight", d.weight),
                        p.optDouble("lineH", d.lineH.toDouble()).toFloat(), p.optDouble("margin", d.margin.toDouble()).toFloat(),
                        p.optBoolean("readingFont", d.readingFont), p.optDouble("brightness", -1.0).toFloat(), p.optInt("theme", -1),
                        p.optBoolean("lockRot", false), p.optBoolean("autoTurn", true), p.optDouble("speed", 1.0).toFloat()
                    )
                    val hl = s.optJSONArray("highlights")?.let { a -> List(a.length()) { i -> a.getJSONObject(i).let { Highlight(it.optInt("page"), it.optString("text")) } } } ?: emptyList()
                    val bm = s.optJSONArray("bookmarks")?.let { a ->
                        List(a.length()) { i ->
                            a.getJSONObject(i).let {
                                Bookmark(it.optInt("page", 1), it.optLong("ms", 0L), it.optLong("ts", 0L), it.optString("note"))
                            }
                        }
                    } ?: emptyList()
                    m[id] = BookState(
                        s.optLong("lastMs"), s.optInt("lastPage", 1), s.optInt("rating"), s.optString("review"),
                        s.optBoolean("finished"), s.optLong("openedAt"), s.optLong("addedAt"), prefs, hl, bm,
                        s.optBoolean("favorite"),
                    )
                }
            }
            states.value = m
            quotes.value = o.optJSONArray("quotes")?.let { a ->
                List(a.length()) { i ->
                    a.getJSONObject(i).let { Quote(it.optString("id"), it.optString("bookId"), it.optInt("page"), it.optString("text"), it.optLong("ts"), if (it.isNull("ms")) null else it.optLong("ms")) }
                }
            } ?: emptyList()
        }
    }
}
