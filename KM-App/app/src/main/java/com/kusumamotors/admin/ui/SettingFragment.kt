package com.kusumamotors.admin.ui

import android.app.AlertDialog
import android.app.TimePickerDialog
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.fragment.app.Fragment
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.DatabaseReference
import com.google.firebase.database.FirebaseDatabase
import com.google.firebase.database.ValueEventListener
import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter
import com.kusumamotors.admin.R
import com.kusumamotors.admin.activity.LoginActivity
import com.kusumamotors.admin.databinding.DialogKonfirmasiUbahQrBinding
import com.kusumamotors.admin.databinding.DialogLogoutBinding
import com.kusumamotors.admin.databinding.DialogQrCodeBinding
import com.kusumamotors.admin.databinding.DialogUbahPasswordBinding
import com.kusumamotors.admin.databinding.FragmentSettingBinding
import com.kusumamotors.admin.utils.showSuccessDialog
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.UUID

class SettingFragment : Fragment() {

    private var _binding: FragmentSettingBinding? = null
    private val binding get() = _binding!!

    private lateinit var dbRefSettings: DatabaseReference
    private var settingsListener: ValueEventListener? = null
    private var currentQrBitmap: Bitmap? = null

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentSettingBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        dbRefSettings = FirebaseDatabase.getInstance().getReference("settings")

        setupTanggalHariIni()
        setupFontSizeOptions()
        loadSettingsFromFirebase()

        binding.btnJamBuka.setOnClickListener { showTimePicker(isJamBuka = true) }
        binding.btnJamTutup.setOnClickListener { showTimePicker(isJamBuka = false) }
        binding.btnSimpanJam.setOnClickListener { simpanSettingKeFirebase() }

