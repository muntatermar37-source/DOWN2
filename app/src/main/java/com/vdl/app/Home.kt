package com.vdl.app

import android.content.*
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.*
import androidx.compose.animation.core.animateFloat
import androidx.compose.ui.layout.onSizeChanged
import kotlinx.coroutines.launch
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.gestures.*
import androidx.compose.ui.unit.IntOffset
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import java.text.SimpleDateFormat
import java.util.*

fun copy(ctx: Context, text: String) {
    ctx.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("", text))
    android.widget.Toast.makeText(ctx, "تم النسخ", android.widget.Toast.LENGTH_SHORT).show()
}

@Composable
fun HomeScreen() {
    val ctx = LocalContext.current
    val tasks by Downloader.tasks.collectAsState()
    var link by Shared.link
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp))
                .background(movingBrush())
                .padding(20.dp), verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Default.CloudDownload, null, Modifier.size(44.dp), tint = Color.White)
            Spacer(Modifier.width(14.dp))
            Column {
                Text("تنزيل فيديو", fontSize = 24.sp, fontWeight = FontWeight.Bold, color = Color.White)
                Text("تيك توك • X • يوتيوب • إنستغرام", fontSize = 12.sp, color = Color.White)
            }
        }
                OutlinedTextField(link, { link = it }, Modifier.fillMaxWidth(), singleLine = true,
                    shape = RoundedCornerShape(30.dp), placeholder = { Text("ألصق الرابط هنا") },
                    trailingIcon = {
                        IconButton({
                            ctx.getSystemService(ClipboardManager::class.java).primaryClip
                                ?.getItemAt(0)?.text?.let { link = it.toString().trim() }
                        }) { Icon(Icons.Default.ContentPaste, null) }
                    })
                Button({ Downloader.enqueue(ctx, link.trim()); link = "" }, Modifier.fillMaxWidth().height(50.dp),
                    enabled = link.isNotBlank()) { Text("تنزيل بأعلى جودة") }
        tasks.reversed().forEach { t ->
            val p by androidx.compose.animation.core.animateFloatAsState(t.progress, label = "p")
            Card(Modifier.fillMaxWidth().pop()) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(t.title.ifBlank { t.url }, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    when (t.state) {
                        2 -> Text("✔ تم الحفظ", color = Green)
                        3 -> Text(t.msg, fontSize = 12.sp, color = Color(0xFFFF8A80))
                        else -> {
                            LinearProgressIndicator(progress = { p }, Modifier.fillMaxWidth())
                            Text(if (t.state == 0) "بالانتظار…" else "${(t.progress * 100).toInt()}%", fontSize = 12.sp)
                        }
                    }
                    TextButton({ Downloader.cancel(t.key) }) { Text(if (t.state < 2) "إلغاء التنزيل" else "إخفاء") }
                }
            }
        }
        val last = Store.library.collectAsState().value.sortedByDescending { it.date }.take(10)
        if (last.isNotEmpty()) Text("🕘 آخر التنزيلات", fontWeight = FontWeight.Bold, fontSize = 18.sp)
        val cols = (androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp / 180).coerceIn(2, 5)
        last.chunked(cols).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                row.forEach { v ->
                    Column(Modifier.weight(1f).pop()) {
                        Box(Modifier.fillMaxWidth().aspectRatio(9f / 16f).clip(RoundedCornerShape(20.dp))
                            .background(Card2).clickable { play(ctx, v.uri) }) {
                            AsyncImage(v.uri, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                            Icon(Icons.Default.PlayCircle, null, Modifier.align(Alignment.Center).size(52.dp), tint = Color.White)
                        }
                        Text(v.title, maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 12.sp)
                    }
                }
                repeat(cols - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
fun AlbumsScreen() {
    val ctx = LocalContext.current
    val lib by Store.library.collectAsState()
    var album by remember { mutableStateOf<String?>(null) }
    var menu by remember { mutableStateOf(false) }
    var create by remember { mutableStateOf(false) }
    if (create) {
        var name by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { create = false },
            title = { Text("ألبوم جديد") },
            text = { OutlinedTextField(name, { name = it }, singleLine = true, placeholder = { Text("اسم الألبوم") }) },
            confirmButton = { TextButton({ Albums.create(name); create = false }) { Text("إنشاء") } }
        )
    }
    if (menu) AlertDialog(
        onDismissRequest = { menu = false },
        title = { Text("حفظ نسخة بالاستوديو") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                (listOf("TikTok", "Instagram", "YouTube", "X", "Facebook") + lib.map { it.platform }).distinct().forEach { name ->
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(name, Modifier.weight(1f))
                        Switch(name !in Gallery.off.value, { Gallery.set(name, it) })
                    }
                }
            }
        },
        confirmButton = { TextButton({ menu = false }) { Text("تم") } }
    )
    var info by remember { mutableStateOf<LibItem?>(null) }
    val df = remember { SimpleDateFormat("yyyy/MM/dd HH:mm", Locale.US) }
    info?.let { v ->
        AlertDialog(
            onDismissRequest = { info = null },
            title = { Text("معلومات الفيديو") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(v.title)
                    Text("${v.platform} • ${df.format(Date(v.date))}", fontSize = 12.sp)
                    if (Albums.names.value.isNotEmpty()) {
                        Text("نقل إلى ألبوم:", fontWeight = FontWeight.Bold)
                        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            (listOf<String?>(null) + Albums.names.value).forEach { n ->
                                val label = n ?: v.platform
                                FilterChip(Albums.of(v) == label, { Albums.move(v, n) }, { Text(label) })
                            }
                        }
                    }
                    if (v.url.isNotBlank()) Text(v.url, color = Purple, modifier = Modifier.clickable {
                        runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(v.url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                    })
                }
            },
            confirmButton = { TextButton({ info = null }) { Text("إغلاق") } },
            dismissButton = {
                TextButton({
                    val u = Uri.parse(v.uri)
                    if (u.scheme == "file") java.io.File(u.path!!).delete()
                    else runCatching { ctx.contentResolver.delete(u, null, null) }
                    Store.removeLib(v.uri); info = null
                }) { Text("حذف من التطبيق", color = Color(0xFFC62828)) }
            }
        )
    }
    androidx.activity.compose.BackHandler(album != null) { album = null }
    LazyVerticalGrid(
        GridCells.Adaptive(160.dp), Modifier.fillMaxSize(), contentPadding = PaddingValues(12.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (album != null) IconButton({ album = null }) { Icon(Icons.Default.ArrowBack, null) }
                Box(Modifier.weight(1f)) { Header(album ?: "التنزيلات", Icons.Default.VideoLibrary) }
                if (album == null) IconButton({ create = true }) { Icon(Icons.Default.CreateNewFolder, "ألبوم جديد") }
                else if (album in Albums.names.value) IconButton({ Albums.delete(album!!); album = null }) { Icon(Icons.Default.FolderDelete, "حذف الألبوم") }
                IconButton({ menu = true }) { Icon(Icons.Default.MoreVert, null) }
            }
            }
        }
        if (album == null) items((Albums.names.value.associateWith { emptyList<LibItem>() } + lib.groupBy { Albums.of(it) }).toList(), key = { "a" + it.first }) { (name, list) ->
            Box(Modifier.pop().aspectRatio(1f).clip(RoundedCornerShape(20.dp)).background(Card2).clickable { album = name }) {
                AsyncImage(list.firstOrNull()?.uri, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                Text("📁 $name (${list.size})", Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                    .background(Color(0xCC1D1230)).padding(10.dp), color = Color.White, fontWeight = FontWeight.Bold)
            }
        }
        else items(lib.filter { Albums.of(it) == album }, key = { it.uri }) { v ->
            Column(Modifier.pop()) {
                Box(Modifier.fillMaxWidth().aspectRatio(9f / 16f).clip(RoundedCornerShape(18.dp))
                    .background(Card2).clickable { play(ctx, v.uri) }) {
                    AsyncImage(v.uri, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                    Icon(Icons.Default.PlayArrow, null, Modifier.align(Alignment.Center).size(48.dp), tint = Color.White)
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(v.title, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 13.sp)
                    IconButton({ info = v }) { Icon(Icons.Default.MoreVert, null) }
                }
            }
        }
    }
}

