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

    private var isWaktunyaServisMode: Boolean = false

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
            // 1. Tentukan Key Pengelompokan Berdasarkan Mode Kartu Yang Diklik
            val currentGroupKey = if (isWaktunyaServisMode) {
                getReminderMonthYearKey(currentItem.tanggalReminder)
            } else {
                getMonthYearKey(currentItem.tanggalReservasi)
            }

            val prevGroupKey = prevItem?.let {
                if (isWaktunyaServisMode) {
                    getReminderMonthYearKey(it.tanggalReminder)
                } else {
                    getMonthYearKey(it.tanggalReservasi)
                }
            }

            // 2. Tampilkan Header Kelompok
            if (prevItem == null || prevGroupKey != currentGroupKey) {
                val totalInGroup = listAntrean.count { item ->
                    if (isWaktunyaServisMode) {
                        getReminderMonthYearKey(item.tanggalReminder) == currentGroupKey
                    } else {
                        getMonthYearKey(item.tanggalReservasi) == currentGroupKey
                    }
                }
                tvHeaderBulanGroup.visibility = View.VISIBLE
                tvHeaderBulanGroup.text = if (isWaktunyaServisMode) {
                    "⏰ Pengingat Servis: ${formatHeaderReminder(currentItem.tanggalReminder)} ($totalInGroup)"
                } else {
                    "${formatHeaderBulan(currentItem.tanggalReservasi)} ($totalInGroup)"
                }
            } else {
                tvHeaderBulanGroup.visibility = View.GONE
            }

            tvPlatDanNamaRiwayat.text = "${currentItem.platNomor} - ${currentItem.displayNama}"

            val jamStr = currentItem.displayJam
            val tglStrFormatted = formatTanggalLengkap(currentItem.tanggalReservasi)
            tvWaktuRiwayat.text = if (jamStr.isNotEmpty()) "$tglStrFormatted | $jamStr" else tglStrFormatted

            val isSelesai = currentItem.status == "Selesai" || currentItem.status == "ACC"

            if (isSelesai) {
                tvStatusRiwayatBadge.text = "Selesai"
                tvStatusRiwayatBadge.setTextColor(Color.parseColor("#00C8FF"))
                tvStatusRiwayatBadge.backgroundTintList = ColorStateList.valueOf(Color.parseColor("#16333D"))

                val catatan = currentItem.catatanAdmin.ifEmpty { "-" }
                tvCatatanRiwayat.text = "Catatan Admin: $catatan"
                tvCatatanRiwayat.setTextColor(Color.parseColor("#0284C7"))

                if (currentItem.tanggalReminder.isNotEmpty()) {
                    tvServisKembaliRiwayat.visibility = View.VISIBLE
                    tvServisKembaliRiwayat.text = "🔄 Servis Kembali: ${currentItem.tanggalReminder}"
                } else {
                    tvServisKembaliRiwayat.visibility = View.GONE
                }
            } else {
                tvStatusRiwayatBadge.text = "Ditunda"
                tvStatusRiwayatBadge.setTextColor(Color.parseColor("#EF4444"))
                tvStatusRiwayatBadge.backgroundTintList = ColorStateList.valueOf(Color.parseColor("#450A0A"))

                val catatanDitunda = currentItem.catatanAdmin.ifEmpty { "-" }
                val htmlContent = "<font color='#EF4444'>Catatan Ditunda: $catatanDitunda</font>"

                tvCatatanRiwayat.text = HtmlCompat.fromHtml(htmlContent, HtmlCompat.FROM_HTML_MODE_LEGACY)
                tvServisKembaliRiwayat.visibility = View.GONE
            }

            // Hanya seluruh kartu yang dapat diklik untuk membuka detail riwayat
            cardRiwayatItem.setOnClickListener { onItemClick(currentItem) }
        }
    }

    override fun getItemCount(): Int = listAntrean.size

    // Mengupdate List Sekaligus Mengirimkan Status Mode
    fun submitList(newList: List<Antrean>, isWaktunyaServis: Boolean = false) {
        listAntrean = newList
        isWaktunyaServisMode = isWaktunyaServis
        notifyDataSetChanged()
    }

    // Helper Parser Tanggal Fleksibel
    private fun parseAnyDate(dateStr: String): Date? {
        if (dateStr.isEmpty()) return null
        val trimmed = dateStr.trim()

        val formatPattern = if (trimmed.length >= 10 && trimmed[4] == '-') {
            "yyyy-MM-dd"
        } else {
            "dd-MM-yyyy"
        }

        return try {
            val sdf = SimpleDateFormat(formatPattern, Locale.getDefault())
            sdf.isLenient = false
            sdf.parse(trimmed)
        } catch (e: Exception) {
            null
        }
    }

    private fun getMonthYearKey(tanggalStr: String): String {
        val date = parseAnyDate(tanggalStr)
        return if (date != null) SimpleDateFormat("yyyy-MM", Locale.getDefault()).format(date) else ""
    }

    private fun getReminderMonthYearKey(reminderStr: String): String {
        val date = parseAnyDate(reminderStr)
        return if (date != null) SimpleDateFormat("yyyy-MM", Locale.getDefault()).format(date) else "Lainnya"
    }

    private fun formatHeaderBulan(tanggalStr: String): String {
        val date = parseAnyDate(tanggalStr)
        return if (date != null) {
            SimpleDateFormat("MMMM yyyy", Locale("id", "ID")).format(date)
        } else tanggalStr
    }

    private fun formatHeaderReminder(reminderStr: String): String {
        val date = parseAnyDate(reminderStr)
        return if (date != null) {
            SimpleDateFormat("MMMM yyyy", Locale("id", "ID")).format(date)
        } else "Jadwal Belum Ditentukan"
    }

    private fun formatTanggalLengkap(tanggalStr: String): String {
        val date = parseAnyDate(tanggalStr)
        return if (date != null) {
            SimpleDateFormat("d MMMM yyyy", Locale("id", "ID")).format(date)
        } else tanggalStr
    }
}