        // LISTENER MENU SETTING
        binding.btnQrCodeBooking.setOnClickListener { showDialogQrCode() }
        binding.btnUbahPassword.setOnClickListener { showDialogUbahPassword() }
        binding.btnLogout.setOnClickListener { showDialogLogout() }
    }

    private fun setupTanggalHariIni() {
        val dateFormat = SimpleDateFormat("EEEE, d MMMM yyyy", Locale("id", "ID"))
        binding.tvTanggalSetting.text = dateFormat.format(Date())
    }

    // --- FITUR PENGATURAN UKURAN FONT APLIKASI ---
    private fun setupFontSizeOptions() {
        val prefs = requireActivity().getSharedPreferences("app_settings", Context.MODE_PRIVATE)
        val currentScale = prefs.getFloat("font_scale", 1.0f)

        fun updateButtonColors(selectedScale: Float) {
            binding.btnFontKecil.setBackgroundResource(R.drawable.bg_input_cyan)
            binding.btnFontNormal.setBackgroundResource(R.drawable.bg_input_cyan)
            binding.btnFontBesar.setBackgroundResource(R.drawable.bg_input_cyan)

            val activeBg = android.graphics.drawable.GradientDrawable().apply {
                shape = android.graphics.drawable.GradientDrawable.RECTANGLE
                cornerRadius = 24f // Menyesuaikan kelengkungan tombol
                setColor(android.graphics.Color.parseColor("#00C8FF"))
            }

            when (selectedScale) {
                0.85f -> binding.btnFontKecil.background = activeBg
                1.15f -> binding.btnFontBesar.background = activeBg
                else -> binding.btnFontNormal.background = activeBg
            }
        }
        updateButtonColors(currentScale)

        val clickListener = android.view.View.OnClickListener { view ->
            val selectedScale = when (view.id) {
                R.id.btnFontKecil -> 0.85f
                R.id.btnFontBesar -> 1.15f
                else -> 1.0f
            }

            if (selectedScale != currentScale) {
                prefs.edit().putFloat("font_scale", selectedScale).apply()
                requireActivity().recreate()
            }
        }

        binding.btnFontKecil.setOnClickListener(clickListener)
        binding.btnFontNormal.setOnClickListener(clickListener)
        binding.btnFontBesar.setOnClickListener(clickListener)
    }

    private fun showTimePicker(isJamBuka: Boolean) {
        val calendar = Calendar.getInstance()
        val timePickerDialog = TimePickerDialog(
            requireContext(),
            { _, selectedHour, selectedMinute ->
                val timeFormatted = String.format(Locale.getDefault(), "%02d:%02d", selectedHour, selectedMinute)
                if (isJamBuka) binding.btnJamBuka.text = timeFormatted else binding.btnJamTutup.text = timeFormatted
            },
            calendar.get(Calendar.HOUR_OF_DAY), calendar.get(Calendar.MINUTE), true
        )
        timePickerDialog.show()
    }

    private fun updateUIState(isOpen: Boolean) {
        binding.layoutJamOperasional.alpha = if (isOpen) 1.0f else 0.4f
        binding.btnJamBuka.isEnabled = isOpen
        binding.btnJamTutup.isEnabled = isOpen
        binding.btnSimpanJam.isEnabled = isOpen
    }

    private fun loadSettingsFromFirebase() {
        settingsListener?.let { dbRefSettings.removeEventListener(it) }

        settingsListener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                if (!isAdded || _binding == null) return

                val isBuka = snapshot.child("isOpen").getValue(Boolean::class.java) ?: false
                val jamBuka = snapshot.child("jamBuka").getValue(String::class.java) ?: "07:00"
                val jamTutup = snapshot.child("jamTutup").getValue(String::class.java) ?: "16:00"

                binding.switchStatusOperasional.setOnCheckedChangeListener(null)

                binding.switchStatusOperasional.isChecked = isBuka
                binding.btnJamBuka.text = jamBuka
                binding.btnJamTutup.text = jamTutup
                updateUIState(isBuka)

                binding.switchStatusOperasional.setOnCheckedChangeListener { _, isChecked ->
                    updateUIState(isChecked)
                    dbRefSettings.child("isOpen").setValue(isChecked)
                }
            }

            override fun onCancelled(error: DatabaseError) {}
        }

        dbRefSettings.addValueEventListener(settingsListener!!)
    }

    private fun simpanSettingKeFirebase() {
        val isBuka = binding.switchStatusOperasional.isChecked
        val jamBuka = binding.btnJamBuka.text.toString()
        val jamTutup = binding.btnJamTutup.text.toString()

        val settingData = HashMap<String, Any>()
        settingData["isOpen"] = isBuka
        settingData["jamBuka"] = jamBuka
        settingData["jamTutup"] = jamTutup
        settingData["jamOperasional"] = generateSlotJamPer2Jam(jamBuka, jamTutup)

        dbRefSettings.updateChildren(settingData).addOnSuccessListener {
            requireContext().showSuccessDialog("Pengaturan jam\nberhasil disimpan !")
        }
    }

    private fun generateSlotJamPer2Jam(bukaStr: String, tutupStr: String): List<String> {
        val listSlot = mutableListOf<String>()
        try {
            val sdf = SimpleDateFormat("HH:mm", Locale.getDefault())
            val dateBuka = sdf.parse(bukaStr) ?: return listSlot
            val dateTutup = sdf.parse(tutupStr) ?: return listSlot

            val calBuka = Calendar.getInstance().apply { time = dateBuka }
            val calTutup = Calendar.getInstance().apply { time = dateTutup }

            while (!calBuka.after(calTutup)) {
                val formattedSlot = String.format(
                    Locale.getDefault(),
                    "%02d:%02d WIB",
                    calBuka.get(Calendar.HOUR_OF_DAY),
                    calBuka.get(Calendar.MINUTE)
                )
                listSlot.add(formattedSlot)
                calBuka.add(Calendar.HOUR_OF_DAY, 2)
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
        return listSlot
    }

    // --- FUNGSI GENERATE BITMAP QR CODE DENGAN ZXING ---
    private fun generateQRCodeBitmap(text: String): Bitmap {
        val writer = QRCodeWriter()
        val bitMatrix = writer.encode(text, BarcodeFormat.QR_CODE, 500, 500)
        val width = bitMatrix.width
        val height = bitMatrix.height
        val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.RGB_565)
        for (x in 0 until width) {
            for (y in 0 until height) {
                bmp.setPixel(x, y, if (bitMatrix.get(x, y)) Color.BLACK else Color.WHITE)
            }
        }
        return bmp
    }

    // --- FUNGSI SIMPAN GAMBAR QR KE GALERI HP ---
    private fun simpanBitmapKeGaleri(bitmap: Bitmap) {
        val filename = "QR_KusumaMotors_${System.currentTimeMillis()}.jpg"

        try {
            val resolver = requireContext().contentResolver
            val contentValues = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, filename)
                put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    put(MediaStore.Images.Media.RELATIVE_PATH, "DCIM/KusumaMotors")
                    put(MediaStore.Images.Media.IS_PENDING, 1)
                }
            }

            val savedImageUri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, contentValues)

            if (savedImageUri != null) {
                resolver.openOutputStream(savedImageUri)?.use { outputStream ->
                    bitmap.compress(Bitmap.CompressFormat.JPEG, 100, outputStream)
                }

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    contentValues.clear()
                    contentValues.put(MediaStore.Images.Media.IS_PENDING, 0)
                    resolver.update(savedImageUri, contentValues, null, null)
                }

                Toast.makeText(requireContext(), "✅ QR Code berhasil disimpan ke Galeri!", Toast.LENGTH_SHORT).show()
            } else {
                Toast.makeText(requireContext(), "Gagal membuat file di Galeri", Toast.LENGTH_SHORT).show()
            }
        } catch (e: Exception) {
            e.printStackTrace()
            Toast.makeText(requireContext(), "Gagal menyimpan gambar: ${e.message}", Toast.LENGTH_SHORT).show()
        }
    }

    // --- DIALOG QR CODE BOOKING ---
    private fun showDialogQrCode() {
        val bindingDialog = DialogQrCodeBinding.inflate(layoutInflater)
        val dialog = AlertDialog.Builder(requireContext())
            .setView(bindingDialog.root)
            .create()

        dialog.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))

        dbRefSettings.child("qrCode").get().addOnSuccessListener { snapshot ->
            val link = snapshot.child("link").getValue(String::class.java) ?: "https://kusuma-motors.web.app"
            val updatedAt = snapshot.child("updatedAt").getValue(String::class.java) ?: "12 Jan 2026, 07:45"

            bindingDialog.tvLinkBooking.text = link
            bindingDialog.tvTerakhirDiperbarui.text = "Terakhir di perbarui $updatedAt"

            currentQrBitmap = generateQRCodeBitmap(link)
            bindingDialog.imgQrCode.setImageBitmap(currentQrBitmap)

            val salinLinkAction = {
                val clipboard = requireContext().getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                val clip = ClipData.newPlainText("Link Booking", link)
                clipboard.setPrimaryClip(clip)
                Toast.makeText(requireContext(), "📋 Link booking berhasil disalin!", Toast.LENGTH_SHORT).show()
            }

            bindingDialog.btnCopyLink.setOnClickListener { salinLinkAction() }
            bindingDialog.tvLinkBooking.setOnClickListener { salinLinkAction() }
        }

        bindingDialog.btnCloseQr.setOnClickListener { dialog.dismiss() }
        bindingDialog.btnUbahQr.setOnClickListener {
            dialog.dismiss()
            showDialogKonfirmasiUbahQr()
        }

        bindingDialog.btnUnduhQr.setOnClickListener {
            currentQrBitmap?.let { bitmap ->
                simpanBitmapKeGaleri(bitmap)
            } ?: run {
                Toast.makeText(requireContext(), "Gambar QR belum siap", Toast.LENGTH_SHORT).show()
            }
        }

        dialog.show()
    }

    // --- DIALOG KONFIRMASI UBAH QR ---
    private fun showDialogKonfirmasiUbahQr() {
        val bindingDialog = DialogKonfirmasiUbahQrBinding.inflate(layoutInflater)
        val dialog = AlertDialog.Builder(requireContext())
            .setView(bindingDialog.root)
            .create()

        dialog.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))

        bindingDialog.btnCloseKonfirmasiQr.setOnClickListener { dialog.dismiss() }
        bindingDialog.btnBatalUbahQr.setOnClickListener { dialog.dismiss() }

        bindingDialog.btnKonfirmasiUbahQr.setOnClickListener {
            val passwordInput = bindingDialog.etPasswordAdminQr.text.toString().trim()
            bindingDialog.tvErrorQrPass.visibility = View.GONE

            if (passwordInput.isEmpty()) {
                bindingDialog.tvErrorQrPass.text = "Password wajib diisi!"
                bindingDialog.tvErrorQrPass.visibility = View.VISIBLE
                bindingDialog.etPasswordAdminQr.requestFocus()
                return@setOnClickListener
            }

            // Verifikasi Password menggunakan FirebaseAuth
            val currentUser = FirebaseAuth.getInstance().currentUser
            val emailAdmin = currentUser?.email

            if (currentUser == null || emailAdmin.isNullOrEmpty()) {
                bindingDialog.tvErrorQrPass.text = "Sesi admin kedaluwarsa. Silakan re-login!"
                bindingDialog.tvErrorQrPass.visibility = View.VISIBLE
                return@setOnClickListener
            }

            FirebaseAuth.getInstance().signInWithEmailAndPassword(emailAdmin, passwordInput)
                .addOnSuccessListener {
                    // Password Benar -> Generate Token QR Baru
                    val randomToken = UUID.randomUUID().toString().take(7)
                    val newLink = "https://kusuma-motors.web.app/?token=$randomToken"
                    val newTime = SimpleDateFormat("dd MMM yyyy, HH:mm", Locale("id", "ID")).format(Date())

                    val qrData = HashMap<String, Any>()
                    qrData["link"] = newLink
                    qrData["updatedAt"] = newTime

                    dbRefSettings.child("qrCode").setValue(qrData).addOnSuccessListener {
                        dialog.dismiss()
                        requireContext().showSuccessDialog("QR Code Berhasil\nDiperbarui !")
                    }
                }
                .addOnFailureListener {
                    bindingDialog.tvErrorQrPass.text = "Password admin salah!"
                    bindingDialog.tvErrorQrPass.visibility = View.VISIBLE
                    bindingDialog.etPasswordAdminQr.text?.clear()
                    bindingDialog.etPasswordAdminQr.requestFocus()
                }
        }

        dialog.show()
    }

    // --- DIALOG UBAH PASSWORD ---
    private fun showDialogUbahPassword() {
        val bindingDialog = DialogUbahPasswordBinding.inflate(layoutInflater)
        val dialog = AlertDialog.Builder(requireContext())
            .setView(bindingDialog.root)
            .create()

        dialog.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))

        bindingDialog.btnCloseUbahPass.setOnClickListener { dialog.dismiss() }
        bindingDialog.btnBatalUbahPass.setOnClickListener { dialog.dismiss() }

        bindingDialog.btnSimpanPassBaru.setOnClickListener {
            val passBaru = bindingDialog.etPassBaru.text.toString().trim()
            val konfirmasiPass = bindingDialog.etKonfirmasiPassBaru.text.toString().trim()

            bindingDialog.tvErrorUbahPass.visibility = View.GONE

            if (passBaru.length < 8) {
                bindingDialog.tvErrorUbahPass.text = "Password baru minimal 8 karakter!"
                bindingDialog.tvErrorUbahPass.visibility = View.VISIBLE
                bindingDialog.etPassBaru.requestFocus()
                return@setOnClickListener
            }

            if (passBaru != konfirmasiPass) {
                bindingDialog.tvErrorUbahPass.text = "Konfirmasi password tidak cocok!"
                bindingDialog.tvErrorUbahPass.visibility = View.VISIBLE
                bindingDialog.etKonfirmasiPassBaru.requestFocus()
                return@setOnClickListener
            }

            // Ubah Password Resmi di Server Firebase Authentication
            val user = FirebaseAuth.getInstance().currentUser
            if (user != null) {
                user.updatePassword(passBaru)
                    .addOnSuccessListener {
                        dialog.dismiss()
                        requireContext().showSuccessDialog("Password Berhasil\nDiperbarui !")
                    }
                    .addOnFailureListener { e ->
                        bindingDialog.tvErrorUbahPass.text = "Gagal memperbarui: ${e.message}"
                        bindingDialog.tvErrorUbahPass.visibility = View.VISIBLE
                    }
            } else {
                bindingDialog.tvErrorUbahPass.text = "Sesi admin tidak ditemukan. Silakan re-login!"
                bindingDialog.tvErrorUbahPass.visibility = View.VISIBLE
            }
        }
        dialog.show()
    }

    // --- DIALOG LOGOUT ---
    private fun showDialogLogout() {
        val bindingDialog = DialogLogoutBinding.inflate(layoutInflater)
        val dialog = AlertDialog.Builder(requireContext())
            .setView(bindingDialog.root)
            .create()

        dialog.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))

        bindingDialog.btnBatalLogout.setOnClickListener { dialog.dismiss() }

        bindingDialog.btnKonfirmasiLogout.setOnClickListener {
            dialog.dismiss()

            // 1. Hapus Sesi Login Admin dari Firebase
            FirebaseAuth.getInstance().signOut()

            // 2. Pindah ke LoginActivity & Bersihkan Halaman Sebelumnya (Backstack)
            val intent = Intent(requireContext(), LoginActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
            }
            startActivity(intent)

            // 3. Tutup Activity Utama (MainActivity)
            requireActivity().finish()
        }

        dialog.show()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        settingsListener?.let { dbRefSettings.removeEventListener(it) }
        _binding = null
    }
}