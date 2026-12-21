package com.rawi.app

import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.io.FileOutputStream

/**
 * يفتح المكتبة ويصوّر الشاشة كصورة، عشان أي تعديل شكلي يتراجع بعينه مش بالوصف.
 * مش من التستات الـ٣٩: ده ملف لقطات بس، بيتشغّل لما حد يطلبه.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "ar-rEG-w411dp-h914dp-xhdpi")
class ShotTest {

    private fun capture(name: String, dest: Dest = Dest.Library, seed: () -> Unit = {}) {
        // اسم وملف شخصي عشان أيقونة الحساب تبان زي ما بتظهر عند المستخدم.
        Repo.profile.value = Profile(name = "عبد الرحمن", avatarIdx = 0, avatarFile = null)
        // كتابان: واحد بيتقرأ (شريط تقدّم) وواحد لسه ما اتفتحش (بلا شريط).
        fun meta(id: String, title: String) = com.rawi.core.BookMeta(
            id = id, title = title, author = "مؤلف", narrator = "", totalPages = 200,
            cover = "", chapters = emptyList(), parts = emptyList(), marks = emptyList(),
        )
        Repo.books.value = listOf(
            com.rawi.core.LoadedBook(meta("a", "طوق الحمامة"), File("/tmp/x"), emptyList(), 200),
            com.rawi.core.LoadedBook(meta("b", "الخيميائي"), File("/tmp/y"), emptyList(), 200),
            com.rawi.core.LoadedBook(meta("c", "كليلة ودمنة"), File("/tmp/z"), emptyList(), 200),
            com.rawi.core.LoadedBook(meta("d", "حي بن يقظان"), File("/tmp/w"), emptyList(), 200),
        )
        Repo.states.value = mapOf(
            "a" to BookState(lastPage = 84, openedAt = 1_000L, addedAt = 1_000L),
            "b" to BookState(addedAt = 2_000L),
            "c" to BookState(lastPage = 30, openedAt = 3_000L, addedAt = 3_000L),
            "d" to BookState(lastPage = 160, openedAt = 4_000L, addedAt = 4_000L),
        )
        // الحالة بتتظبط قبل ما الشاشة تتركّب، عشان الكومبوز تشوفها من أول رسمة.
        seed()
        val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
        val activity = controller.get()
        // التطبيق بيقرأ مكتبته الحقيقية عند الإقلاع ويمسح اللي حطناه، فبنعيد الحالة بعده.
        seed()
        // المكتبة على طول، بدل شاشة الترحيب.
        if (dest != Dest.Library) { Nav.stack.clear(); Nav.stack.add(dest) } else Nav.root(Dest.Library)
        org.robolectric.shadows.ShadowLooper.idleMainLooper()
        val view: View = activity.window.decorView
        val dm = activity.resources.displayMetrics
        val w = if (view.width > 0) view.width else dm.widthPixels
        val h = if (view.height > 0) view.height else dm.heightPixels
        if (view.width == 0) {
            view.measure(
                View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY),
            )
            view.layout(0, 0, w, h)
        }
        // صفحة القارئ بتتحمّل على خيط IO؛ نستنى شوية ونعيد التمثيل.
        repeat(6) {
            Thread.sleep(120)
            org.robolectric.shadows.ShadowLooper.idleMainLooper()
        }
        // Roborazzi بيعرف يرسم طبقات RenderNode بتاعة كومبوز؛ الكانفس البرمجي مش بيعرف.
        val out = File("/tmp/shots/$name.png").apply { parentFile?.mkdirs() }
        view.captureRoboImage(out.path)
        println("shot: ${out.absolutePath}")
    }

    @Test
    fun library() {
        capture("library")
    }

    /** شاشة «كتب جاهزة» والكتالوج فاضي: لازم تقول مفيش كتب وتدّي زرار إعادة محاولة. */

    /** ورقة العلامات: المكوّن الحقيقي من القارئ مركّب في هوست عشان يبان في لقطة. */
    @Test
    fun bookmarks() {
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        val marks = listOf(
            Bookmark(page = 12, ms = 0, ts = 1_000L, note = "بداية الحكاية"),
            Bookmark(page = 48, ms = 0, ts = 2_000L, note = "بيت الشعر"),
            Bookmark(page = 91, ms = 0, ts = 3_000L, note = ""),
        )
        val cv = ComposeView(activity)
        cv.setContent {
            val pal = palFor(0)
            CompositionLocalProvider(LocalPal provides pal) {
                Box(Modifier.fillMaxSize().background(pal.paper)) {
                    Column(Modifier.padding(24.dp)) { BookmarksPanel(marks, {}, {}) }
                }
            }
        }
        activity.setContentView(cv)
        org.robolectric.shadows.ShadowLooper.idleMainLooper()
        val dm = activity.resources.displayMetrics
        cv.measure(
            View.MeasureSpec.makeMeasureSpec(dm.widthPixels, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(dm.heightPixels, View.MeasureSpec.EXACTLY),
        )
        cv.layout(0, 0, dm.widthPixels, dm.heightPixels)
        repeat(5) { Thread.sleep(100); org.robolectric.shadows.ShadowLooper.idleMainLooper() }
        val out = File("/tmp/shots/bookmarks.png").apply { parentFile?.mkdirs() }
        cv.captureRoboImage(out.path)
        println("shot: ${out.absolutePath}")
    }




    /** شاشة الكتاب: القلب المفعّل عليه حباية، وشريط علوي موحّد. */
    @Test
    fun details() {
        capture("details", dest = Dest.Details("a"), seed = {
            Repo.states.value = Repo.states.value.mapValues { (id, st) -> if (id == "a") st.copy(favorite = true) else st }
        })
    }

    /** شاشة الإضافة: أيقونة الاختيار في دايرة طين زي باقي التطبيق. */
    @Test
    fun add() {
        capture("add", dest = Dest.Add)
    }

    /** أوفلاين: مفيش نت، والكتالوج مش محمّل — لازم تقول مفيش اتصال مش شاشة فاضية. */
    @Test
    fun offline() {
        Catalog.items.value = null
        Catalog.failed.value = true
        Catalog.offline.value = true
        capture("offline", dest = Dest.Ready)
    }

    @Test
    fun freeBooksEmpty() {
        Catalog.items.value = emptyList()
        Catalog.failed.value = true
        capture("free_empty", dest = Dest.Ready)
    }
}
