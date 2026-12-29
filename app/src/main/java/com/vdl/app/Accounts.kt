package com.vdl.app

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

fun parseAccount(input: String): Account? {
    val m = Regex("@([A-Za-z0-9._]+)").find(input)
    val name = (m?.groupValues?.get(1) ?: input.trim().removePrefix("@")).trim()
    if (name.isEmpty() || name.contains(" ") || name.contains("/")) return null
    return Account(name, "https://www.tiktok.com/@$name", 0)
}

suspend fun resolveLink(input: String): String = withContext(Dispatchers.IO) {
    val link = Regex("https?://\\S+").find(input)?.value ?: return@withContext input
    if ("@" in link) return@withContext link
    runCatching {
        val c = java.net.URL(link).openConnection() as java.net.HttpURLConnection
        c.setRequestProperty("User-Agent", "Mozilla/5.0")
        c.connectTimeout = 15000
        c.readTimeout = 15000
        c.responseCode
        c.url.toString().also { c.disconnect() }
    }.getOrDefault(link)
}

@Composable
fun AccountsScreen() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val accounts by Store.accounts.collectAsState()
    val lib by Store.library.collectAsState()
    val tasks by Downloader.tasks.collectAsState()
    var selected by remember { mutableStateOf<String?>(null) }
    var showAdd by remember { mutableStateOf(false) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var filter by remember { mutableIntStateOf(0) }
    var ver by remember { mutableIntStateOf(0) }
    val df = remember { SimpleDateFormat("yyyy/MM/dd HH:mm", Locale.US) }

    val acc = accounts.find { it.name == selected } ?: accounts.firstOrNull()
    val videos = remember(acc?.name, acc?.updated, ver) { acc?.let { Store.videosOf(it.name) } ?: emptyList() }
    val done = lib.associateBy { it.vid }
    val remaining = videos.filter { done[it.id] == null }
    val shown = when (filter) {
        1 -> videos.filter { done[it.id] != null }
        2 -> remaining
        else -> videos
    }

    var fetching by remember { mutableStateOf<String?>(null) }
    var count by remember { mutableIntStateOf(0) }
    var peek by remember { mutableStateOf(false) }
    fun refresh(a: Account) {
        selected = a.name; count = 0; peek = false; error = null
        fetching = null; loading = true
        scope.launch {
            // الطريقة الأولى yt-dlp، وإذا فشلت الصفحة المخفية
            runCatching { Downloader.fetchAccount("https://www.tiktok.com/@${a.name}") }
                .onSuccess { Store.saveVideos(a, it); loading = false }
                .onFailure { fetching = a.name }
        }
    }

    if (showAdd) {
        var text by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAdd = false },
            title = { Text("إضافة حساب تيك توك") },
            text = {
                OutlinedTextField(text, { text = it }, label = { Text("الرابط أو @اسم_المستخدم") }, singleLine = true)
            },
            confirmButton = {
                TextButton(onClick = {
                    showAdd = false
                    error = null
                    scope.launch {
                        val a = parseAccount(resolveLink(text.trim()))
                        if (a != null) { Store.addAccount(a); selected = a.name; refresh(a) }
                        else error = "ما عرفت الحساب. اكتب @اسم_المستخدم"
                    }
                }) { Text("إضافة") }
            },
            dismissButton = { TextButton(onClick = { showAdd = false }) { Text("إلغاء") } }
        )
    }

    Box(Modifier.fillMaxSize()) {
    fetching?.let { n ->
        key(n) { TikFetch(n, { count = it }) { fetching = null; loading = false; peek = false } }
    }
    if (peek) Button(onClick = { peek = false }, modifier = Modifier.align(Alignment.BottomCenter).padding(16.dp)) { Text("رجوع") }
    else Surface(Modifier.fillMaxSize(), color = Bg) {
    LazyVerticalGrid(
        columns = GridCells.Adaptive(160.dp), modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(14.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item(span = { androidx.compose.foundation.lazy.grid.GridItemSpan(2) }) {
Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) { Text("🎵 تيك توك", fontSize = 26.sp, fontWeight = FontWeight.ExtraBold, color = Purple) }
            Button(onClick = { showAdd = true }) { Icon(Icons.Default.Add, null); Spacer(Modifier.width(4.dp)); Text("إضافة حساب") }
        }
        Spacer(Modifier.height(10.dp))
        LazyRow(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            items(accounts, key = { it.name }) { a ->
                val thumb = remember(a.name, a.updated) { Store.videosOf(a.name).firstOrNull()?.thumb }
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.clickable { selected = a.name }) {
                    Box(
                        Modifier.size(64.dp).clip(CircleShape).background(Card2)
                            .border(if (a.name == acc?.name) 3.dp else 0.dp, Purple, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        if (!thumb.isNullOrBlank()) AsyncImage(thumb, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                        else Text(a.name.take(1).uppercase(), fontSize = 24.sp)
                    }
                    Text("@${a.name}", fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.width(70.dp))
                }
            }
        }
        Spacer(Modifier.height(12.dp))

        if (acc == null) {
            error?.let { Text(it, color = Color(0xFFFF6B6B)) }
            Text("أضف حساب تيك توك حتى تظهر فيديوهاته هنا", color = Color.Gray)
            return@Column
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("@${acc.name}", fontSize = 20.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            IconButton(onClick = { Store.removeAccount(acc.name); selected = null }) {
                Icon(Icons.Default.Delete, null, tint = Color(0xFFFF6B6B))
            }
        }
        val upd = if (acc.updated > 0) df.format(Date(acc.updated)) else "-"
        Text("${videos.size} فيديو • منزّل ${videos.size - remaining.size} • آخر تحديث $upd", fontSize = 12.sp, color = Color.Gray)
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Button(
                enabled = remaining.isNotEmpty(),
                onClick = { remaining.forEach { Downloader.enqueue(ctx, it.url, it.id, it.title) } }
            ) { Icon(Icons.Default.Download, null); Spacer(Modifier.width(4.dp)); Text("تنزيل الكل (${remaining.size})") }
            OutlinedButton(enabled = !loading, onClick = { refresh(acc) }) {
                if (loading) CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                else Icon(Icons.Default.Refresh, null, Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp)); Text("تحديث")
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(vertical = 6.dp)) {
            listOf("الكل", "المنزّلة", "غير المنزّلة").forEachIndexed { i, l ->
                FilterChip(selected = filter == i, onClick = { filter = i }, label = { Text(l, fontSize = 12.sp) })
            }
        }
        error?.let { Text(it, color = Color(0xFFFF6B6B), fontSize = 12.sp) }
        if (loading && fetching == null) LinearProgressIndicator(Modifier.fillMaxWidth())
        if (fetching != null) {
            LinearProgressIndicator(Modifier.fillMaxWidth())
            if (count >= 0) Text("جاري جلب الفيديوهات… $count", fontSize = 13.sp, color = Purple)
            else TextButton(onClick = { peek = true }) { Text("تيك توك ما رجّع شي. اضغط للتحقق") }
        }

        }
        }
            items(shown, key = { it.id }) { v ->
                val d = done[v.id]
                val busy = tasks.any { it.url == v.url && it.state < 2 }
                VideoCard(v, d, busy) {
                    if (d != null) play(ctx, d.uri) else Downloader.enqueue(ctx, v.url, v.id, v.title)
                }
            }
        }
        }
    }
}

