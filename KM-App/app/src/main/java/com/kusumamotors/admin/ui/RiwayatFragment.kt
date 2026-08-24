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
import android.widget.PopupMenu
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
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
    private var selectedStatusFilter: String = "All"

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

            val bulanMap = LinkedHashMap<String, String>()
            val cal = Calendar.getInstance()
            val sdfKey = SimpleDateFormat("yyyy-MM", Locale.getDefault())
            val sdfLabel = SimpleDateFormat("MMM yyyy", Locale("id", "ID"))

            for (i in 0..11) {
                cal.set(Calendar.MONTH, i)
                val key = sdfKey.format(cal.time)
                val label = sdfLabel.format(cal.time)
                bulanMap[label] = key
                popup.menu.add(label)
            }

            popup.setOnMenuItemClickListener { menuItem ->
                val title = menuItem.title.toString()
                if (title == "Semua Bulan") {
                    selectedMonthFilter = "Semua"
                    binding.tvFilterBulanText.text = "Semua Bulan"
                } else {
                    selectedMonthFilter = bulanMap[title] ?: "Semua"
                    binding.tvFilterBulanText.text = title
                }
                applyCombinedFilters()
                true
            }
            popup.show()
        }

        // 3. Chip Group Status Filter
        binding.chipGroupRiwayat.setOnCheckedChangeListener { _, checkedId ->
            selectedStatusFilter = when (checkedId) {
                binding.chipRiwayatSelesai.id -> "Selesai"
                binding.chipRiwayatDitunda.id -> "Ditunda"
                else -> "All"
            }
            applyCombinedFilters()
        }
    }

    private fun fetchRiwayatFromFirebase() {
        val sdfHariIni = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
        val strHariIni = sdfHariIni.format(Date())

        // Hapus listener lama jika masih aktif
        riwayatListener?.let { dbRefReservasi.removeEventListener(it) }

        riwayatListener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                // Proteksi jika Fragment sudah ditutup / _binding bernilai null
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
        // Proteksi jika dipanggil saat _binding null
        if (!isAdded || _binding == null) return

        var filteredList = masterListRiwayat.toList()

        // 1. Filter Bulan
        if (selectedMonthFilter != "Semua") {
            filteredList = filteredList.filter { it.tanggalReservasi.startsWith(selectedMonthFilter) }
        }

        // 2. Filter Search Plat / Nama
        if (searchQuery.isNotEmpty()) {
            filteredList = filteredList.filter {
                it.platNomor.lowercase().contains(searchQuery) ||
                        it.displayNama.lowercase().contains(searchQuery)
            }
        }

        // Update Counter Chips Selesai & Ditunda
        val countSelesai = filteredList.count { it.status == "Selesai" || it.status == "ACC" }
        val countDitunda = filteredList.count { it.status != "Selesai" && it.status != "ACC" }

        binding.chipRiwayatSelesai.text = "Selesai ($countSelesai)"
        binding.chipRiwayatDitunda.text = "Ditunda ($countDitunda)"

        // 3. Filter Chip Status
        if (selectedStatusFilter != "All") {
            filteredList = filteredList.filter { item ->
                val isSelesai = item.status == "Selesai" || item.status == "ACC"
                if (selectedStatusFilter == "Selesai") {
                    isSelesai
                } else {
                    !isSelesai
                }
            }
        }

        // Urutkan Terbaru ke Terlama
        val sortedList = filteredList.sortedWith(
            compareByDescending<Antrean> { it.tanggalReservasi }.thenByDescending { it.displayJam }
        )
        adapterRiwayat.submitList(sortedList)
    }

    private fun showDialogDetailRiwayat(item: Antrean) {
        val dialogBinding = DialogDetailAntreanBinding.inflate(layoutInflater)
        val dialog = AlertDialog.Builder(requireContext())
            .setView(dialogBinding.root)
            .create()

        dialog.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))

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

            // 1. Tampilkan Catatan Admin di EditText
            layoutCatatanAdmin.visibility = View.VISIBLE
            etDetailCatatanAdmin.setText(item.catatanAdmin)
            etDetailCatatanAdmin.isEnabled = true
            btnSimpanCatatanAdmin.visibility = View.VISIBLE

            // Simpan perubahan catatan admin langsung ke Firebase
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

            // 2. Tampilkan Tanggal Reminder jika ada
            if (item.tanggalReminder.isNotEmpty()) {
                rowReminder.visibility = View.VISIBLE
                tvDetailTglReminder.text = item.tanggalReminder
            } else {
                rowReminder.visibility = View.GONE
            }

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

                // Format Tanggal Ke Indonesia secara Otomatis
                val infoWaktu = try {
                    val parser = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.getDefault())
                    val formatter = java.text.SimpleDateFormat("EEEE, d MMMM yyyy", java.util.Locale("id", "ID"))
                    val dateObj = parser.parse(item.tanggalReservasi)
                    val tglIndo = if (dateObj != null) formatter.format(dateObj) else item.tanggalReservasi

                    if (item.displayJam.isNotEmpty()) "$tglIndo jam ${item.displayJam}" else tglIndo
                } catch (e: Exception) {
                    if (item.displayJam.isNotEmpty()) "${item.tanggalReservasi} jam ${item.displayJam}" else item.tanggalReservasi
                }

                val pesanText = if (item.status == "Selesai" && item.tanggalReminder.isNotEmpty()) {
                    "Halo Pak/bu ${item.displayNama}, tidak terasa kendaraan ${item.displayUnit} [${item.platNomor}] sudah waktunya servis rutin kembali di Kusuma Motors. Yuk atur jadwal servis kamu!"
                } else {
                    "Halo Pak/Bu ${item.displayNama}, kami dari Kusuma Motors ingin mengonfirmasi mengenai reservasi servis untuk kendaraan ${item.displayUnit} [${item.platNomor}]. Apakah benar melakukan reservasi pada $infoWaktu?\n\nMohon konfirmasi: Ya / Tidak"
                }

                val urlWa = "https://api.whatsapp.com/send?phone=$wa&text=${Uri.encode(pesanText)}"
                startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(urlWa)))
            }
        }

        dialog.show()
    }

    // Cabut listener Firebase saat layar ditinggalkan agar tidak crash
    override fun onDestroyView() {
        super.onDestroyView()
        riwayatListener?.let { dbRefReservasi.removeEventListener(it) }
        _binding = null
    }
}