package com.vdl.app

import android.app.*
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Bundle
import android.os.IBinder
import android.widget.Toast
import kotlinx.coroutines.*

class DownloadService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var job: Job? = null
    override fun onBind(intent: Intent?): IBinder? = null

    private fun note(text: String): Notification =
        Notification.Builder(this, "dl")
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle("تنزيل الفيديوهات")
            .setContentText(text)
            .setOnlyAlertOnce(true)
            .setOngoing(true)
            .build()

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel("dl", "التنزيلات", NotificationManager.IMPORTANCE_LOW))
        val n = note("جاري التنزيل…")
        if (Build.VERSION.SDK_INT >= 29) startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        else startForeground(1, n)
        job?.cancel()
        job = scope.launch {
            while (true) {
                val active = Downloader.tasks.value.filter { it.state < 2 }
                if (active.isEmpty()) break
                nm.notify(1, note("باقي ${active.size} • ${(active.maxOf { it.progress } * 100).toInt()}%"))
                delay(1000)
            }
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() { scope.cancel() }
}

/** يستقبل "مشاركة" من أي تطبيق ويبدأ التنزيل مباشرة */
class ShareActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val link = intent.getStringExtra(Intent.EXTRA_TEXT)?.let { Regex("https?://\\S+").find(it)?.value }
        if (link != null) Downloader.enqueue(this, link)
        Toast.makeText(this, if (link != null) "بدأ التنزيل" else "ماكو رابط", Toast.LENGTH_SHORT).show()
        finish()
    }
}
