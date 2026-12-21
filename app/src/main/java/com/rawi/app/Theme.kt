package com.rawi.app

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.material3.ripple
import androidx.compose.ui.draw.scale
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rawi.core.LoadedBook
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/* ───────── الألوان (أرقام نهائية من البرومبت) ───────── */
data class Pal(
    val paper: Color, val card: Color, val sunken: Color, val hair: Color,
    val ink: Color, val ink2: Color, val hint: Color,
    val clay: Color, val clayLight: Color, val coral: Color, val onClay: Color, val dark: Boolean
)

val PaperPal = Pal(
    Color(0xFFFBF4EA), Color(0xFFFFFDF9), Color(0xFFF3E7D8), Color(0xFFE4D6C2),
    Color(0xFF221D17), Color(0xFF6F6455), Color(0xFF9A8F80),
    Color(0xFFB4552D), Color(0xFFF3E3D6), Color(0xFFE4613C), Color(0xFFFFFDF9), false
)
val LightPal = Pal(
    Color(0xFFFFFFFF), Color(0xFFFFFFFF), Color(0xFFF2F0ED), Color(0xFFE3E0DB),
    Color(0xFF1B1A18), Color(0xFF626059), Color(0xFF959189),
    Color(0xFFB4552D), Color(0xFFF6E8E0), Color(0xFFE4613C), Color(0xFFFFFDF9), false
)
val DarkPal = Pal(
    Color(0xFF17140F), Color(0xFF211D17), Color(0xFF2B261E), Color(0xFF3A342A),
    Color(0xFFEFE6D8), Color(0xFFB7AB99), Color(0xFF8C8272),
    Color(0xFFE0825A), Color(0xFF3A2A20), Color(0xFFE4613C), Color(0xFFFFFDF9), true
)

/** 0 فاتح · 1 ورقي (الافتراضي) · 2 داكن */
fun palFor(i: Int): Pal = when (i) { 0 -> LightPal; 2 -> DarkPal; else -> PaperPal }

val LocalPal = staticCompositionLocalOf { PaperPal }

/* ───────── الخطوط والمقاسات ───────── */
val Plex = FontFamily(
    Font(R.font.plex_regular, FontWeight.Normal), Font(R.font.plex_medium, FontWeight.Medium),
    Font(R.font.plex_semibold, FontWeight.SemiBold), Font(R.font.plex_bold, FontWeight.Bold)
)
val Amiri = FontFamily(Font(R.font.amiri_regular, FontWeight.Normal), Font(R.font.amiri_bold, FontWeight.Bold))

/** display 32 · title 24 · heading 20 · body 15 · label 13 · caption 11 — بارتفاعات السطر المكتوبة */
object Ty {
    val display = TextStyle(fontFamily = Amiri, fontWeight = FontWeight.Bold, fontSize = 32.sp, lineHeight = 40.sp)
    val title = TextStyle(fontFamily = Amiri, fontWeight = FontWeight.Bold, fontSize = 24.sp, lineHeight = 32.sp)
    val heading = TextStyle(fontFamily = Amiri, fontWeight = FontWeight.Bold, fontSize = 20.sp, lineHeight = 28.sp)
    val body = TextStyle(fontFamily = Plex, fontWeight = FontWeight.Normal, fontSize = 15.sp, lineHeight = 24.sp)
    val label = TextStyle(fontFamily = Plex, fontWeight = FontWeight.Medium, fontSize = 13.sp, lineHeight = 18.sp)
    val caption = TextStyle(fontFamily = Plex, fontWeight = FontWeight.Normal, fontSize = 11.sp, lineHeight = 16.sp)
}

/* ───────── الحركة: 150 / 250 / 400 ومنحنيان ───────── */
val Standard = CubicBezierEasing(0.2f, 0f, 0f, 1f)
val Emphasized = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1f)
const val D1 = 150
const val D2 = 250
const val D3 = 400

val PillShape = RoundedCornerShape(50)
val CardShape = RoundedCornerShape(24.dp)
val CoverShape = RoundedCornerShape(12.dp)
val SheetShape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)

@Composable
fun RawiTheme(content: @Composable () -> Unit) {
    val s by Repo.settings.collectAsState()
    val pal = palFor(s.appearance)
    val scheme = if (pal.dark) darkColorScheme(
        primary = pal.clay, onPrimary = pal.onClay, surface = pal.card, onSurface = pal.ink,
        background = pal.paper, onBackground = pal.ink, surfaceVariant = pal.sunken, outline = pal.hair
    ) else lightColorScheme(
        primary = pal.clay, onPrimary = pal.onClay, surface = pal.card, onSurface = pal.ink,
        background = pal.paper, onBackground = pal.ink, surfaceVariant = pal.sunken, outline = pal.hair
    )
    MaterialTheme(colorScheme = scheme) {
        CompositionLocalProvider(LocalPal provides pal) { content() }
    }
}

/* ───────── العناصر المشتركة (shared element) ───────── */
@OptIn(ExperimentalSharedTransitionApi::class)
val LocalShared = compositionLocalOf<SharedTransitionScope?> { null }

