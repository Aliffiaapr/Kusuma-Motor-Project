package com.kusumamotors.admin.adapter

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.text.HtmlCompat
import androidx.recyclerview.widget.RecyclerView
import com.kusumamotors.admin.databinding.ItemAntreanRiwayatBinding
import com.kusumamotors.admin.model.Antrean
import java.text.SimpleDateFormat
import java.util.*

class RiwayatAdapter(
    private val context: Context,
    private var listAntrean: List<Antrean> = emptyList(),
    private val onItemClick: (Antrean) -> Unit
) : RecyclerView.Adapter<RiwayatAdapter.RiwayatViewHolder>() {

    inner class RiwayatViewHolder(val binding: ItemAntreanRiwayatBinding) :
        RecyclerView.ViewHolder(binding.root)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RiwayatViewHolder {
        val binding = ItemAntreanRiwayatBinding.inflate(
            LayoutInflater.from(parent.context), parent, false
        )
        return RiwayatViewHolder(binding)
    }

    override fun onBindViewHolder(holder: RiwayatViewHolder, position: Int) {
        val currentItem = listAntrean[position]
        val prevItem = if (position > 0) listAntrean[position - 1] else null

        with(holder.binding) {
            val currentMonthKey = getMonthYearKey(currentItem.tanggalReservasi)
            val prevMonthKey = prevItem?.let { getMonthYearKey(it.tanggalReservasi) }

            // 1. Header Grup Bulan (Contoh: Agustus 2026 (24))
            if (prevItem == null || prevMonthKey != currentMonthKey) {
                val totalInMonth = listAntrean.count { getMonthYearKey(it.tanggalReservasi) == currentMonthKey }
                tvHeaderBulanGroup.visibility = View.VISIBLE
                tvHeaderBulanGroup.text = "${formatHeaderBulan(currentItem.tanggalReservasi)} ($totalInMonth)"
            } else {
                tvHeaderBulanGroup.visibility = View.GONE
            }

            // 2. Teks Plat & Nama Pelanggan (Tetap Hitam Clean)
            tvPlatDanNamaRiwayat.text = "${currentItem.platNomor} - ${currentItem.displayNama}"

            // 3. Format Waktu Servis
            val jamStr = currentItem.displayJam
            val tglStrFormatted = formatTanggalLengkap(currentItem.tanggalReservasi)
            tvWaktuRiwayat.text = if (jamStr.isNotEmpty()) "$tglStrFormatted - $jamStr" else tglStrFormatted

            val isSelesai = currentItem.status == "Selesai" || currentItem.status == "ACC"

            // 4. Logika Pewarnaan Teks Catatan & Servis Kembali
            if (isSelesai) {
                // STATUS SELESAI
                tvStatusRiwayatBadge.text = "Selesai"
                tvStatusRiwayatBadge.backgroundTintList = ColorStateList.valueOf(Color.parseColor("#2196F3")) // Biru

                // Set Catatan Admin (Warna Biru)
                val catatan = currentItem.catatanAdmin.ifEmpty { "-" }
                tvCatatanRiwayat.text = "Catatan Admin: $catatan"
                tvCatatanRiwayat.setTextColor(Color.parseColor("#0284C7"))

                // Set Servis Kembali (Warna Hijau & Dedicated Row)
                if (currentItem.tanggalReminder.isNotEmpty()) {
                    tvServisKembaliRiwayat.visibility = View.VISIBLE
                    tvServisKembaliRiwayat.text = "🔄 Servis Kembali: ${currentItem.tanggalReminder}"
                } else {
                    tvServisKembaliRiwayat.visibility = View.GONE
                }
            } else {
                // STATUS DITUNDA (Badge Merah)
                tvStatusRiwayatBadge.text = "Ditunda"
                tvStatusRiwayatBadge.backgroundTintList = ColorStateList.valueOf(Color.parseColor("#E53935"))

                val catatanDitunda = currentItem.catatanAdmin.ifEmpty { "-" }
                val htmlContent = "<font color='#DC2626'>Catatan Ditunda: $catatanDitunda</font>"

                tvCatatanRiwayat.text = HtmlCompat.fromHtml(htmlContent, HtmlCompat.FROM_HTML_MODE_LEGACY)
            }

            // Klik Item Card
            cardRiwayatItem.setOnClickListener { onItemClick(currentItem) }
        }
    }

    override fun getItemCount(): Int = listAntrean.size

    fun submitList(newList: List<Antrean>) {
        listAntrean = newList
        notifyDataSetChanged()
    }

    private fun getMonthYearKey(tanggalStr: String): String {
        return try {
            tanggalStr.substring(0, 7) // Ambil YYYY-MM
        } catch (e: Exception) {
            ""
        }
    }

    private fun formatHeaderBulan(tanggalStr: String): String {
        return try {
            val sdfInput = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
            val date = sdfInput.parse(tanggalStr)
            if (date != null) {
                SimpleDateFormat("MMMM yyyy", Locale("id", "ID")).format(date)
            } else tanggalStr
        } catch (e: Exception) {
            tanggalStr
        }
    }

    private fun formatTanggalLengkap(tanggalStr: String): String {
        return try {
            val sdfInput = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
            val date = sdfInput.parse(tanggalStr)
            if (date != null) {
                SimpleDateFormat("d MMMM yyyy", Locale("id", "ID")).format(date)
            } else tanggalStr
        } catch (e: Exception) {
            tanggalStr
        }
    }
}