package com.homeonline.app

import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaRecorder
import android.net.Uri
import android.net.wifi.WifiManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.OpenableColumns
import android.provider.Settings
import androidx.core.app.NotificationCompat
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.FileOutputStream
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketTimeoutException
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

data class Peer(val id: String, var name: String, var ip: String, var seen: Long)

data class Msg(
    val mid: String, val from: String, val to: String, val type: String,
    val text: String, val path: String?, val time: Long, val mine: Boolean
)

/** هەموو تۆڕ و داتای بەرنامەکە لێرەیە: دۆزینەوەی کەسەکان (UDP)، ناردنی نامە (TCP)، پەیوەندی دەنگی (UDP). */
object Hub {
    const val UDP = 45454
    const val TCP = 45455
    const val AUDIO = 45456
    const val ALL = "ALL"

    private lateinit var ctx: Context
    lateinit var prefs: SharedPreferences
    var myId = ""
    @Volatile var myName = ""
    @Volatile var suggested: String? = null

    val peers = ConcurrentHashMap<String, Peer>()
    val msgs = CopyOnWriteArrayList<Msg>()
    val listeners = CopyOnWriteArrayList<Runnable>()
    val main = Handler(Looper.getMainLooper())
    private val pool: ExecutorService = Executors.newCachedThreadPool()

    @Volatile private var running = false
    @Volatile var visible = 0
    @Volatile var unlocked = false
    @Volatile var incoming: Peer? = null
    @Volatile var callPeer: Peer? = null
    @Volatile var inCall = false
    @Volatile private var audioRun = false
    private var initDone = false

    val mediaDir: File get() = File(ctx.filesDir, "media").also { it.mkdirs() }
    private val msgFile: File get() = File(ctx.filesDir, "messages.jsonl")
    private fun now() = System.currentTimeMillis()

    @Synchronized
    fun init(c: Context) {
        if (initDone) return
        initDone = true
        ctx = c.applicationContext
        prefs = ctx.getSharedPreferences("ho", Context.MODE_PRIVATE)
        myId = Settings.Secure.getString(ctx.contentResolver, Settings.Secure.ANDROID_ID)
            ?: prefs.getString("rid", null)
            ?: UUID.randomUUID().toString().also { prefs.edit().putString("rid", it).apply() }
        myName = prefs.getString("name", "") ?: ""
        channels()
        loadMsgs()
        start()
    }

    fun changed() { main.post { for (l in listeners) l.run() } }
    fun isOnline(p: Peer) = now() - p.seen < 12000
    fun nameTaken(n: String) = peers.values.any { it.name.equals(n, true) && it.id != myId }
    fun setName(n: String) { myName = n; prefs.edit().putString("name", n).apply() }

    private fun channels() {
        if (Build.VERSION.SDK_INT >= 26) {
            val nm = ctx.getSystemService(NotificationManager::class.java)
            nm.createNotificationChannel(NotificationChannel("msgs", "Messages", NotificationManager.IMPORTANCE_HIGH))
            nm.createNotificationChannel(NotificationChannel("svc", "Service", NotificationManager.IMPORTANCE_LOW))
        }
    }

    // ---------- ناوی ناسراو (بۆ گەڕانەوەی ناو دوای سڕینەوە) ----------
    private fun knownName(id: String): String? = try {
        JSONObject(prefs.getString("known", "{}")!!).optString(id, "").ifEmpty { null }
    } catch (_: Exception) { null }

    private fun remember(id: String, n: String) {
        try {
            val j = JSONObject(prefs.getString("known", "{}")!!)
            if (j.optString(id) != n) { j.put(id, n); prefs.edit().putString("known", j.toString()).apply() }
        } catch (_: Exception) {}
    }

    // ---------- هەڵگرتنی نامەکان ----------
    private fun toJson(m: Msg) = JSONObject().put("mid", m.mid).put("from", m.from).put("to", m.to)
        .put("type", m.type).put("text", m.text).put("path", m.path ?: "").put("time", m.time).put("mine", m.mine)

    private fun loadMsgs() {
        try {
            if (msgFile.exists()) msgFile.forEachLine { l ->
                try {
                    val j = JSONObject(l)
                    msgs.add(Msg(j.getString("mid"), j.getString("from"), j.getString("to"), j.getString("type"),
                        j.optString("text"), j.optString("path").ifEmpty { null }, j.getLong("time"), j.getBoolean("mine")))
                } catch (_: Exception) {}
            }
        } catch (_: Exception) {}
    }

