package com.example.fbsaver

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.Uri
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.yausername.ffmpeg.FFmpeg
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLRequest
import java.io.File
import java.util.concurrent.Executors

class DownloadService : Service() {

    private val executor = Executors.newSingleThreadExecutor()

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val url = intent?.getStringExtra(EXTRA_URL)
        if (url == null) {
            stopSelf(startId)
            return START_NOT_STICKY
        }
        ensureChannel(this)
        val n = buildNotification(this, "بجهّز التحميل...", -1, ongoing = true)
        if (Build.VERSION.SDK_INT >= 29) {
            ServiceCompat.startForeground(this, NOTIF_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            startForeground(NOTIF_ID, n)
        }
        DownloadState.update(DownloadState.Phase.WORKING, "بجهّز التحميل...", -1, url)
        executor.execute {
            try {
                runJob(url)
            } finally {
                stopForeground(STOP_FOREGROUND_DETACH)
                stopSelf(startId)
            }
        }
        return START_NOT_STICKY
    }

    private fun runJob(url: String) {
        val nm = getSystemService(NotificationManager::class.java)
        val tmp = File(cacheDir, "job-${System.currentTimeMillis()}").apply { mkdirs() }
        try {
            initLibs()
            progress("بقرا الفيديو من فيسبوك...", -1, url)

            var result = try {
                download(url, tmp)
            } catch (first: Exception) {
                if (looksPrivate(first.message)) throw first
                // Facebook changes often. Refresh yt-dlp once and retry.
                progress("بحدّث أداة التحميل وبحاول تاني...", -1, url)
                try {
                    YoutubeDL.getInstance().updateYoutubeDL(applicationContext, YoutubeDL.UpdateChannel.STABLE)
                } catch (_: Exception) { /* offline update failure is fine, retry anyway */ }
                download(url, tmp)
            }

            progress("بحفظ في المعرض...", 100, url)
            val name = "FB_" + java.text.SimpleDateFormat("yyyyMMdd_HHmmss", java.util.Locale.US)
                .format(java.util.Date()) + ".mp4"
            val uri = Gallery.save(this, result, name)
            getSharedPreferences("fbsaver", MODE_PRIVATE).edit()
                .putString("last_file", name + "  (" + java.text.DateFormat.getDateTimeInstance().format(java.util.Date()) + ")").apply()
            DownloadState.update(DownloadState.Phase.DONE, "تم. الفيديو في المعرض (فولدر FBSaver)", 100, url, uri.toString())
            nm.notify(NOTIF_ID, doneNotification(uri))
        } catch (e: Exception) {
            val msg = friendlyError(e)
            DownloadState.update(DownloadState.Phase.ERROR, msg, -1, url)
            nm.notify(NOTIF_ID, buildNotification(this, "فشل التحميل: " + msg.lineSequence().first(), -1, ongoing = false, openApp = true))
        } finally {
            tmp.deleteRecursively()
        }
    }

    private fun download(url: String, dir: File): File {
        val req = YoutubeDLRequest(url).apply {
            addOption("--no-playlist")
            addOption("--no-mtime")
            addOption("-f", "bv*[height<=1080][ext=mp4]+ba[ext=m4a]/bv*[height<=1080]+ba/b[height<=1080][ext=mp4]/b[height<=1080]/b")
            addOption("--merge-output-format", "mp4")
            addOption("-o", File(dir, "video.%(ext)s").absolutePath)
        }
        var last = -1
        YoutubeDL.getInstance().execute(req, "fbdl-job") { p, _, line ->
            val pct = if (p >= 0f) p.toInt() else -1
            if (pct != last) {
                last = pct
                progress(if (pct >= 0) "بنزّل... $pct%" else "بنزّل...", pct, DownloadState.url)
            }
        }
        val out = dir.listFiles { f -> f.isFile && f.length() > 0 && !f.name.endsWith(".part") && !f.name.endsWith(".ytdl") }
            ?.filter { it.extension.lowercase() in setOf("mp4", "mkv", "webm", "mov") }
            ?.maxByOrNull { it.length() }
            ?: throw IllegalStateException("التحميل خلص بس مفيش ملف فيديو اتعمل")
        return out
    }

