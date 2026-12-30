package com.vdl.app

import android.content.Context
import androidx.compose.runtime.mutableStateOf
import org.json.JSONObject

/** ألبومات المستخدم: أسماؤها، وأي فيديو في أي ألبوم */
object Albums {
    private fun sp() = App.instance.getSharedPreferences("albums", Context.MODE_PRIVATE)
    val names by lazy { mutableStateOf(sp().getStringSet("names", emptySet())!!.toSet()) }
    private val map by lazy {
        val o = JSONObject(sp().getString("map", "{}")!!)
        mutableStateOf(o.keys().asSequence().associateWith { o.getString(it) })
    }
    fun of(v: LibItem) = map.value[v.uri] ?: v.platform
    private fun save() {
        sp().edit().putStringSet("names", names.value).putString("map", JSONObject(map.value as Map<*, *>).toString()).apply()
    }
    fun create(name: String) { if (name.isNotBlank()) { names.value = names.value + name.trim(); save() } }
    fun move(v: LibItem, album: String?) {
        map.value = if (album == null) map.value - v.uri else map.value + (v.uri to album)
        save()
    }
    fun delete(name: String) {
        names.value = names.value - name
        map.value = map.value.filterValues { it != name }
        save()
    }
}