    private fun saveMsg(m: Msg) = pool.execute {
        try { synchronized(msgs) { msgFile.appendText(toJson(m).toString() + "\n") } } catch (_: Exception) {}
    }

    // ---------- دەستپێکردنی تۆڕ ----------
    @Synchronized
    fun start() {
        if (running) return
        running = true
        locks()
        udpListen(); udpBeat(); tcpServer()
    }

    @SuppressLint("WifiManagerLeak")
    private fun locks() {
        try {
            val w = ctx.getSystemService(Context.WIFI_SERVICE) as WifiManager
            w.createMulticastLock("ho").apply { setReferenceCounted(false); acquire() }
            @Suppress("DEPRECATION")
            w.createWifiLock(WifiManager.WIFI_MODE_FULL_HIGH_PERF, "ho").apply { setReferenceCounted(false); acquire() }
        } catch (_: Exception) {}
    }

    private fun udpListen() = pool.execute {
        while (running) {
            try {
                val s = DatagramSocket(null)
                s.reuseAddress = true; s.broadcast = true
                s.bind(InetSocketAddress(UDP))
                val buf = ByteArray(1024)
                while (running) {
                    val p = DatagramPacket(buf, buf.size)
                    s.receive(p)
                    val ip = p.address.hostAddress ?: continue
                    val t = String(p.data, 0, p.length, Charsets.UTF_8).split("|")
                    when (t[0]) {
                        "HO" -> if (t.size >= 3 && t[1] != myId) {
                            val old = peers[t[1]]
                            peers[t[1]] = Peer(t[1], t[2], ip, now())
                            remember(t[1], t[2])
                            if (old == null || old.name != t[2] || old.ip != ip) changed()
                        }
                        "WHO" -> if (t.size >= 2 && t[1] != myId) {
                            val n = knownName(t[1])
                            if (n != null) udpTo(ip, "ME|${t[1]}|$n")
                        }
                        "ME" -> if (t.size >= 3 && t[1] == myId && myName.isEmpty()) { suggested = t[2]; changed() }
                    }
                }
            } catch (_: Exception) { try { Thread.sleep(2000) } catch (_: Exception) {} }
        }
    }

    private fun udpBeat() = pool.execute {
        while (running) {
            broadcast(if (myName.isNotEmpty()) "HO|$myId|$myName" else "WHO|$myId")
            try { Thread.sleep(3000) } catch (_: Exception) {}
        }
    }

    private fun broadcast(text: String) {
        val data = text.toByteArray(Charsets.UTF_8)
        try {
            DatagramSocket().use { s ->
                s.broadcast = true
                val targets = mutableSetOf("255.255.255.255")
                try {
                    @Suppress("DEPRECATION")
                    val d = (ctx.getSystemService(Context.WIFI_SERVICE) as WifiManager).dhcpInfo
                    if (d != null && d.ipAddress != 0) {
                        val b = (d.ipAddress and d.netmask) or d.netmask.inv()
                        targets.add("${b and 255}.${(b shr 8) and 255}.${(b shr 16) and 255}.${(b shr 24) and 255}")
                    }
                } catch (_: Exception) {}
                for (t in targets) try { s.send(DatagramPacket(data, data.size, InetAddress.getByName(t), UDP)) } catch (_: Exception) {}
            }
        } catch (_: Exception) {}
    }

    private fun udpTo(ip: String, text: String) {
        try {
            DatagramSocket().use { s ->
                val d = text.toByteArray(Charsets.UTF_8)
                s.send(DatagramPacket(d, d.size, InetAddress.getByName(ip), UDP))
            }
        } catch (_: Exception) {}
    }

    private fun tcpServer() = pool.execute {
        while (running) {
            try {
                val ss = ServerSocket()
                ss.reuseAddress = true
                ss.bind(InetSocketAddress(TCP))
                while (running) { val c = ss.accept(); pool.execute { handle(c) } }
            } catch (_: Exception) { try { Thread.sleep(2000) } catch (_: Exception) {} }
        }
    }

