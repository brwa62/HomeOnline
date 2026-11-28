package com.homeonline.app

import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat

/** ئەم خزمەتگوزارییە وا دەکات بەرنامەکە لە باکگراوندیش نامە وەربگرێت. */
class HomeService : Service() {
    override fun onBind(i: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        Hub.init(this)
        val pi = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val n = NotificationCompat.Builder(this, "svc")
            .setSmallIcon(android.R.drawable.stat_notify_chat)
            .setContentTitle("Home Online")
            .setContentText("ئامادەیە بۆ وەرگرتنی نامە")
            .setContentIntent(pi).setOngoing(true).build()
        ServiceCompat.startForeground(this, 1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        Hub.start()
    }

    override fun onStartCommand(i: Intent?, f: Int, id: Int) = START_STICKY
}
