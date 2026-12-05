package com.example.fbsaver

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat

class MainActivity : AppCompatActivity() {

    private lateinit var title: TextView
    private lateinit var status: TextView
    private lateinit var bar: ProgressBar
    private lateinit var copyBtn: Button
    private lateinit var openBtn: Button

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        buildUi()
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
        }
        handleIntent(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIntent(intent)
    }

    override fun onStart() {
        super.onStart()
        DownloadState.listener = { render() }
        render()
    }

    override fun onStop() {
        DownloadState.listener = null
        super.onStop()
    }

    private fun handleIntent(intent: Intent?) {
        if (intent?.action != Intent.ACTION_SEND) return
        // Consume the intent so rotating the screen does not start the same download twice.
        intent.action = Intent.ACTION_MAIN
        val shared = intent.getStringExtra(Intent.EXTRA_TEXT) ?: intent.getStringExtra(Intent.EXTRA_SUBJECT)
        val url = UrlParser.normalize(shared)
        if (url == null) {
            DownloadState.update(DownloadState.Phase.ERROR, "مفيش لينك في اللي اتشارك. شير لينك الفيديو من فيسبوك.", -1, shared ?: "")
            return
        }
        val svc = Intent(this, DownloadService::class.java).putExtra(DownloadService.EXTRA_URL, url)
        ContextCompat.startForegroundService(this, svc)
    }

    private fun render() {
        val s = DownloadState
        when (s.phase) {
            DownloadState.Phase.IDLE -> {
                val last = getSharedPreferences("fbsaver", Context.MODE_PRIVATE).getString("last_file", null)
                status.text = "افتح فيسبوك، اختار الفيديو، اضغط مشاركة (Share)، واختار \"FB Saver\"." +
                    (if (last != null) "\n\nآخر ملف اتحفظ:\n$last" else "")
                bar.visibility = View.GONE
                copyBtn.visibility = View.GONE
                openBtn.visibility = View.GONE
            }
            DownloadState.Phase.WORKING -> {
                status.text = s.message
                bar.visibility = View.VISIBLE
                bar.isIndeterminate = s.progress < 0
                if (s.progress >= 0) bar.progress = s.progress
                copyBtn.visibility = View.GONE
                openBtn.visibility = View.GONE
            }
            DownloadState.Phase.DONE -> {
                status.text = s.message
                bar.visibility = View.GONE
                copyBtn.visibility = View.GONE
                openBtn.visibility = if (s.savedUri != null) View.VISIBLE else View.GONE
            }
            DownloadState.Phase.ERROR -> {
                status.text = s.message
                bar.visibility = View.GONE
                copyBtn.visibility = if (s.url.isNotBlank()) View.VISIBLE else View.GONE
                openBtn.visibility = View.GONE
            }
        }
    }

    private fun buildUi() {
        val pad = (24 * resources.displayMetrics.density).toInt()
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(pad, pad * 2, pad, pad)
            layoutDirection = View.LAYOUT_DIRECTION_RTL
        }
        title = TextView(this).apply {
            text = "FB Saver"
            textSize = 26f
            setTypeface(typeface, Typeface.BOLD)
            gravity = Gravity.CENTER
        }
        status = TextView(this).apply {
            textSize = 18f
            gravity = Gravity.CENTER
            setPadding(0, pad, 0, pad)
        }
        bar = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 100
            visibility = View.GONE
        }
        copyBtn = Button(this).apply {
            text = "انسخ اللينك"
            visibility = View.GONE
            setOnClickListener {
                val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                cm.setPrimaryClip(ClipData.newPlainText("link", DownloadState.url))
                Toast.makeText(this@MainActivity, "اتنسخ", Toast.LENGTH_SHORT).show()
            }
        }
        openBtn = Button(this).apply {
            text = "افتح الفيديو"
            visibility = View.GONE
            setOnClickListener {
                val uri = DownloadState.savedUri?.let { Uri.parse(it) } ?: return@setOnClickListener
                startActivity(
                    Intent(Intent.ACTION_VIEW).setDataAndType(uri, "video/mp4")
                        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                )
            }
        }
        root.addView(title)
        root.addView(status)
        root.addView(bar, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        root.addView(copyBtn)
        root.addView(openBtn)
        setContentView(root)
    }
}
