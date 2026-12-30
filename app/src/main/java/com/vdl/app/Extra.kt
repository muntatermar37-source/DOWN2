package com.vdl.app

import android.app.Activity
import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

private fun sp() = App.instance.getSharedPreferences("extra", Context.MODE_PRIVATE)

/** الألبومات التي لا تُنسخ إلى الاستوديو */
object Gallery {
    val off by lazy { mutableStateOf(sp().getStringSet("noGallery", emptySet())!!.toSet()) }
    fun set(album: String, on: Boolean) {
        off.value = if (on) off.value - album else off.value + album
        sp().edit().putStringSet("noGallery", off.value).apply()
    }
}

object Lock {
    var left = 0L
    val locked = mutableStateOf(false)
    var enabled: Boolean
        get() = sp().getBoolean("lock", false)
        set(v) { sp().edit().putBoolean("lock", v).apply() }
    fun expired() = enabled && System.currentTimeMillis() - left > 30_000
    fun touch() { if (!locked.value) left = System.currentTimeMillis() }
    fun ask(a: Activity) {
        val i = a.getSystemService(KeyguardManager::class.java).createConfirmDeviceCredentialIntent("فتح التطبيق", null)
        if (i == null) locked.value = false else a.startActivityForResult(i, 77)
    }
}

@Composable
fun LockScreen() {
    val a = LocalContext.current as Activity
    LaunchedEffect(Unit) { Lock.ask(a) }
    Column(Modifier.fillMaxSize(), Arrangement.Center, Alignment.CenterHorizontally) {
        Icon(Icons.Default.Fingerprint, null, Modifier.size(96.dp), tint = Purple)
        Button({ Lock.ask(a) }) { Text("فتح القفل") }
    }
}

@Composable
fun LockSetting() {
    val ctx = LocalContext.current
    var on by remember { mutableStateOf(Lock.enabled) }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text("قفل بالبصمة", Modifier.weight(1f))
        Switch(on, {
            if (it && !ctx.getSystemService(KeyguardManager::class.java).isDeviceSecure)
                android.widget.Toast.makeText(ctx, "فعّل قفل الشاشة بالنقال أولاً", android.widget.Toast.LENGTH_LONG).show()
            else { on = it; Lock.enabled = it; Lock.left = System.currentTimeMillis() }
        })
    }
}

fun reels(ctx: Context, items: List<LibItem>) {
    if (items.isEmpty()) return
    val list = ArrayList(items.shuffled().map { it.uri })
    ctx.startActivity(Intent(ctx, PlayerActivity::class.java)
        .setData(android.net.Uri.parse(list[0])).putStringArrayListExtra("list", list))
}
