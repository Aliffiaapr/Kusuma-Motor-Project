package com.kusumamotors.admin.ui

import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.net.Uri
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.widget.PopupMenu
import androidx.fragment.app.Fragment
import androidx.recyclerview.widget.LinearLayoutManager
import com.google.firebase.database.*
import com.kusumamotors.admin.adapter.RiwayatAdapter
import com.kusumamotors.admin.databinding.DialogDetailAntreanBinding
import com.kusumamotors.admin.databinding.FragmentRiwayatBinding
import com.kusumamotors.admin.model.Antrean
import java.text.SimpleDateFormat
import java.util.*

class RiwayatFragment : Fragment() {

    private var _binding: FragmentRiwayatBinding? = null
    private val binding get() = _binding!!

    private lateinit var dbRefReservasi: DatabaseReference
    private var riwayatListener: ValueEventListener? = null
    private lateinit var adapterRiwayat: RiwayatAdapter
    private val masterListRiwayat = mutableListOf<Antrean>()

    private var selectedMonthFilter: String = "Semua" // YYYY-MM atau "Semua"
    private var searchQuery: String = ""
    private var selectedStatusFilter: String = "All" // "All", "WaktunyaServis", "Selesai", "Ditunda"

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentRiwayatBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        dbRefReservasi = FirebaseDatabase.getInstance().getReference("reservasi")

