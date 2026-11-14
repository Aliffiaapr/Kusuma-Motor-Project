package com.kusumamotors.admin.utils

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.net.Uri
import android.view.LayoutInflater
import android.view.View
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import com.kusumamotors.admin.databinding.DialogSuccessBinding

fun Context.showSuccessDialog(
    pesanDialog: String,
    nomorWa: String? = null,
    pesanWa: String? = null,
    judulDialog: String? = null,
    platNomor: String? = null,
    statusBaru: String? = null
) {
    val binding = DialogSuccessBinding.inflate(LayoutInflater.from(this))

    // KEMBALIKAN KE ALERT DIALOG (MENGAMBANG DI TENGAH)
    val dialog = AlertDialog.Builder(this)
        .setView(binding.root)
        .create()

    dialog.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))

    // Set Judul (Jika ada custom judul)
    if (!judulDialog.isNullOrEmpty()) {
        binding.tvTitleSuccess.text = judulDialog
    }

    binding.tvMessageSuccess.text = pesanDialog

    // Logika memunculkan Kapsul Kendaraan
    if (!platNomor.isNullOrEmpty() && !statusBaru.isNullOrEmpty()) {
        binding.layoutVehicleStatusStrip.visibility = View.VISIBLE
        binding.tvPlatNomorSuccess.text = platNomor
        binding.tvStatusBadgeSuccess.text = statusBaru

        // Pewarnaan dinamis badge di dalam dialog
        if (statusBaru.equals("Ditunda", ignoreCase = true)) {
            binding.cardStatusBadgeSuccess.setCardBackgroundColor(Color.parseColor("#450A0A"))
            binding.tvStatusBadgeSuccess.setTextColor(Color.parseColor("#EF4444"))
        } else {
            binding.cardStatusBadgeSuccess.setCardBackgroundColor(Color.parseColor("#16333D"))
            binding.tvStatusBadgeSuccess.setTextColor(Color.parseColor("#00C8FF"))
        }
    } else {
        binding.layoutVehicleStatusStrip.visibility = View.GONE
    }

    // Logika Tombol WA
    if (!nomorWa.isNullOrEmpty() && !pesanWa.isNullOrEmpty()) {
        binding.btnKirimWaSuccess.visibility = View.VISIBLE

        binding.btnKirimWaSuccess.setOnClickListener {
            dialog.dismiss()

            var formattedNumber = nomorWa.replace("[^0-9]".toRegex(), "")
            if (formattedNumber.startsWith("0")) {
                formattedNumber = "62" + formattedNumber.substring(1)
            }

            try {
                val url = "https://api.whatsapp.com/send?phone=$formattedNumber&text=${Uri.encode(pesanWa)}"
                val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
                startActivity(intent)
            } catch (e: Exception) {
                Toast.makeText(this, "Gagal membuka WhatsApp", Toast.LENGTH_SHORT).show()
            }
        }
    } else {
        binding.btnKirimWaSuccess.visibility = View.GONE
    }

    binding.btnOkSuccess.setOnClickListener {
        dialog.dismiss()
    }

    dialog.show()
}