@OptIn(ExperimentalSharedTransitionApi::class)
val LocalAnim = compositionLocalOf<AnimatedVisibilityScope?> { null }

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun Modifier.shared(key: String): Modifier {
    val s = LocalShared.current
    val a = LocalAnim.current
    if (s == null || a == null) return this
    return with(s) {
        this@shared.sharedElement(
            rememberSharedContentState(key), a,
            boundsTransform = { _, _ -> tween(350, easing = Standard) }
        )
    }
}

/* ───────── الصور ───────── */
object Img {
    private val cache = object : LruCache<String, Bitmap>(48 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap) = value.byteCount
    }

    fun load(f: File, targetW: Int): Bitmap? {
        val k = f.path + "#" + targetW + "#" + f.lastModified()
        cache.get(k)?.let { return it }
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(f.path, o)
        if (o.outWidth <= 0) return null
        var s = 1
        while (o.outWidth / (s * 2) >= targetW) s *= 2
        val b = BitmapFactory.decodeFile(f.path, BitmapFactory.Options().apply { inSampleSize = s }) ?: return null
        cache.put(k, b)
        return b
    }

    fun decodeBytes(bytes: ByteArray, targetW: Int): Bitmap? {
        val k = "b#" + bytes.contentHashCode() + "#" + targetW
        cache.get(k)?.let { return it }
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, o)
        if (o.outWidth <= 0) return null
        var s = 1
        while (o.outWidth / (s * 2) >= targetW) s *= 2
        val b = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = s }) ?: return null
        cache.put(k, b)
        return b
    }
}

@Composable
fun rememberFileBitmap(file: File?, w: Int): ImageBitmap? =
    produceState<ImageBitmap?>(null, file?.path, w) {
        value = if (file == null) null else withContext(Dispatchers.IO) { Img.load(file, w)?.asImageBitmap() }
    }.value

@Composable
fun rememberUrlBitmap(url: String?, w: Int): ImageBitmap? =
    produceState<ImageBitmap?>(null, url, w) {
        value = if (url.isNullOrBlank()) null else withContext(Dispatchers.IO) {
            runCatching { Img.decodeBytes(Http.getBytes(url), w)?.asImageBitmap() }.getOrNull()
        }
    }.value

