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
import com.kusumamotors.admin.adapter.ListSoonAdapter
import com.kusumamotors.admin.databinding.DialogDetailAntreanBinding
import com.kusumamotors.admin.databinding.DialogKonfirmasiDitundaBinding
import com.kusumamotors.admin.databinding.FragmentListSoonBinding
import com.kusumamotors.admin.model.Antrean
import java.text.SimpleDateFormat
import java.util.*

class ListSoonFragment : Fragment() {

    private var _binding: FragmentListSoonBinding? = null
    private val binding get() = _binding!!

    private lateinit var dbRefReservasi: DatabaseReference
    private lateinit var adapterSoon: ListSoonAdapter
    private val masterListSoon = mutableListOf<Antrean>()

    private var selectedMonthFilter: String = "Semua" // YYYY-MM atau "Semua"
    private var searchQuery: String = ""
    private var selectedStatusFilter: String = "Semua" // "Semua", "Dikonfirmasi", "Mendatang", "Ditunda"

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentListSoonBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        dbRefReservasi = FirebaseDatabase.getInstance().getReference("reservasi")

        setupRecyclerViewSoon()
        setupSearchAndFilters()
        fetchListSoonFromFirebase()
    }

    // HELPER: Sanitasi key jam agar selaras dengan Web & Database (misal "07:00 WIB" -> "07_00_WIB")
    private fun sanitizeJamKey(jamStr: String): String {
        return jamStr.replace(Regex("[\\.\\:\\#\\$\\[\\]\\s]"), "_")
    }

    private fun sanitizePlatKey(platStr: String): String {
        if (platStr.isEmpty() || platStr == "-") return ""
        return platStr.trim()
            .uppercase(Locale.getDefault())
            .replace(Regex("[^A-Z0-9\\s]"), "")
            .replace(Regex("\\s+"), "_")
    }

    private fun setupRecyclerViewSoon() {
        adapterSoon = ListSoonAdapter(
            context = requireContext(),
            onItemClick = { antrean -> showDialogDetailListSoon(antrean) },
            onStatusChanged = { antrean, statusBaru ->
                if (statusBaru.equals("Ditunda", ignoreCase = true)) {
                    showDialogKonfirmasiDitunda(antrean)
                } else {
                    updateStatusFirebase(antrean, statusBaru)
                }
            }
        )
        binding.rvListSoon.layoutManager = LinearLayoutManager(requireContext())
        binding.rvListSoon.adapter = adapterSoon
    }

    private fun setupSearchAndFilters() {
        // 1. TextWatcher Search Bar
        binding.etSearchSoon.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                searchQuery = s.toString().trim().lowercase()
                applyCombinedFilters()
            }
            override fun afterTextChanged(s: Editable?) {}
        })

        // 2. Dropdown Filter Bulan Sederhana
        binding.btnFilterBulanSoon.setOnClickListener { view ->
            val contextThemeWrapper = androidx.appcompat.view.ContextThemeWrapper(
                requireContext(),
                com.kusumamotors.admin.R.style.Theme_KusumaMotorsAdmin
            )
            val popup = PopupMenu(contextThemeWrapper, view)

            popup.menu.add(0, 0, 0, "Semua Bulan")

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

        // 3. Chip Filter Status
        binding.chipGroupStatus.setOnCheckedChangeListener { _, checkedId ->
            selectedStatusFilter = when (checkedId) {
                binding.chipACC.id -> "Dikonfirmasi"
                binding.chipSoon.id -> "Mendatang"
                binding.chipDitunda.id -> "Ditunda"
                else -> "Semua"
            }
            applyCombinedFilters()
        }
    }

    private fun fetchListSoonFromFirebase() {
        val sdfHariIni = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
        val strHariIni = sdfHariIni.format(Date())
        val rootRef = FirebaseDatabase.getInstance().reference

        dbRefReservasi.addValueEventListener(object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                if (!isAdded || _binding == null) return

                masterListSoon.clear()
                val syncUpdates = HashMap<String, Any?>()

                for (child in snapshot.children) {
                    val item = child.getValue(Antrean::class.java)
                    if (item != null) {
                        item.id = child.key ?: ""
                        // Hanya ambil reservasi tanggal mendatang (H+1 dan seterusnya)
                        if (item.tanggalReservasi > strHariIni) {
                            masterListSoon.add(item)

                            val tgl = item.tanggalReservasi
                            val jam = item.jamServis.ifEmpty { item.waktuServis }
                            val jamKey = if (jam.isNotEmpty()) sanitizeJamKey(jam) else ""
                            val platKey = sanitizePlatKey(item.platNomor)

                            if (item.status.equals("Ditunda", ignoreCase = true) ||
                                item.status.equals("Batal", ignoreCase = true)) {
                                if (jamKey.isNotEmpty()) syncUpdates["slot_terisi/$tgl/$jamKey"] = null
                                if (platKey.isNotEmpty()) syncUpdates["plat_terisi/$tgl/$platKey"] = null
                            } else {
                                if (jamKey.isNotEmpty()) syncUpdates["slot_terisi/$tgl/$jamKey"] = true
                                if (platKey.isNotEmpty()) syncUpdates["plat_terisi/$tgl/$platKey"] = true
                            }
                        }
                    }
                }

                if (syncUpdates.isNotEmpty()) {
                    rootRef.updateChildren(syncUpdates)
                }
                applyCombinedFilters()
            }

            override fun onCancelled(error: DatabaseError) {
                if (isAdded && context != null) {
                    Toast.makeText(requireContext(), "Gagal memuat data", Toast.LENGTH_SHORT).show()
                }
            }
        })
    }

    // GABUNGAN 3 FILTER: SEARCH + BULAN + CHIP STATUS & UPDATE COUNTER BADGE
    private fun applyCombinedFilters() {
        if (!isAdded || _binding == null) return

        var baseFilteredList = masterListSoon.toList()

        // 1. Filter Bulan
        if (selectedMonthFilter != "Semua") {
            baseFilteredList = baseFilteredList.filter { item ->
                item.tanggalReservasi.length >= 7 &&
                        item.tanggalReservasi.substring(5, 7) == selectedMonthFilter
            }
        }

        // 2. Filter Search Plat / Nama
        if (searchQuery.isNotEmpty()) {
            baseFilteredList = baseFilteredList.filter {
                it.platNomor.lowercase().contains(searchQuery) ||
                        it.displayNama.lowercase().contains(searchQuery)
            }
        }

        // 3. Hitung Counter Badge untuk Chips (Real-Time)
        val countACC = baseFilteredList.count {
            it.status.equals("ACC", ignoreCase = true) || it.status.equals("Dikonfirmasi", ignoreCase = true)
        }
        val countDitunda = baseFilteredList.count {
            it.status.equals("Ditunda", ignoreCase = true) || it.status.equals("Batal", ignoreCase = true)
        }
        val countSoon = baseFilteredList.count { item ->
            val isAcc = item.status.equals("ACC", ignoreCase = true) || item.status.equals("Dikonfirmasi", ignoreCase = true)
            val isDitunda = item.status.equals("Ditunda", ignoreCase = true) || item.status.equals("Batal", ignoreCase = true)
            !isAcc && !isDitunda
        }

        // Set Teks Chips Lengkap Dengan Angka Counter
        binding.chipACC.text = "Dikonfirmasi ($countACC)"
        binding.chipSoon.text = "Mendatang ($countSoon)"
        binding.chipDitunda.text = "Ditunda ($countDitunda)"

        // 4. Filter Berdasarkan Chip Status Terpilih
        var finalList = baseFilteredList
        if (selectedStatusFilter != "Semua") {
            finalList = when (selectedStatusFilter) {
                "Dikonfirmasi" -> baseFilteredList.filter {
                    it.status.equals("ACC", ignoreCase = true) || it.status.equals("Dikonfirmasi", ignoreCase = true)
                }
                "Mendatang" -> baseFilteredList.filter { item ->
                    val isAcc = item.status.equals("ACC", ignoreCase = true) || item.status.equals("Dikonfirmasi", ignoreCase = true)
                    val isDitunda = item.status.equals("Ditunda", ignoreCase = true) || item.status.equals("Batal", ignoreCase = true)
                    !isAcc && !isDitunda
                }
                "Ditunda" -> baseFilteredList.filter {
                    it.status.equals("Ditunda", ignoreCase = true) || it.status.equals("Batal", ignoreCase = true)
                }
                else -> baseFilteredList
            }
        }

        // 5. Urutkan berdasarkan Tanggal Reservasi dan Jam Servis Ascending
        val sortedList = finalList.sortedWith(
            compareBy<Antrean> { it.tanggalReservasi }.thenBy { it.displayJam }
        )

        // --- LOGIKA MENAMPILKAN / MENYEMBUNYIKAN EMPTY STATE ---
        if (sortedList.isEmpty()) {
            binding.rvListSoon.visibility = View.GONE
            binding.layoutEmptyState.visibility = View.VISIBLE
        } else {
            binding.rvListSoon.visibility = View.VISIBLE
            binding.layoutEmptyState.visibility = View.GONE
        }

        adapterSoon.submitList(sortedList)
    }

    // UPDATE STATUS FIREBASE (SINKRON KE NODE /slot_terisi & /reservasi)
    private fun updateStatusFirebase(antrean: Antrean, statusBaru: String) {
        if (antrean.id.isEmpty()) return

        val rootRef = FirebaseDatabase.getInstance().reference
        val updateMap = HashMap<String, Any?>()

        updateMap["reservasi/${antrean.id}/status"] = statusBaru

        val tgl = antrean.tanggalReservasi
        val jam = antrean.jamServis.ifEmpty { antrean.waktuServis }
        val platKey = sanitizePlatKey(antrean.platNomor)

        if (tgl.isNotEmpty()) {
            if (jam.isNotEmpty()) {
                val jamKey = sanitizeJamKey(jam)
                if (statusBaru.equals("Ditunda", ignoreCase = true) || statusBaru.equals("Batal", ignoreCase = true)) {
                    updateMap["slot_terisi/$tgl/$jamKey"] = null
                } else {
                    updateMap["slot_terisi/$tgl/$jamKey"] = true
                }
            }
            if (platKey.isNotEmpty()) {
                if (statusBaru.equals("Ditunda", ignoreCase = true) || statusBaru.equals("Batal", ignoreCase = true)) {
                    updateMap["plat_terisi/$tgl/$platKey"] = null
                } else {
                    updateMap["plat_terisi/$tgl/$platKey"] = true
                }
            }
        }

        rootRef.updateChildren(updateMap)
            .addOnSuccessListener {
                if (isAdded && context != null) {
                    Toast.makeText(requireContext(), "Status diperbarui ke $statusBaru", Toast.LENGTH_SHORT).show()
                }
            }
            .addOnFailureListener {
                if (isAdded && context != null) {
                    Toast.makeText(requireContext(), "Gagal memperbarui status", Toast.LENGTH_SHORT).show()
                }
            }
    }

    private fun showDialogDetailListSoon(item: Antrean) {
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
            tvDetailKeluhan.visibility = View.VISIBLE
            tvDetailLayanan.text = item.layanan

            etDetailCatatanAdmin.visibility = View.GONE
            btnSimpanCatatanAdmin.visibility = View.GONE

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

            btnHubungiWa.setOnClickListener {
                var wa = item.displayWa.replace("[^0-9]".toRegex(), "")
                if (wa.startsWith("0")) wa = "62" + wa.substring(1)

                val infoWaktu = try {
                    val parser = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
                    val formatter = SimpleDateFormat("EEEE, d MMMM yyyy", Locale("id", "ID"))
                    val dateObj = parser.parse(item.tanggalReservasi)
                    val tglIndo = if (dateObj != null) formatter.format(dateObj) else item.tanggalReservasi

                    if (item.displayJam.isNotEmpty()) "$tglIndo jam ${item.displayJam}" else tglIndo
                } catch (e: Exception) {
                    if (item.displayJam.isNotEmpty()) "${item.tanggalReservasi} jam ${item.displayJam}" else item.tanggalReservasi
                }

                val pesanText = "Halo Pak/Bu ${item.displayNama}, kami dari Kusuma Motors ingin mengonfirmasi mengenai reservasi servis untuk kendaraan ${item.displayUnit} [${item.platNomor}]. Apakah benar melakukan reservasi pada $infoWaktu?\n\nMohon konfirmasi: Ya / Tidak"

                val urlWa = "https://api.whatsapp.com/send?phone=$wa&text=${Uri.encode(pesanText)}"
                startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(urlWa)))
            }
        }

        dialog.show()
    }

    private fun showDialogKonfirmasiDitunda(item: Antrean) {
        val bindingDialog = DialogKonfirmasiDitundaBinding.inflate(layoutInflater)
        val dialog = com.google.android.material.bottomsheet.BottomSheetDialog(requireContext())
        dialog.setContentView(bindingDialog.root)

        dialog.window?.findViewById<android.view.View>(com.google.android.material.R.id.design_bottom_sheet)?.setBackgroundResource(android.R.color.transparent)

        bindingDialog.tvPlatNomorDitunda.text = item.platNomor
        bindingDialog.tvNamaPelangganDitunda.text = "• ${item.displayNama}"

        val chips = listOf(
            bindingDialog.chipReschedule,
            bindingDialog.chipBengkelPenuh,
            bindingDialog.chipTidakDatang
        )

        chips.forEach { chip ->
            chip.setOnClickListener {
                val teksSekarang = bindingDialog.etCatatanDitunda.text.toString().trim()
                val teksChip = chip.text.toString()

                if (teksSekarang.isEmpty()) {
                    bindingDialog.etCatatanDitunda.setText(teksChip)
                } else if (!teksSekarang.contains(teksChip)) {
                    bindingDialog.etCatatanDitunda.setText("$teksSekarang, $teksChip")
                }
            }
        }

        bindingDialog.btnBatalDitunda.setOnClickListener { dialog.dismiss() }

        bindingDialog.btnKonfirmasiDitunda.setOnClickListener {
            val catatanInput = bindingDialog.etCatatanDitunda.text.toString().trim()
            val catatanFinal = catatanInput.ifEmpty { "Reschedule / Ditunda" }

            tundaAntreanDenganCatatan(item, catatanFinal)
            dialog.dismiss()
        }

        dialog.show()
    }

    private fun tundaAntreanDenganCatatan(antrean: Antrean, catatanDitunda: String) {
        if (antrean.id.isEmpty()) return

        val rootRef = FirebaseDatabase.getInstance().reference
        val updateMap = HashMap<String, Any?>()

        updateMap["reservasi/${antrean.id}/status"] = "Ditunda"
        updateMap["reservasi/${antrean.id}/catatanAdmin"] = catatanDitunda

        val tgl = antrean.tanggalReservasi
        val jam = antrean.jamServis.ifEmpty { antrean.waktuServis }
        val platKey = sanitizePlatKey(antrean.platNomor)

        if (tgl.isNotEmpty()) {
            if (jam.isNotEmpty()) {
                val jamKey = sanitizeJamKey(jam)
                updateMap["slot_terisi/$tgl/$jamKey"] = null
            }
            if (platKey.isNotEmpty()) {
                updateMap["plat_terisi/$tgl/$platKey"] = null
            }
        }

        rootRef.updateChildren(updateMap)
            .addOnSuccessListener {
                if (isAdded && context != null) {
                    Toast.makeText(requireContext(), "Status diubah ke Ditunda", Toast.LENGTH_SHORT).show()
                }
            }
            .addOnFailureListener {
                if (isAdded && context != null) {
                    Toast.makeText(requireContext(), "Gagal memperbarui status", Toast.LENGTH_SHORT).show()
                }
            }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}