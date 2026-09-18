package com.kusumamotors.admin.service

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.media.RingtoneManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.google.firebase.database.FirebaseDatabase
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import com.kusumamotors.admin.R
import com.kusumamotors.admin.activity.MainActivity

class MyFirebaseMessagingService : FirebaseMessagingService() {

    override fun onNewToken(token: String) {
        super.onNewToken(token)
        FirebaseDatabase.getInstance().reference
            .child("admin_token")
            .setValue(token)
    }

    override fun onMessageReceived(remoteMessage: RemoteMessage) {
        super.onMessageReceived(remoteMessage)

        // 1. Ambil Judul & Pesan dari Notification Payload / Data Payload
        val title = remoteMessage.notification?.title
            ?: remoteMessage.data["title"]
            ?: "Kusuma Motors Admin"

        val message = remoteMessage.notification?.body
            ?: remoteMessage.data["body"]
            ?: "Ada pembaruan data reservasi."

        // 2. Ambil Action & ID Reservasi (Mendukung ID dari Reservasi Baru, Cron Auto-Cancel, dan Cron Reminder H-1)
        val action = remoteMessage.data["action"] ?: ""
        val idReservasi = remoteMessage.data["idReservasi"]
            ?: remoteMessage.data["id_reservasi"]
            ?: ""

        tampilkanNotifikasiKustom(title, message, action, idReservasi)
    }

    private fun tampilkanNotifikasiKustom(
        title: String,
        message: String,
        action: String,
        idReservasi: String
    ) {
        val channelId = "kusuma_admin_channel_v2"
        val notificationId = System.currentTimeMillis().toInt()

        // Intent saat Notifikasi Diklik (Membuka MainActivity dengan membawa data Extra)
        val intent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra("EXTRA_ACTION", action)
            putExtra("EXTRA_ID_RESERVASI", idReservasi)
        }

        val pendingIntent = PendingIntent.getActivity(
            this,
            notificationId,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        // Suara Notifikasi bawaan HP
        val soundUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)

        // Desain Notifikasi
        val builder = NotificationCompat.Builder(this, channelId)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setColor(ContextCompat.getColor(this, R.color.primary_blue))
            .setContentTitle(title)
            .setContentText(message)
            .setStyle(NotificationCompat.BigTextStyle().bigText(message))
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setDefaults(NotificationCompat.DEFAULT_ALL)
            .setSound(soundUri)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)

        val notificationManager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        // Konfigurasi Channel Notifikasi untuk Android 8.0+
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                channelId,
                "Notifikasi Admin Kusuma Motors",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Channel khusus notifikasi reservasi baru dan pengingat antrean"
                enableLights(true)
                enableVibration(true)
            }
            notificationManager.createNotificationChannel(channel)
        }

        notificationManager.notify(notificationId, builder.build())
    }
}