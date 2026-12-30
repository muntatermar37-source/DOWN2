package com.vdl.app

import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.compose.animation.*
import androidx.compose.animation.core.tween
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalConfiguration
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.background
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.clickable
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.yausername.youtubedl_android.YoutubeDL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import java.io.File

object Shared {
    val link = mutableStateOf("")
    val tab = mutableIntStateOf(0)
}

class MainActivity : ComponentActivity() {
    override fun onResume() {
        super.onResume()
        if (Lock.expired()) Lock.locked.value = true
    }
    override fun onPause() { super.onPause(); Lock.touch() }
    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == 77 && resultCode == RESULT_OK) { Lock.left = System.currentTimeMillis(); Lock.locked.value = false }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        handleIntent(intent)
        androidx.core.view.WindowCompat.getInsetsController(window, window.decorView).isAppearanceLightStatusBars = false
        if (android.os.Build.VERSION.SDK_INT >= 33) requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 1)
        setContent { AppRoot() }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    private fun handleIntent(i: Intent?) {
        if (i?.action == Intent.ACTION_SEND) {
            val t = i.getStringExtra(Intent.EXTRA_TEXT) ?: return
            Regex("https?://\\S+").find(t)?.value?.let {
                Shared.link.value = it
                Shared.tab.intValue = 0
            }
        }
    }
}

val Bg = Color(0xFF1D1230)
val Card2 = Color(0xFF33234F)
val Purple = Color(0xFFB794F6)
val Green = Color(0xFF1FA463)

@Composable
fun AppRoot() {
    val scheme = darkColorScheme(
        primary = Purple, onPrimary = Color(0xFF1D1230), background = Bg, surface = Color(0xFF26193D),
        surfaceVariant = Card2, onBackground = Color(0xFFF1EAFF), onSurface = Color(0xFFF1EAFF),
        secondaryContainer = Color(0xFF4B3475)
    )
    val items = listOf(
        "الرئيسية" to Icons.Default.Home,
        "ريلز" to Icons.Default.Slideshow,
        "التنزيلات" to Icons.Default.VideoLibrary,
        "الإشعارات" to Icons.Default.Notifications,
        "الإعدادات" to Icons.Default.Settings
    )
    MaterialTheme(colorScheme = scheme, shapes = Shapes(small = RoundedCornerShape(14.dp), medium = RoundedCornerShape(20.dp))) {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
            val wide = LocalConfiguration.current.screenWidthDp >= 600
            val reelsCtx = androidx.compose.ui.platform.LocalContext.current
            if (Lock.locked.value) Surface(Modifier.fillMaxSize(), color = Bg) { LockScreen() }
            else Row(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF2B1850), Bg)))) {
                if (wide) NavigationRail(containerColor = Color(0xFF26193D)) {
                    Spacer(Modifier.weight(1f))
                    items.forEachIndexed { i, (label, icon) ->
                        NavigationRailItem(Shared.tab.intValue == i, { if (i == 1) openReels(reelsCtx) else Shared.tab.intValue = i },
                            icon = { Icon(icon, null) }, label = { Text(label) })
                    }
                    Spacer(Modifier.weight(1f))
                }
                Scaffold(
                    modifier = Modifier.weight(1f),
                    containerColor = Color.Transparent,
                    contentColor = Color(0xFFF1EAFF),
                    bottomBar = {
                        if (!wide) NavigationBar(Modifier.clip(RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp))) {
                            items.forEachIndexed { i, (label, icon) ->
                                NavigationBarItem(
                                    selected = Shared.tab.intValue == i,
                                    onClick = { if (i == 1) openReels(reelsCtx) else Shared.tab.intValue = i },
                                    icon = { Icon(icon, null) },
                                    label = { Text(label, fontSize = 10.sp, maxLines = 1) }
                                )
                            }
                        }
                    }
                ) { pad ->
                    Box(Modifier.padding(pad).fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                        AnimatedContent(
                            Shared.tab.intValue, Modifier.widthIn(max = 1000.dp), label = "tab",
                            transitionSpec = { (fadeIn(tween(300)) + slideInVertically { it / 12 }) togetherWith fadeOut(tween(150)) }
                        ) { tab ->
                            when (tab) {
                                0 -> HomeScreen()
                                                                2 -> AlbumsScreen()
                                3 -> NotesScreen()
                                else -> SettingsScreen()
                            }
                        }
                    }
                }
            }
        }
    }
}

