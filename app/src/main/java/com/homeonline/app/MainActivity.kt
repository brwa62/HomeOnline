package com.homeonline.app

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Typeface
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat

class MainActivity : BaseActivity() {
    private var ready = false
    private var authing = false
    private lateinit var root: LinearLayout
    private lateinit var group: ChatView
    private lateinit var peersBox: LinearLayout
    private lateinit var peersScroll: ScrollView
    private lateinit var tabGroup: TextView
    private lateinit var tabPeers: TextView
    private lateinit var lineGroup: View
    private lateinit var linePeers: View

    private val tick = object : Runnable {
        override fun run() { refreshPeers(); Hub.main.postDelayed(this, 4000) }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Hub.myName.isEmpty()) { startActivity(Intent(this, SetupActivity::class.java)); finish(); return }
        val fg = col(R.color.fg); val accent = col(R.color.bubble_mine)

        root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setBackgroundColor(col(R.color.bg)) }

        // بەشی سەرەوە: ناوی کەسەکە لە ناوەڕاست، ڕێکخستنەکان لای ڕاست
        val header = FrameLayout(this)
        header.addView(TextView(this).apply {
            text = Hub.myName; textSize = 28f; typeface = Typeface.DEFAULT_BOLD; setTextColor(fg); gravity = Gravity.CENTER
        }, FrameLayout.LayoutParams(MATCH, MATCH))
        header.addView(TextView(this).apply {
            text = "⚙️"; textSize = 24f; gravity = Gravity.CENTER
            setPadding(dp(16), 0, dp(16), 0)
            setOnClickListener { startActivity(Intent(this@MainActivity, SettingsActivity::class.java)) }
        }, FrameLayout.LayoutParams(WRAP, MATCH, Gravity.RIGHT))
        root.addView(header, LinearLayout.LayoutParams(MATCH, dp(64)))

        // دوو بەش: گروپ IP (سەرەکی) و کەسەکان
        fun tab(t: String, onClick: () -> Unit): Pair<TextView, View> {
            val tv = TextView(this).apply { text = t; textSize = 17f; gravity = Gravity.CENTER; setPadding(0, dp(10), 0, dp(10)); setOnClickListener { onClick() } }
            val line = View(this).apply { setBackgroundColor(accent) }
            val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            box.addView(tv, LinearLayout.LayoutParams(MATCH, WRAP))
            box.addView(line, LinearLayout.LayoutParams(MATCH, dp(3)))
            tabsRow.addView(box, LinearLayout.LayoutParams(0, WRAP, 1f))
            return Pair(tv, line)
        }
        tabsRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val a = tab("گروپ IP") { select(0) }; tabGroup = a.first; lineGroup = a.second
        val b = tab("کەسەکان") { select(1) }; tabPeers = b.first; linePeers = b.second
        root.addView(tabsRow, LinearLayout.LayoutParams(MATCH, WRAP))

        val content = FrameLayout(this)
        group = ChatView(this, null)
        content.addView(group, FrameLayout.LayoutParams(MATCH, MATCH))
        peersBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        peersScroll = ScrollView(this).apply { visibility = View.GONE; addView(peersBox) }
        content.addView(peersScroll, FrameLayout.LayoutParams(MATCH, MATCH))
        root.addView(content, LinearLayout.LayoutParams(MATCH, 0, 1f))
        setContentView(root)
        select(0)
        ready = true

        ContextCompat.startForegroundService(this, Intent(this, HomeService::class.java))
        val ps = mutableListOf(Manifest.permission.RECORD_AUDIO)
        if (Build.VERSION.SDK_INT >= 33) ps.add(Manifest.permission.POST_NOTIFICATIONS)
        val missing = ps.filter { ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED }
        if (missing.isNotEmpty()) ActivityCompat.requestPermissions(this, missing.toTypedArray(), 10)
    }

    private lateinit var tabsRow: LinearLayout

    private fun select(i: Int) {
        val fg = col(R.color.fg); val accent = col(R.color.bubble_mine)
        group.visibility = if (i == 0) View.VISIBLE else View.GONE
        peersScroll.visibility = if (i == 1) View.VISIBLE else View.GONE
        tabGroup.setTextColor(if (i == 0) accent else fg); tabPeers.setTextColor(if (i == 1) accent else fg)
        lineGroup.visibility = if (i == 0) View.VISIBLE else View.INVISIBLE
        linePeers.visibility = if (i == 1) View.VISIBLE else View.INVISIBLE
    }

    private fun refreshPeers() {
        if (!ready) return
        val fg = col(R.color.fg)
        peersBox.removeAllViews()
        val list = Hub.peers.values.sortedWith(compareByDescending<Peer> { Hub.isOnline(it) }.thenBy { it.name.lowercase() })
        tabPeers.text = "کەسەکان (${list.count { Hub.isOnline(it) }})"
        if (list.isEmpty()) peersBox.addView(TextView(this).apply {
            text = "هێشتا کەسێک نەدۆزراوەتەوە..."; setTextColor(col(R.color.muted)); gravity = Gravity.CENTER; setPadding(dp(20), dp(40), dp(20), dp(20))
        })
        for (p in list) peersBox.addView(TextView(this).apply {
            val on = Hub.isOnline(p)
            text = (if (on) "🟢  " else "⚪  ") + p.name; textSize = 20f
            setTextColor(if (on) fg else col(R.color.muted)); setPadding(dp(20), dp(16), dp(20), dp(16))
            setOnClickListener { startActivity(Intent(this@MainActivity, PrivateChatActivity::class.java).putExtra("peer", p.name)) }
        })
    }

    override fun onHubChanged() { if (ready) { group.refresh(); refreshPeers() } }

    override fun onResume() {
        super.onResume()
        if (!ready) return
        Hub.main.post(tick)
        if (Hub.prefs.getBoolean("lock", false) && !Hub.unlocked) {
            root.visibility = View.INVISIBLE
            if (!authing) {
                authing = true
                authenticate(
                    { Hub.unlocked = true; authing = false; root.visibility = View.VISIBLE },
                    { authing = false; finish() })
            }
        } else root.visibility = View.VISIBLE
    }

    override fun onPause() { super.onPause(); Hub.main.removeCallbacks(tick) }
}
