package com.vdl.app

import android.content.Context
import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.io.*
import java.net.*
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.*
import kotlin.concurrent.thread
import java.util.concurrent.TimeUnit

/** مزامنة الإشعارات بين جهازين على نفس الشبكة، مشفرة برمز الربط */
object Sync {
    private const val PORT = 47815
    @Volatile private var running = false
    private var udp: DatagramSocket? = null
    private var tcp: ServerSocket? = null
    private var lock: android.net.wifi.WifiManager.MulticastLock? = null
    private var cache: Pair<String, SecretKeySpec>? = null

    fun prefs(c: Context) = c.getSharedPreferences("sync", Context.MODE_PRIVATE)

    private fun id(c: Context): String = prefs(c).getString("id", null)
        ?: java.util.UUID.randomUUID().toString().also { prefs(c).edit().putString("id", it).apply() }

    @Synchronized private fun key(c: Context): SecretKeySpec? {
        val code = prefs(c).getString("code", "") ?: ""
        if (code.length < 8) return null
        cache?.let { if (it.first == code) return it.second }
        val spec = PBEKeySpec(code.toCharArray(), "vdl-sync".toByteArray(), 100000, 256)
        val k = SecretKeySpec(SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded, "AES")
        cache = code to k
        return k
    }

    private fun seal(k: SecretKeySpec, data: String): ByteArray {
        val iv = ByteArray(12).also { SecureRandom().nextBytes(it) }
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.ENCRYPT_MODE, k, GCMParameterSpec(128, iv))
        return iv + c.doFinal(data.toByteArray())
    }

    private fun open(k: SecretKeySpec, b: ByteArray, len: Int = b.size): String {
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.DECRYPT_MODE, k, GCMParameterSpec(128, b, 0, 12))
        return String(c.doFinal(b, 12, len - 12))
    }

    fun start(ctx: Context) {
        if (running) return
        running = true
        val c = ctx.applicationContext
        lock = c.getSystemService(android.net.wifi.WifiManager::class.java).createMulticastLock("vdl").also { it.acquire() }
        thread { runCatching {
            val server = ServerSocket(PORT).also { tcp = it }
            while (running) server.accept().use { s -> runCatching { receive(c, s) } }
        } }
        thread { runCatching {
            val sock = DatagramSocket(PORT).also { udp = it; it.broadcast = true }
            timer = java.util.concurrent.Executors.newSingleThreadScheduledExecutor().also {
                it.schedule({ hello(c, "h", null) }, 3, TimeUnit.SECONDS)
            }
            val buf = ByteArray(512)
            while (running) {
                val p = DatagramPacket(buf, buf.size)
                sock.receive(p)
                runCatching {
                    val (kind, peer) = open(key(c)!!, p.data, p.length).split(":", limit = 2)
                    if (peer != id(c)) {
                        if (kind == "h") hello(c, "r", p.address)
                        thread { runCatching { send(c, peer, p.address) } }
                    }
                }
            }
        } }
    }

    private var timer: java.util.concurrent.ScheduledExecutorService? = null
    private var pending: java.util.concurrent.ScheduledFuture<*>? = null

    private fun hello(c: Context, kind: String, to: InetAddress?) {
        runCatching {
            val b = seal(key(c) ?: return, "$kind:${id(c)}")
            udp?.send(DatagramPacket(b, b.size, to ?: InetAddress.getByName("255.255.255.255"), PORT))
        }
    }

    /** يصفّر العداد مع كل إشعار جديد */
    @Synchronized fun poke(c: Context) {
        val app = c.applicationContext
        pending?.cancel(false)
        pending = runCatching { timer?.schedule({ hello(app, "h", null) }, 2, TimeUnit.MINUTES) }.getOrNull()
    }

    fun stop() {
        timer?.shutdownNow()
        running = false
        udp?.close(); tcp?.close()
        lock?.let { if (it.isHeld) it.release() }
    }

    private fun send(c: Context, peer: String, host: InetAddress) {
        val since = prefs(c).getLong("sent_$peer", 0)
        val batch = Notes.list.value.filter { it.from.isEmpty() && it.time > since }.sortedBy { it.time }.take(20)
        if (batch.isEmpty()) return
        val arr = JSONArray(batch.map { n ->
            val img = if (n.img.isBlank()) "" else runCatching { Base64.encodeToString(File(n.img).readBytes(), Base64.NO_WRAP) }.getOrDefault("")
            JSONObject().put("a", n.app).put("t", n.title).put("x", n.text).put("d", n.time).put("i", img)
        })
        val data = seal(key(c)!!, JSONObject().put("from", android.os.Build.MODEL).put("n", arr).toString())
        Socket().use { s ->
            s.connect(InetSocketAddress(host, PORT), 5000)
            s.soTimeout = 15000
            val out = DataOutputStream(s.getOutputStream())
            out.writeInt(data.size); out.write(data); out.flush()
            if (s.getInputStream().read() == 1) prefs(c).edit().putLong("sent_$peer", batch.last().time).apply()
        }
    }

    private fun receive(c: Context, s: Socket) {
        s.soTimeout = 15000
        val input = DataInputStream(s.getInputStream())
        val size = input.readInt()
        if (size !in 13..30_000_000) return
        val o = JSONObject(open(key(c) ?: return, ByteArray(size).also { input.readFully(it) }))
        val a = o.getJSONArray("n")
        for (i in 0 until a.length()) {
            val j = a.getJSONObject(i)
            var img = ""
            if (j.optString("i").isNotBlank()) {
                val f = File(c.filesDir, "noteimg").apply { mkdirs() }.resolve("${java.util.UUID.randomUUID()}.jpg")
                f.writeBytes(Base64.decode(j.getString("i"), Base64.NO_WRAP))
                img = f.absolutePath
            }
            Notes.merge(Note(j.getString("a"), j.getString("t"), j.getString("x"), j.getLong("d"), img, o.getString("from")))
        }
        s.getOutputStream().write(1)
    }
}