fun play(ctx: Context, uri: String) {
    ctx.startActivity(Intent(ctx, PlayerActivity::class.java).setData(Uri.parse(uri)))
}

fun fmtDur(s: Int) = "%d:%02d".format(s / 60, s % 60)

@Composable
fun SettingsScreen() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var rel by remember { mutableStateOf<Updater.Rel?>(null) }
    var appMsg by remember { mutableStateOf("") }
    var engMsg by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var prog by remember { mutableFloatStateOf(0f) }
    var engine by remember { mutableStateOf("-") }
       
        val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            engMsg = try {
                ctx.contentResolver.openInputStream(uri)!!.use { i ->
                    File(ctx.filesDir, "cookies.txt").outputStream().use { o -> i.copyTo(o) }
                }
                "تم استيراد الكوكيز ✔"
            } catch (e: Exception) { "فشل: ${e.message}" }
        }
    }

    LaunchedEffect(Unit) {
        engine = withContext(Dispatchers.IO) {
            runCatching { YoutubeDL.getInstance().version(ctx) }.getOrNull() ?: "-"
        }
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Header("الإعدادات", Icons.Default.Settings)

        Card(colors = CardDefaults.cardColors(containerColor = Card2)) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("تحديث التطبيق", fontWeight = FontWeight.Bold)
                Text("الإصدار الحالي: ${BuildConfig.VERSION_NAME}", fontSize = 13.sp, color = Color.Gray)
                if (appMsg.isNotBlank()) Text(appMsg, fontSize = 13.sp)
                if (prog > 0f && prog < 1f) LinearProgressIndicator(progress = { prog }, modifier = Modifier.fillMaxWidth())
                Button(enabled = !busy, onClick = {
                    scope.launch {
                        busy = true; prog = 0f
                        try {
                            val r = rel ?: Updater.latest().also { rel = it }
                            if (r == null) {
                                appMsg = "ماكو إصدار منشور على GitHub"
                            } else if (r.code <= BuildConfig.VERSION_CODE) {
                                appMsg = "أنت على آخر إصدار ✔"
                            } else {
                                appMsg = "جاري تنزيل الإصدار ${r.code}…"
                                val f = Updater.download(ctx, r) { prog = it }
                                appMsg = "جاري التثبيت…"
                                Updater.install(ctx, f)
                            }
                        } catch (e: Exception) {
                            appMsg = "فشل: ${e.message}"
                        }
                        busy = false
                    }
                }, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Default.SystemUpdate, null); Spacer(Modifier.width(8.dp)); Text("فحص وتحديث التطبيق")
                }
            }
        }

        Card(colors = CardDefaults.cardColors(containerColor = Card2)) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("محرك التحميل (yt-dlp)", fontWeight = FontWeight.Bold)
                Text("النسخة: $engine", fontSize = 13.sp, color = Color.Gray)
                Text("إذا موقع وقف يحمّل، حدّث المحرك — بدون ما تعيد بناء التطبيق.", fontSize = 12.sp, color = Color.Gray)
                if (engMsg.isNotBlank()) Text(engMsg, fontSize = 13.sp)
                Button(enabled = !busy, onClick = {
                    scope.launch {
                        busy = true; engMsg = "جاري تحديث المحرك…"
                        engMsg = try {
                            withContext(Dispatchers.IO) {
                                val r = YoutubeDL.getInstance().updateYoutubeDL(ctx)
                                engine = YoutubeDL.getInstance().version(ctx) ?: "-"
                                "تم الفحص ✔ ($r)"
                            }
                        } catch (e: Exception) { "فشل: ${e.message}" }
                        busy = false
                    }
                }, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Default.Refresh, null); Spacer(Modifier.width(8.dp)); Text("تحديث المحرك")
                }
            }
        }
                OutlinedButton(onClick = { picker.launch(arrayOf("*/*")) }, modifier = Modifier.fillMaxWidth()) {
            Text("استيراد كوكيز تيك توك (cookies.txt)")
        }
            LockSetting()
            NoteSettings()
            Text("المستودع: ${BuildConfig.REPO}", fontSize = 12.sp, color = Color.Gray)
        }
    }

fun openReels(ctx: Context) {
    if (Store.library.value.isEmpty()) android.widget.Toast.makeText(ctx, "نزّل فيديو أولاً", android.widget.Toast.LENGTH_SHORT).show()
    else reels(ctx, Store.library.value)
}