        setupRecyclerView()
        setupSearchAndFilters()
        fetchRiwayatFromFirebase()
    }

    // Helper: Konversi dd-MM-yyyy ke yyyy-MM-dd untuk keperluan Sorting & Pengecekan Tanggal
    private fun convertReminderToYyyyMmDd(reminderStr: String): String {
        if (reminderStr.isEmpty()) return ""
        val trimmed = reminderStr.trim()

        val formatPattern = if (trimmed.length >= 10 && trimmed[4] == '-') {
            "yyyy-MM-dd"
        } else {
            "dd-MM-yyyy"
        }

        return try {
            val sdfInput = SimpleDateFormat(formatPattern, Locale.getDefault())
            sdfInput.isLenient = false
            val date = sdfInput.parse(trimmed)
            if (date != null) {
                SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(date)
            } else ""
        } catch (e: Exception) {
            ""
        }
    }

    private fun setupRecyclerView() {
        adapterRiwayat = RiwayatAdapter(
            context = requireContext(),
            onItemClick = { antrean -> showDialogDetailRiwayat(antrean) }
        )
        binding.rvRiwayat.layoutManager = LinearLayoutManager(requireContext())
        binding.rvRiwayat.adapter = adapterRiwayat
    }

    private fun setupSearchAndFilters() {
        // 1. TextWatcher Search Bar
        binding.etSearchRiwayat.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                searchQuery = s.toString().trim().lowercase()
                applyCombinedFilters()
            }
            override fun afterTextChanged(s: Editable?) {}
        })

        // 2. Filter Dropdown Bulan Dalam Setahun
        binding.btnFilterBulanRiwayat.setOnClickListener { view ->
            val popup = PopupMenu(requireContext(), view)
            popup.menu.add("Semua Bulan")

            val namaBulan = arrayOf(
                "Januari", "Februari", "Maret", "April", "Mei", "Juni",
                "Juli", "Agustus", "September", "Oktober", "November", "Desember"
            )

            namaBulan.forEachIndexed { index, bulan ->
                popup.menu.add(0, index + 1, index + 1, bulan)
            }

            popup.setOnMenuItemClickListener { menuItem ->
                val title = menuItem.title.toString()
                if (title == "Semua Bulan") {
                    selectedMonthFilter = "Semua"
                    binding.tvFilterBulanText.text = "Semua Bulan"
                } else {
                    val monthNumber = String.format("%02d", menuItem.itemId)
                    selectedMonthFilter = monthNumber
                    binding.tvFilterBulanText.text = title
                }
                applyCombinedFilters()
                true
            }
            popup.show()
        }

        // 3. Stat Cards Click Listener (Menggantikan ChipGroup Listener)
        binding.cardStatAll.setOnClickListener {
            selectedStatusFilter = "All"
            updateStatCardVisuals()
            applyCombinedFilters()
        }

        binding.cardStatWaktunyaServis.setOnClickListener {
            selectedStatusFilter = "WaktunyaServis"
            updateStatCardVisuals()
            applyCombinedFilters()
        }

        binding.cardStatSelesai.setOnClickListener {
            selectedStatusFilter = "Selesai"
            updateStatCardVisuals()
            applyCombinedFilters()
        }

        binding.cardStatDitunda.setOnClickListener {
            selectedStatusFilter = "Ditunda"
            updateStatCardVisuals()
            applyCombinedFilters()
        }

        // Set highlight kartu awal
        updateStatCardVisuals()
    }

    // Highlighting Visual Kartu Aktif
    private fun updateStatCardVisuals() {
        val activeBg = Color.parseColor("#E0F2FE")  // Biru muda soft (aktif)
        val defaultBg = Color.parseColor("#FFFFFF") // Putih bersih (default)

        binding.cardStatAll.setCardBackgroundColor(if (selectedStatusFilter == "All") activeBg else defaultBg)
        binding.cardStatWaktunyaServis.setCardBackgroundColor(if (selectedStatusFilter == "WaktunyaServis") activeBg else defaultBg)
        binding.cardStatSelesai.setCardBackgroundColor(if (selectedStatusFilter == "Selesai") activeBg else defaultBg)
        binding.cardStatDitunda.setCardBackgroundColor(if (selectedStatusFilter == "Ditunda") activeBg else defaultBg)
    }

    private fun fetchRiwayatFromFirebase() {
        val sdfHariIni = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
        val strHariIni = sdfHariIni.format(Date())

        riwayatListener?.let { dbRefReservasi.removeEventListener(it) }

        riwayatListener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                if (!isAdded || _binding == null) return

                masterListRiwayat.clear()
                for (child in snapshot.children) {
                    val item = child.getValue(Antrean::class.java)
                    if (item != null) {
                        item.id = child.key ?: ""

                        // Kriteria Riwayat: Tanggal Reservasi < Hari Ini (H-1 dan lampau)
                        if (item.tanggalReservasi < strHariIni) {
                            masterListRiwayat.add(item)
                        }
                    }
                }
                applyCombinedFilters()
            }

            override fun onCancelled(error: DatabaseError) {
                if (isAdded && context != null) {
                    Toast.makeText(requireContext(), "Gagal memuat data riwayat", Toast.LENGTH_SHORT).show()
                }
            }
        }

        dbRefReservasi.addValueEventListener(riwayatListener!!)
    }

    private fun applyCombinedFilters() {
        if (!isAdded || _binding == null) return

        var filteredList = masterListRiwayat.toList()
        val strHariIniYyyyMmDd = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date())

        // 1. Filter Bulan
        if (selectedMonthFilter != "Semua") {
            filteredList = filteredList.filter { item ->
                item.tanggalReservasi.length >= 7 &&
                        item.tanggalReservasi.substring(5, 7) == selectedMonthFilter
            }
        }

        // 2. Filter Search Plat / Nama
        if (searchQuery.isNotEmpty()) {
            filteredList = filteredList.filter {
                it.platNomor.lowercase().contains(searchQuery) ||
                        it.displayNama.lowercase().contains(searchQuery)
            }
        }

        // Hitung Counter Angka di Stat Cards (Real-time)
        val countAll = filteredList.size
        val countSelesai = filteredList.count { it.status == "Selesai" || it.status == "ACC" }
        val countDitunda = filteredList.count { it.status != "Selesai" && it.status != "ACC" }
        val countWaktunyaServis = filteredList.count { item ->
            val isSelesai = item.status == "Selesai" || item.status == "ACC"
            val reminderYyyyMmDd = convertReminderToYyyyMmDd(item.tanggalReminder)
            isSelesai && reminderYyyyMmDd.isNotEmpty() && reminderYyyyMmDd <= strHariIniYyyyMmDd
        }

        // Update Teks Angka Pada Kartu
        binding.tvCountAll.text = countAll.toString()
        binding.tvCountWaktunyaServis.text = countWaktunyaServis.toString()
        binding.tvCountSelesai.text = countSelesai.toString()
        binding.tvCountDitunda.text = countDitunda.toString()

        // 3. Filter Stat Cards Status
        if (selectedStatusFilter != "All") {
            filteredList = when (selectedStatusFilter) {
                "WaktunyaServis" -> {
                    filteredList.filter { item ->
                        val isSelesai = item.status == "Selesai" || item.status == "ACC"
                        isSelesai && item.tanggalReminder.isNotEmpty()
                    }
                }
                "Selesai" -> filteredList.filter { it.status == "Selesai" || it.status == "ACC" }
                "Ditunda" -> filteredList.filter { it.status != "Selesai" && it.status != "ACC" }
                else -> filteredList
            }
        }

        /// 4. Sorting Data
        val sortedList = if (selectedStatusFilter == "WaktunyaServis") {
            filteredList.sortedBy { convertReminderToYyyyMmDd(it.tanggalReminder) }
        } else {
            filteredList.sortedWith(
                compareByDescending<Antrean> { it.tanggalReservasi }.thenByDescending { it.displayJam }
            )
        }

        // Poin B: Kirim sortedList beserta status modenya ke adapter
        adapterRiwayat.submitList(
            sortedList,
            isWaktunyaServis = (selectedStatusFilter == "WaktunyaServis")
        )
    }

    private fun showDialogDetailRiwayat(item: Antrean) {
        val dialogBinding = DialogDetailAntreanBinding.inflate(layoutInflater)
        val dialog = AlertDialog.Builder(requireContext())
            .setView(dialogBinding.root)
            .create()

        dialog.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))

        val isStatusSelesai = item.status == "Selesai" || item.status == "ACC"

        with(dialogBinding) {
            tvDetailPlat.text = item.platNomor
            tvDetailNama.text = item.displayNama
            tvDetailUnit.text = item.displayUnit
            tvDetailWa.text = item.displayWa

            val jamStr = item.displayJam
            tvDetailTglJam.text = if (jamStr.isNotEmpty()) {
                "${item.tanggalReservasi} | $jamStr"
            } else {
                item.tanggalReservasi
            }

            tvDetailKeluhan.text = item.displayCatatan.ifEmpty { "-" }
            tvDetailLayanan.text = item.layanan
            tvDetailKeluhan.visibility = View.GONE

            // 1. Tampilkan Catatan Admin
            layoutCatatanAdmin.visibility = View.VISIBLE
            etDetailCatatanAdmin.setText(item.catatanAdmin)
            etDetailCatatanAdmin.isEnabled = true
            btnSimpanCatatanAdmin.visibility = View.VISIBLE

            btnSimpanCatatanAdmin.setOnClickListener {
                val newCatatan = etDetailCatatanAdmin.text.toString().trim()
                if (item.id.isNotEmpty()) {
                    dbRefReservasi.child(item.id).child("catatanAdmin").setValue(newCatatan)
                        .addOnSuccessListener {
                            item.catatanAdmin = newCatatan
                            Toast.makeText(requireContext(), "Catatan berhasil diperbarui!", Toast.LENGTH_SHORT).show()
                        }
                        .addOnFailureListener {
                            Toast.makeText(requireContext(), "Gagal memperbarui catatan", Toast.LENGTH_SHORT).show()
                        }
                }
            }

            // 2. Baris Reminder
            if (isStatusSelesai && item.tanggalReminder.isNotEmpty()) {
                rowReminder.visibility = View.VISIBLE
                tvDetailTglReminder.text = item.tanggalReminder
            } else {
                rowReminder.visibility = View.GONE
            }

            // 3. Fitur Home Service
            if (item.isHomeService) {
                rowAlamat.visibility = View.VISIBLE
                btnBukaMaps.visibility = View.VISIBLE
                layoutMapPreview.visibility = View.VISIBLE
                tvDetailAlamat.text = if (item.hasGpsLocation) {
                    "Titik GPS (${item.latitude}, ${item.longitude})"
                } else {
                    item.alamat.ifEmpty { "-" }
                }

                btnBukaMaps.setOnClickListener {
                    val labelMaps = "Home Service - ${item.displayNama}"
                    val mapUri = if (item.hasGpsLocation) {
                        Uri.parse("geo:${item.latitude},${item.longitude}?q=${item.latitude},${item.longitude}($labelMaps)")
                    } else {
                        Uri.parse("geo:0,0?q=${Uri.encode(item.alamat)}")
                    }
                    startActivity(Intent(Intent.ACTION_VIEW, mapUri))
                }
            } else {
                rowAlamat.visibility = View.GONE
                btnBukaMaps.visibility = View.GONE
                layoutMapPreview.visibility = View.GONE
            }

            btnCloseDetail.setOnClickListener { dialog.dismiss() }

            // 4. Smart WhatsApp Button
            btnHubungiWa.setOnClickListener {
                var wa = item.displayWa.replace("[^0-9]".toRegex(), "")
                if (wa.startsWith("0")) wa = "62" + wa.substring(1)

                val pesanText = if (isStatusSelesai && item.tanggalReminder.isNotEmpty()) {
                    "Halo Pak/Bu ${item.displayNama}, tidak terasa kendaraan ${item.displayUnit} [${item.platNomor}] sudah waktunya servis rutin kembali di Kusuma Motors. Yuk atur jadwal servis kamu!"
                } else {
                    "Halo Pak/Bu ${item.displayNama}, kami dari Kusuma Motors ingin mengonfirmasi mengenai reservasi servis untuk kendaraan ${item.displayUnit} [${item.platNomor}] yang sebelumnya ditunda. Apakah ada jadwal baru yang ingin disesuaikan?"
                }

                val urlWa = "https://api.whatsapp.com/send?phone=$wa&text=${Uri.encode(pesanText)}"
                startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(urlWa)))
            }
        }

        dialog.show()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        riwayatListener?.let { dbRefReservasi.removeEventListener(it) }
        _binding = null
    }
}