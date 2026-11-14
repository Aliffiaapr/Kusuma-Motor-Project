package com.kusumamotors.admin

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.PopupMenu
import androidx.recyclerview.widget.RecyclerView
import com.kusumamotors.admin.databinding.ItemAntreanBinding
import com.kusumamotors.admin.model.Antrean

class AntreanAdapter(
    private val context: Context,
    private var listAntrean: List<Antrean> = emptyList(),
    private val onItemClick: (Antrean) -> Unit,
    private val onStatusChanged: (Antrean, String) -> Unit
) : RecyclerView.Adapter<AntreanAdapter.AntreanViewHolder>() {

    inner class AntreanViewHolder(val binding: ItemAntreanBinding) :
        RecyclerView.ViewHolder(binding.root)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): AntreanViewHolder {
        val binding = ItemAntreanBinding.inflate(
            LayoutInflater.from(parent.context), parent, false
        )
        return AntreanViewHolder(binding)
    }

    override fun onBindViewHolder(holder: AntreanViewHolder, position: Int) {
        val item = listAntrean[position]

        with(holder.binding) {
            // Perbaikan format teks Plat dan Nama menjadi sejajar
            tvPlatDanNama.text = "${item.platNomor} - ${item.displayNama}"

            val jamStr = item.displayJam
            val infoWaktu = if (jamStr.isNotEmpty()) {
                "${item.tanggalReservasi} ($jamStr)"
            } else {
                item.tanggalReservasi
            }
            tvWaktuDanLayanan.text = "$infoWaktu | ${item.layanan}"

            val keluhanText = item.displayCatatan
            tvKeluhan.text = if (keluhanText.isNotEmpty()) "Keluhan: $keluhanText" else "Keluhan: -"

            val isSelesai = item.status == "Selesai" || item.status == "ACC"
            if (isSelesai && item.catatanAdmin.isNotEmpty()) {
                tvCatatanAdmin.text = "Catatan Admin: ${item.catatanAdmin}"
                tvCatatanAdmin.visibility = View.VISIBLE
            } else {
                tvCatatanAdmin.visibility = View.GONE
            }

            val statusUi = when (item.status) {
                "Pending" -> "Menunggu"
                "ACC" -> "Disetujui"
                else -> item.status
            }
            tvStatusBadge.text = statusUi

            // PEWARNAAN BADGE DINAMIS (Teks, Ikon Panah, dan Latar)
            when (item.status) {
                "Selesai", "ACC", "Diproses" -> {
                    tvStatusBadge.setTextColor(Color.parseColor("#00C8FF"))
                    ivArrowStatus.setColorFilter(Color.parseColor("#00C8FF"))
                    btnStatusBadge.backgroundTintList = ColorStateList.valueOf(Color.parseColor("#16333D"))
                }
                "Ditunda" -> {
                    tvStatusBadge.setTextColor(Color.parseColor("#EF4444"))
                    ivArrowStatus.setColorFilter(Color.parseColor("#EF4444"))
                    btnStatusBadge.backgroundTintList = ColorStateList.valueOf(Color.parseColor("#450A0A"))
                }
                else -> { // Menunggu / Pending
                    tvStatusBadge.setTextColor(Color.parseColor("#D97706"))
                    ivArrowStatus.setColorFilter(Color.parseColor("#D97706"))
                    btnStatusBadge.backgroundTintList = ColorStateList.valueOf(Color.parseColor("#FEF3C7"))
                }
            }

            cardAntrean.setOnClickListener { onItemClick(item) }

            btnStatusBadge.setOnClickListener { view ->
                val popup = PopupMenu(view.context, view)
                popup.menu.add("Menunggu")
                popup.menu.add("Diproses")
                popup.menu.add("Ditunda")
                popup.menu.add("Selesai")

                popup.setOnMenuItemClickListener { menuItem ->
                    val statusUiTerpilih = menuItem.title.toString()

                    val statusFirebase = when (statusUiTerpilih) {
                        "Menunggu" -> "Pending"
                        else -> statusUiTerpilih
                    }

                    onStatusChanged(item, statusFirebase)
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
}