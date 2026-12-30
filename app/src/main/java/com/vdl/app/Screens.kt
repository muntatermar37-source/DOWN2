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
    private var player: androidx.media3.exoplayer.ExoPlayer? = null
    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        val uri = intent.data ?: return finish()
        val p = androidx.media3.exoplayer.ExoPlayer.Builder(this).build().also { player = it }
        val view = androidx.media3.ui.PlayerView(this)
        view.player = p
        val isReel = intent.hasExtra("list")
        view.useController = !isReel
        if (isReel) view.setOnClickListener { if (p.isPlaying) p.pause() else p.play() }
        view.setOnLongClickListener { p.setPlaybackSpeed(2f); true }
        view.setOnTouchListener { _, e ->
            if (e.action == android.view.MotionEvent.ACTION_UP || e.action == android.view.MotionEvent.ACTION_CANCEL)
                p.setPlaybackSpeed(speed)
            false
        }
        view.keepScreenOn = true
        view.setBackgroundColor(android.graphics.Color.BLACK)
        view.fitsSystemWindows = true
        val box = FrameLayout(this)
        box.addView(view)
        val back = TextView(this)
        back.text = "➜"
        back.textSize = 32f
        back.setTextColor(android.graphics.Color.WHITE)
        back.setPadding(40, 100, 40, 40)
        back.setOnClickListener { finish() }
        box.addView(back, FrameLayout.LayoutParams(-2, -2, android.view.Gravity.TOP or android.view.Gravity.RIGHT))
        val rate = TextView(this)
        rate.text = "1x"
        rate.textSize = 18f
        rate.setTextColor(android.graphics.Color.WHITE)
        rate.setPadding(40, 110, 40, 40)
        rate.setOnClickListener {
            speed = when (speed) { 1f -> 1.25f; 1.25f -> 1.5f; 1.5f -> 2f; 2f -> 0.5f; else -> 1f }
            p.setPlaybackSpeed(speed)
            rate.text = "${speed}x".replace(".0x", "x")
        }
        box.addView(rate, FrameLayout.LayoutParams(-2, -2, android.view.Gravity.TOP or android.view.Gravity.LEFT))
        setContentView(box)
        p.setMediaItem(androidx.media3.common.MediaItem.fromUri(uri))
        p.repeatMode = androidx.media3.common.Player.REPEAT_MODE_ONE
        p.prepare()
        p.play()
    }
    private var index = 0
    private var speed = 1f
    private val gestures by lazy {
        android.view.GestureDetector(this, object : android.view.GestureDetector.SimpleOnGestureListener() {
            override fun onFling(a: android.view.MotionEvent?, b: android.view.MotionEvent, vx: Float, vy: Float): Boolean {
                if (kotlin.math.abs(vy) > 1200 && kotlin.math.abs(vy) > kotlin.math.abs(vx)) move(if (vy < 0) 1 else -1)
                return false
            }
        })
    }
    private fun move(step: Int) {
        val list = intent.getStringArrayListExtra("list") ?: return
        index = (index + step + list.size) % list.size
        player?.setMediaItem(androidx.media3.common.MediaItem.fromUri(android.net.Uri.parse(list[index])))
        player?.play()
        findViewById<android.view.View>(android.R.id.content).apply {
            translationY = step * height * 0.4f
            animate().translationY(0f).setDuration(250).start()
        }
    }
    override fun dispatchTouchEvent(e: android.view.MotionEvent): Boolean {
        gestures.onTouchEvent(e)
        return super.dispatchTouchEvent(e)
    }
    override fun onPause() { super.onPause(); Lock.touch() }
    override fun onRestart() { super.onRestart(); if (Lock.expired()) finish() }
    override fun onStop() { super.onStop(); player?.pause() }
    override fun onDestroy() { player?.release(); super.onDestroy() }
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
        val cover = TextView(this)
        cover.text = "⏳ جاري جلب فيديوهات @$name\n\nاضغط هنا لعرض الصفحة"
        cover.textSize = 18f
        cover.gravity = android.view.Gravity.CENTER
        cover.setTextColor(android.graphics.Color.WHITE)
        cover.setBackgroundColor(0xFF1D1230.toInt())
        cover.setOnClickListener { cover.visibility = android.view.View.GONE }
        val root = FrameLayout(this)
        root.addView(col)
        root.addView(cover)
        setContentView(root)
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
                if (found.isEmpty() && idle >= 10) cover.visibility = android.view.View.GONE
                else if (cover.visibility == android.view.View.VISIBLE) cover.text = "⏳ جاري الجلب: ${found.size} فيديو\n\nاضغط هنا لعرض الصفحة"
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