    private fun handle(c: Socket) {
        try {
            c.use { sock ->
                val ip = sock.inetAddress.hostAddress ?: ""
                val inp = DataInputStream(BufferedInputStream(sock.getInputStream()))
                val h = JSONObject(inp.readUTF())
                val size = inp.readLong()
                var path: String? = null
                if (size > 0) {
                    val ext = h.optString("ext", "bin").filter { it.isLetterOrDigit() }.take(6).ifEmpty { "bin" }
                    val f = File(mediaDir, "${UUID.randomUUID()}.$ext")
                    FileOutputStream(f).use { o ->
                        val b = ByteArray(16384); var left = size
                        while (left > 0) {
                            val n = inp.read(b, 0, minOf(b.size.toLong(), left).toInt())
                            if (n < 0) break
                            o.write(b, 0, n); left -= n
                        }
                    }
                    path = f.absolutePath
                }
                onReceive(h, ip, path)
            }
        } catch (_: Exception) {}
    }

    private fun onReceive(h: JSONObject, ip: String, path: String?) {
        val type = h.getString("type"); val fromId = h.getString("fromId"); val from = h.getString("from")
        val peer = Peer(fromId, from, ip, now())
        peers[fromId] = peer; remember(fromId, from)
        when (type) {
            "call_req" -> if (inCall || callPeer != null || incoming != null) ctl(peer, "call_busy")
                          else { incoming = peer; notifyText(from, "پەیوەندی دەکات...", 2, true); changed() }
            "call_acc" -> if (callPeer?.id == fromId && !inCall) { startAudio(ip); changed() }
            "call_end", "call_busy" -> if (callPeer?.id == fromId || incoming?.id == fromId) endCall(false)
            else -> {
                val to = h.optString("to", ALL)
                if (to != ALL && to != myName) return
                val m = Msg(h.optString("mid", UUID.randomUUID().toString()), from, to, type, h.optString("text"), path, now(), false)
                msgs.add(m); saveMsg(m)
                val body = when (type) { "text" -> m.text; "image" -> "📷 وێنە"; "video" -> "🎬 ڤیدیۆ"; "audio" -> "🎤 دەنگ"; else -> "📎 " + m.text }
                notifyText(if (to == ALL) "$from (گروپ)" else from, body, 1, false)
                changed()
            }
        }
    }

