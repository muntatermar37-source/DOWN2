package com.vdl.app

import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.animation.core.*
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.viewinterop.AndroidView
import kotlinx.coroutines.delay
import org.json.JSONArray

/** حركة ظهور للبطاقات */
fun Modifier.pop(): Modifier = composed {
    val a = remember { Animatable(0f) }
    LaunchedEffect(Unit) { a.animateTo(1f, spring(dampingRatio = 0.65f, stiffness = 300f)) }
    graphicsLayer { scaleX = 0.8f + 0.2f * a.value; scaleY = scaleX; alpha = a.value.coerceIn(0f, 1f) }
}

/** يجمع فيديوهات الحساب من صفحة مخفية داخل التطبيق */
@Composable
fun TikFetch(name: String, onCount: (Int) -> Unit, onDone: () -> Unit) {
    var web by remember { mutableStateOf<WebView?>(null) }
    AndroidView(modifier = Modifier.fillMaxSize(), factory = { c ->
        WebView(c).apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.userAgentString = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) Chrome/124.0 Safari/537.36"
            webViewClient = WebViewClient()
            loadUrl("https://www.tiktok.com/@$name")
            web = this
        }
    }, onRelease = { it.destroy() })

    LaunchedEffect(web) {
        val w = web ?: return@LaunchedEffect
        val js = """(function(){window.scrollTo(0,document.body.scrollHeight);return Array.from(document.querySelectorAll('a[href*="/video/"]')).map(function(a){var i=a.querySelector('img');return [a.href,i?i.src:'',i?i.alt:'']})})()"""
        val found = LinkedHashMap<String, VideoEntry>()
        var saved = 0
        var idle = 0
        while (found.isEmpty() || idle < 8) {
            delay(2000)
            w.evaluateJavascript(js) { r ->
                runCatching {
                    val a = JSONArray(r)
                    for (i in 0 until a.length()) {
                        val x = a.getJSONArray(i)
                        val url = x.getString(0)
                        val id = url.substringAfter("/video/").takeWhile { it.isDigit() }
                        if (id.isNotEmpty() && url.contains("/@$name/", true))
                            found[id] = VideoEntry(id, url, x.getString(2), 0, x.getString(1))
                    }
                }
            }
            if (found.size > saved) {
                saved = found.size
                idle = 0
                Store.accounts.value.find { it.name == name }?.let { Store.saveVideos(it, found.values.toList()) }
                onCount(saved)
            } else idle++
            if (found.isEmpty() && idle == 12) onCount(-1)
        }
        onDone()
    }
}
