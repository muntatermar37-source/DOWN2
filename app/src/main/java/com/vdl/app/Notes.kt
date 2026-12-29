package com.vdl.app

import android.content.*
import android.net.Uri
import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import kotlinx.coroutines.flow.MutableStateFlow
import org.json.JSONArray
import org.json.JSONObject

data class Note(val app: String, val title: String, val text: String, val time: Long)

object Notes {
    val list = MutableStateFlow<List<Note>>(emptyList())
    private var sp: SharedPreferences? = null
    fun init(c: Context) {
        sp = c.getSharedPreferences("notes", Context.MODE_PRIVATE)
        val a = JSONArray(sp!!.getString("n", "[]"))
        allowed.value = sp!!.getStringSet("on", emptySet())!!.toSet()
        list.value = (0 until a.length()).map { a.getJSONObject(it) }
            .map { Note(it.getString("a"), it.getString("t"), it.getString("x"), it.getLong("d")) }
    }
    private fun set(l: List<Note>) {
        list.value = l
        sp?.edit()?.putString("n", JSONArray(l.map {
            JSONObject().put("a", it.app).put("t", it.title).put("x", it.text).put("d", it.time)
        }).toString())?.apply()
    }
    fun add(n: Note) {
        val last = list.value.firstOrNull()
        if (last?.app == n.app && last.title == n.title && last.text == n.text) return
        set((listOf(n) + list.value).take(1000))
    }
    fun clear() = set(emptyList())
    fun remove(n: Note) = set(list.value - n)
    val allowed = MutableStateFlow<Set<String>>(emptySet())
    fun toggle(p: String) {
        allowed.value = if (p in allowed.value) allowed.value - p else allowed.value + p
        sp?.edit()?.putStringSet("on", allowed.value)?.apply()
    }
}

class NoteService : NotificationListenerService() {
    override fun onNotificationPosted(s: StatusBarNotification) {
        if (s.packageName == packageName || s.isOngoing || s.packageName !in Notes.allowed.value) return
        val e = s.notification.extras
        val title = e.getCharSequence(Notification.EXTRA_TITLE)?.toString() ?: ""
        val text = (e.getCharSequence(Notification.EXTRA_BIG_TEXT) ?: e.getCharSequence(Notification.EXTRA_TEXT))?.toString() ?: ""
        if (title.isBlank() && text.isBlank()) return
        val app = runCatching {
            packageManager.getApplicationLabel(packageManager.getApplicationInfo(s.packageName, 0)).toString()
        }.getOrDefault(s.packageName)
        Notes.add(Note(app, title, text, s.postTime))
    }
}
