package com.kusumamotors.admin.activity

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.View
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.fragment.app.Fragment
import com.google.android.material.bottomnavigation.BottomNavigationView
import com.kusumamotors.admin.R
import com.kusumamotors.admin.databinding.DialogDetailAntreanBinding
import com.kusumamotors.admin.model.Antrean
import com.kusumamotors.admin.service.NotifikasiSchedulerWorker
import com.kusumamotors.admin.ui.DashboardFragment
import com.kusumamotors.admin.ui.ListSoonFragment
import com.kusumamotors.admin.ui.RiwayatFragment
import com.kusumamotors.admin.ui.SettingFragment
import androidx.work.*
import java.text.SimpleDateFormat
import java.util.*
import java.util.concurrent.TimeUnit

class MainActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        androidx.appcompat.app.AppCompatDelegate.setDefaultNightMode(
            androidx.appcompat.app.AppCompatDelegate.MODE_NIGHT_NO
        )

        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        window.statusBarColor = android.graphics.Color.parseColor("#121212")

        val bottomNav = findViewById<BottomNavigationView>(R.id.bottom_navigation)

        if (savedInstanceState == null) {
            loadFragment(DashboardFragment())
        }

        bottomNav.setOnItemSelectedListener { item ->
            when (item.itemId) {
                R.id.nav_home -> loadFragment(DashboardFragment())
                R.id.nav_soon -> loadFragment(ListSoonFragment())
                R.id.nav_riwayat -> loadFragment(RiwayatFragment())
                R.id.nav_setting -> loadFragment(SettingFragment())
            }
            true
        }

        izinNotifikasi()
        tokenFcm()
        pasangJadwalNotifikasiLokal()

        // Panggil penanganan intent saat Activity baru saja di-create (klik dari notif HP mati/background)
        handleNotificationIntent(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        // Panggil penanganan intent saat Activity sudah jalan lalu diklik lagi (foreground)
        handleNotificationIntent(intent)
    }

    private fun izinNotifikasi() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) !=
                android.content.pm.PackageManager.PERMISSION_GRANTED) {
                requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 101)
            }
        }
    }

    private fun handleNotificationIntent(intent: Intent?) {
        if (intent == null) return

        // Cek Action untuk mengetahui jenis notifikasinya
        val action = intent.getStringExtra("EXTRA_ACTION") ?: intent.getStringExtra("action") ?: ""

        val idReservasi = intent.getStringExtra("EXTRA_ID_RESERVASI")
            ?: intent.getStringExtra("idReservasi")
            ?: intent.getStringExtra("id_reservasi")
            ?: intent.getStringExtra("id")
            ?: ""

        intent.removeExtra("EXTRA_ID_RESERVASI")
        intent.removeExtra("idReservasi")
        intent.removeExtra("id_reservasi")
        intent.removeExtra("id")
        intent.removeExtra("EXTRA_ACTION")

        val bottomNav = findViewById<BottomNavigationView>(R.id.bottom_navigation)

        if (idReservasi.isEmpty() && action.isNotEmpty()) {
            when {
                action.contains("RUTIN") || action.contains("EVALUASI") -> {
                    bottomNav.selectedItemId = R.id.nav_riwayat
                }
                action.contains("H1_1600") || action.contains("KONFIRMASI") -> {
                    bottomNav.selectedItemId = R.id.nav_soon
                }
                else -> {
                    bottomNav.selectedItemId = R.id.nav_home
                }
            }
            return // Hentikan eksekusi di sini, karena tidak ada ID untuk Pop-up Dialog
        }

        // SKENARIO 2: Notifikasi FCM dari Vercel (Reservasi Baru) -> Punya ID Reservasi
        if (idReservasi.isNotEmpty()) {
            fetchAndShowDialogFromNotification(idReservasi, action)
        }
    }

    override fun attachBaseContext(newBase: Context) {
        val prefs = newBase.getSharedPreferences("app_settings", Context.MODE_PRIVATE)
        val fontScale = prefs.getFloat("font_scale", 1.0f)

        val config = newBase.resources.configuration
        config.fontScale = fontScale

        val updatedContext = newBase.createConfigurationContext(config)
        super.attachBaseContext(updatedContext)
    }

    private fun tokenFcm() {
        com.google.firebase.messaging.FirebaseMessaging.getInstance().token
            .addOnCompleteListener { task ->
                if (task.isSuccessful) {
                    val token = task.result ?: return@addOnCompleteListener
                    android.util.Log.d("FCM_TOKEN", "Token didapat: $token")
                    simpanTokenKeFirebase(token)
                } else {
                    android.util.Log.e("FCM_TOKEN", "Gagal mengambil token FCM", task.exception)
                }
            }
    }

    // MODIFIKASI: Routing tab berdasarkan aksi / tanggal
    private fun fetchAndShowDialogFromNotification(idReservasi: String, actionType: String) {
        val dbRef = com.google.firebase.database.FirebaseDatabase.getInstance()
            .getReference("reservasi").child(idReservasi)

        dbRef.addListenerForSingleValueEvent(object : com.google.firebase.database.ValueEventListener {
            override fun onDataChange(snapshot: com.google.firebase.database.DataSnapshot) {
                if (!isFinishing && !isDestroyed) {
                    val item = snapshot.getValue(Antrean::class.java)
                    if (item != null) {
                        item.id = snapshot.key ?: ""

                        val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
                        val tglHariIni = sdf.format(Date())
                        val bottomNav = findViewById<BottomNavigationView>(R.id.bottom_navigation)

                        // 1. Jika itu adalah Reminder H-3 Rutin / Evaluasi -> Arahkan ke RIWAYAT
                        if (actionType.contains("RUTIN") || actionType.contains("EVALUASI") || item.status == "Selesai") {
                            bottomNav.selectedItemId = R.id.nav_riwayat
                        }
                        // 2. Jika Reservasi untuk Hari Ini -> Arahkan ke DASHBOARD
                        else if (item.tanggalReservasi == tglHariIni) {
                            bottomNav.selectedItemId = R.id.nav_home
                        }
                        // 3. Jika Reservasi untuk Mendatang -> Arahkan ke LIST SOON
                        else {
                            bottomNav.selectedItemId = R.id.nav_soon
                        }

                        // Munculkan dialog Pop-Up detail pelanggan
                        showDialogDetailNotifikasi(item)
                    }
                }
            }

            override fun onCancelled(error: com.google.firebase.database.DatabaseError) {}
        })
    }

    private fun showDialogDetailNotifikasi(item: Antrean) {
        val dialogBinding = DialogDetailAntreanBinding.inflate(layoutInflater)
        val dialog = AlertDialog.Builder(this)
            .setView(dialogBinding.root)
            .create()

        dialog.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))

        with(dialogBinding) {
            tvDetailPlat.text = item.platNomor
            tvDetailNama.text = item.displayNama
            tvDetailUnit.text = item.displayUnit
            tvDetailWa.text = item.displayWa

            val jamStr = item.displayJam
            tvDetailTglJam.text = if (jamStr.isNotEmpty()) {
                "${item.tanggalReservasi} | $jamStr"
            } else {
                item.tanggalReservasi
            }

            tvDetailKeluhan.text = item.displayCatatan.ifEmpty { "-" }
            tvDetailKeluhan.visibility = View.VISIBLE
            tvDetailLayanan.text = item.layanan

            etDetailCatatanAdmin.visibility = View.GONE
            btnSimpanCatatanAdmin.visibility = View.GONE

            if (item.tanggalReminder.isNotEmpty()) {
                rowReminder.visibility = View.VISIBLE
                tvDetailTglReminder.text = item.tanggalReminder
            } else {
                rowReminder.visibility = View.GONE
            }

            if (item.isHomeService) {
                rowAlamat.visibility = View.VISIBLE
                btnBukaMaps.visibility = View.VISIBLE
                layoutMapPreview.visibility = View.VISIBLE
                tvDetailAlamat.text = if (item.hasGpsLocation) {
                    "Titik GPS (${item.latitude}, ${item.longitude})"
                } else {
                    item.alamat.ifEmpty { "-" }
                }

                btnBukaMaps.setOnClickListener {
                    val labelMaps = "Home Service - ${item.displayNama}"
                    val mapUri = if (item.hasGpsLocation) {
                        Uri.parse("geo:${item.latitude},${item.longitude}?q=${item.latitude},${item.longitude}($labelMaps)")
                    } else {
                        Uri.parse("geo:0,0?q=${Uri.encode(item.alamat)}")
                    }
                    startActivity(Intent(Intent.ACTION_VIEW, mapUri))
                }
            } else {
                rowAlamat.visibility = View.GONE
                btnBukaMaps.visibility = View.GONE
                layoutMapPreview.visibility = View.GONE
            }

            btnCloseDetail.setOnClickListener { dialog.dismiss() }

            btnHubungiWa.setOnClickListener {
                var wa = item.displayWa.replace("[^0-9]".toRegex(), "")
                if (wa.startsWith("0")) wa = "62" + wa.substring(1)

                val infoWaktu = try {
                    val parser = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
                    val formatter = SimpleDateFormat("EEEE, d MMMM yyyy", Locale("id", "ID"))
                    val dateObj = parser.parse(item.tanggalReservasi)
                    val tglIndo = if (dateObj != null) formatter.format(dateObj) else item.tanggalReservasi

                    if (item.displayJam.isNotEmpty()) "$tglIndo jam ${item.displayJam}" else tglIndo
                } catch (e: Exception) {
                    if (item.displayJam.isNotEmpty()) "${item.tanggalReservasi} jam ${item.displayJam}" else item.tanggalReservasi
                }

                val pesanText = "Halo Pak/Bu ${item.displayNama}, kami dari Kusuma Motors ingin mengonfirmasi mengenai reservasi servis untuk kendaraan ${item.displayUnit} [${item.platNomor}]. Apakah benar melakukan reservasi pada $infoWaktu?\n\nMohon konfirmasi: Ya / Tidak"

                val urlWa = "https://api.whatsapp.com/send?phone=$wa&text=${Uri.encode(pesanText)}"
                startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(urlWa)))
            }
        }

        dialog.show()
    }

    private fun simpanTokenKeFirebase(token: String) {
        val databaseRef = com.google.firebase.database.FirebaseDatabase.getInstance().reference

        databaseRef.child("admin_token").setValue(token)
            .addOnSuccessListener {
                android.util.Log.d("FCM_TOKEN", "Token Admin Berhasil Diperbarui di Firebase!")
            }
            .addOnFailureListener { error ->
                android.util.Log.e("FCM_TOKEN", "Gagal menyimpan token: ${error.message}")
            }
    }

    private fun pasangJadwalNotifikasiLokal() {
        jadwalkanJamSpesifik("SERVIS_RUTIN_0800", 8, 0)
        jadwalkanJamSpesifik("KONFIRMASI_H1_1600", 16, 0)
        jadwalkanJamSpesifik("EVALUASI_2000", 20, 0)
    }

    private fun jadwalkanJamSpesifik(tag: String, jam: Int, menit: Int) {
        val currentDate = Calendar.getInstance()
        val dueDate = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, jam)
            set(Calendar.MINUTE, menit)
            set(Calendar.SECOND, 0)
        }

        if (dueDate.before(currentDate)) {
            dueDate.add(Calendar.HOUR_OF_DAY, 24)
        }

        // PERBAIKAN TYPO: Menambahkan tanda kurang (-) di timeDiff
        val timeDiff = dueDate.timeInMillis - currentDate.timeInMillis
        val inputData = Data.Builder().putString("TIPE_NOTIFIKASI", tag).build()

        val dailyWorkRequest = PeriodicWorkRequestBuilder<NotifikasiSchedulerWorker>(24, TimeUnit.HOURS)
            .setInitialDelay(timeDiff, TimeUnit.MILLISECONDS)
            .setInputData(inputData)
            .addTag(tag)
            .build()

        WorkManager.getInstance(this).enqueueUniquePeriodicWork(
            tag,
            ExistingPeriodicWorkPolicy.KEEP,
            dailyWorkRequest
        )
    }

    private fun loadFragment(fragment: Fragment) {
        supportFragmentManager.beginTransaction()
            .replace(R.id.fragment_container, fragment)
            .commit()
    }
}