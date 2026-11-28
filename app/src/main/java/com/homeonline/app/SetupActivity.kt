package com.homeonline.app

import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.text.InputFilter
import android.view.Gravity
import android.widget.Button
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast

class SetupActivity : BaseActivity() {
    private var done = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Hub.myName.isNotEmpty()) { goMain(); return }
        val fg = col(R.color.fg)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER
            setPadding(dp(32), dp(32), dp(32), dp(32)); setBackgroundColor(col(R.color.bg))
        }
        root.addView(ImageView(this).apply { setImageResource(R.mipmap.ic_launcher) }, LinearLayout.LayoutParams(dp(110), dp(110)))
        root.addView(TextView(this).apply {
            text = "Home Online"; textSize = 26f; setTextColor(fg); typeface = Typeface.DEFAULT_BOLD; gravity = Gravity.CENTER
            setPadding(0, dp(12), 0, dp(24))
        })
        val edit = EditText(this).apply {
            hint = "ناوێک بنووسە"; setHintTextColor(col(R.color.muted)); setTextColor(fg)
            gravity = Gravity.CENTER; textSize = 20f; setSingleLine()
            // تەنها پیتی ئینگلیزی، ژمارە و _
            filters = arrayOf(
                InputFilter { src, s, e, _, _, _ -> src.subSequence(s, e).toString().filter { it.code < 128 && (it.isLetterOrDigit() || it == '_') } },
                InputFilter.LengthFilter(20)
            )
        }
        root.addView(edit, LinearLayout.LayoutParams(MATCH, WRAP))
        root.addView(Button(this).apply {
            text = "خەزنکردن"
            setOnClickListener {
                val n = edit.text.toString().trim()
                when {
                    !Regex("^[A-Za-z][A-Za-z0-9_]{1,19}$").matches(n) ->
                        Toast.makeText(this@SetupActivity, "ناو دەبێت بە ئینگلیزی بێت (٢ پیت یان زیاتر، بە پیت دەستپێبکات)", Toast.LENGTH_LONG).show()
                    Hub.nameTaken(n) ->
                        Toast.makeText(this@SetupActivity, "ئەم ناوە پێشتر بەکارهاتووە", Toast.LENGTH_LONG).show()
                    else -> { Hub.setName(n); goMain() }
                }
            }
        }, LinearLayout.LayoutParams(MATCH, WRAP).apply { topMargin = dp(16) })
        setContentView(root)
    }

    // ئەگەر ئەم مۆبایلە پێشتر ناوی هەبووە و کەسێکی تر لە تۆڕەکەدا ناوەکەی لەبیرە، خۆکارانە دەگەڕێتەوە
    override fun onHubChanged() {
        val s = Hub.suggested
        if (s != null && Hub.myName.isEmpty()) { Hub.setName(s); goMain() }
    }

    private fun goMain() {
        if (done) return
        done = true
        startActivity(Intent(this, MainActivity::class.java))
        finish()
    }
}
