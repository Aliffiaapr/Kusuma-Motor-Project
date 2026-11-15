package com.kusumamotors.admin.ui

import android.app.AlertDialog
import android.app.DatePickerDialog
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.net.Uri
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.recyclerview.widget.LinearLayoutManager
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.FirebaseDatabase
import com.google.firebase.database.ValueEventListener
import com.kusumamotors.admin.AntreanAdapter
import com.kusumamotors.admin.R
import com.kusumamotors.admin.databinding.DialogDetailAntreanBinding
import com.kusumamotors.admin.databinding.DialogKonfirmasiDitundaBinding
import com.kusumamotors.admin.databinding.DialogKonfirmasiSelesaiBinding
import com.kusumamotors.admin.databinding.DialogTambahAntreanBinding
import com.kusumamotors.admin.databinding.FragmentDashboardBinding
import com.kusumamotors.admin.model.Antrean
import com.kusumamotors.admin.utils.showSuccessDialog
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

class DashboardFragment : Fragment() {

    private var _binding: FragmentDashboardBinding? = null
    private val binding get() = _binding!!
    private lateinit var antreanAdapter: AntreanAdapter
    private var fullListHariIni: List<Antrean> = emptyList()
    private var selectedStatusFilter: String = "Semua"
    private var selectedLayananFilter: String = "Semua"

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentDashboardBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        setupCurrentDate()
        setupRecyclerView()
        setupListeners()
        getDataAntreanHariIni()
    }

    // HELPER: Format dan Buka WhatsApp Intent
    private fun kirimNotifikasiWA(nomorWaRaw: String, pesan: String) {
        if (nomorWaRaw.isEmpty() || nomorWaRaw == "-") {
            Toast.makeText(requireContext(), "Nomor WhatsApp tidak ditemukan", Toast.LENGTH_SHORT).show()
            return
        }

        var nomorWa = nomorWaRaw.replace("[^0-9]".toRegex(), "")
        if (nomorWa.startsWith("0")) {
            nomorWa = "62" + nomorWa.substring(1)
        }

        try {
            val url = "https://api.whatsapp.com/send?phone=$nomorWa&text=${Uri.encode(pesan)}"
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
            startActivity(intent)
        } catch (e: Exception) {
            Toast.makeText(requireContext(), "Gagal membuka WhatsApp", Toast.LENGTH_SHORT).show()
        }
    }

    // HELPER: Sanitasi key jam agar selaras dengan web (misal "07:00 WIB" -> "07_00_WIB")
    private fun sanitizeJamKey(jamStr: String): String {
        return jamStr.replace(Regex("[\\.\\:\\#\\$\\[\\]\\s]"), "_")
    }

    // HELPER: Sanitasi key plat nomor agar aman dijadikan node Firebase
    private fun sanitizePlatKey(platStr: String): String {
        if (platStr.isEmpty() || platStr == "-") return ""
        return platStr.trim()
            .uppercase(Locale.getDefault())
            .replace(Regex("[^A-Z0-9\\s]"), "")
            .replace(Regex("\\s+"), "_")
    }

    // 1. Tanggal Hari Ini (Format Indonesia)
    private fun setupCurrentDate() {
        val calendar = Calendar.getInstance().time
        val dateFormat = SimpleDateFormat("EEEE, d MMMM yyyy", Locale("id", "ID"))
        binding.tvCurrentDate.text = dateFormat.format(calendar)
    }

    // 2. Inisialisasi RecyclerView & Adapter
    private fun setupRecyclerView() {
        antreanAdapter = AntreanAdapter(
            context = requireContext(),
            onItemClick = { itemAntrean ->
                showDialogDetailAntrean(itemAntrean)
            },
            onStatusChanged = { itemAntrean, statusBaru ->
                when (statusBaru) {
                    "Selesai" -> showDialogKonfirmasiSelesai(itemAntrean)
                    "Ditunda" -> showDialogKonfirmasiDitunda(itemAntrean)
                    else -> updateStatusAntrean(itemAntrean, statusBaru)
                }
            }
        )

        binding.rvAntrean.apply {
            layoutManager = LinearLayoutManager(requireContext())
            adapter = antreanAdapter
        }
    }

    // 3. Listener untuk Tombol Tambah & Chip Filters
    private fun setupListeners() {
        binding.fabAddAntrean.setOnClickListener {
            showDialogTambahAntrean()
        }

        // Filter Status
        binding.chipGroupStatus.setOnCheckedStateChangeListener { _, checkedIds ->
            selectedStatusFilter = if (checkedIds.isNotEmpty()) {
                when (checkedIds[0]) {
                    R.id.chipAll -> "Semua"
                    R.id.chipDitunda -> "Ditunda"
                    R.id.chipPending -> "Pending"
                    R.id.chipDiproses -> "Diproses"
                    R.id.chipSelesai -> "Selesai"
                    else -> "Semua"
                }
            } else {
                "Semua"
            }
            applyCombinedFilters()
        }

        // Filter Layanan
        binding.chipGroupLayanan.setOnCheckedStateChangeListener { _, checkedIds ->
            selectedLayananFilter = if (checkedIds.isNotEmpty()) {
                when (checkedIds[0]) {
                    R.id.chipOnSite -> "On-Site"
                    R.id.chipHomeService -> "Home Service"
                    else -> "Semua"
                }
            } else {
                "Semua"
            }
            applyCombinedFilters()
        }
    }

    // Penerapan Combined Filter (Status + Layanan)
    private fun applyCombinedFilters() {
        var filteredList = fullListHariIni.toList()

        if (selectedStatusFilter != "Semua") {
            filteredList = filteredList.filter { it.status.equals(selectedStatusFilter, ignoreCase = true) }
        }

        if (selectedLayananFilter != "Semua") {
            filteredList = filteredList.filter { it.layanan.equals(selectedLayananFilter, ignoreCase = true) }
        }

        val sortedList = filteredList.sortedBy { item ->
            item.jamServis.ifEmpty { item.waktuServis }
        }

        if (sortedList.isEmpty()) {
            binding.rvAntrean.visibility = View.GONE
            binding.layoutEmptyState.visibility = View.VISIBLE
        } else {
            binding.rvAntrean.visibility = View.VISIBLE
            binding.layoutEmptyState.visibility = View.GONE
        }

        antreanAdapter.submitList(sortedList)
    }

    // 4. Load Realtime Data dari Firebase
    private fun getDataAntreanHariIni() {
        val dbRef = FirebaseDatabase.getInstance().getReference("reservasi")
        val rootRef = FirebaseDatabase.getInstance().reference
        val todayDate = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date())

        dbRef.addValueEventListener(object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                if (!isAdded) return

                val listHariIni = mutableListOf<Antrean>()
                val syncUpdates = HashMap<String, Any?>()

                for (data in snapshot.children) {
                    val item = data.getValue(Antrean::class.java)
                    if (item != null) {
                        item.id = data.key ?: ""

                        if (item.tanggalReservasi == todayDate) {

                            if (item.status == "ACC" || item.status == "Soon") {
                                item.status = "Pending"
                                if (item.id.isNotEmpty()) {
                                    syncUpdates["reservasi/${item.id}/status"] = "Pending"
                                }
                            }

                            val jam = item.jamServis.ifEmpty { item.waktuServis }
                            val jamKey = sanitizeJamKey(jam)
                            val platKey = sanitizePlatKey(item.platNomor)

                            if (item.status.equals("Ditunda", ignoreCase = true) || item.status.equals("Batal", ignoreCase = true)) {
                                if (jam.isNotEmpty()) syncUpdates["slot_terisi/$todayDate/$jamKey"] = null
                                if (platKey.isNotEmpty()) syncUpdates["plat_terisi/$todayDate/$platKey"] = null
                            } else {
                                if (jam.isNotEmpty()) syncUpdates["slot_terisi/$todayDate/$jamKey"] = true
                                if (platKey.isNotEmpty()) syncUpdates["plat_terisi/$todayDate/$platKey"] = true
                            }

                            listHariIni.add(item)
                        }
                    }
                }

                if (syncUpdates.isNotEmpty()) {
                    rootRef.updateChildren(syncUpdates)
                }

                fullListHariIni = listHariIni
                updateChipCounts(listHariIni)
                applyCombinedFilters()
            }

            override fun onCancelled(error: DatabaseError) {
                if (isAdded && context != null) {
                    Toast.makeText(requireContext(), "Gagal memuat data: ${error.message}", Toast.LENGTH_SHORT).show()
                }
            }
        })
    }

    // 5. Update Status di Firebase + Dialog Sukses dengan Opsi WA (Diproses)
    private fun updateStatusAntrean(antrean: Antrean, statusBaru: String) {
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
                    if (statusBaru.equals("Diproses", ignoreCase = true)) {
                        val pesanWA = "Halo Kak ${antrean.displayNama}, kendaraan Anda [ ${antrean.platNomor} - ${antrean.displayUnit} ] saat ini:\n\n*[ STATUS: DIPROSES ]*\n\n" +
                                "Perkembangan pengerjaan selanjutnya akan kami informasikan kembali.\nHarap ditunggu ya kak, Terima Kasih!"
                        requireContext().showSuccessDialog(
                            pesanDialog = "Perubahan status servis telah tersimpan di sistem",
                            nomorWa = antrean.displayWa,
                            pesanWa = pesanWA,
                            platNomor = antrean.platNomor,
                            statusBaru = "Diproses"
                        )
                    } else {
                        Toast.makeText(requireContext(), "Status diperbarui ke $statusBaru", Toast.LENGTH_SHORT).show()
                    }
                }
            }
            .addOnFailureListener {
                if (isAdded && context != null) {
                    Toast.makeText(requireContext(), "Gagal memperbarui status", Toast.LENGTH_SHORT).show()
                }
            }
    }

    // 6. Update Angka Badge Chip
    private fun updateChipCounts(listAntrean: List<Antrean>) {
        val totalAll = listAntrean.size
        val countDitunda = listAntrean.count { it.status.equals("Ditunda", ignoreCase = true) }
        val countPending = listAntrean.count { it.status.equals("Menunggu", ignoreCase = true) }
        val countDiproses = listAntrean.count { it.status.equals("Diproses", ignoreCase = true) }
        val countSelesai = listAntrean.count { it.status.equals("Selesai", ignoreCase = true) }

        val countOnSite = listAntrean.count { it.layanan.equals("On-Site", ignoreCase = true) }
        val countHomeService = listAntrean.count { it.layanan.equals("Home Service", ignoreCase = true) }

        binding.chipAll.text = if (totalAll > 0) "Semua ($totalAll)" else "Semua"
        binding.chipDitunda.text = if (countDitunda > 0) "Ditunda ($countDitunda)" else "Ditunda"
        binding.chipPending.text = if (countPending > 0) "Menunggu ($countPending)" else "Menunggu"
        binding.chipDiproses.text = if (countDiproses > 0) "Diproses ($countDiproses)" else "Diproses"
        binding.chipSelesai.text = if (countSelesai > 0) "Selesai ($countSelesai)" else "Selesai"

        binding.chipOnSite.text = if (countOnSite > 0) "On-Site ($countOnSite)" else "On-Site"
        binding.chipHomeService.text = if (countHomeService > 0) "Home Service ($countHomeService)" else "Home Service"
    }

    // 8. Dialog Detail Antrean
    private fun showDialogDetailAntrean(item: Antrean) {
        val bindingDialog = DialogDetailAntreanBinding.inflate(layoutInflater)
        val dialog = AlertDialog.Builder(requireContext())
            .setView(bindingDialog.root)
            .create()

        dialog.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))

        with(bindingDialog) {
            tvDetailPlat.text = item.platNomor
            tvDetailNama.text = item.displayNama
            tvDetailUnit.text = item.displayUnit
            tvDetailWa.text = item.displayWa

            val jamText = item.displayJam
            tvDetailTglJam.text = if (jamText.isNotEmpty()) {
                "${item.tanggalReservasi} | $jamText"
            } else {
                item.tanggalReservasi
            }

            tvDetailKeluhan.text = item.displayCatatan.ifEmpty { "-" }
            tvDetailLayanan.text = item.layanan

            etDetailCatatanAdmin.setText(item.catatanAdmin)

            if (item.status == "Selesai") {
                layoutCatatanAdmin.visibility = View.VISIBLE
                etDetailCatatanAdmin.isEnabled = true
                btnSimpanCatatanAdmin.visibility = View.VISIBLE
            } else {
                layoutCatatanAdmin.visibility = View.GONE
            }

            btnSimpanCatatanAdmin.setOnClickListener {
                val newCatatan = etDetailCatatanAdmin.text.toString().trim()
                if (item.id.isNotEmpty()) {
                    FirebaseDatabase.getInstance().getReference("reservasi")
                        .child(item.id).child("catatanAdmin").setValue(newCatatan)
                        .addOnSuccessListener {
                            item.catatanAdmin = newCatatan
                            Toast.makeText(requireContext(), "Catatan admin berhasil disimpan!", Toast.LENGTH_SHORT).show()
                        }
                        .addOnFailureListener {
                            Toast.makeText(requireContext(), "Gagal menyimpan catatan", Toast.LENGTH_SHORT).show()
                        }
                }
            }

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

                tvDetailAlamat.text = when {
                    item.hasGpsLocation -> "Titik GPS (${item.latitude}, ${item.longitude})"
                    item.alamat.isNotEmpty() -> item.alamat
                    else -> "-"
                }

                btnBukaMaps.setOnClickListener {
                    val labelMaps = "Home Service - ${item.displayNama}"
                    val gmmIntentUri = if (item.hasGpsLocation) {
                        Uri.parse("geo:${item.latitude},${item.longitude}?q=${item.latitude},${item.longitude}($labelMaps)")
                    } else {
                        val alamatEncoded = Uri.encode(item.alamat)
                        Uri.parse("geo:0,0?q=$alamatEncoded")
                    }

                    val mapIntent = Intent(Intent.ACTION_VIEW, gmmIntentUri).apply {
                        setPackage("com.google.android.apps.maps")
                    }

                    try {
                        startActivity(mapIntent)
                    } catch (e: Exception) {
                        val urlWebMap = if (item.hasGpsLocation) {
                            "https://maps.google.com/?q=${item.latitude},${item.longitude}"
                        } else {
                            "https://maps.google.com/?q=${Uri.encode(item.alamat)}"
                        }
                        startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(urlWebMap)))
                    }
                }
            } else {
                rowAlamat.visibility = View.GONE
                btnBukaMaps.visibility = View.GONE
                layoutMapPreview.visibility = View.GONE
            }

            btnCloseDetail.setOnClickListener { dialog.dismiss() }

            btnHubungiWa.setOnClickListener {
                val formattedWaktu = try {
                    val parser = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
                    val formatter = SimpleDateFormat("EEEE, d MMMM yyyy", Locale("id", "ID"))
                    val dateObj = parser.parse(item.tanggalReservasi)
                    val tglIndo = if (dateObj != null) formatter.format(dateObj) else item.tanggalReservasi

                    if (item.displayJam.isNotEmpty()) "$tglIndo jam ${item.displayJam}" else tglIndo
                } catch (e: Exception) {
                    if (item.displayJam.isNotEmpty()) "${item.tanggalReservasi} jam ${item.displayJam}" else item.tanggalReservasi
                }

                val pesanText = "Halo Kak ${item.displayNama}, kami dari Kusuma Motors ingin mengonfirmasi mengenai reservasi servis untuk kendaraan ${item.displayUnit} [${item.platNomor}]. Apakah benar melakukan reservasi pada $formattedWaktu?\n\nMohon konfirmasi: Ya / Tidak"

                kirimNotifikasiWA(item.displayWa, pesanText)
            }
        }

        dialog.show()
    }

    // 9. Dialog Konfirmasi Selesai
    private fun showDialogKonfirmasiSelesai(item: Antrean) {
        val bindingDialog = DialogKonfirmasiSelesaiBinding.inflate(layoutInflater)
        val dialog = com.google.android.material.bottomsheet.BottomSheetDialog(requireContext())
        dialog.setContentView(bindingDialog.root)

        dialog.setOnShowListener {
            (bindingDialog.root.parent as? View)?.setBackgroundResource(android.R.color.transparent)
        }

        bindingDialog.tvPlatNomorKonfirmasi.text = item.platNomor
        bindingDialog.tvNamaPelangganKonfirmasi.text = "• ${item.displayNama}"

        bindingDialog.btnBatalSelesai.setOnClickListener { dialog.dismiss() }

        bindingDialog.btnKonfirmasiSelesai.setOnClickListener {
            val cal = Calendar.getInstance()
            cal.add(Calendar.WEEK_OF_YEAR, 1)
            val tglReminderFormatted = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(cal.time)

            val catatanInput = bindingDialog.etCatatanAdmin.text.toString().trim()
            val catatanFinal = catatanInput.ifEmpty { "Servis selanjutnya ($tglReminderFormatted) " }

            selesaikanAntreanDenganCatatan(item, catatanFinal, tglReminderFormatted)
            dialog.dismiss()
        }

        dialog.show()
    }

    // Simpan Status Selesai ke Firebase + Dialog Sukses dengan Opsi WA
    private fun selesaikanAntreanDenganCatatan(antrean: Antrean, catatanAdmin: String, tglReminder: String) {
        if (antrean.id.isEmpty()) return

        val rootRef = FirebaseDatabase.getInstance().reference
        val updateMap = HashMap<String, Any?>()

        updateMap["reservasi/${antrean.id}/status"] = "Selesai"
        updateMap["reservasi/${antrean.id}/catatanAdmin"] = catatanAdmin.ifEmpty { "Servis Selesai" }
        updateMap["reservasi/${antrean.id}/tanggalReminder"] = tglReminder

        val tgl = antrean.tanggalReservasi
        val jam = antrean.jamServis.ifEmpty { antrean.waktuServis }
        if (tgl.isNotEmpty() && jam.isNotEmpty()) {
            val jamKey = sanitizeJamKey(jam)
            updateMap["slot_terisi/$tgl/$jamKey"] = true
        }

        rootRef.updateChildren(updateMap)
            .addOnSuccessListener {
                if (isAdded && context != null) {
                    val pesanWA = "Halo Kak ${antrean.displayNama}, status pengerjaan servis untuk kendaraan [ ${antrean.platNomor} - ${antrean.displayUnit} ] saat ini:\n\n*[ STATUS: SELESAI ]*\n\nKendaraan sudah siap untuk diambil.\nTerima kasih telah menggunakan jasa Kusuma Motors."
                    requireContext().showSuccessDialog(
                        pesanDialog = "Servis telah selesai dan tersimpan di sistem",
                        nomorWa = antrean.displayWa,
                        pesanWa = pesanWA,
                        platNomor = antrean.platNomor,
                        statusBaru = "Selesai"
                    )
                }
            }
            .addOnFailureListener {
                if (isAdded && context != null) {
                    Toast.makeText(requireContext(), "Gagal menyelesaikan servis", Toast.LENGTH_SHORT).show()
                }
            }
    }

    // 10. Dialog Tambah Antrean Manual
    private fun showDialogTambahAntrean() {
        val dialogBinding = DialogTambahAntreanBinding.inflate(layoutInflater)
        val builder = AlertDialog.Builder(requireContext())
        builder.setView(dialogBinding.root)
        val dialog = builder.create()

        dialog.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))

        val calendar = Calendar.getInstance()
        var selectedDateFormatted = ""
        var selectedTimeFormatted = ""

        dialogBinding.btnPilihTanggal.setOnClickListener {
            val datePickerDialog = DatePickerDialog(requireContext(), { _, year, month, dayOfMonth ->
                calendar.set(year, month, dayOfMonth)
                selectedDateFormatted = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(calendar.time)
                val displayDate = SimpleDateFormat("dd MMM yyyy", Locale("id", "ID")).format(calendar.time)
                dialogBinding.btnPilihTanggal.text = "$displayDate ▼"
                dialogBinding.btnPilihTanggal.setTextColor(Color.parseColor("#0F172A"))

                selectedTimeFormatted = ""
                dialogBinding.btnPilihJam.text = "Pilih waktu  ▼"
                dialogBinding.btnPilihJam.setTextColor(Color.parseColor("#64748B"))
                dialogBinding.tvErrorWaktuService.visibility = View.GONE
            }, calendar.get(Calendar.YEAR), calendar.get(Calendar.MONTH), calendar.get(Calendar.DAY_OF_MONTH))

            datePickerDialog.datePicker.minDate = System.currentTimeMillis() - 1000
            datePickerDialog.show()
        }

        dialogBinding.btnPilihJam.setOnClickListener {
            if (selectedDateFormatted.isEmpty()) {
                dialogBinding.tvErrorWaktuService.text = "Pilih tanggal terlebih dahulu"
                dialogBinding.tvErrorWaktuService.visibility = View.VISIBLE
                return@setOnClickListener
            }

            val settingsRef = FirebaseDatabase.getInstance().getReference("settings/jamOperasional")
            val slotRef = FirebaseDatabase.getInstance().getReference("slot_terisi/$selectedDateFormatted")

            settingsRef.get().addOnSuccessListener { snapshotSettings ->
                val listJam = mutableListOf<String>()
                for (child in snapshotSettings.children) {
                    child.getValue(String::class.java)?.let { listJam.add(it) }
                }

                if (listJam.isEmpty()) {
                    Toast.makeText(requireContext(), "Jam operasional belum diatur di Pengaturan", Toast.LENGTH_SHORT).show()
                    return@addOnSuccessListener
                }

                slotRef.get().addOnSuccessListener { snapshotSlots ->
                    val displayArray = listJam.map { jam ->
                        val jamKey = sanitizeJamKey(jam)
                        val isBooked = snapshotSlots.child(jamKey).getValue(Boolean::class.java) == true
                        if (isBooked) "$jam (Sudah Di-booking)" else jam
                    }.toTypedArray()

                    AlertDialog.Builder(requireContext())
                        .setTitle("Pilih Jam Service ($selectedDateFormatted)")
                        .setItems(displayArray) { _, which ->
                            val chosenJam = listJam[which]
                            val jamKey = sanitizeJamKey(chosenJam)
                            val isBooked = snapshotSlots.child(jamKey).getValue(Boolean::class.java) == true

                            if (isBooked) {
                                Toast.makeText(
                                    requireContext(),
                                    "⚠️ Jam $chosenJam sudah di-booking antrean lain! Silakan pilih jam lain.",
                                    Toast.LENGTH_LONG
                                ).show()
                            } else {
                                selectedTimeFormatted = chosenJam
                                dialogBinding.btnPilihJam.text = "$selectedTimeFormatted ▼"
                                dialogBinding.btnPilihJam.setTextColor(Color.parseColor("#0F172A"))
                                dialogBinding.tvErrorWaktuService.visibility = View.GONE
                            }
                        }
                        .show()
                }.addOnFailureListener {
                    Toast.makeText(requireContext(), "Gagal memeriksa jadwal", Toast.LENGTH_SHORT).show()
                }
            }.addOnFailureListener {
                Toast.makeText(requireContext(), "Gagal mengambil data jam operasional", Toast.LENGTH_SHORT).show()
            }
        }

        dialogBinding.btnClose.setOnClickListener { dialog.dismiss() }
        dialogBinding.btnBatal.setOnClickListener { dialog.dismiss() }

        dialogBinding.btnSimpan.setOnClickListener {
            val plat = dialogBinding.etPlatNomor.text.toString().trim().uppercase(Locale.getDefault())
            val nama = dialogBinding.etNama.text.toString().trim()
            val wa = dialogBinding.etWhatsapp.text.toString().trim()
            val unit = dialogBinding.etJenisMobil.text.toString().trim()
            val keluhan = dialogBinding.etKeluhan.text.toString().trim()

            // Reset error sebelumnya
            dialogBinding.tilKeluhan.error = null
            dialogBinding.tvErrorWaktuService.visibility = View.GONE

            // 1. Validasi Plat Nomor (Wajib)
            if (plat.isEmpty()) {
                dialogBinding.etPlatNomor.error = "Plat nomor wajib diisi!"
                dialogBinding.etPlatNomor.requestFocus()
                return@setOnClickListener
            }

            // 2. Validasi Nama Pelanggan (Wajib)
            if (nama.isEmpty()) {
                dialogBinding.etNama.error = "Nama pelanggan wajib diisi!"
                dialogBinding.etNama.requestFocus()
                return@setOnClickListener
            }

            // 3. Validasi Nomor WhatsApp (Wajib, diawali 0 atau 62, 10 - 15 digit)
            if (wa.isEmpty()) {
                dialogBinding.etWhatsapp.error = "Nomor WhatsApp wajib diisi!"
                dialogBinding.etWhatsapp.requestFocus()
                return@setOnClickListener
            }
            if (!wa.startsWith("0") && !wa.startsWith("62")) {
                dialogBinding.etWhatsapp.error = "Nomor WhatsApp harus diawali angka 0 atau 62!"
                dialogBinding.etWhatsapp.requestFocus()
                return@setOnClickListener
            }
            if (wa.length < 10 || wa.length > 15) {
                dialogBinding.etWhatsapp.error = "Nomor WhatsApp harus antara 10 hingga 15 angka!"
                dialogBinding.etWhatsapp.requestFocus()
                return@setOnClickListener
            }

            // 4. Validasi Jenis Unit (Wajib)
            if (unit.isEmpty()) {
                dialogBinding.etJenisMobil.error = "Jenis unit kendaraan wajib diisi!"
                dialogBinding.etJenisMobil.requestFocus()
                return@setOnClickListener
            }

            // 5. Validasi Tanggal & Jam Service (Wajib - Pesan teks merah di bawah kolom)
            if (selectedDateFormatted.isEmpty() || selectedTimeFormatted.isEmpty()) {
                dialogBinding.tvErrorWaktuService.text = "Tanggal dan jam harus diisi"
                dialogBinding.tvErrorWaktuService.visibility = View.VISIBLE
                return@setOnClickListener
            }

            // 6. Keluhan (Opsional, hanya batasi maksimal 250 karakter)
            if (keluhan.length > 250) {
                dialogBinding.tilKeluhan.error = "Keluhan tidak boleh lebih dari 250 karakter!"
                dialogBinding.etKeluhan.requestFocus()
                return@setOnClickListener
            }

            val rootRef = FirebaseDatabase.getInstance().reference
            val newKey = rootRef.child("reservasi").push().key ?: System.currentTimeMillis().toString()
            val currentTime = SimpleDateFormat("dd/M/yyyy, HH.mm.ss", Locale.getDefault()).format(Date())

            val dataAntrean = HashMap<String, Any>()
            dataAntrean["namaPelanggan"] = nama
            dataAntrean["nomorWhatsapp"] = wa
            dataAntrean["platNomor"] = plat
            dataAntrean["jenisUnit"] = unit
            dataAntrean["waktuServis"] = selectedTimeFormatted
            dataAntrean["jamServis"] = selectedTimeFormatted
            dataAntrean["layanan"] = "On-Site"
            dataAntrean["status"] = "Pending"
            dataAntrean["catatan"] = keluhan.ifEmpty { "-" }
            dataAntrean["alamat"] = "-"
            dataAntrean["tanggalReservasi"] = selectedDateFormatted
            dataAntrean["waktuDibuat"] = currentTime

            val jamKey = sanitizeJamKey(selectedTimeFormatted)
            val platKey = sanitizePlatKey(plat)

            val updates = HashMap<String, Any?>()
            updates["reservasi/$newKey"] = dataAntrean
            updates["slot_terisi/$selectedDateFormatted/$jamKey"] = true
            if (platKey.isNotEmpty()) {
                updates["plat_terisi/$selectedDateFormatted/$platKey"] = true
            }

            rootRef.updateChildren(updates).addOnSuccessListener {
                dialog.dismiss()
                requireContext().showSuccessDialog(
                    pesanDialog = "Antrean baru berhasil ditambahkan ke jadwal",
                    judulDialog = "Antrean Ditambahkan"
                )
            }.addOnFailureListener {
                Toast.makeText(requireContext(), "Gagal menyimpan data antrean", Toast.LENGTH_SHORT).show()
            }
        }

        dialog.show()
    }

    // 11. Dialog Konfirmasi Ditunda
    private fun showDialogKonfirmasiDitunda(item: Antrean) {
        val bindingDialog = DialogKonfirmasiDitundaBinding.inflate(layoutInflater)

        val dialog = com.google.android.material.bottomsheet.BottomSheetDialog(requireContext())
        dialog.setContentView(bindingDialog.root)

        dialog.setOnShowListener {
            (bindingDialog.root.parent as? View)?.setBackgroundResource(android.R.color.transparent)
        }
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

    // Simpan Status Ditunda ke Firebase + Dialog Sukses dengan Opsi WA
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
                    val pesanWA = "Halo Kak ${antrean.displayNama}, mohon maaf reservasi servis kendaraan [ ${antrean.platNomor} - ${antrean.displayUnit} ] saat ini:\n\n*[ STATUS: DITUNDA ]*\n\nKeterangan: $catatanDitunda\nSilakan hubungi kami untuk informasi lebih lanjut."
                    requireContext().showSuccessDialog(
                        pesanDialog = "Status servis telah diubah menjadi Ditunda",
                        nomorWa = antrean.displayWa,
                        pesanWa = pesanWA,
                        platNomor = antrean.platNomor,
                        statusBaru = "Ditunda"
                    )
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