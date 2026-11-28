package com.homeonline.app

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.media.MediaPlayer
import android.view.ViewGroup
import android.webkit.MimeTypeMap
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

const val MATCH = ViewGroup.LayoutParams.MATCH_PARENT
const val WRAP = ViewGroup.LayoutParams.WRAP_CONTENT

fun Context.dp(v: Int) = (v * resources.displayMetrics.density).toInt()
fun Context.col(id: Int) = ContextCompat.getColor(this, id)
fun timeStr(t: Long): String = SimpleDateFormat("HH:mm", Locale.US).format(Date(t))

fun openFile(a: Activity, path: String, type: String) {
    try {
        val f = File(path)
        val uri = FileProvider.getUriForFile(a, a.packageName + ".files", f)
        val mime = when (type) {
            "image" -> "image/*"; "video" -> "video/*"; "audio" -> "audio/*"
            else -> MimeTypeMap.getSingleton().getMimeTypeFromExtension(f.extension.lowercase()) ?: "*/*"
        }
        a.startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(uri, mime).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
    } catch (e: Exception) {
        Toast.makeText(a, "ناتوانرێت بکرێتەوە", Toast.LENGTH_SHORT).show()
    }
}

object Player {
    private var mp: MediaPlayer? = null
    private var cur = ""
    fun toggle(path: String) {
        val same = cur == path && mp != null
        stop()
        if (same) return
        try {
            mp = MediaPlayer().apply {
                setDataSource(path); prepare(); start()
                setOnCompletionListener { Player.stop() }
            }
            cur = path
        } catch (_: Exception) { stop() }
    }
    fun stop() {
        try { mp?.stop() } catch (_: Exception) {}
        try { mp?.release() } catch (_: Exception) {}
        mp = null; cur = ""
    }
}