@Composable
fun SwipeAway(onGone: () -> Unit, content: @Composable () -> Unit) {
    val x = remember { androidx.compose.animation.core.Animatable(0f) }
    val scope = rememberCoroutineScope()
    var width by remember { mutableFloatStateOf(1000f) }
    Box(Modifier.fillMaxWidth().onSizeChanged { width = it.width.toFloat() }) {
        if (x.value != 0f) Box(Modifier.matchParentSize().clip(RoundedCornerShape(20.dp)).background(Color(0xFFB3261E)),
            contentAlignment = Alignment.Center) { Icon(Icons.Default.Delete, null, tint = Color.White) }
        Box(Modifier.offset { IntOffset(x.value.toInt(), 0) }.draggable(
            rememberDraggableState { d -> scope.launch { x.snapTo(x.value + d) } }, Orientation.Horizontal,
            reverseDirection = true,
            onDragStopped = { v ->
                if (kotlin.math.abs(x.value) > width * 0.3f || kotlin.math.abs(v) > 2500f) {
                    x.animateTo(if (x.value > 0) width else -width)
                    onGone()
                } else x.animateTo(0f)
            }
        )) { content() }
    }
}

@Composable
fun NotesScreen() {
    val ctx = LocalContext.current
    val notes by Notes.list.collectAsState()
    var app by remember { mutableStateOf<String?>(null) }
    val df = remember { SimpleDateFormat("MM/dd HH:mm", Locale.US) }
    Column(Modifier.fillMaxSize().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        var ask by remember { mutableStateOf(false) }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) { Header("الإشعارات", Icons.Default.NotificationsActive) }
            TextButton({ ask = true }, enabled = notes.isNotEmpty()) { Text("مسح الكل") }
        }
        if (ask) AlertDialog(
            onDismissRequest = { ask = false },
            title = { Text("مسح كل الإشعارات؟") },
            confirmButton = { TextButton({ Notes.clear(); ask = false }) { Text("مسح") } },
            dismissButton = { TextButton({ ask = false }) { Text("إلغاء") } }
        )
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            (listOf<String?>(null) + notes.map { it.app }.distinct()).forEach { p ->
                FilterChip(app == p, { app = p }, { Text(p ?: "الكل") })
            }
        }
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(notes.filter { app == null || it.app == app }, key = { "${it.time}${it.app}${it.title}${it.text}".hashCode().toString() + it.time }) { n ->
                SwipeAway({ Notes.remove(n) }) {
                    Card(Modifier.fillMaxWidth().clickable { copy(ctx, n.title + "\n" + n.text) }) {
                        Column(Modifier.padding(10.dp)) {
                            Text("${n.app} • ${df.format(Date(n.time))}" + if (n.from.isNotBlank()) " • 📱 ${n.from}" else "", fontSize = 11.sp, color = Purple)
                            Text(n.title, fontWeight = FontWeight.Bold)
                            Text(n.text, fontSize = 13.sp)
                            if (n.img.isNotBlank()) AsyncImage(java.io.File(n.img), null,
                                Modifier.fillMaxWidth().heightIn(max = 260.dp).clip(RoundedCornerShape(12.dp)),
                                contentScale = ContentScale.Fit)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun NoteSettings() {
    val ctx = LocalContext.current
    val on by Notes.blocked.collectAsState()
    var show by remember { mutableStateOf(false) }
    OutlinedButton({ ctx.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) }, Modifier.fillMaxWidth()) {
        Text("إذن الوصول للإشعارات")
    }
    var code by remember { mutableStateOf(Sync.prefs(ctx).getString("code", "") ?: "") }
    OutlinedTextField(code, { code = it.trim() }, Modifier.fillMaxWidth(), singleLine = true,
        label = { Text("رمز الربط (8 خانات أو أكثر، نفسه بالجهازين)") })
    Button({
        Sync.prefs(ctx).edit().putString("code", code).apply()
        android.service.notification.NotificationListenerService.requestRebind(ComponentName(ctx, NoteService::class.java))
        android.widget.Toast.makeText(ctx, "انحفظ. طفّي إذن الإشعارات وشغّله مرة ثانية", android.widget.Toast.LENGTH_LONG).show()
    }, Modifier.fillMaxWidth(), enabled = code.isEmpty() || code.length >= 8) { Text("حفظ رمز الربط") }
    OutlinedButton({ show = true }, Modifier.fillMaxWidth()) { Text("اختيار تطبيقات الإشعارات") }
    if (show) {
        val apps = remember {
            val pm = ctx.packageManager
            pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
                .map { it.activityInfo.packageName to it.loadLabel(pm).toString() }
                .distinctBy { it.first }.sortedBy { it.second.lowercase() }
        }
        AlertDialog(
            onDismissRequest = { show = false },
            title = { Text("اختر التطبيقات") },
            text = {
                LazyColumn(Modifier.height(400.dp)) {
                    items(apps, key = { it.first }) { (pkg, label) ->
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text(label, Modifier.weight(1f))
                            Switch(pkg !in on, { Notes.toggle(pkg) })
                        }
                    }
                }
            },
            confirmButton = { TextButton({ show = false }) { Text("تم") } }
        )
    }
}

@Composable
fun Header(title: String, icon: androidx.compose.ui.graphics.vector.ImageVector) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(46.dp).clip(RoundedCornerShape(15.dp))
            .background(androidx.compose.ui.graphics.Brush.linearGradient(listOf(Color(0xFF9D6BFF), Color(0xFF5B35A8)))),
            contentAlignment = Alignment.Center) { Icon(icon, null, tint = Color.White) }
        Spacer(Modifier.width(12.dp))
        Text(title, fontSize = 26.sp, fontWeight = FontWeight.ExtraBold)
    }
}

@Composable
fun movingBrush(): androidx.compose.ui.graphics.Brush {
    val t = androidx.compose.animation.core.rememberInfiniteTransition(label = "bg")
    val x by t.animateFloat(0f, 900f, androidx.compose.animation.core.infiniteRepeatable(
        androidx.compose.animation.core.tween(4000), androidx.compose.animation.core.RepeatMode.Reverse), label = "x")
    return androidx.compose.ui.graphics.Brush.linearGradient(
        listOf(Color(0xFF8E5BF0), Color(0xFFD062B8), Color(0xFF4B3475)),
        start = androidx.compose.ui.geometry.Offset(x, 0f), end = androidx.compose.ui.geometry.Offset(x + 700f, 400f))
}
