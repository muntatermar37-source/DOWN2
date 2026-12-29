package com.vdl.app

import android.content.*
import android.net.Uri
import android.app.Activity
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.*
import org.json.JSONArray

class PlayerActivity : Activity() {
    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        val v = VideoView(this)
        val box = FrameLayout(this)
        box.setBackgroundColor(android.graphics.Color.BLACK)
        box.addView(v, FrameLayout.LayoutParams(-1, -1, android.view.Gravity.CENTER))
        val back = TextView(this)
        back.text = "←"
        back.textSize = 32f
        back.setTextColor(android.graphics.Color.WHITE)
        back.setPadding(40, 100, 40, 40)
        back.setOnClickListener { finish() }
        box.addView(back, FrameLayout.LayoutParams(-2, -2, android.view.Gravity.TOP or android.view.Gravity.LEFT))
        setContentView(box)
        v.setMediaController(MediaController(this).also { it.setAnchorView(v) })
        v.setVideoURI(intent.data)
        v.setOnPreparedListener { v.start() }
    }
}

/** يفتح صفحة الحساب ويجمع روابط الفيديوهات أثناء التمرير */
class TikActivity : Activity() {
    private val found = LinkedHashMap<String, VideoEntry>()
    private val handler = Handler(Looper.getMainLooper())
    private var web: WebView? = null
    private var saved = 0
    private var idle = 0

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        val name = intent.getStringExtra("name") ?: return finish()
        val w = WebView(this).also { web = it }
        w.settings.javaScriptEnabled = true
        w.settings.domStorageEnabled = true
        w.settings.userAgentString = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) Chrome/124.0 Safari/537.36"
        w.webViewClient = WebViewClient()
        val btn = Button(this)
        btn.text = "عرض بالقائمة (0)"
        btn.setOnClickListener {
            finish()
        }
        val col = LinearLayout(this)
        col.orientation = LinearLayout.VERTICAL
        col.fitsSystemWindows = true
        col.addView(btn)
        col.addView(w, LinearLayout.LayoutParams(-1, 0, 1f))
        setContentView(col)
        w.loadUrl("https://www.tiktok.com/@$name")
        val js = """(function(){window.scrollTo(0,document.body.scrollHeight);return Array.from(document.querySelectorAll('a[href*="/video/"]')).map(function(a){var i=a.querySelector('img');return [a.href,i?i.src:'',i?i.alt:'']})})()"""
        handler.post(object : Runnable {
            override fun run() {
                w.evaluateJavascript(js) { r ->
                    runCatching {
                        val a = JSONArray(r)
                        for (i in 0 until a.length()) {
                            val x = a.getJSONArray(i)
                            val url = x.getString(0)
                            val id = url.substringAfter("/video/").takeWhile { it.isDigit() }
                            if (id.isNotEmpty() && "/@$name/" in url.lowercase().let { u -> u.replace(name.lowercase(), name) })
                                found[id] = VideoEntry(id, url, x.getString(2), 0, x.getString(1))
                        }
                    }
                    idle = if (found.size > saved) 0 else idle + 1
                    btn.text = "عرض بالقائمة (${found.size})"
                    val acc = Store.accounts.value.find { it.name == name }
                    if (acc != null && found.size > saved) {
                        saved = found.size
                        Store.saveVideos(acc, found.values.toList())
                    }
                }
                if (found.isNotEmpty() && idle >= 8) finish()
                else handler.postDelayed(this, 2000)
            }
        })
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        web?.destroy()
        super.onDestroy()
    }
}
