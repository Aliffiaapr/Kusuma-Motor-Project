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
    pesanWa: String? = null
) {
    // Menggunakan DialogSuccessBinding dari hasil rename dialog_success.xml
    val binding = DialogSuccessBinding.inflate(LayoutInflater.from(this))
    val dialog = AlertDialog.Builder(this)
        .setView(binding.root)
        .create()

    dialog.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))

    binding.tvMessageSuccess.text = pesanDialog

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