/** غلاف بنسبة 2:3 بلا قص (Fit). */
@Composable
fun CoverBox(bmp: ImageBitmap?, title: String, modifier: Modifier = Modifier) {
    val pal = LocalPal.current
    Box(
        modifier.aspectRatio(2f / 3f).clip(CoverShape).background(pal.sunken),
        contentAlignment = Alignment.Center
    ) {
        if (bmp != null) Image(bmp, null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
        else Text(title.take(1), style = Ty.display, color = pal.clay)
    }
}

@Composable
fun BookCover(book: LoadedBook, modifier: Modifier = Modifier, w: Int = 500) {
    val f = File(book.dir, book.meta.cover).takeIf { it.isFile }
    CoverBox(rememberFileBitmap(f, w), book.meta.title, modifier)
}

@Composable
fun RemoteCover(url: String?, title: String, modifier: Modifier = Modifier) =
    CoverBox(rememberUrlBitmap(url, 400), title, modifier)

/* ───────── الصورة الشخصية ───────── */
private val AvatarColors = listOf(0xFFB4552D, 0xFF7A8450, 0xFFC9A66B, 0xFF8E3B2B, 0xFFD49A3A, 0xFF5C4033)
const val DEFAULT_AVATARS = 6

@Composable
fun Avatar(p: Profile?, size: Dp, modifier: Modifier = Modifier) {
    val file = p?.avatarFile?.let { File(Repo.ctx.filesDir, it) }?.takeIf { it.isFile }
    val bmp = rememberFileBitmap(file, 256)
    if (bmp != null) {
        Image(bmp, null, modifier.size(size).clip(CircleShape), contentScale = ContentScale.Crop)
    } else {
        DefaultAvatar(p?.avatarIdx ?: 0, size, modifier)
    }
}

@Composable
fun DefaultAvatar(idx: Int, size: Dp, modifier: Modifier = Modifier) {
    val i = idx.mod(AvatarColors.size)
    Canvas(modifier.size(size).clip(CircleShape).background(Color(AvatarColors[i]))) {
        val c = Color(0xFFFFFDF9)
        val w = this.size.width
        val st = Stroke(w * 0.07f)
        when (i) {
            0 -> drawCircle(c, w * 0.22f)
            1 -> drawRect(c, Offset(w * 0.3f, w * 0.3f), Size(w * 0.4f, w * 0.4f))
            2 -> drawCircle(c, w * 0.26f, style = st)
            3 -> {
                drawRect(c, Offset(w * 0.28f, w * 0.30f), Size(w * 0.44f, w * 0.08f))
                drawRect(c, Offset(w * 0.28f, w * 0.46f), Size(w * 0.44f, w * 0.08f))
                drawRect(c, Offset(w * 0.28f, w * 0.62f), Size(w * 0.30f, w * 0.08f))
            }
            4 -> drawRect(c, Offset(w * 0.3f, w * 0.3f), Size(w * 0.4f, w * 0.4f), style = st)
            else -> {
                drawCircle(c, w * 0.12f, Offset(w * 0.36f, w * 0.5f))
                drawCircle(c, w * 0.12f, Offset(w * 0.64f, w * 0.5f))
            }
        }
    }
}

/* ───────── مكوّنات صغيرة ───────── */
@Composable
fun Pill(label: String, selected: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val pal = LocalPal.current
    Box(
        modifier.height(38.dp).clip(PillShape)
            .background(if (selected) pal.clay else pal.sunken)
            .clickable(onClick = onClick).padding(horizontal = 16.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(label, style = Ty.label, color = if (selected) pal.onClay else pal.ink2, maxLines = 1)
    }
}

@Composable
fun PrimaryButton(text: String, modifier: Modifier = Modifier, looksDisabled: Boolean = false, onClick: () -> Unit) {
    val pal = LocalPal.current
    Box(
        modifier.height(48.dp).clip(PillShape)
            .background(if (looksDisabled) pal.sunken else pal.coral)
            .clickable(onClick = onClick).padding(horizontal = 24.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text, style = Ty.body.copy(fontWeight = FontWeight.SemiBold),
            color = if (looksDisabled) pal.hint else pal.onClay, maxLines = 1
        )
    }
}

@Composable
fun SoftButton(text: String, modifier: Modifier = Modifier, icon: ImageVector? = null, onClick: () -> Unit) {
    val pal = LocalPal.current
    Row(
        modifier.height(40.dp).clip(PillShape).background(pal.sunken).clickable(onClick = onClick).padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (icon != null) Icon(icon, null, Modifier.size(18.dp), tint = pal.ink)
        Text(text, style = Ty.label, color = pal.ink, maxLines = 1)
    }
}

@Composable
fun IconBtn(
    icon: ImageVector, desc: String, modifier: Modifier = Modifier,
    tint: Color = LocalPal.current.ink, size: Int = 40,
    /** بيحط حباية طين خفيفة ورا الأيقونة لما تكون الحالة مفعّلة (مفضلة، علامة، تحديد). */
    active: Boolean = false,
    onClick: () -> Unit
) {
    val pal = LocalPal.current
    // نفس إحساس اللمس في كل الشاشات: الأيقونة بتصغر شوية وهي مضغوطة وبترجع بزنبرك.
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        if (pressed) 0.86f else 1f,
        spring(dampingRatio = 0.45f, stiffness = 900f), label = "iconPress"
    )
    val bg by animateColorAsState(
        if (active) pal.clay.copy(alpha = 0.14f) else Color.Transparent,
        tween(200), label = "iconActive"
    )
    Box(
        modifier.size(size.dp).scale(scale).clip(CircleShape).background(bg)
            .clickable(interactionSource = interaction, indication = ripple(), onClick = onClick),
        contentAlignment = Alignment.Center
    ) { Icon(icon, desc, Modifier.size(22.dp), tint = tint) }
}

@Composable
fun PillField(
    value: String, onChange: (String) -> Unit, hint: String, modifier: Modifier = Modifier,
    height: Int = 44, leading: (@Composable () -> Unit)? = null, trailing: (@Composable () -> Unit)? = null,
    error: Boolean = false, singleLine: Boolean = true
) {
    val pal = LocalPal.current
    BasicTextField(
        value = value, onValueChange = onChange, singleLine = singleLine,
        textStyle = Ty.body.copy(color = pal.ink), cursorBrush = SolidColor(pal.clay),
        modifier = modifier.fillMaxWidth().height(height.dp),
        decorationBox = { inner ->
            Row(
                Modifier.fillMaxSize().clip(PillShape).background(pal.card)
                    .border(1.dp, if (error) pal.coral else pal.hair, PillShape).padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                leading?.invoke()
                Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                    if (value.isEmpty()) Text(hint, style = Ty.body, color = pal.hint, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    inner()
                }
                trailing?.invoke()
            }
        }
    )
}

@Composable
fun Hairline(modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().height(1.dp).background(LocalPal.current.hair))
}

@Composable
fun EmptyState(title: String, sub: String, button: String?, onClick: () -> Unit = {}) {
    val pal = LocalPal.current
    Column(
        Modifier.fillMaxSize().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(title, style = Ty.title, color = pal.ink, textAlign = TextAlign.Center)
        Spacer(Modifier.height(8.dp))
        Text(sub, style = Ty.body, color = pal.ink2, textAlign = TextAlign.Center)
        if (button != null) {
            Spacer(Modifier.height(24.dp))
            PrimaryButton(button, onClick = onClick)
        }
    }
}

fun fmtTime(ms: Long): String {
    val t = (ms / 1000).coerceAtLeast(0)
    val h = t / 3600; val m = (t % 3600) / 60; val s = t % 60
    return if (h > 0) "$h:${m.toString().padStart(2, '0')}:${s.toString().padStart(2, '0')}"
    else "$m:${s.toString().padStart(2, '0')}"
}
