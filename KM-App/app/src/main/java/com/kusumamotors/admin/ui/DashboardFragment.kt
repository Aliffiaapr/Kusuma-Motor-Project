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
    private var selectedStatusFilter: String = "All"
    private var selectedLayananFilter: String = "All"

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
                if (statusBaru == "Selesai") {
                    showDialogKonfirmasiSelesai(itemAntrean)
                } else {
                    updateStatusAntrean(itemAntrean, statusBaru)
                }
            }
        )

        binding.rvAntrean.apply {
            layoutManager = LinearLayoutManager(requireContext())
            adapter = antreanAdapter
        }
    }

    // 3. Listener untuk Tombol Tambah & Chip Filters
    // 3. Listener untuk Tombol Tambah & Chip Filters (Combined Filter)
    private fun setupListeners() {
        binding.fabAddAntrean.setOnClickListener {
            showDialogTambahAntrean()
        }

        // Filter Status
        binding.chipGroupStatus.setOnCheckedStateChangeListener { _, checkedIds ->
            selectedStatusFilter = if (checkedIds.isNotEmpty()) {
                when (checkedIds[0]) {
                    R.id.chipAll -> "All"
                    R.id.chipDitunda -> "Ditunda"
                    R.id.chipPending -> "Pending"
                    R.id.chipDiproses -> "Diproses"
                    else -> "All"
                }
            } else {
                "All"
            }
            applyCombinedFilters()
        }

        // Filter Layanan
        binding.chipGroupLayanan.setOnCheckedStateChangeListener { _, checkedIds ->
            selectedLayananFilter = if (checkedIds.isNotEmpty()) {
                when (checkedIds[0]) {
                    R.id.chipOnSite -> "On-Site"
                    R.id.chipHomeService -> "Home Service"
                    else -> "All"
                }
            } else {
                "All"
            }
            applyCombinedFilters()
        }
    }

    // 7. Penerapan Combined Filter (Status + Layanan)
    private fun applyCombinedFilters() {
        var filteredList = fullListHariIni.toList()

        // Filter Status
        if (selectedStatusFilter != "All") {
            filteredList = filteredList.filter { it.status.equals(selectedStatusFilter, ignoreCase = true) }
        }

        // Filter Layanan
        if (selectedLayananFilter != "All") {
            filteredList = filteredList.filter { it.layanan.equals(selectedLayananFilter, ignoreCase = true) }
        }

        antreanAdapter.submitList(filteredList)
    }

    // 4. Load Realtime Data dari Firebase
    private fun getDataAntreanHariIni() {
        val dbRef = FirebaseDatabase.getInstance().getReference("reservasi")
        val todayDate = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date())

        dbRef.addValueEventListener(object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                if (!isAdded) return

                val listHariIni = mutableListOf<Antrean>()
                for (data in snapshot.children) {
                    val item = data.getValue(Antrean::class.java)
                    if (item != null) {
                        item.id = data.key ?: ""

                        // Filter khusus antrean hari ini
                        if (item.tanggalReservasi == todayDate) {

                            // CONVERT STATUS AUTOMATICALLY: Reset "ACC" / "Soon" dari List Soon menjadi "Pending"
                            if (item.status == "ACC" || item.status == "Soon") {
                                item.status = "Pending"
                                if (item.id.isNotEmpty()) {
                                    dbRef.child(item.id).child("status").setValue("Pending")
                                }
                            }

                            listHariIni.add(item)
                        }
                    }
                }

                fullListHariIni = listHariIni
                antreanAdapter.submitList(listHariIni)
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

    // 5. Update Status di Firebase
    private fun updateStatusAntrean(antrean: Antrean, statusBaru: String) {
        if (antrean.id.isEmpty()) return

        val dbRef = FirebaseDatabase.getInstance().getReference("reservasi")
        dbRef.child(antrean.id).child("status").setValue(statusBaru)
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

    // 6. Update Angka Badge Chip
    private fun updateChipCounts(listAntrean: List<Antrean>) {
        val totalAll = listAntrean.size
        val countDitunda = listAntrean.count { it.status.equals("Ditunda", ignoreCase = true) }
        val countPending = listAntrean.count { it.status.equals("Pending", ignoreCase = true) }
        val countDiproses = listAntrean.count { it.status.equals("Diproses", ignoreCase = true) }

        val countOnSite = listAntrean.count { it.layanan.equals("On-Site", ignoreCase = true) }
        val countHomeService = listAntrean.count { it.layanan.equals("Home Service", ignoreCase = true) }

        binding.chipAll.text = if (totalAll > 0) "All ($totalAll)" else "All"
        binding.chipDitunda.text = if (countDitunda > 0) "Ditunda ($countDitunda)" else "Ditunda"
        binding.chipPending.text = if (countPending > 0) "Pending ($countPending)" else "Pending"
        binding.chipDiproses.text = if (countDiproses > 0) "Diproses ($countDiproses)" else "Diproses"

        binding.chipOnSite.text = if (countOnSite > 0) "On-Site ($countOnSite)" else "On-Site"
        binding.chipHomeService.text = if (countHomeService > 0) "Home Service ($countHomeService)" else "Home Service"
    }

    // 7. Filter Data Status & Layanan
    private fun filterDataByStatus(status: String) {
        if (status == "All") {
            antreanAdapter.submitList(fullListHariIni)
        } else {
            val filtered = fullListHariIni.filter { it.status.equals(status, ignoreCase = true) }
            antreanAdapter.submitList(filtered)
        }
    }

    private fun filterDataByLayanan(layanan: String) {
        val filtered = fullListHariIni.filter { it.layanan.equals(layanan, ignoreCase = true) }
        antreanAdapter.submitList(filtered)
    }

    // 8. Dialog Detail Antrean (On-Site & Home Service)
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

            // 1. Format Tgl & Jam (Aman dari string kosong)
            val jamText = item.displayJam
            tvDetailTglJam.text = if (jamText.isNotEmpty()) {
                "${item.tanggalReservasi} | $jamText"
            } else {
                item.tanggalReservasi
            }

            tvDetailKeluhan.text = item.displayCatatan.ifEmpty { "-" }
            tvDetailLayanan.text = item.layanan

            // 1. SET CATATAN ADMIN & SIMPAN KE FIREBASE
            etDetailCatatanAdmin.setText(item.catatanAdmin)

            // KODE PERBAIKAN:
            if (item.status == "Selesai") {
                // Jika Selesai: Kotak Catatan Muncul & Bisa Diedit
                layoutCatatanAdmin.visibility = View.VISIBLE
                etDetailCatatanAdmin.isEnabled = true
                btnSimpanCatatanAdmin.visibility = View.VISIBLE
            } else {
                // Jika Pending / Diproses / Ditunda: Sembunyikan Kotak Catatan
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

            // 2. TAMPILKAN TANGGAL REMINDER
            if (item.tanggalReminder.isNotEmpty()) {
                rowReminder.visibility = View.VISIBLE
                tvDetailTglReminder.text = item.tanggalReminder
            } else {
                rowReminder.visibility = View.GONE
            }

            // 2. Fitur Home Service (Cek Helper `isHomeService` & GPS)
            if (item.isHomeService) {
                rowAlamat.visibility = View.VISIBLE
                btnBukaMaps.visibility = View.VISIBLE
                layoutMapPreview.visibility = View.VISIBLE

                // Tampilkan Teks Alamat / Titik GPS
                tvDetailAlamat.text = when {
                    item.hasGpsLocation -> "Titik GPS (${item.latitude}, ${item.longitude})"
                    item.alamat.isNotEmpty() -> item.alamat
                    else -> "-"
                }

                btnBukaMaps.setOnClickListener {
                    val labelMaps = "Home Service - ${item.displayNama}"
                    val gmmIntentUri = if (item.hasGpsLocation) {
                        // Navigasi presisi via Titik GPS Laptop/HP
                        Uri.parse("geo:${item.latitude},${item.longitude}?q=${item.latitude},${item.longitude}($labelMaps)")
                    } else {
                        // Navigasi via Alamat Teks
                        val alamatEncoded = Uri.encode(item.alamat)
                        Uri.parse("geo:0,0?q=$alamatEncoded")
                    }

                    val mapIntent = Intent(Intent.ACTION_VIEW, gmmIntentUri).apply {
                        setPackage("com.google.android.apps.maps")
                    }

                    try {
                        startActivity(mapIntent)
                    } catch (e: Exception) {
                        // Fallback membuka via Browser jika aplikasi Google Maps tidak ada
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

            // 3. Format Nomor WhatsApp (Ubah 08xx ke 628xx Otomatis)
            btnHubungiWa.setOnClickListener {
                var nomorWa = item.displayWa.replace("[^0-9]".toRegex(), "")
                if (nomorWa.startsWith("0")) {
                    nomorWa = "62" + nomorWa.substring(1)
                }

                val formattedWaktu = try {
                    val parser =
                        java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.getDefault())
                    val formatter = java.text.SimpleDateFormat(
                        "EEEE, d MMMMM yyyy",
                        java.util.Locale("id", "ID")
                    )
                    val dateObj = parser.parse(item.tanggalReservasi)
                    val tglIndo =
                        if (dateObj != null) formatter.format(dateObj) else item.tanggalReservasi

                    if (item.displayJam.isNotEmpty()) "$tglIndo jam ${item.displayJam}" else tglIndo
                } catch (e: Exception) {
                    if (item.displayJam.isNotEmpty()) "${item.tanggalReservasi} jam ${item.displayJam}" else item.tanggalReservasi
                }

                val pesanText = if (item.status == "Selesai" && item.tanggalReminder.isNotEmpty()) {
                    "Halo Kak ${item.displayNama}, tidak terasa kendaraan ${item.displayUnit} [${item.platNomor}] sudah waktunya servis rutin kembali di Kusuma Motors. Yuk atur jadwal servis kamu!"
                } else {
                    "Halo Pak/Bu ${item.displayNama}, kami dari Kusuma Motors ingin mengonfirmasi mengenai reservasi servis untuk kendaraan ${item.displayUnit} [${item.platNomor}]. Apakah benar melakukan reservasi pada $formattedWaktu?\n\nMohon konfirmasi: Ya / Tidak"
                }
                val url = "https://api.whatsapp.com/send?phone=$nomorWa"
                val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
                startActivity(intent)
            }
        }

        dialog.show()
    }

    // 9. Dialog Konfirmasi Selesai
    private fun showDialogKonfirmasiSelesai(item: Antrean) {
        val bindingDialog = DialogKonfirmasiSelesaiBinding.inflate(layoutInflater)
        val dialog = AlertDialog.Builder(requireContext())
            .setView(bindingDialog.root)
            .create()

        dialog.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))

        bindingDialog.tvPesanKonfirmasi.text = "Apakah servis untuk [ ${item.platNomor} - ${item.displayNama} ] sudah selesai?"

        bindingDialog.btnBatalSelesai.setOnClickListener { dialog.dismiss() }

        bindingDialog.btnKonfirmasiSelesai.setOnClickListener {
            // Hitung Tanggal Reminder (+8 Minggu / 56 Hari dari Hari Ini)
            val cal = Calendar.getInstance()
            cal.add(Calendar.WEEK_OF_YEAR, 8)
            val tglReminderFormatted = SimpleDateFormat("dd-MM-yyyy", Locale.getDefault()).format(cal.time)

            val catatanInput = bindingDialog.etCatatanAdmin.text.toString().trim()
            val catatanFinal = catatanInput.ifEmpty { "Servis Rutin ($tglReminderFormatted)" }

            selesaikanAntreanDenganCatatan(item, catatanFinal, tglReminderFormatted)
            dialog.dismiss()
        }

        dialog.show()
    }

    // Helper: Simpan Status Selesai, Catatan Admin, dan Tanggal Reminder ke Firebase
    private fun selesaikanAntreanDenganCatatan(antrean: Antrean, catatanAdmin: String, tglReminder: String) {
        if (antrean.id.isEmpty()) return

        val dbRef = FirebaseDatabase.getInstance().getReference("reservasi").child(antrean.id)

        val updateMap = HashMap<String, Any>()
        updateMap["status"] = "Selesai"
        updateMap["catatanAdmin"] = catatanAdmin.ifEmpty { "Servis Selesai" }
        updateMap["tanggalReminder"] = tglReminder

        dbRef.updateChildren(updateMap)
            .addOnSuccessListener {
                if (isAdded && context != null) {
                    showSuccessDialog("Servis Berhasil\nDiselesaikan !")
                }
            }
            .addOnFailureListener {
                if (isAdded && context != null) {
                    Toast.makeText(requireContext(), "Gagal menyelesaikan servis", Toast.LENGTH_SHORT).show()
                }
            }
    }

    // 10. Dialog Tambah Antrean Manual (Dengan Proteksi Jam Penuh & Plat Duplikat)
    private fun showDialogTambahAntrean() {
        val dialogBinding = DialogTambahAntreanBinding.inflate(layoutInflater)
        val builder = AlertDialog.Builder(requireContext())
        builder.setView(dialogBinding.root)
        val dialog = builder.create()

        dialog.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))

        val calendar = Calendar.getInstance()
        var selectedDateFormatted = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(calendar.time)
        var selectedTimeFormatted = ""

        // 1. Pilih Tanggal
        dialogBinding.btnPilihTanggal.setOnClickListener {
            val datePickerDialog = DatePickerDialog(requireContext(), { _, year, month, dayOfMonth ->
                calendar.set(year, month, dayOfMonth)
                selectedDateFormatted = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(calendar.time)
                val displayDate = SimpleDateFormat("dd MMM yyyy", Locale.getDefault()).format(calendar.time)
                dialogBinding.btnPilihTanggal.text = "$displayDate ▼"

                // Reset jam jika tanggal diubah agar user memilih jam baru yang sesuai tanggal tersebut
                selectedTimeFormatted = ""
                dialogBinding.btnPilihJam.text = "Pilih Jam Service ▼"
            }, calendar.get(Calendar.YEAR), calendar.get(Calendar.MONTH), calendar.get(Calendar.DAY_OF_MONTH))

            datePickerDialog.datePicker.minDate = System.currentTimeMillis() - 1000
            datePickerDialog.show()
        }

        // 2. Pilih Jam (Hanya Menampilkan Jam yang Masih Kosong)
        dialogBinding.btnPilihJam.setOnClickListener {
            val settingsRef = FirebaseDatabase.getInstance().getReference("settings/jamOperasional")
            val reservasiRef = FirebaseDatabase.getInstance().getReference("reservasi")

            // Ambil master jam dari settings
            settingsRef.get().addOnSuccessListener { snapshotSettings ->
                val listJam = mutableListOf<String>()
                for (child in snapshotSettings.children) {
                    child.getValue(String::class.java)?.let { listJam.add(it) }
                }

                if (listJam.isEmpty()) {
                    Toast.makeText(requireContext(), "Jam operasional belum diatur di Setting", Toast.LENGTH_SHORT).show()
                    return@addOnSuccessListener
                }

                // Ambil daftar jam yang SUDAH DIBOOKING pada tanggal terpilih
                reservasiRef.get().addOnSuccessListener { snapshotReservasi ->
                    val bookedHours = HashSet<String>()
                    for (child in snapshotReservasi.children) {
                        val tgl = child.child("tanggalReservasi").getValue(String::class.java) ?: ""
                        val status = child.child("status").getValue(String::class.java) ?: ""
                        val jam = child.child("jamServis").getValue(String::class.java)
                            ?: child.child("waktuServis").getValue(String::class.java) ?: ""

                        if (tgl == selectedDateFormatted && status != "Batal" && jam.isNotEmpty()) {
                            bookedHours.add(jam)
                        }
                    }

                    // Tandai jam yang sudah terisi dengan teks "(Penuh)"
                    val displayArray = listJam.map { jam ->
                        if (bookedHours.contains(jam)) "$jam (Sudah Di-booking)" else jam
                    }.toTypedArray()

                    AlertDialog.Builder(requireContext())
                        .setTitle("Pilih Jam Service ($selectedDateFormatted)")
                        .setItems(displayArray) { _, which ->
                            val chosenJam = listJam[which]
                            if (bookedHours.contains(chosenJam)) {
                                Toast.makeText(
                                    requireContext(),
                                    "⚠️ Jam $chosenJam sudah di-booking antrean lain! Silakan pilih jam lain.",
                                    Toast.LENGTH_LONG
                                ).show()
                            } else {
                                selectedTimeFormatted = chosenJam
                                dialogBinding.btnPilihJam.text = "$selectedTimeFormatted ▼"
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

        // 3. Simpan Antrean Manual
        dialogBinding.btnSimpan.setOnClickListener {
            val plat = dialogBinding.etPlatNomor.text.toString().trim()
            val nama = dialogBinding.etNama.text.toString().trim()
            val wa = dialogBinding.etWhatsapp.text.toString().trim()
            val unit = dialogBinding.etJenisMobil.text.toString().trim()
            val keluhan = dialogBinding.etKeluhan.text.toString().trim()

            if (plat.isEmpty()) {
                dialogBinding.etPlatNomor.error = "Plat nomor wajib diisi"
                return@setOnClickListener
            }
            if (nama.isEmpty()) {
                dialogBinding.etNama.error = "Nama wajib diisi"
                return@setOnClickListener
            }
            if (selectedTimeFormatted.isEmpty()) {
                Toast.makeText(requireContext(), "Pilih jam service terlebih dahulu", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }

            if (keluhan.length > 250) {
                dialogBinding.etKeluhan.error = "Keluhan tidak boleh lebih dari 250 karakter!"
                dialogBinding.etKeluhan.requestFocus()
                return@setOnClickListener
            }

            val dbRef = FirebaseDatabase.getInstance().getReference("reservasi")

            // Validasi Akhir: Pengecekan Duplikasi Plat & Jam Terisi di Firebase
            dbRef.get().addOnSuccessListener { snapshot ->
                val cleanInputPlat = plat.uppercase(Locale.getDefault()).replace("\\s+".toRegex(), "")
                var isJamBooked = false
                var isPlatBooked = false

                for (child in snapshot.children) {
                    val tgl = child.child("tanggalReservasi").getValue(String::class.java) ?: ""
                    val status = child.child("status").getValue(String::class.java) ?: ""
                    val jam = child.child("jamServis").getValue(String::class.java)
                        ?: child.child("waktuServis").getValue(String::class.java) ?: ""
                    val resPlat = (child.child("platNomor").getValue(String::class.java) ?: "")
                        .uppercase(Locale.getDefault()).replace("\\s+".toRegex(), "")

                    if (tgl == selectedDateFormatted && status != "Batal") {
                        if (jam.equals(selectedTimeFormatted, ignoreCase = true)) {
                            isJamBooked = true
                        }
                        if (resPlat == cleanInputPlat) {
                            isPlatBooked = true
                        }
                    }
                }

                if (isJamBooked) {
                    Toast.makeText(requireContext(), "⚠️ Jam $selectedTimeFormatted pada tanggal ini sudah di-booking!", Toast.LENGTH_LONG).show()
                    return@addOnSuccessListener
                }

                if (isPlatBooked) {
                    AlertDialog.Builder(requireContext())
                        .setTitle("⚠️ Plat Nomor Sudah Terdaftar")
                        .setMessage("Plat nomor $plat sudah memiliki jadwal antrean aktif pada tanggal $selectedDateFormatted.\n\nSilakan periksa kembali atau pilih tanggal lain.")
                        .setPositiveButton("Mengerti", null)
                        .show()
                    return@addOnSuccessListener
                }

                // Lulus Pengecekan -> Simpan Data
                val newKey = dbRef.push().key ?: System.currentTimeMillis().toString()
                val currentTime = SimpleDateFormat("dd/M/yyyy, HH.mm.ss", Locale.getDefault()).format(Date())

                val dataAntrean = HashMap<String, Any>()
                dataAntrean["namaPelanggan"] = nama
                dataAntrean["nomorWhatsapp"] = wa.ifEmpty { "-" }
                dataAntrean["platNomor"] = plat
                dataAntrean["jenisUnit"] = unit.ifEmpty { "-" }
                dataAntrean["waktuServis"] = selectedTimeFormatted
                dataAntrean["jamServis"] = selectedTimeFormatted
                dataAntrean["layanan"] = "On-Site"
                dataAntrean["status"] = "Pending"
                dataAntrean["catatan"] = keluhan.ifEmpty { "-" }
                dataAntrean["alamat"] = "-"
                dataAntrean["tanggalReservasi"] = selectedDateFormatted
                dataAntrean["waktuDibuat"] = currentTime

                dbRef.child(newKey).setValue(dataAntrean).addOnSuccessListener {
                    dialog.dismiss()
                    showSuccessDialog("Antrian berhasil di\ntambahkan !")
                }
            }.addOnFailureListener {
                Toast.makeText(requireContext(), "Gagal menyimpan data antrean", Toast.LENGTH_SHORT).show()
            }
        }

        dialog.show()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}