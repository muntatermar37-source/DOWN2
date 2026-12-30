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
    private val list by lazy { intent.getStringArrayListExtra("list") }
    private var index = 0
    private var speed = 1f
    private var moving = false
    private lateinit var view: androidx.media3.ui.PlayerView
    private lateinit var cover: ImageView
    private val frames = java.util.concurrent.ConcurrentHashMap<String, android.graphics.Bitmap>()
    private val worker = java.util.concurrent.Executors.newSingleThreadExecutor()
    private val handler = Handler(Looper.getMainLooper())

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        val uri = intent.data ?: return finish()
        val isReel = list != null
        val p = androidx.media3.exoplayer.ExoPlayer.Builder(this).build().also { player = it }
        view = androidx.media3.ui.PlayerView(this)
        view.player = p
        view.keepScreenOn = true
        view.setShutterBackgroundColor(android.graphics.Color.TRANSPARENT)
        view.setKeepContentOnPlayerReset(true)
        view.useController = !isReel
        if (isReel) view.setOnClickListener { if (p.isPlaying) p.pause() else p.play() }
        view.setOnLongClickListener { p.setPlaybackSpeed(2f); true }
        view.setOnTouchListener { _, e ->
            if (e.action == android.view.MotionEvent.ACTION_UP || e.action == android.view.MotionEvent.ACTION_CANCEL)
                p.setPlaybackSpeed(speed)
            false
        }
        cover = ImageView(this)
        cover.scaleType = ImageView.ScaleType.FIT_CENTER
        cover.setBackgroundColor(android.graphics.Color.BLACK)
        cover.visibility = android.view.View.GONE
        val box = FrameLayout(this)
        box.setBackgroundColor(android.graphics.Color.BLACK)
        box.fitsSystemWindows = true
        box.addView(view)
        box.addView(cover)
        fun label(text: String, size: Float, side: Int, click: (TextView) -> Unit) {
            val t = TextView(this)
            t.text = text
            t.textSize = size
            t.setTextColor(android.graphics.Color.WHITE)
            t.setShadowLayer(8f, 0f, 0f, android.graphics.Color.BLACK)
            t.setPadding(40, 60, 40, 40)
            t.setOnClickListener { click(t) }
            box.addView(t, FrameLayout.LayoutParams(-2, -2, android.view.Gravity.TOP or side))
        }
        label("➜", 32f, android.view.Gravity.RIGHT) { finish() }
        label("1x", 18f, android.view.Gravity.LEFT) { t ->
            speed = when (speed) { 1f -> 1.25f; 1.25f -> 1.5f; 1.5f -> 2f; 2f -> 0.5f; else -> 1f }
            p.setPlaybackSpeed(speed)
            t.text = "${speed}x".replace(".0x", "x")
        }
        if (isReel) {
            val bar = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal)
            bar.max = 1000
            box.addView(bar, FrameLayout.LayoutParams(-1, 12, android.view.Gravity.BOTTOM))
            handler.post(object : Runnable {
                override fun run() {
                    if (p.duration > 0) bar.progress = (p.currentPosition * 1000 / p.duration).toInt()
                    handler.postDelayed(this, 100)
                }
            })
        }
        setContentView(box)
        p.addListener(object : androidx.media3.common.Player.Listener {
            override fun onRenderedFirstFrame() {
                if (!moving) cover.visibility = android.view.View.GONE
            }
        })
        p.repeatMode = androidx.media3.common.Player.REPEAT_MODE_ONE
        val all = list ?: arrayListOf(uri.toString())
        p.setMediaItems(all.map { androidx.media3.common.MediaItem.fromUri(it) })
        p.prepare()
        p.play()
        preload()
    }

    private fun preload() {
        val l = list ?: return
        val near = listOf(l[(index + 1) % l.size], l[(index - 1 + l.size) % l.size])
        frames.keys.retainAll(near.toSet())
        near.filter { !frames.containsKey(it) }.forEach { u ->
            runCatching {
                worker.execute {
                    val r = android.media.MediaMetadataRetriever()
                    runCatching {
                        r.setDataSource(this, android.net.Uri.parse(u))
                        r.getFrameAtTime(0)?.let { frames[u] = it }
                    }
                    r.release()
                }
            }
        }
    }

    private fun move(step: Int) {
        val l = list ?: return
        val p = player ?: return
        if (moving || l.size < 2) return
        moving = true
        index = (index + step + l.size) % l.size
        p.pause()
        cover.setImageBitmap(frames[l[index]])
        cover.translationY = step * view.height.toFloat()
        cover.visibility = android.view.View.VISIBLE
        cover.animate().translationY(0f).setDuration(220)
            .setInterpolator(android.view.animation.DecelerateInterpolator())
            .withEndAction {
                moving = false
                p.seekTo(index, 0)
                p.play()
                preload()
            }.start()
    }

    private val gestures by lazy {
        android.view.GestureDetector(this, object : android.view.GestureDetector.SimpleOnGestureListener() {
            override fun onFling(a: android.view.MotionEvent?, b: android.view.MotionEvent, vx: Float, vy: Float): Boolean {
                if (kotlin.math.abs(vy) > 900 && kotlin.math.abs(vy) > kotlin.math.abs(vx)) move(if (vy < 0) 1 else -1)
                return false
            }
        })
    }
    override fun dispatchTouchEvent(e: android.view.MotionEvent): Boolean {
        gestures.onTouchEvent(e)
        return super.dispatchTouchEvent(e)
    }
    override fun onPause() { super.onPause(); Lock.touch() }
    override fun onRestart() { super.onRestart(); if (Lock.expired()) finish() }
    override fun onStop() { super.onStop(); player?.pause() }
    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        worker.shutdown()
        player?.release()
        super.onDestroy()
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
