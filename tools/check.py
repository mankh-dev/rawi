import re, glob, os, sys
root = "app/src/main/java/com/rawi/app"
files = glob.glob(root + "/*.kt")
strings = set(re.findall(r'name="(\w+)"', open("app/src/main/res/values/strings.xml", encoding="utf-8").read()))
fonts = {os.path.splitext(f)[0] for f in os.listdir("app/src/main/res/font")}
bad = 0
COMMON = {
 "Box":"androidx.compose.foundation.layout.Box","Column":"androidx.compose.foundation.layout.Column","Row":"androidx.compose.foundation.layout.Row",
 "Spacer":"androidx.compose.foundation.layout.Spacer","Modifier":"androidx.compose.ui.Modifier","Alignment":"androidx.compose.ui.Alignment",
 "Text":"androidx.compose.material3.Text","Icon":"androidx.compose.material3.Icon","Composable":"androidx.compose.runtime.Composable",
 "dp":"androidx.compose.ui.unit.dp","sp":"androidx.compose.ui.unit.sp","clip":"androidx.compose.ui.draw.clip","background":"androidx.compose.foundation.background",
 "clickable":"androidx.compose.foundation.clickable","padding":"androidx.compose.foundation.layout.padding","fillMaxSize":"androidx.compose.foundation.layout.fillMaxSize",
 "fillMaxWidth":"androidx.compose.foundation.layout.fillMaxWidth","height":"androidx.compose.foundation.layout.height","width":"androidx.compose.foundation.layout.width",
 "size":"androidx.compose.foundation.layout.size","getValue":"androidx.compose.runtime.getValue","setValue":"androidx.compose.runtime.setValue",
 "remember":"androidx.compose.runtime.remember","mutableStateOf":"androidx.compose.runtime.mutableStateOf","collectAsState":"androidx.compose.runtime.collectAsState",
 "LaunchedEffect":"androidx.compose.runtime.LaunchedEffect","stringResource":"androidx.compose.ui.res.stringResource","Arrangement":"androidx.compose.foundation.layout.Arrangement",
 "Color":"androidx.compose.ui.graphics.Color","LocalContext":"androidx.compose.ui.platform.LocalContext","statusBarsPadding":"androidx.compose.foundation.layout.statusBarsPadding",
 "navigationBarsPadding":"androidx.compose.foundation.layout.navigationBarsPadding","verticalScroll":"androidx.compose.foundation.verticalScroll",
 "rememberScrollState":"androidx.compose.foundation.rememberScrollState","TextOverflow":"androidx.compose.ui.text.style.TextOverflow","TextAlign":"androidx.compose.ui.text.style.TextAlign",
 "CircleShape":"androidx.compose.foundation.shape.CircleShape","shadow":"androidx.compose.ui.draw.shadow","offset":"androidx.compose.foundation.layout.offset",
 "LinearProgressIndicator":"androidx.compose.material3.LinearProgressIndicator","AnimatedVisibility":"androidx.compose.animation.AnimatedVisibility",
 "tween":"androidx.compose.animation.core.tween","fadeIn":"androidx.compose.animation.fadeIn","fadeOut":"androidx.compose.animation.fadeOut",
 "Dispatchers":"kotlinx.coroutines.Dispatchers","withContext":"kotlinx.coroutines.withContext","delay":"kotlinx.coroutines.delay","launch":"kotlinx.coroutines.launch",
 "produceState":"androidx.compose.runtime.produceState","rememberSaveable":"androidx.compose.runtime.saveable.rememberSaveable","border":"androidx.compose.foundation.border",
 "PaddingValues":"androidx.compose.foundation.layout.PaddingValues","Slider":"androidx.compose.material3.Slider","Switch":"androidx.compose.material3.Switch",
 "DropdownMenu":"androidx.compose.material3.DropdownMenu","DropdownMenuItem":"androidx.compose.material3.DropdownMenuItem","Image":"androidx.compose.foundation.Image",
 "Canvas":"androidx.compose.foundation.Canvas","ContentScale":"androidx.compose.ui.layout.ContentScale","asImageBitmap":"androidx.compose.ui.graphics.asImageBitmap",
 "mutableIntStateOf":"androidx.compose.runtime.mutableIntStateOf","mutableFloatStateOf":"androidx.compose.runtime.mutableFloatStateOf","DisposableEffect":"androidx.compose.runtime.DisposableEffect",
 "CompositionLocalProvider":"androidx.compose.runtime.CompositionLocalProvider","ImageVector":"androidx.compose.ui.graphics.vector.ImageVector","Offset":"androidx.compose.ui.geometry.Offset",
 "pointerInput":"androidx.compose.ui.input.pointer.pointerInput","graphicsLayer":"androidx.compose.ui.graphics.graphicsLayer","imePadding":"androidx.compose.foundation.layout.imePadding",
 "systemBarsPadding":"androidx.compose.foundation.layout.systemBarsPadding","heightIn":"androidx.compose.foundation.layout.heightIn","aspectRatio":"androidx.compose.foundation.layout.aspectRatio",
 "BasicTextField":"androidx.compose.foundation.text.BasicTextField","LazyColumn":"androidx.compose.foundation.lazy.LazyColumn","LazyRow":"androidx.compose.foundation.lazy.LazyRow",
 "TextButton":"androidx.compose.material3.TextButton","AlertDialog":"androidx.compose.material3.AlertDialog","SolidColor":"androidx.compose.ui.graphics.SolidColor",
 "AnimatedContent":"androidx.compose.animation.AnimatedContent","LocalLayoutDirection":"androidx.compose.ui.platform.LocalLayoutDirection","LayoutDirection":"androidx.compose.ui.unit.LayoutDirection",
 "TextStyle":"androidx.compose.ui.text.TextStyle","FontWeight":"androidx.compose.ui.text.font.FontWeight","BackHandler":"androidx.activity.compose.BackHandler",
 "Animatable":"androidx.compose.animation.core.Animatable","animateFloatAsState":"androidx.compose.animation.core.animateFloatAsState","Stroke":"androidx.compose.ui.graphics.drawscope.Stroke",
 "ModalBottomSheet":"androidx.compose.material3.ModalBottomSheet","StrokeCap":"androidx.compose.ui.graphics.StrokeCap","Size":"androidx.compose.ui.geometry.Size",
}
for f in sorted(files):
    s = open(f, encoding="utf-8").read()
    name = os.path.basename(f)
    imports = set(re.findall(r'^import ([\w.]+)', s, re.M))
    # 1. strings/fonts
    for m in set(re.findall(r'R\.string\.(\w+)', s)):
        if m not in strings: print(f"[{name}] MISSING string: {m}"); bad += 1
    for m in set(re.findall(r'R\.font\.(\w+)', s)):
        if m not in fonts: print(f"[{name}] MISSING font: {m}"); bad += 1
    # 2. icons
    for m in set(re.findall(r'Icons\.Rounded\.(\w+)', s)):
        if f"androidx.compose.material.icons.rounded.{m}" not in imports: print(f"[{name}] icon not imported: Rounded.{m}"); bad += 1
    for m in set(re.findall(r'Icons\.AutoMirrored\.Rounded\.(\w+)', s)):
        if f"androidx.compose.material.icons.automirrored.rounded.{m}" not in imports: print(f"[{name}] icon not imported: AutoMirrored.{m}"); bad += 1
    if "Icons." in s and "androidx.compose.material.icons.Icons" not in imports: print(f"[{name}] Icons not imported"); bad += 1
    # 3. balance
    body = re.sub(r'"(?:\\.|[^"\\\n])*"', '""', s)
    body = re.sub(r'//.*', '', body)
    for a, b in ("()", "{}", "[]"):
        if body.count(a) != body.count(b): print(f"[{name}] unbalanced {a}{b}: {body.count(a)} vs {body.count(b)}"); bad += 1
    # 4. common identifiers used but not imported
    code = re.sub(r'^import .*$', '', body, flags=re.M)
    for ident, path in COMMON.items():
        used = re.search(r'(?<![\w.])' + re.escape(ident) + r'(?=\s*[({.:<,)=\s])' if ident[0].isupper() else r'(?<![\w])\.?' + re.escape(ident) + r'\b', code)
        if not used: continue
        if path in imports: continue
        # defined in-package? (Theme.kt defines Pal etc.) skip names we define
        print(f"[{name}] maybe missing import: {path}"); bad += 1
print("problems:", bad)