    private fun notifyText(title: String, text: String, id: Int, ignoreMute: Boolean) {
        if (visible > 0) return
        if (!ignoreMute && prefs.getBoolean("mute", false)) return
        val pi = PendingIntent.getActivity(ctx, 0,
            Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val n = NotificationCompat.Builder(ctx, "msgs").setSmallIcon(android.R.drawable.stat_notify_chat)
            .setContentTitle(title).setContentText(text).setAutoCancel(true).setContentIntent(pi).build()
        try { (ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).notify(id, n) } catch (_: Exception) {}
    }

    // ---------- ناردن ----------
    fun send(to: String, type: String, text: String, file: File?, ext: String) {
        val mid = UUID.randomUUID().toString()
        val m = Msg(mid, myName, to, type, text, file?.absolutePath, now(), true)
        msgs.add(m); saveMsg(m); changed()
        val targets = if (to == ALL) peers.values.filter { isOnline(it) } else peers.values.filter { it.name == to && isOnline(it) }
        for (p in targets) pool.execute {
            deliver(p, JSONObject().put("mid", mid).put("type", type).put("to", to).put("text", text).put("ext", ext), file)
        }
    }

    private fun deliver(p: Peer, h: JSONObject, f: File?): Boolean = try {
        Socket().use { s ->
            s.connect(InetSocketAddress(p.ip, TCP), 3000)
            h.put("from", myName).put("fromId", myId)
            val o = DataOutputStream(BufferedOutputStream(s.getOutputStream()))
            o.writeUTF(h.toString()); o.writeLong(f?.length() ?: 0L)
            if (f != null) f.inputStream().use { it.copyTo(o) }
            o.flush(); true
        }
    } catch (_: Exception) { false }

    fun sendUri(to: String, uri: Uri) = pool.execute {
        val mime = ctx.contentResolver.getType(uri) ?: ""
        val r = copyToMedia(uri) ?: return@execute
        val type = when {
            mime.startsWith("image") -> "image"; mime.startsWith("video") -> "video"
            mime.startsWith("audio") -> "audio"; else -> "file"
        }
        send(to, type, if (type == "file") r.third else "", r.first, r.second)
    }

    private fun copyToMedia(uri: Uri): Triple<File, String, String>? = try {
        var name = "file"
        ctx.contentResolver.query(uri, null, null, null, null)?.use { c ->
            if (c.moveToFirst()) { val i = c.getColumnIndex(OpenableColumns.DISPLAY_NAME); if (i >= 0) name = c.getString(i) }
        }
        val ext = name.substringAfterLast('.', "bin").filter { it.isLetterOrDigit() }.take(6).ifEmpty { "bin" }
        val f = File(mediaDir, "out_${now()}.$ext")
        val ins = ctx.contentResolver.openInputStream(uri)
        if (ins == null) null else { ins.use { i -> f.outputStream().use { i.copyTo(it) } }; Triple(f, ext, name) }
    } catch (_: Exception) { null }

    // ---------- پەیوەندی دەنگی ----------
    private fun ctl(p: Peer, type: String) = pool.execute {
        deliver(p, JSONObject().put("mid", UUID.randomUUID().toString()).put("type", type).put("to", p.name), null)
    }

    fun callStart(p: Peer) {
        if (inCall || callPeer != null || incoming != null) return
        callPeer = p; ctl(p, "call_req"); changed()
        main.postDelayed({ if (callPeer?.id == p.id && !inCall) endCall(true) }, 30000)
    }

    fun callAccept() {
        val p = incoming ?: return
        incoming = null; callPeer = p; ctl(p, "call_acc"); startAudio(p.ip); changed()
    }

    fun callReject() { incoming?.let { ctl(it, "call_end") }; incoming = null; changed() }

    fun endCall(tell: Boolean) {
        callPeer?.let { if (tell) ctl(it, "call_end") }
        incoming = null; callPeer = null; stopAudio(); changed()
    }

    private fun audioMgr() = ctx.getSystemService(Context.AUDIO_SERVICE) as AudioManager

    @SuppressLint("MissingPermission")
    private fun startAudio(ip: String) {
        if (audioRun) return
        audioRun = true; inCall = true
        try { audioMgr().mode = AudioManager.MODE_IN_COMMUNICATION } catch (_: Exception) {}
        val rate = 16000
        pool.execute { // مایک -> ڕاوتەر
            var rec: AudioRecord? = null
            val sock = DatagramSocket()
            try {
                val min = AudioRecord.getMinBufferSize(rate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
                rec = AudioRecord(MediaRecorder.AudioSource.VOICE_COMMUNICATION, rate,
                    AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, maxOf(min, 4096))
                val addr = InetAddress.getByName(ip); val buf = ByteArray(1280)
                rec.startRecording()
                while (audioRun) { val n = rec.read(buf, 0, buf.size); if (n > 0) sock.send(DatagramPacket(buf, n, addr, AUDIO)) }
            } catch (_: Exception) {
            } finally {
                try { rec?.stop() } catch (_: Exception) {}
                try { rec?.release() } catch (_: Exception) {}
                sock.close()
            }
        }
        pool.execute { // ڕاوتەر -> بڵندگۆ
            var track: AudioTrack? = null
            var sock: DatagramSocket? = null
            try {
                val min = AudioTrack.getMinBufferSize(rate, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT)
                @Suppress("DEPRECATION")
                track = AudioTrack(AudioManager.STREAM_VOICE_CALL, rate, AudioFormat.CHANNEL_OUT_MONO,
                    AudioFormat.ENCODING_PCM_16BIT, maxOf(min, 4096), AudioTrack.MODE_STREAM)
                sock = DatagramSocket(null).apply { reuseAddress = true; soTimeout = 1000; bind(InetSocketAddress(AUDIO)) }
                track.play()
                val buf = ByteArray(2048)
                while (audioRun) {
                    val p = DatagramPacket(buf, buf.size)
                    try { sock.receive(p); track.write(p.data, 0, p.length) } catch (_: SocketTimeoutException) {}
                }
            } catch (_: Exception) {
            } finally {
                try { track?.stop() } catch (_: Exception) {}
                try { track?.release() } catch (_: Exception) {}
                sock?.close()
            }
        }
    }

    private fun stopAudio() {
        audioRun = false; inCall = false
        try { audioMgr().mode = AudioManager.MODE_NORMAL } catch (_: Exception) {}
    }
}
