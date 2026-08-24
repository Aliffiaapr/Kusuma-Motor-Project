package com.kusumamotors.admin.activity

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.View
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.google.firebase.auth.FirebaseAuth
import com.kusumamotors.admin.databinding.ActivityLoginBinding
import java.net.URLEncoder

class LoginActivity : AppCompatActivity() {

    private lateinit var binding: ActivityLoginBinding
    private lateinit var auth: FirebaseAuth
    private val nomorWaDeveloper = "6282324609083"

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityLoginBinding.inflate(layoutInflater)
        setContentView(binding.root)

        // Inisialisasi Firebase Auth
        auth = FirebaseAuth.getInstance()

        binding.btnLogin.setOnClickListener {
            var inputEmail = binding.etUsername.text.toString().trim()
            val inputPassword = binding.etPassword.text.toString().trim()

            // Jika tidak mengetik @gmail.com, otomatis ditambahkan oleh sistem
            if (!inputEmail.contains("@")) {
                inputEmail = "$inputEmail@gmail.com"
            }

            binding.tvErrorMessage.visibility = View.GONE

            when {
                inputEmail.isEmpty() -> {
                    binding.etUsername.error = "Email/Username wajib diisi!"
                    binding.etUsername.requestFocus()
                }
                inputPassword.isEmpty() -> {
                    binding.etPassword.error = "Password wajib diisi!"
                    binding.etPassword.requestFocus()
                }
                else -> {
                    // Login resmi menggunakan Firebase Auth (Sesuai UID di Rules Database)
                    auth.signInWithEmailAndPassword(inputEmail, inputPassword)
                        .addOnSuccessListener {
                            val intent = Intent(this, MainActivity::class.java)
                            startActivity(intent)
                            finish()
                        }
                        .addOnFailureListener {
                            binding.tvErrorMessage.text = "Email atau Password salah!"
                            binding.tvErrorMessage.visibility = View.VISIBLE

                            binding.etUsername.text?.clear()
                            binding.etPassword.text?.clear()
                            binding.etUsername.requestFocus()
                        }
                }
            }
        }

        // Fitur Lupa Password -> Buka WhatsApp Developer
        binding.tvLupaPassword.setOnClickListener {
            try {
                val pesan = "Halo Kak, saya admin Kusuma Motors lupa akses login. Mohon bantu reset akun."
                val url = "https://api.whatsapp.com/send?phone=$nomorWaDeveloper&text=${URLEncoder.encode(pesan, "UTF-8")}"

                val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
                startActivity(intent)
            } catch (e: Exception) {
                Toast.makeText(this, "Gagal membuka WhatsApp: ${e.message}", Toast.LENGTH_SHORT).show()
            }
        }
    }

    // Auto-Login: Jika sesi admin masih aktif, langsung buka Dashboard
    override fun onStart() {
        super.onStart()
        if (FirebaseAuth.getInstance().currentUser != null) {
            val intent = Intent(this, MainActivity::class.java)
            startActivity(intent)
            finish()
        }
    }
}