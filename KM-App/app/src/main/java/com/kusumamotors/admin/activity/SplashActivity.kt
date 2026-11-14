package com.kusumamotors.admin.activity

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import androidx.appcompat.app.AppCompatActivity
import com.google.firebase.auth.FirebaseAuth
import com.kusumamotors.admin.R

class SplashActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_splash)

        window.statusBarColor = Color.parseColor("#121212")

        // Hanya skip splash jika benar-benar membawa data dari klik notifikasi
        val extras = intent.extras
        val isFromNotification = extras != null && (
                extras.containsKey("google.message_id") ||
                        extras.containsKey("FROM_NOTIFICATION") ||
                        extras.containsKey("antrean_id") ||
                        extras.containsKey("antreanId") ||
                        extras.containsKey("id_antrean")
                )

        if (isFromNotification) {
            checkUserSession()
        } else {
            Handler(Looper.getMainLooper()).postDelayed({
                checkUserSession()
            }, 2000)
        }
    }

    private fun checkUserSession() {
        val currentUser = FirebaseAuth.getInstance().currentUser

        if (currentUser != null) {
            val mainIntent = Intent(this, MainActivity::class.java).apply {
                intent.extras?.let { putExtras(it) }
            }
            startActivity(mainIntent)
        } else {
            startActivity(Intent(this, LoginActivity::class.java))
        }
        finish()
    }
}