    private fun progress(text: String, pct: Int, url: String) {
        DownloadState.update(DownloadState.Phase.WORKING, text, pct, url)
        getSystemService(NotificationManager::class.java)
            .notify(NOTIF_ID, buildNotification(this, text, pct, ongoing = true))
    }

    private fun doneNotification(uri: Uri): Notification {
        val view = Intent(Intent.ACTION_VIEW).setDataAndType(uri, "video/mp4")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        val pi = PendingIntent.getActivity(this, 1, view, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat)
            .setContentTitle("تم التحميل")
            .setContentText("الفيديو في المعرض. اضغط للفتح.")
            .setContentIntent(pi)
            .setAutoCancel(true)
            .setOngoing(false)
            .build()
    }

    private fun friendlyError(e: Exception): String {
        val raw = (e.message ?: e.toString()).trim()
        val lastLine = raw.lines().map { it.trim() }.lastOrNull { it.isNotEmpty() } ?: raw
        return when {
            looksPrivate(raw) -> "الفيديو خاص أو محتاج تسجيل دخول، والأبلكيشن مفيهوش دخول. جرب فيديو عام.\n\n$lastLine"
            raw.contains("Unable to resolve host", true) || raw.contains("Network is unreachable", true) ||
                raw.contains("timed out", true) -> "مفيش نت أو النت ضعيف. جرب تاني.\n\n$lastLine"
            else -> "مقدرتش أستخرج الفيديو.\n\n$lastLine"
        }
    }

    private fun looksPrivate(msg: String?): Boolean {
        val m = (msg ?: "").lowercase()
        return "login" in m || "log in" in m || "private" in m || "cookies" in m || "not available" in m
    }

    override fun onDestroy() {
        executor.shutdown()
        super.onDestroy()
    }

    companion object {
        const val EXTRA_URL = "url"
        const val CHANNEL_ID = "fbdl"
        const val NOTIF_ID = 42

        @Volatile private var inited = false

        @Synchronized
        fun initLibs(ctx: Context = appCtx) {
            if (inited) return
            YoutubeDL.getInstance().init(ctx)
            FFmpeg.getInstance().init(ctx)
            inited = true
            // Refresh yt-dlp on first run, then at most every 24 hours, like his App.kt.
            val prefs = ctx.getSharedPreferences("fbsaver", Context.MODE_PRIVATE)
            val last = prefs.getLong("ytdlp_updated", 0L)
            if (System.currentTimeMillis() - last > 24L * 3600 * 1000) {
                try {
                    YoutubeDL.getInstance().updateYoutubeDL(ctx, YoutubeDL.UpdateChannel.STABLE)
                    prefs.edit().putLong("ytdlp_updated", System.currentTimeMillis()).apply()
                } catch (_: Exception) { /* offline: try again next time */ }
            }
        }

        lateinit var appCtx: Context

        fun ensureChannel(ctx: Context) {
            if (Build.VERSION.SDK_INT >= 26) {
                val nm = ctx.getSystemService(NotificationManager::class.java)
                if (nm.getNotificationChannel(CHANNEL_ID) == null) {
                    nm.createNotificationChannel(
                        NotificationChannel(CHANNEL_ID, "تحميل الفيديو", NotificationManager.IMPORTANCE_LOW)
                    )
                }
            }
        }

        fun buildNotification(ctx: Context, text: String, pct: Int, ongoing: Boolean, openApp: Boolean = false): Notification {
            val open = PendingIntent.getActivity(
                ctx, 0, Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
            val b = NotificationCompat.Builder(ctx, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_stat)
                .setContentTitle("تحميل فيسبوك")
                .setContentText(text)
                .setContentIntent(open)
                .setOnlyAlertOnce(true)
                .setOngoing(ongoing)
                .setAutoCancel(!ongoing)
            if (ongoing) {
                if (pct in 0..100) b.setProgress(100, pct, false) else b.setProgress(0, 0, true)
            }
            return b.build()
        }
    }
}
