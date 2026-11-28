package com.homeonline.app

import android.Manifest
import android.content.Intent
import android.graphics.Typeface
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Button
import android.widget.LinearLayout
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatDelegate
import androidx.appcompat.widget.SwitchCompat
import androidx.core.app.ActivityCompat

class SettingsActivity : BaseActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val fg = col(R.color.fg)
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(18), dp(18), dp(18), dp(30)) }
        val sv = ScrollView(this).apply { setBackgroundColor(col(R.color.bg)); addView(box) }

        fun label(t: String, size: Float = 16f, bold: Boolean = false, color: Int = fg) = TextView(this).apply {
            text = t; textSize = size; setTextColor(color); if (bold) typeface = Typeface.DEFAULT_BOLD
            setPadding(0, dp(14), 0, dp(4))
        }

        box.addView(label("ڕێکخستنەکان", 26f, true))

        // 1) ڕێگەپێدانەکان
        box.addView(label("ڕێگەپێدانەکان", 18f, true))
        box.addView(label("وای فای، نۆتیفیکەیشن، کامێرا، مایکرۆفۆن، گەلەری و فایل", 13f, color = col(R.color.muted)))
        val perms = mutableListOf(Manifest.permission.RECORD_AUDIO, Manifest.permission.CAMERA)
        if (Build.VERSION.SDK_INT >= 33) perms.addAll(listOf(Manifest.permission.POST_NOTIFICATIONS,
            Manifest.permission.READ_MEDIA_IMAGES, Manifest.permission.READ_MEDIA_VIDEO, Manifest.permission.READ_MEDIA_AUDIO))
        else perms.add(Manifest.permission.READ_EXTERNAL_STORAGE)
        box.addView(Button(this).apply { text = "داواکردنی هەموو ڕێگەپێدانەکان"; setOnClickListener { ActivityCompat.requestPermissions(this@SettingsActivity, perms.toTypedArray(), 2) } })
        box.addView(Button(this).apply {
            text = "کردنەوەی ڕێکخستنی مۆبایل بۆ ئەم بەرنامەیە"
            setOnClickListener { startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null))) }
        })

        // 2) ڕەنگی شاشە
        box.addView(label("ڕەنگی شاشە", 18f, true))
        val rg = RadioGroup(this)
        val names = listOf("وەک سیستەمی مۆبایل", "ڕووناک (سپی)", "تاریک (ڕەش)")
        names.forEachIndexed { i, n -> rg.addView(RadioButton(this).apply { id = 100 + i; text = n; setTextColor(fg) }) }
        rg.check(100 + Hub.prefs.getInt("theme", 0))
        rg.setOnCheckedChangeListener { _, id ->
            val t = id - 100
            Hub.prefs.edit().putInt("theme", t).apply()
            AppCompatDelegate.setDefaultNightMode(when (t) {
                1 -> AppCompatDelegate.MODE_NIGHT_NO; 2 -> AppCompatDelegate.MODE_NIGHT_YES
                else -> AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM })
        }
        box.addView(rg)

        // 3) بێدەنگکردنی نۆتیفیکەیشن
        val mute = SwitchCompat(this).apply {
            text = "بێدەنگکردنی نۆتیفیکەیشن"; setTextColor(fg); isChecked = Hub.prefs.getBoolean("mute", false)
            setPadding(0, dp(14), 0, dp(14))
            setOnClickListener { Hub.prefs.edit().putBoolean("mute", isChecked).apply() }
        }
        box.addView(mute)

        // 4) قفڵی بایۆمەتری
        val lock = SwitchCompat(this).apply {
            text = "قفڵی بەرنامە بە پاسۆرد/پەنجەمۆری مۆبایل"; setTextColor(fg); isChecked = Hub.prefs.getBoolean("lock", false)
            setPadding(0, dp(14), 0, dp(14))
        }
        lock.setOnClickListener {
            val on = lock.isChecked
            if (on && !canAuth()) {
                Toast.makeText(this, "پاسۆرد یان پەنجەمۆر لەسەر مۆبایلەکە دانەنراوە", Toast.LENGTH_LONG).show()
                lock.isChecked = false
            } else authenticate(
                { Hub.prefs.edit().putBoolean("lock", on).apply(); Hub.unlocked = true },
                { lock.isChecked = !on })
        }
        box.addView(lock)

        // 5) دەربارە
        box.addView(label("دەربارە", 18f, true))
        box.addView(label(getString(R.string.about_text), 15f))
        setContentView(sv)
    }
}
