package com.kusumamotors.admin.service

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.media.RingtoneManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.work.Worker
import androidx.work.WorkerParameters
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.FirebaseDatabase
import com.google.firebase.database.ValueEventListener
import com.kusumamotors.admin.activity.MainActivity
import com.kusumamotors.admin.R
import java.text.SimpleDateFormat
import java.util.*

class NotifikasiSchedulerWorker(
    private val context: Context,
    workerParams: WorkerParameters
) : Worker(context, workerParams) {

    override fun doWork(): Result {
        val tipeNotif = inputData.getString("TIPE_NOTIFIKASI") ?: return Result.success()
        val databaseRef = FirebaseDatabase.getInstance().reference.child("reservasi")

        val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
        val todayStr = sdf.format(Date())

        val calendarBesok = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, 1) }
        val besokStr = sdf.format(calendarBesok.time)

        databaseRef.addListenerForSingleValueEvent(object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                if (!snapshot.exists()) return

                when (tipeNotif) {
                    // TIPE 2: EVALUASI ANTREAN JAM 20.00
                    "EVALUASI_2000" -> {
                        var pendingCount = 0
                        for (child in snapshot.children) {
                            val tgl = child.child("tanggalReservasi").value.toString()
                            val status = child.child("status").value.toString()
                            if (tgl == todayStr && (status == "Pending" || status == "Diproses")) {
                                pendingCount++
                            }
                        }
                        if (pendingCount > 0) {
                            tampilkanNotifikasiLokal(
                                "⚠️ Evaluasi Antrean Hari Ini!",
                                "Ada $pendingCount antrean hari ini yang belum selesai di-update. Klik untuk mengecek.",
                                tipeNotif
                            )
                        }
                    }

                    // TIPE 3: SERVIS RUTIN PAGI JAM 08.00 (Pengingat H-3 sebelum Tanggal Reminder)
                    "SERVIS_RUTIN_0800" -> {
                        val calH3 = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, 3) }
                        val targetH3Str = sdf.format(calH3.time)

                        var reminderCount = 0
                        for (child in snapshot.children) {
                            val tglReminder = child.child("tanggalReminder").value.toString()
                            val status = child.child("status").value.toString()

                            // Mengecek apakah tanggal reminder jatuh pada 3 hari lagi (H-3)
                            if (tglReminder == targetH3Str && (status == "Selesai" || status == "ACC")) {
                                reminderCount++
                            }
                        }

                        if (reminderCount > 0) {
                            tampilkanNotifikasiLokal(
                                "⚠️ Pengingat Servis Rutin (H-3)!",
                                "Ada $reminderCount pelanggan yang jadwal servis berkala 3 hari lagi. Klik untuk mengingatkan via WhatsApp.",
                                tipeNotif
                            )
                        }
                    }

                    // TIPE 4: KONFIRMASI H-1 LIST SOON JAM 16.00
                    "KONFIRMASI_H1_1600" -> {
                        var besokCount = 0
                        for (child in snapshot.children) {
                            val tgl = child.child("tanggalReservasi").value.toString()
                            if (tgl == besokStr) {
                                besokCount++
                            }
                        }
                        if (besokCount > 0) {
                            tampilkanNotifikasiLokal(
                                "📲 Konfirmasi Jadwal Besok (H-1)",
                                "Ada $besokCount reservasi untuk esok hari. Ingatkan pelanggan via WhatsApp sekarang.",
                                tipeNotif
                            )
                        }
                    }
                }
            }

            override fun onCancelled(error: DatabaseError) {}
        })

        return Result.success()
    }

    private fun tampilkanNotifikasiLokal(title: String, message: String, action: String) {
        val channelId = "kusuma_admin_scheduler_channel"
        val notificationId = System.currentTimeMillis().toInt()

        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra("EXTRA_ACTION", action)
        }

        val pendingIntent = PendingIntent.getActivity(
            context, notificationId, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val soundUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)

        val builder = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(message)
            .setStyle(NotificationCompat.BigTextStyle().bigText(message))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setSound(soundUri)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)

        val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                channelId, "Pengingat Berjadwal Admin", NotificationManager.IMPORTANCE_HIGH
            )
            notificationManager.createNotificationChannel(channel)
        }

        notificationManager.notify(notificationId, builder.build())
    }
}