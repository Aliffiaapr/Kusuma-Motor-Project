package com.kusumamotors.admin.adapter

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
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

            // Header Grup Bulan (Contoh: Januari 2026 (3))
            if (prevItem == null || prevMonthKey != currentMonthKey) {
                val totalInMonth = listAntrean.count { getMonthYearKey(it.tanggalReservasi) == currentMonthKey }
                tvHeaderBulanGroup.visibility = View.VISIBLE
                tvHeaderBulanGroup.text = "${formatHeaderBulan(currentItem.tanggalReservasi)} ($totalInMonth)"
            } else {
                tvHeaderBulanGroup.visibility = View.GONE
            }

            // Teks Data
            tvPlatDanNamaRiwayat.text = "${currentItem.platNomor} - ${currentItem.displayNama}"

            val jamStr = currentItem.displayJam
            val tglStrFormatted = formatTanggalLengkap(currentItem.tanggalReservasi)
            tvWaktuRiwayat.text = if (jamStr.isNotEmpty()) "$tglStrFormatted - $jamStr" else tglStrFormatted

            val catatan = currentItem.displayCatatan
            tvCatatanRiwayat.text = if (catatan.isNotEmpty()) "Catatan: $catatan" else "Catatan: -"

            // Status Badge Statis (Selesai -> Biru/Cyan, Ditunda -> Merah)
            val isSelesai = currentItem.status == "Selesai" || currentItem.status == "ACC"
            tvStatusRiwayatBadge.text = if (isSelesai) "Selesai" else "Ditunda"

            val warnaHex = if (isSelesai) "#2196F3" else "#E53935" // Biru untuk Selesai, Merah untuk Ditunda
            tvStatusRiwayatBadge.backgroundTintList = ColorStateList.valueOf(Color.parseColor(warnaHex))

            // Klik Item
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