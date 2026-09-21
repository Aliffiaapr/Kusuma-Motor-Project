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

            btnStatusBadge.setBackgroundResource(R.drawable.bg_badge_rounded)

            val warnaHex = when (item.status) {
                "Menunggu" -> "#FBC02D"
                "Diproses" -> "#4CAF50"
                "Ditunda" -> "#E53935"
                "Selesai", "ACC" -> "#2196F3"
                else -> "#FBC02D"
            }
            btnStatusBadge.backgroundTintList = ColorStateList.valueOf(Color.parseColor(warnaHex))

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