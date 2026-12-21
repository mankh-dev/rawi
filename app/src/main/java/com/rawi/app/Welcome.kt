package com.rawi.app

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.rawi.core.NameError
import com.rawi.core.NameRules
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** مسودة الصورة الشخصية: افتراضية (idx) أو ملف محفوظ أو صورة مقصوصة جديدة لم تُحفظ بعد. */
class AvatarDraft(initial: Profile?) {
    var idx by mutableIntStateOf(initial?.avatarIdx ?: 0)
    var file by mutableStateOf(initial?.avatarFile)
    var bmp by mutableStateOf<Bitmap?>(null)
    fun resolve(): String? = bmp?.let { Repo.saveAvatar(it) } ?: file
}

fun nameErrorRes(e: NameError): Int = when (e) {
    NameError.EMPTY -> R.string.err_empty
    NameError.DIGITS -> R.string.err_digits
    NameError.SYMBOLS -> R.string.err_symbols
    NameError.TOO_LONG -> R.string.err_long
}

@Composable
fun AvatarEditor(draft: AvatarDraft, sharedKey: String? = null) {
    val pal = LocalPal.current
    var cropUri by remember { mutableStateOf<Uri?>(null) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { u -> if (u != null) cropUri = u }

    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        val big = Modifier.let { if (sharedKey != null) it.shared(sharedKey) else it }
        val b = draft.bmp
        if (b != null) Image(b.asImageBitmap(), null, big.size(112.dp).clip(CircleShape), contentScale = ContentScale.Crop)
        else Avatar(Profile("", draft.idx, draft.file), 112.dp, big)
        Spacer(Modifier.height(16.dp))
        SoftButton(stringResource(R.string.pick_photo)) {
            picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
        }
        Spacer(Modifier.height(16.dp))
        Text(stringResource(R.string.or_default), style = Ty.caption, color = pal.hint)
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            for (i in 0 until DEFAULT_AVATARS) {
                val sel = draft.bmp == null && draft.file == null && draft.idx == i
                Box(
                    Modifier.size(40.dp).clip(CircleShape)
                        .border(if (sel) 2.dp else 0.dp, if (sel) pal.clay else Color.Transparent, CircleShape)
                        .padding(3.dp).clickable { draft.idx = i; draft.file = null; draft.bmp = null }
                ) { DefaultAvatar(i, 34.dp) }
            }
        }
    }
    val u = cropUri
    if (u != null) {
        androidx.compose.ui.window.Dialog(
            onDismissRequest = { cropUri = null },
            properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)
        ) {
            CropScreen(u, onDone = { draft.bmp = it; cropUri = null }, onCancel = { cropUri = null })
        }
    }
}

private fun decodeForCrop(ctx: android.content.Context, uri: Uri): Bitmap? = runCatching {
    if (Build.VERSION.SDK_INT >= 28) {
        ImageDecoder.decodeBitmap(ImageDecoder.createSource(ctx.contentResolver, uri)) { d, info, _ ->
            d.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            var s = 1
            while (minOf(info.size.width, info.size.height) / (s * 2) >= 1024) s *= 2
            d.setTargetSampleSize(s)
        }
    } else {
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        ctx.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, o) }
        var s = 1
        while (minOf(o.outWidth, o.outHeight) / (s * 2) >= 1024) s *= 2
        ctx.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = s }) }
    }
}.getOrNull()