@Composable
fun VideoCard(v: VideoEntry, done: LibItem?, busy: Boolean, onClick: () -> Unit) {
    Column(Modifier.pop()) {
        Box(
            Modifier.fillMaxWidth().aspectRatio(9f / 16f).clip(RoundedCornerShape(14.dp))
                .background(Card2).clickable(onClick = onClick)
        ) {
            val model: Any? = if (v.thumb.isNotBlank()) v.thumb else done?.uri
            if (model != null) AsyncImage(model, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            Box(Modifier.align(Alignment.TopEnd).padding(6.dp)) {
                when {
                    done != null -> Surface(color = Green, contentColor = Color.White, shape = RoundedCornerShape(50)) {
                        Row(Modifier.padding(horizontal = 8.dp, vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.PlayArrow, null, Modifier.size(14.dp)); Text("تشغيل", fontSize = 11.sp)
                        }
                    }
                    busy -> CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp)
                    else -> Surface(color = Color(0x99000000), contentColor = Color.White, shape = CircleShape) {
                        Icon(Icons.Default.Download, null, Modifier.padding(6.dp).size(18.dp))
                    }
                }
            }
            if (v.duration > 0) Surface(
                color = Color(0x99000000), contentColor = Color.White, shape = RoundedCornerShape(8.dp),
                modifier = Modifier.align(Alignment.BottomStart).padding(6.dp)
            ) { Text(fmtDur(v.duration), fontSize = 11.sp, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)) }
        }
        Text(v.title.ifBlank { "(بدون وصف)" }, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, color = Color.Gray)
    }
}
