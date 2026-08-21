package com.kusumamotors.admin.activity

import android.content.Context
import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import androidx.fragment.app.Fragment
import com.google.android.material.bottomnavigation.BottomNavigationView
import com.kusumamotors.admin.ui.DashboardFragment
import com.kusumamotors.admin.R
import com.kusumamotors.admin.ui.ListSoonFragment
import com.kusumamotors.admin.ui.RiwayatFragment
import com.kusumamotors.admin.ui.SettingFragment

class MainActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        val bottomNav = findViewById<BottomNavigationView>(R.id.bottom_navigation)

        // Halaman awal default saat aplikasi dibuka: Dashboard
        loadFragment(DashboardFragment())

        // Logika perpindahan halaman saat menu diklik
        bottomNav.setOnItemSelectedListener { item ->
            when (item.itemId) {
                R.id.nav_home -> loadFragment(DashboardFragment())
                R.id.nav_soon -> loadFragment(ListSoonFragment ())
                R.id.nav_riwayat -> loadFragment(RiwayatFragment())
                R.id.nav_setting -> loadFragment(SettingFragment())
            }
            true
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

    private fun loadFragment(fragment: Fragment) {
        supportFragmentManager.beginTransaction()
            .replace(R.id.fragment_container, fragment)
            .commit()
    }

}