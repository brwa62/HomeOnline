package com.homeonline.app

import android.Manifest
import android.graphics.Typeface
import android.os.Bundle
import android.view.Gravity
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast

/** چاتی تایبەت: تەنها تۆ و ئەو کەسە دەیبینن. کرتە لەسەر ناو = گەڕانەوە بۆ گروپ. */
class PrivateChatActivity : BaseActivity() {
    private var chat: ChatView? = null
    private lateinit var status: TextView
    private var peer = ""

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        peer = intent.getStringExtra("peer") ?: ""
        if (peer.isEmpty()) { finish(); return }
        val fg = col(R.color.fg)
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setBackgroundColor(col(R.color.bg)) }

        val header = FrameLayout(this)
        val center = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER
            setOnClickListener { finish() }
        }
        center.addView(TextView(this).apply { text = peer; textSize = 24f; typeface = Typeface.DEFAULT_BOLD; setTextColor(fg); gravity = Gravity.CENTER })
        status = TextView(this).apply { textSize = 12f; setTextColor(col(R.color.muted)); gravity = Gravity.CENTER }
        center.addView(status)
        header.addView(center, FrameLayout.LayoutParams(MATCH, MATCH))
        header.addView(TextView(this).apply {
            text = "📞"; textSize = 24f; gravity = Gravity.CENTER; setPadding(dp(16), 0, dp(16), 0)
            setOnClickListener {
                val p = Hub.peers.values.firstOrNull { it.name == peer && Hub.isOnline(it) }
                if (p == null) Toast.makeText(this@PrivateChatActivity, "ئەم کەسە ئۆفلاینە", Toast.LENGTH_SHORT).show()
                else if (need(Manifest.permission.RECORD_AUDIO)) Hub.callStart(p)
            }
        }, FrameLayout.LayoutParams(WRAP, MATCH, Gravity.RIGHT))
        root.addView(header, LinearLayout.LayoutParams(MATCH, dp(64)))

        chat = ChatView(this, peer)
        root.addView(chat, LinearLayout.LayoutParams(MATCH, 0, 1f))
        setContentView(root)
    }

    override fun onHubChanged() {
        val c = chat ?: return
        c.refresh()
        val on = Hub.peers.values.any { it.name == peer && Hub.isOnline(it) }
        status.text = (if (on) "ئۆنلاین" else "ئۆفلاین") + "  ·  کرتە لەسەر ناو بۆ گەڕانەوە بۆ گروپ"
    }
}
