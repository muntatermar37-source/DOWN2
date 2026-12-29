package com.vdl.app

import android.content.*
import android.net.Uri
import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import kotlinx.coroutines.flow.MutableStateFlow
import org.json.JSONArray
import org.json.JSONObject

data class Note(val app: String, val title: String, val text: String, val time: Long, val img: String = "", val from: String = "")

object Notes {
    val list = MutableStateFlow<List<Note>>(emptyList())
    private var sp: SharedPreferences? = null
    fun init(c: Context) {
        sp = c.getSharedPreferences("notes", Context.MODE_PRIVATE)
        val a = JSONArray(sp!!.getString("n", "[]"))
        blocked.value = sp!!.getStringSet("off", emptySet())!!.toSet()
        list.value = (0 until a.length()).map { a.getJSONObject(it) }
            .map { Note(it.getString("a"), it.getString("t"), it.getString("x"), it.getLong("d"), it.optString("i"), it.optString("f")) }
    }
    private fun set(l: List<Note>) {
        (list.value.map { it.img } - l.map { it.img }.toSet()).filter { it.isNotBlank() }.forEach { java.io.File(it).delete() }
        list.value = l
        sp?.edit()?.putString("n", JSONArray(l.map {
            JSONObject().put("a", it.app).put("t", it.title).put("x", it.text).put("d", it.time).put("i", it.img).put("f", it.from)
        }).toString())?.apply()
    }
    @Synchronized fun merge(n: Note) {
        if (list.value.any { it.time == n.time && it.app == n.app && it.title == n.title && it.text == n.text }) {
            if (n.img.isNotBlank()) java.io.File(n.img).delete()
            return
        }
        set((listOf(n) + list.value).sortedByDescending { it.time }.take(1000))
    }
    @Synchronized fun add(n: Note) {
        val last = list.value.firstOrNull()
        if (last?.app == n.app && last.title == n.title && last.text == n.text && (n.img.isBlank() || last.img.isNotBlank())) {
            if (n.img.isNotBlank()) java.io.File(n.img).delete()
            return
        }
        set((listOf(n) + list.value).take(1000))
    }
    fun clear() = set(emptyList())
    fun remove(n: Note) = set(list.value - n)
    val blocked = MutableStateFlow<Set<String>>(emptySet())
    fun toggle(p: String) {
        blocked.value = if (p in blocked.value) blocked.value - p else blocked.value + p
        sp?.edit()?.putStringSet("off", blocked.value)?.apply()
    }
}

class NoteService : NotificationListenerService() {
    override fun onListenerConnected() {
        val nm = getSystemService(android.app.NotificationManager::class.java)
        nm.createNotificationChannel(android.app.NotificationChannel("sync", "المزامنة", android.app.NotificationManager.IMPORTANCE_MIN))
        if (!Sync.prefs(this).getString("code", "").isNullOrEmpty())
            nm.notify(7, Notification.Builder(this, "sync").setSmallIcon(android.R.drawable.stat_notify_sync)
                .setContentTitle("مزامنة الإشعارات شغالة").setOngoing(true).build())
        else nm.cancel(7)
        Sync.start(this)
    }

    override fun onListenerDisconnected() {
        Sync.stop()
        getSystemService(android.app.NotificationManager::class.java).cancel(7)
    }

    override fun onNotificationPosted(s: StatusBarNotification) {
        if (s.packageName == packageName || s.isOngoing || s.packageName in Notes.blocked.value) return
        val e = s.notification.extras
        val title = e.getCharSequence(Notification.EXTRA_TITLE)?.toString() ?: ""
        val text = (e.getCharSequence(Notification.EXTRA_BIG_TEXT) ?: e.getCharSequence(Notification.EXTRA_TEXT))?.toString() ?: ""
        if (title.isBlank() && text.isBlank()) return
        val app = runCatching {
            packageManager.getApplicationLabel(packageManager.getApplicationInfo(s.packageName, 0)).toString()
        }.getOrDefault(s.packageName)
        @Suppress("DEPRECATION")
        val bmp = runCatching {
            e.getParcelable<android.graphics.Bitmap>(Notification.EXTRA_PICTURE)
                ?: if (android.os.Build.VERSION.SDK_INT >= 31)
                    (e.getParcelable<android.graphics.drawable.Icon>(Notification.EXTRA_PICTURE_ICON)
                        ?.loadDrawable(this) as? android.graphics.drawable.BitmapDrawable)?.bitmap
                else null
        }.getOrNull()
        val img = if (bmp == null) "" else runCatching {
            val f = java.io.File(filesDir, "noteimg").apply { mkdirs() }.resolve("${java.util.UUID.randomUUID()}.jpg")
            f.outputStream().use { bmp.compress(android.graphics.Bitmap.CompressFormat.JPEG, 90, it) }
            f.absolutePath
        }.getOrDefault("")
        Notes.add(Note(app, title, text, s.postTime, img))
        Sync.poke(this)
    }
}
