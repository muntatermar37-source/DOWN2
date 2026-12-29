package com.vdl.app

import android.content.*
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.*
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
    val lib by Store.library.collectAsState()
    var link by Shared.link
    val df = remember { SimpleDateFormat("yyyy/MM/dd HH:mm", Locale.US) }
    LazyVerticalGrid(
        GridCells.Fixed(2), Modifier.fillMaxSize(), contentPadding = PaddingValues(12.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item(span = { GridItemSpan(2) }) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("منزّلاتي", fontSize = 28.sp, fontWeight = FontWeight.Bold)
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
            }
        }
        items(tasks.filter { it.state != 2 }.reversed(), key = { it.key }, span = { GridItemSpan(2) }) { t ->
            Card {
                Column(Modifier.padding(12.dp)) {
                    Text(t.title.ifBlank { t.url }, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (t.state == 3) Text(t.msg, fontSize = 12.sp, color = Color(0xFFFF6B6B))
                    else LinearProgressIndicator(progress = { t.progress }, Modifier.fillMaxWidth())
                }
            }
        }
        items(lib, key = { it.uri }) { v ->
            Column {
                Box(Modifier.fillMaxWidth().aspectRatio(9f / 16f).clip(RoundedCornerShape(18.dp))
                    .background(Card2).clickable { play(ctx, v.uri) }) {
                    AsyncImage(v.uri, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                    Icon(Icons.Default.PlayArrow, null, Modifier.align(Alignment.Center).size(48.dp), tint = Color.White)
                    IconButton({
                        try { ctx.contentResolver.delete(Uri.parse(v.uri), null, null) } catch (_: Exception) { }
                        Store.removeLib(v.uri)
                    }, Modifier.align(Alignment.TopEnd)) { Icon(Icons.Default.Delete, null, tint = Color.White) }
                }
                Text(v.title, maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 13.sp)
                Text("${v.platform} • ${df.format(Date(v.date))}", fontSize = 11.sp, color = Color.Gray)
                if (v.url.isNotBlank()) Text("🔗 " + v.url.substringAfter("://").removePrefix("www.").take(22) + "…",
                    fontSize = 11.sp, color = Purple, maxLines = 1, modifier = Modifier.clickable { copy(ctx, v.url) })
            }
        }
    }
}

@Composable
fun NotesScreen() {
    val ctx = LocalContext.current
    val notes by Notes.list.collectAsState()
    var q by remember { mutableStateOf("") }
    val df = remember { SimpleDateFormat("MM/dd HH:mm", Locale.US) }
    Column(Modifier.fillMaxSize().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("الإشعارات المحفوظة", fontSize = 24.sp, fontWeight = FontWeight.Bold)
        Row {
            Button({ ctx.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) }) { Text("إذن الوصول") }
            TextButton({ Notes.clear() }) { Text("مسح الكل") }
        }
        OutlinedTextField(q, { q = it }, Modifier.fillMaxWidth(), singleLine = true, placeholder = { Text("بحث") })
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(notes.filter { q.isBlank() || "${it.app} ${it.title} ${it.text}".contains(q, true) }) { n ->
                Card(Modifier.fillMaxWidth().clickable { copy(ctx, n.title + "\n" + n.text) }) {
                    Column(Modifier.padding(10.dp)) {
                        Text("${n.app} • ${df.format(Date(n.time))}", fontSize = 11.sp, color = Purple)
                        Text(n.title, fontWeight = FontWeight.Bold)
                        Text(n.text, fontSize = 13.sp)
                    }
                }
            }
        }
    }
}
