package com.kusumamotors.admin.adapter

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.PopupMenu
import androidx.recyclerview.widget.RecyclerView
import com.kusumamotors.admin.databinding.ItemAntreanSoonBinding
import com.kusumamotors.admin.model.Antrean
import java.text.SimpleDateFormat
import java.util.Locale

class ListSoonAdapter(
    private val context: Context,
    private var listAntrean: List<Antrean> = emptyList(),
    private val onItemClick: (Antrean) -> Unit,
    private val onStatusChanged: (Antrean, String) -> Unit
) : RecyclerView.Adapter<ListSoonAdapter.SoonViewHolder>() {

    inner class SoonViewHolder(val binding: ItemAntreanSoonBinding) :
        RecyclerView.ViewHolder(binding.root)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): SoonViewHolder {
        val binding = ItemAntreanSoonBinding.inflate(
            LayoutInflater.from(parent.context), parent, false
        )
        return SoonViewHolder(binding)
    }

    override fun onBindViewHolder(holder: SoonViewHolder, position: Int) {
        val currentItem = listAntrean[position]
        val prevItem = if (position > 0) listAntrean[position - 1] else null

        with(holder.binding) {
            // Pengelompokan Header Tanggal (Format Rapi: Rabu, 19 Agustus 2026)
            if (prevItem == null || prevItem.tanggalReservasi != currentItem.tanggalReservasi) {
                tvHeaderTanggalGroup.visibility = View.VISIBLE
                tvHeaderTanggalGroup.text = formatHeaderTanggal(currentItem.tanggalReservasi)
            } else {
                tvHeaderTanggalGroup.visibility = View.GONE
            }

            // Teks Card
            tvPlatDanNamaSoon.text = "${currentItem.platNomor} - ${currentItem.displayNama}"
            val jamStr = currentItem.displayJam
            tvWaktuLayananSoon.text = if (jamStr.isNotEmpty()) {
                "$jamStr | ${currentItem.layanan}"
            } else {
                currentItem.layanan
            }

            // Pemetaan Status dari Firebase ke UI Bahasa Indonesia
            val statusUi = when (currentItem.status) {
                "ACC", "Diproses", "Selesai" -> "Dikonfirmasi"
                "Ditunda", "Batal" -> "Ditunda"
                else -> "Mendatang"
            }
            tvStatusSoonBadge.text = statusUi

            // Warna Badge Khas List Soon (Mengikuti Tampilan UI Bahasa Indonesia)
            val warnaHex = when (statusUi) {
                "Dikonfirmasi" -> "#0D9488"
                "Mendatang" -> "#F59342"
                "Ditunda"   -> "#E53935"
                else        -> "#FFC107"
            }
            btnStatusSoon.backgroundTintList = ColorStateList.valueOf(Color.parseColor(warnaHex))

            // Event Klik Card
            cardSoonItem.setOnClickListener { onItemClick(currentItem) }

            // Event Popup Menu Dropdown Badge (Pilihan UI Bahasa Indonesia -> Simpan String Firebase)
            btnStatusSoon.setOnClickListener { view ->
                val popup = PopupMenu(context, view)
                popup.menu.add("Dikonfirmasi")
                popup.menu.add("Mendatang")
                popup.menu.add("Ditunda")

                popup.setOnMenuItemClickListener { menuItem ->
                    val statusUiTerpilih = menuItem.title.toString()

                    // Konversi kata UI Bahasa Indonesia kembali ke nilai Firebase asli
                    val statusFirebase = when (statusUiTerpilih) {
                        "Dikonfirmasi" -> "ACC"
                        "Mendatang" -> "Soon"
                        "Ditunda"   -> "Ditunda"
                        else        -> statusUiTerpilih
                    }

                    onStatusChanged(currentItem, statusFirebase)
                    true
                }
                popup.show()
            }
        }
    }

    override fun getItemCount(): Int = listAntrean.size

    fun submitList(newList: List<Antrean>) {
        listAntrean = newList
        notifyDataSetChanged()
    }

    // HELPER: Mengubah format string "yyyy-MM-dd" menjadi "Hari, d MMMM yyyy"
    private fun formatHeaderTanggal(tanggalStr: String): String {
        return try {
            val sdfInput = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
            val date = sdfInput.parse(tanggalStr)
            if (date != null) {
                val sdfOutput = SimpleDateFormat("EEEE, d MMMM yyyy", Locale("id", "ID"))
                sdfOutput.format(date)
            } else {
                tanggalStr
            }
        } catch (e: Exception) {
            tanggalStr
        }
    }
}