package com.rawi.app

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import kotlinx.coroutines.delay

sealed interface Dest {
    data object Welcome : Dest
    data object Library : Dest
    data object Ready : Dest
    data object Add : Dest
    data object Settings : Dest
    data object Profile : Dest
    data object Quotes : Dest
    data class Details(val id: String, val catalog: Boolean = false) : Dest
    data class Reader(val id: String, val page: Int? = null, val autoplay: Boolean = false) : Dest
}

sealed interface Overlay {
    data class Rating(val bookId: String) : Overlay
    data class ShareQuote(val text: String, val bookId: String?, val page: Int?, val ms: Long?, val offerSave: Boolean) : Overlay
}

object Nav {
    val stack = mutableStateListOf<Dest>()
    var forward by mutableStateOf(true)
    var pendingAdd = false

    fun push(d: Dest) { forward = true; stack.add(d) }
    fun pop() { if (stack.size > 1) { forward = false; stack.removeAt(stack.lastIndex) } }
    fun root(d: Dest) { forward = d !is Dest.Library; stack.clear(); stack.add(d) }
}

object Ui {
    var overlay by mutableStateOf<Overlay?>(null)
    var hudAt by mutableLongStateOf(0L)
    var hudLevel by mutableFloatStateOf(0f)
    /** يضبطه القارئ فقط وهو في المقدمة؛ يرجع true لو استهلك الضغطة */
    var volumeHandler: ((Int) -> Boolean)? = null

    fun showHud(level: Float) { hudLevel = level; hudAt = System.currentTimeMillis() }
    fun toast(msg: String) = Toast.makeText(Repo.ctx, msg, Toast.LENGTH_SHORT).show()
}

fun Context.findActivity(): Activity? {
    var c: Context? = this
    while (c is ContextWrapper) { if (c is Activity) return c; c = c.baseContext }
    return null
}

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun RawiRoot() {
    val pal = LocalPal.current
    val view = LocalView.current
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl

    SideEffect {
        val w = (view.context.findActivity())?.window ?: return@SideEffect
        val c = WindowCompat.getInsetsController(w, view)
        c.isAppearanceLightStatusBars = !pal.dark
        c.isAppearanceLightNavigationBars = !pal.dark
    }

    LaunchedEffect(Unit) { Updater.check() }
    LaunchedEffect(Unit) { Audio.ended.collect { id -> Ui.overlay = Overlay.Rating(id) } }

    val top = Nav.stack.lastOrNull() ?: Dest.Welcome
    BackHandler(enabled = Nav.stack.size > 1 || top is Dest.Quotes) {
        if (Nav.stack.size > 1) Nav.pop() else Nav.root(Dest.Library)
    }
    BackHandler(enabled = Ui.overlay != null) { Ui.overlay = null }

    val ov = Ui.overlay
    val lastOv = remember { mutableStateOf<Overlay?>(null) }
    if (ov != null) lastOv.value = ov

    Box(Modifier.fillMaxSize().background(pal.paper)) {
        Box(Modifier.fillMaxSize().then(if (ov != null) Modifier.blur(16.dp) else Modifier)) {
            SharedTransitionLayout {
                AnimatedContent(
                    targetState = top, label = "nav",
                    transitionSpec = {
                        val end = if (rtl) -1 else 1
                        val sign = if (Nav.forward) end else -end
                        (slideInHorizontally(tween(D2, easing = Standard)) { sign * it } + fadeIn(tween(D1))) togetherWith
                            (slideOutHorizontally(tween(D2, easing = Standard)) { -sign * it / 4 } + fadeOut(tween(D1)))
                    }
                ) { d ->
                    CompositionLocalProvider(LocalShared provides this@SharedTransitionLayout, LocalAnim provides this) {
                        when (d) {
                            Dest.Welcome -> WelcomeScreen()
                            Dest.Library -> LibraryScreen()
                            Dest.Ready -> ReadyScreen()
                            Dest.Add -> AddScreen()
                            Dest.Settings -> SettingsScreen()
                            Dest.Profile -> ProfileScreen()
                            Dest.Quotes -> QuotesScreen()
                            is Dest.Details -> DetailsScreen(d)
                            is Dest.Reader -> ReaderScreen(d)
                        }
                    }
                }
            }
        }

        AnimatedVisibility(
            visible = ov != null,
            enter = fadeIn(tween(D2, easing = Standard)) + slideInVertically(tween(D2, easing = Standard)) { it / 12 },
            exit = fadeOut(tween(D1))
        ) {
            Box(
                Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.38f))
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { Ui.overlay = null },
                contentAlignment = Alignment.Center
            ) {
                when (val o = lastOv.value) {
                    is Overlay.Rating -> RatingOverlay(o)
                    is Overlay.ShareQuote -> ShareQuoteOverlay(o)
                    null -> {}
                }
            }
        }
        VolumeHud()
    }
}

/** مؤشر الصوت الخاص بالتطبيق (لما أزرار الصوت تتحكم في الصوت وإحنا في القارئ). */
@Composable
fun VolumeHud() {
    val pal = LocalPal.current
    var visible by remember { mutableStateOf(false) }
    LaunchedEffect(Ui.hudAt) {
        if (Ui.hudAt == 0L) return@LaunchedEffect
        visible = true; delay(1400); visible = false
    }
    Box(Modifier.fillMaxSize().statusBarsPadding().padding(top = 12.dp), contentAlignment = Alignment.TopCenter) {
        AnimatedVisibility(visible, enter = fadeIn(tween(D1)), exit = fadeOut(tween(D2))) {
            Row(
                Modifier.clip(PillShape).background(pal.ink.copy(alpha = 0.88f)).padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(Icons.Rounded.VolumeUp, null, Modifier.size(18.dp), tint = pal.paper)
                LinearProgressIndicator(
                    progress = { Ui.hudLevel.coerceIn(0f, 1f) },
                    modifier = Modifier.size(width = 110.dp, height = 4.dp).clip(PillShape),
                    color = pal.coral, trackColor = pal.paper.copy(alpha = 0.3f)
                )
            }
        }
    }
}
