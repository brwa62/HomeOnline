package com.homeonline.app

import android.Manifest
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.media.ExifInterface
import android.media.MediaRecorder
import android.os.Build
import android.util.LruCache
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.GridLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.core.content.FileProvider
import androidx.core.widget.doAfterTextChanged
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import java.io.File

/** شاشەی چات: peer == null واتە گروپی گشتی، ئەگەرنا چاتی تایبەت لەگەڵ ئەو ناوە. */
class ChatView(private val act: BaseActivity, private val peer: String?) : LinearLayout(act) {
    private val to = peer ?: Hub.ALL
    private val list = RecyclerView(act)
    private val input = EditText(act)
    private val action = TextView(act)
    private var items = listOf<Msg>()
    private var recorder: MediaRecorder? = null
    private var recFile: File? = null
    private var camFile: File? = null
    private val cache = object : LruCache<String, Bitmap>(24) {}

    private val picker = act.registerForActivityResult(ActivityResultContracts.OpenDocument()) { u ->
        if (u != null) Hub.sendUri(to, u)
    }
    private val camera = act.registerForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val f = camFile
        if (ok && f != null) Hub.send(to, "image", "", f, "jpg")
    }

    private val adapter = object : RecyclerView.Adapter<RecyclerView.ViewHolder>() {
        override fun getItemCount() = items.size
        override fun onCreateViewHolder(p: ViewGroup, t: Int): RecyclerView.ViewHolder {
            val row = FrameLayout(act)
            row.layoutParams = RecyclerView.LayoutParams(MATCH, WRAP)
            return object : RecyclerView.ViewHolder(row) {}
        }
        override fun onBindViewHolder(h: RecyclerView.ViewHolder, i: Int) {
            val row = h.itemView as FrameLayout
            row.removeAllViews(); row.addView(bubble(items[i]))
        }
    }

    init {
        orientation = VERTICAL
        list.layoutManager = LinearLayoutManager(act).apply { stackFromEnd = true }
        list.adapter = adapter
        addView(list, LayoutParams(MATCH, 0, 1f))

        val fg = act.col(R.color.fg)
        val bar = LinearLayout(act).apply { orientation = HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(act.dp(4), act.dp(6), act.dp(4), act.dp(6)) }
        fun btn(t: String, click: () -> Unit) = TextView(act).apply {
            text = t; textSize = 24f; gravity = Gravity.CENTER; setPadding(act.dp(8), act.dp(6), act.dp(8), act.dp(6)); setOnClickListener { click() }
        }
        bar.addView(btn("📎") { attachDialog() })
        bar.addView(btn("😊") { emojiDialog() })
        input.apply {
            hint = "نامە بنووسە..."; setHintTextColor(act.col(R.color.muted)); setTextColor(fg); maxLines = 4
            background = GradientDrawable().apply { cornerRadius = act.dp(22).toFloat(); setColor(act.col(R.color.bubble_other)) }
            setPadding(act.dp(14), act.dp(8), act.dp(14), act.dp(8))
            doAfterTextChanged { if (recorder == null) action.text = if (it.isNullOrBlank()) "🎤" else "➤" }
        }
        bar.addView(input, LayoutParams(0, WRAP, 1f))
        action.apply { text = "🎤"; textSize = 26f; gravity = Gravity.CENTER; setPadding(act.dp(10), act.dp(6), act.dp(10), act.dp(6)); setOnClickListener { onAction() } }
        bar.addView(action)
        addView(bar, LayoutParams(MATCH, WRAP))
        refresh()
    }

    fun refresh() {
        val me = Hub.myName
        val n = Hub.msgs.filter {
            if (peer == null) it.to == Hub.ALL
            else (it.from == peer && it.to == me && !it.mine) || (it.mine && it.to == peer)
        }
        val grew = n.size != items.size
        items = n
        adapter.notifyDataSetChanged()
        if (grew && items.isNotEmpty()) list.scrollToPosition(items.size - 1)
    }

    private fun onAction() {
        val t = input.text.toString().trim()
        if (t.isNotEmpty() && recorder == null) { Hub.send(to, "text", t, null, ""); input.setText("") }
        else toggleRec()
    }

    // ---------- تۆمارکردنی دەنگ ----------
    @Suppress("DEPRECATION")
    private fun toggleRec() {
        val cur = recorder
        if (cur == null) {
            if (!act.need(Manifest.permission.RECORD_AUDIO)) return
            val f = File(Hub.mediaDir, "rec_${System.currentTimeMillis()}.m4a")
            try {
                val r = if (Build.VERSION.SDK_INT >= 31) MediaRecorder(act) else MediaRecorder()
                r.setAudioSource(MediaRecorder.AudioSource.MIC)
                r.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                r.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                r.setOutputFile(f.absolutePath)
                r.prepare(); r.start()
                recorder = r; recFile = f; action.text = "⏹"
                Toast.makeText(act, "تۆمارکردن... بۆ ناردن ⏹ دابگرە", Toast.LENGTH_SHORT).show()
            } catch (e: Exception) { Toast.makeText(act, "تۆمارکردن نەکرا", Toast.LENGTH_SHORT).show() }
        } else {
            recorder = null
            action.text = if (input.text.isNullOrBlank()) "🎤" else "➤"
            try { cur.stop(); cur.release(); recFile?.let { Hub.send(to, "audio", "", it, "m4a") } }
            catch (e: Exception) { try { cur.release() } catch (_: Exception) {} }
        }
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        try { recorder?.release() } catch (_: Exception) {}
        recorder = null
        Player.stop()
    }

    // ---------- پاشکۆ و ئیمۆجی ----------
    private fun attachDialog() {
        AlertDialog.Builder(act).setItems(arrayOf("🖼  وێنە یان ڤیدیۆ لە گەلەری", "📷  وێنەگرتن بە کامێرا", "📎  فایل")) { _, i ->
            when (i) {
                0 -> picker.launch(arrayOf("image/*", "video/*"))
                1 -> takePhoto()
                2 -> picker.launch(arrayOf("*/*"))
            }
        }.show()
    }

    private fun takePhoto() {
        if (!act.need(Manifest.permission.CAMERA)) return
        try {
            val f = File(Hub.mediaDir, "cam_${System.currentTimeMillis()}.jpg"); f.createNewFile(); camFile = f
            camera.launch(FileProvider.getUriForFile(act, act.packageName + ".files", f))
        } catch (e: Exception) { Toast.makeText(act, "کامێرا نەکرایەوە", Toast.LENGTH_SHORT).show() }
    }

    private fun emojiDialog() {
        val es = listOf("😀","😁","😂","🤣","😊","😍","😘","😎","🤔","😢","😭","😡","👍","👎","👏","🙏","💪","❤","🔥","🎉",
            "✨","🌹","🏠","📶","📞","🎤","📷","😴","🤝","🙌","😅","🥰")
        val grid = GridLayout(act).apply { columnCount = 6; setPadding(act.dp(8), act.dp(8), act.dp(8), act.dp(8)) }
        var d: AlertDialog? = null
        for (e in es) grid.addView(TextView(act).apply {
            text = e; textSize = 28f; setPadding(act.dp(10), act.dp(6), act.dp(10), act.dp(6))
            setOnClickListener { input.append(e); d?.dismiss() }
        })
        d = AlertDialog.Builder(act).setView(ScrollView(act).apply { addView(grid) }).create()
        d?.show()
    }

    // ---------- بلۆکی نامە ----------
    private fun tv(t: String, fg: Int, click: (() -> Unit)? = null) = TextView(act).apply {
        text = t; textSize = 16f; setTextColor(fg)
        maxWidth = (act.resources.displayMetrics.widthPixels * 0.72).toInt()
        if (click != null) { setOnClickListener { click() }; setPadding(0, act.dp(6), 0, act.dp(6)) }
    }

    private fun bubble(m: Msg): View {
        val fg = if (m.mine) Color.WHITE else act.col(R.color.fg)
        val b = LinearLayout(act).apply {
            orientation = VERTICAL
            setPadding(act.dp(12), act.dp(8), act.dp(12), act.dp(6))
            background = GradientDrawable().apply {
                cornerRadius = act.dp(16).toFloat()
                setColor(act.col(if (m.mine) R.color.bubble_mine else R.color.bubble_other))
            }
            layoutParams = FrameLayout.LayoutParams(WRAP, WRAP, if (m.mine) Gravity.RIGHT else Gravity.LEFT)
                .apply { setMargins(act.dp(8), act.dp(3), act.dp(8), act.dp(3)) }
        }
        // ناوی ناردەر (کرتەی لەسەر = چاتی تایبەت)
        if (!m.mine && peer == null) b.addView(TextView(act).apply {
            text = m.from; textSize = 12f; setTypeface(null, Typeface.BOLD); setTextColor(act.col(R.color.name_color))
            setOnClickListener { act.startActivity(Intent(act, PrivateChatActivity::class.java).putExtra("peer", m.from)) }
        })
        val path = m.path
        when (m.type) {
            "text" -> b.addView(tv(m.text, fg))
            "image" -> {
                val bmp = if (path != null) bitmap(path) else null
                if (bmp != null) b.addView(ImageView(act).apply {
                    setImageBitmap(bmp); adjustViewBounds = true
                    maxWidth = (act.resources.displayMetrics.widthPixels * 0.72).toInt(); maxHeight = act.dp(320)
                    setOnClickListener { if (path != null) openFile(act, path, "image") }
                }) else b.addView(tv("🖼 وێنە", fg))
            }
            "video" -> b.addView(tv("▶  ڤیدیۆ", fg) { if (path != null) openFile(act, path, "video") })
            "audio" -> b.addView(tv("🎤  ▶  دەنگ", fg) { if (path != null) Player.toggle(path) })
            else -> b.addView(tv("📎  " + m.text, fg) { if (path != null) openFile(act, path, "file") })
        }
        b.addView(TextView(act).apply {
            text = timeStr(m.time); textSize = 10f
            setTextColor(if (m.mine) 0xCCFFFFFF.toInt() else act.col(R.color.muted))
        }, LayoutParams(WRAP, WRAP).apply { gravity = Gravity.END })
        return b
    }

    private fun bitmap(path: String): Bitmap? {
        cache.get(path)?.let { return it }
        return try {
            val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(path, o)
            var s = 1
            while (o.outWidth / s > 900) s *= 2
            var bmp = BitmapFactory.decodeFile(path, BitmapFactory.Options().apply { inSampleSize = s }) ?: return null
            val deg = when (ExifInterface(path).getAttributeInt(ExifInterface.TAG_ORIENTATION, 1)) { 6 -> 90f; 3 -> 180f; 8 -> 270f; else -> 0f }
            if (deg != 0f) bmp = Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, Matrix().apply { postRotate(deg) }, true)
            cache.put(path, bmp); bmp
        } catch (_: Exception) { null }
    }
}