@Composable
fun CropScreen(uri: Uri, onDone: (Bitmap) -> Unit, onCancel: () -> Unit) {
    val ctx = LocalContext.current
    val pal = LocalPal.current
    val bmp by produceState<Bitmap?>(null, uri) { value = withContext(Dispatchers.IO) { decodeForCrop(ctx, uri) } }
    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.94f)).systemBarsPadding(), contentAlignment = Alignment.Center) {
        val b = bmp
        if (b == null) {
            Text("…", style = Ty.title, color = Color.White)
        } else BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            val frameDp = minOf(maxWidth - 48.dp, maxHeight * 0.6f)
            val framePx = with(LocalDensity.current) { frameDp.toPx() }
            var scale by remember { mutableFloatStateOf(1f) }
            var ox by remember { mutableFloatStateOf(0f) }
            var oy by remember { mutableFloatStateOf(0f) }
            val base = framePx / minOf(b.width, b.height)
            fun clamp() {
                val mx = ((b.width * base * scale) - framePx) / 2f
                val my = ((b.height * base * scale) - framePx) / 2f
                ox = ox.coerceIn(-mx, mx); oy = oy.coerceIn(-my, my)
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(stringResource(R.string.crop_title), style = Ty.heading, color = Color.White)
                Spacer(Modifier.height(20.dp))
                Box(
                    Modifier.size(frameDp).clip(CircleShape).background(Color.DarkGray)
                        .pointerInput(Unit) {
                            detectTransformGestures { _, pan, zoom, _ ->
                                scale = (scale * zoom).coerceIn(1f, 5f)
                                ox += pan.x; oy += pan.y; clamp()
                            }
                        }
                ) {
                    Image(
                        b.asImageBitmap(), null,
                        Modifier.fillMaxSize().graphicsLayer { scaleX = scale; scaleY = scale; translationX = ox; translationY = oy },
                        contentScale = ContentScale.Crop
                    )
                }
                Spacer(Modifier.height(24.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    SoftButton(stringResource(R.string.cancel), onClick = onCancel)
                    PrimaryButton(stringResource(R.string.done)) {
                        val s = base * scale
                        val size = (framePx / s).coerceAtMost(minOf(b.width, b.height).toFloat())
                        val left = (b.width / 2f - ox / s - size / 2f).coerceIn(0f, b.width - size)
                        val top = (b.height / 2f - oy / s - size / 2f).coerceIn(0f, b.height - size)
                        val cut = Bitmap.createBitmap(b, left.toInt(), top.toInt(), size.toInt().coerceAtLeast(1), size.toInt().coerceAtLeast(1))
                        onDone(Bitmap.createScaledBitmap(cut, 512, 512, true))
                    }
                }
            }
        }
    }
}

@Composable
fun WelcomeScreen() {
    val pal = LocalPal.current
    var name by rememberSaveable { mutableStateOf("") }
    var showErr by remember { mutableStateOf(false) }
    val draft = remember { AvatarDraft(null) }
    val err = NameRules.validate(name)
    val shake = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current.density

    // رسالة الخطأ تظهر بعد ما يبطّل الكتابة
    LaunchedEffect(name) {
        showErr = false
        if (name.isNotEmpty()) { delay(600); showErr = NameRules.validate(name) != null }
    }

    Column(
        Modifier.fillMaxSize().systemBarsPadding().imePadding().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Spacer(Modifier.height(40.dp))
        Text(stringResource(R.string.welcome_title), style = Ty.display, color = pal.ink, textAlign = TextAlign.Center)
        Spacer(Modifier.height(8.dp))
        Text(stringResource(R.string.welcome_sub), style = Ty.body, color = pal.ink2, textAlign = TextAlign.Center)
        Spacer(Modifier.height(32.dp))
        AvatarEditor(draft, sharedKey = "avatar")
        Spacer(Modifier.height(28.dp))
        PillField(name, { name = it }, stringResource(R.string.name_hint), Modifier.shared("name"), height = 52, error = showErr && err != null)
        AnimatedVisibility(showErr && err != null, enter = fadeIn(tween(D1)) + expandVertically(tween(D2)), exit = fadeOut(tween(D1)) + shrinkVertically(tween(D2))) {
            Text(
                if (err != null) stringResource(nameErrorRes(err)) else "", style = Ty.label, color = pal.coral,
                modifier = Modifier.padding(top = 8.dp)
            )
        }
        Spacer(Modifier.height(24.dp))
        PrimaryButton(
            stringResource(R.string.start),
            Modifier.fillMaxWidth().offset { IntOffset((shake.value * density).toInt(), 0) },
            looksDisabled = err != null
        ) {
            if (err != null) {
                showErr = true
                scope.launch {
                    repeat(3) { shake.animateTo(4f, tween(40)); shake.animateTo(-4f, tween(40)) }
                    shake.animateTo(0f, tween(40))
                }
            } else {
                Repo.setProfile(Profile(name.trim(), draft.idx, draft.resolve()))
                Nav.root(Dest.Library)
                if (Nav.pendingAdd) { Nav.pendingAdd = false; Nav.push(Dest.Add) }
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}
