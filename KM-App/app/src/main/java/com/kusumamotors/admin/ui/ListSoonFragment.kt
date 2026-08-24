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
import com.kusumamotors.admin.adapter.ListSoonAdapter
import com.kusumamotors.admin.databinding.DialogDetailAntreanBinding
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
    private var selectedStatusFilter: String = "Semua"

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

    private fun setupRecyclerViewSoon() {
        adapterSoon = ListSoonAdapter(
            context = requireContext(),
            onItemClick = { antrean -> showDialogDetailListSoon(antrean) },
            onStatusChanged = { antrean, statusBaru -> updateStatusFirebase(antrean, statusBaru) }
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

        // 2. Dropdown Filter Bulan (Persis Seperti Riwayat)
        binding.btnFilterBulanSoon.setOnClickListener { view ->
            val popup = PopupMenu(requireContext(), view)
            popup.menu.add("Semua Bulan")

            val bulanMap = LinkedHashMap<String, String>() // Key: Label (Jan 2026), Value: YYYY-MM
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

        // 3. Chip Filter Status (Semua, ACC, Soon, Ditunda)
        binding.chipGroupStatus.setOnCheckedChangeListener { _, checkedId ->
            selectedStatusFilter = when (checkedId) {
                binding.chipACC.id -> "ACC"
                binding.chipSoon.id -> "Soon"
                binding.chipDitunda.id -> "Ditunda"
                else -> "Semua"
            }
            applyCombinedFilters()
        }
    }

    private fun fetchListSoonFromFirebase() {
        val sdfHariIni = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
        val strHariIni = sdfHariIni.format(Date())

        dbRefReservasi.addValueEventListener(object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                if (!isAdded) return

                masterListSoon.clear()
                for (child in snapshot.children) {
                    val item = child.getValue(Antrean::class.java)
                    if (item != null) {
                        item.id = child.key ?: ""
                        // Kriteria List Soon: Tanggal Reservasi > Hari Ini (H+1 dan seterusnya)
                        if (item.tanggalReservasi > strHariIni) {
                            masterListSoon.add(item)
                        }
                    }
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

    // GABUNGAN 3 FILTER: SEARCH + BULAN + CHIP STATUS
    private fun applyCombinedFilters() {
        var filteredList = masterListSoon.toList()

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

        // 3. Filter Chip Status
        if (selectedStatusFilter != "Semua") {
            filteredList = filteredList.filter { item ->
                val statusNormalized = when (item.status) {
                    "ACC", "Diproses", "Selesai" -> "ACC"
                    "Ditunda", "Batal" -> "Ditunda"
                    else -> "Soon"
                }
                statusNormalized == selectedStatusFilter
            }
        }

        // Urutkan Tanggal -> Jam Servis
        val sortedList = filteredList.sortedWith(
            compareBy<Antrean> { it.tanggalReservasi }.thenBy { it.displayJam }
        )
        adapterSoon.submitList(sortedList)
    }

    private fun updateStatusFirebase(antrean: Antrean, statusBaru: String) {
        if (antrean.id.isNotEmpty()) {
            dbRefReservasi.child(antrean.id).child("status").setValue(statusBaru)
                .addOnSuccessListener {
                    if (isAdded && context != null) {
                        Toast.makeText(requireContext(), "Status diperbarui ke $statusBaru", Toast.LENGTH_SHORT).show()
                    }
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
            tvDetailLayanan.text = item.layanan

            // 1. SEMBUNYIKAN SEPENUHNYA CATATAN ADMIN DI LIST SOON
            etDetailCatatanAdmin.visibility = View.GONE
            btnSimpanCatatanAdmin.visibility = View.GONE

            // 2. SEMBUNYIKAN ROW REMINDER (BELUM ADA KARENA BELUM SERVIS)
            if (item.tanggalReminder.isNotEmpty()) {
                rowReminder.visibility = View.VISIBLE
                tvDetailTglReminder.text = item.tanggalReminder
            } else {
                rowReminder.visibility = View.GONE
            }

            // 3. FITUR HOME SERVICE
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
                    // Label nama di Google Maps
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

            // 4. SMART WHATSAPP BUTTON (TEMPLATE KONFIRMASI RESERVASI)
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

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}