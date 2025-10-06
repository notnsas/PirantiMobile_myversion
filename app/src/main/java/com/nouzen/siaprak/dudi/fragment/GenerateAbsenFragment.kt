package com.nouzen.siaprak.dudi.fragment

import android.Manifest
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.location.Location
import android.location.LocationManager
import android.os.Bundle
import android.os.Looper
import android.provider.Settings
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import android.app.AlertDialog
import com.google.android.gms.location.*
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import com.google.zxing.BarcodeFormat
import com.google.zxing.MultiFormatWriter
import com.google.zxing.common.BitMatrix
import com.journeyapps.barcodescanner.BarcodeEncoder
import com.nouzen.siaprak.R

class GenerateAbsenFragment : Fragment() {

    private val db = FirebaseFirestore.getInstance()
    private lateinit var imgQrCode: ImageView
    private lateinit var tvDudiName: TextView
    private lateinit var tvDudiLocation: TextView
    private lateinit var tvGpsStatus: TextView
    private lateinit var btnGenerateQr: Button

    // Location related fields
    private lateinit var fusedLocationClient: FusedLocationProviderClient
    private lateinit var locationRequest: LocationRequest
    private lateinit var locationCallback: LocationCallback
    private lateinit var locationManager: LocationManager
    private var currentLocation: Location? = null
    private var isGpsEnabled = false

    // GPS status receiver
    private var gpsReceiver: BroadcastReceiver? = null
    private var isReceiverRegistered = false

    // Firebase listeners untuk cleanup
    private val firebaseListeners = mutableListOf<ListenerRegistration>()

    companion object {
        private const val TAG = "GenerateAbsenFragment"
        private const val LOCATION_PERMISSION_REQUEST_CODE = 1001
        private const val GPS_REQUEST_CODE = 1002
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        return inflater.inflate(R.layout.fragment_generate_absen, container, false)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        // Initialize views
        imgQrCode = view.findViewById(R.id.img_qr_code)
        tvDudiName = view.findViewById(R.id.tv_dudi_name)
        tvDudiLocation = view.findViewById(R.id.tv_dudi_location)
        tvGpsStatus = view.findViewById(R.id.tv_gps_status)
        btnGenerateQr = view.findViewById(R.id.btn_generate_qr)

        // Initially disable generate button
        btnGenerateQr.isEnabled = false

        // Initialize location services
        setupLocationServices()

        // Initialize GPS status receiver
        setupGpsStatusReceiver()

        // Get current DUDI information
        loadDudiInformation()

        // Set up generate QR button
        btnGenerateQr.setOnClickListener {
            if (isGpsEnabled && currentLocation != null) {
                generateQRCode()
            } else {
                showGpsRequiredDialog()
            }
        }

        // Check location permissions
        checkLocationPermission()
    }

    private fun setupLocationServices() {
        if (!isAdded) return

        locationManager = requireContext().getSystemService(Context.LOCATION_SERVICE) as LocationManager
        fusedLocationClient = LocationServices.getFusedLocationProviderClient(requireActivity())
        createLocationRequest()
        createLocationCallback()
    }

    private fun setupGpsStatusReceiver() {
        gpsReceiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                if (LocationManager.PROVIDERS_CHANGED_ACTION == intent.action) {
                    // Check GPS status when provider state changes
                    checkGpsEnabled()
                }
            }
        }
    }

    private fun createLocationRequest() {
        locationRequest = LocationRequest.create().apply {
            interval = 10000 // 10 seconds
            fastestInterval = 5000 // 5 seconds
            priority = LocationRequest.PRIORITY_HIGH_ACCURACY
        }
    }

    private fun createLocationCallback() {
        locationCallback = object : LocationCallback() {
            override fun onLocationResult(locationResult: LocationResult) {
                // Cek apakah fragment masih aktif
                if (!isAdded || activity == null) {
                    return
                }

                for (location in locationResult.locations) {
                    currentLocation = location
                    updateLocationText()
                    btnGenerateQr.isEnabled = isGpsEnabled
                    updateGpsStatusText(true)
                    break
                }
            }
        }
    }

    private fun checkLocationPermission() {
        if (!isAdded) return

        if (ContextCompat.checkSelfPermission(
                requireContext(),
                Manifest.permission.ACCESS_FINE_LOCATION
            ) == PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(
                requireContext(),
                Manifest.permission.ACCESS_COARSE_LOCATION
            ) == PackageManager.PERMISSION_GRANTED
        ) {
            checkGpsEnabled()
        } else {
            requestLocationPermissions()
        }
    }

    private fun requestLocationPermissions() {
        if (!isAdded) return

        requestPermissions(
            arrayOf(
                Manifest.permission.ACCESS_FINE_LOCATION,
                Manifest.permission.ACCESS_COARSE_LOCATION
            ),
            LOCATION_PERMISSION_REQUEST_CODE
        )
    }

    private fun checkGpsEnabled() {
        if (!isAdded) return

        val previousState = isGpsEnabled
        isGpsEnabled = locationManager.isProviderEnabled(LocationManager.GPS_PROVIDER)

        Log.d(TAG, "GPS status changed: $previousState -> $isGpsEnabled")

        if (isGpsEnabled) {
            updateGpsStatusText(true)
            startLocationUpdates()
        } else {
            updateGpsStatusText(false)
            if (!previousState && previousState != isGpsEnabled) {
                showGpsRequiredDialog()
            } else {
                showToastSafely("GPS dinonaktifkan. QR Code tidak dapat dibuat.")
            }
        }
    }

    private fun updateGpsStatusText(isEnabled: Boolean) {
        if (!isAdded) return

        if (isEnabled) {
            tvGpsStatus.text = "Status GPS: Aktif"
            tvGpsStatus.setTextColor(ContextCompat.getColor(requireContext(), android.R.color.holo_green_dark))
            if (currentLocation != null) {
                btnGenerateQr.isEnabled = true
            }
        } else {
            tvGpsStatus.text = "Status GPS: Tidak Aktif"
            tvGpsStatus.setTextColor(ContextCompat.getColor(requireContext(), android.R.color.holo_red_dark))
            btnGenerateQr.isEnabled = false
        }
    }

    private fun showGpsRequiredDialog() {
        if (!isAdded || activity == null) return

        AlertDialog.Builder(requireContext())
            .setTitle("GPS Diperlukan")
            .setMessage("QR code hanya dapat dibuat ketika GPS aktif. Aktifkan GPS sekarang?")
            .setPositiveButton("Aktifkan") { _, _ ->
                val intent = Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)
                startActivityForResult(intent, GPS_REQUEST_CODE)
            }
            .setNegativeButton("Batal") { dialog, _ ->
                dialog.dismiss()
                showToastSafely("Generate QR code membutuhkan GPS aktif")
            }
            .setCancelable(false)
            .show()
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)

        if (requestCode == GPS_REQUEST_CODE) {
            checkGpsEnabled()
        }
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)

        if (requestCode == LOCATION_PERMISSION_REQUEST_CODE) {
            if (grantResults.isNotEmpty() &&
                (grantResults[0] == PackageManager.PERMISSION_GRANTED ||
                        (grantResults.size > 1 && grantResults[1] == PackageManager.PERMISSION_GRANTED))
            ) {
                checkGpsEnabled()
            } else {
                showToastSafely("Izin lokasi diperlukan untuk membuat QR code dengan lokasi")

                if (isAdded) {
                    tvDudiLocation.text = "Lokasi tidak tersedia (izin ditolak)"
                    btnGenerateQr.isEnabled = false
                    updateGpsStatusText(false)
                }
            }
        }
    }

    private fun startLocationUpdates() {
        if (!isAdded || ContextCompat.checkSelfPermission(
                requireContext(),
                Manifest.permission.ACCESS_FINE_LOCATION
            ) != PackageManager.PERMISSION_GRANTED &&
            ContextCompat.checkSelfPermission(
                requireContext(),
                Manifest.permission.ACCESS_COARSE_LOCATION
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }

        try {
            fusedLocationClient.requestLocationUpdates(
                locationRequest,
                locationCallback,
                Looper.getMainLooper()
            )

            fusedLocationClient.lastLocation
                .addOnSuccessListener { location ->
                    if (!isAdded) return@addOnSuccessListener

                    if (location != null) {
                        currentLocation = location
                        updateLocationText()
                        btnGenerateQr.isEnabled = isGpsEnabled
                    } else {
                        tvDudiLocation.text = "Menunggu sinyal GPS..."
                        btnGenerateQr.isEnabled = false
                    }
                }
                .addOnFailureListener { e ->
                    if (!isAdded) return@addOnFailureListener

                    Log.e(TAG, "Failed to get last location", e)
                    tvDudiLocation.text = "Mencari lokasi GPS..."
                    btnGenerateQr.isEnabled = false
                }
        } catch (e: Exception) {
            Log.e(TAG, "Error starting location updates", e)
            if (isAdded) {
                tvDudiLocation.text = "Error mendapatkan lokasi: ${e.message}"
                btnGenerateQr.isEnabled = false
            }
        }
    }

    private fun updateLocationText() {
        if (!isAdded) return

        activity?.runOnUiThread {
            if (!isAdded) return@runOnUiThread

            currentLocation?.let { location ->
                val locationText = "${location.latitude}, ${location.longitude}"
                tvDudiLocation.text = locationText
            }
        }
    }

    private fun loadDudiInformation() {
        if (!isAdded) return

        val sharedPref = requireActivity().getSharedPreferences("UserPrefs", Context.MODE_PRIVATE)
        val isLoggedIn = sharedPref.getBoolean("isLoggedIn", false)
        val dudiId = sharedPref.getString("userId", "")

        if (!isLoggedIn || dudiId.isNullOrEmpty()) {
            showToastSafely("Anda belum login")
            return
        }

        Log.d(TAG, "Loading DUDI information for ID: $dudiId")

        db.collection("dudi")
            .document(dudiId)
            .get()
            .addOnSuccessListener { document ->
                if (!isAdded) return@addOnSuccessListener

                if (document != null && document.exists()) {
                    val company = document.getString("company") ?: "Unknown"
                    tvDudiName.text = company
                    Log.d(TAG, "DUDI data loaded: $company")
                } else {
                    showToastSafely("Data DUDI tidak ditemukan")
                    Log.e(TAG, "DUDI document doesn't exist for ID: $dudiId")
                }
            }
            .addOnFailureListener { e ->
                if (!isAdded) return@addOnFailureListener

                showToastSafely("Error: ${e.message}")
                Log.e(TAG, "Error loading DUDI data", e)
            }
    }

    private fun generateQRCode() {
        if (!isAdded) return

        if (!isGpsEnabled || currentLocation == null) {
            showToastSafely("GPS harus aktif dan lokasi harus tersedia untuk membuat QR code")
            showGpsRequiredDialog()
            return
        }

        val sharedPref = requireActivity().getSharedPreferences("UserPrefs", Context.MODE_PRIVATE)
        val isLoggedIn = sharedPref.getBoolean("isLoggedIn", false)
        val dudiId = sharedPref.getString("userId", "")

        if (!isLoggedIn || dudiId.isNullOrEmpty()) {
            showToastSafely("Anda belum login")
            return
        }

        db.collection("dudi")
            .document(dudiId)
            .get()
            .addOnSuccessListener { document ->
                if (!isAdded) return@addOnSuccessListener

                if (document != null && document.exists()) {
                    val company = document.getString("company") ?: "Unknown"
                    val locationStr = "${currentLocation?.latitude}, ${currentLocation?.longitude}"
                    val qrContent = "$dudiId|$company|$locationStr"

                    Log.d(TAG, "Generating QR code with content: $qrContent")

                    try {
                        val multiFormatWriter = MultiFormatWriter()
                        val bitMatrix: BitMatrix = multiFormatWriter.encode(
                            qrContent,
                            BarcodeFormat.QR_CODE,
                            500,
                            500
                        )
                        val barcodeEncoder = BarcodeEncoder()
                        val bitmap: Bitmap = barcodeEncoder.createBitmap(bitMatrix)

                        imgQrCode.setImageBitmap(bitmap)
                        imgQrCode.visibility = View.VISIBLE

                        showToastSafely("QR Code berhasil dibuat")
                    } catch (e: Exception) {
                        showToastSafely("Gagal membuat QR code: ${e.message}")
                        Log.e(TAG, "Error generating QR code", e)
                    }
                } else {
                    showToastSafely("Data DUDI tidak ditemukan")
                }
            }
            .addOnFailureListener { e ->
                if (!isAdded) return@addOnFailureListener

                showToastSafely("Error: ${e.message}")
                Log.e(TAG, "Error retrieving DUDI data for QR generation", e)
            }
    }

    private fun showToastSafely(message: String) {
        if (isAdded && context != null) {
            Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
        }
    }

    override fun onResume() {
        super.onResume()
        checkGpsEnabled()

        // Register GPS receiver dengan safety check
        if (!isReceiverRegistered && gpsReceiver != null && isAdded) {
            try {
                val filter = IntentFilter(LocationManager.PROVIDERS_CHANGED_ACTION)
                requireContext().registerReceiver(gpsReceiver, filter)
                isReceiverRegistered = true
            } catch (e: Exception) {
                Log.e(TAG, "Error registering GPS receiver", e)
            }
        }
    }

    override fun onPause() {
        super.onPause()

        // Stop location updates
        try {
            fusedLocationClient.removeLocationUpdates(locationCallback)
        } catch (e: Exception) {
            Log.e(TAG, "Error removing location updates", e)
        }

        // Unregister GPS receiver
        unregisterGpsReceiver()
    }

    override fun onDestroy() {
        super.onDestroy()

        // Clean up semua resources
        cleanup()
    }

    override fun onDetach() {
        super.onDetach()

        // Final cleanup sebelum detach
        cleanup()
    }

    private fun unregisterGpsReceiver() {
        if (isReceiverRegistered && gpsReceiver != null) {
            try {
                if (context != null) {
                    requireContext().unregisterReceiver(gpsReceiver)
                }
                isReceiverRegistered = false
            } catch (e: Exception) {
                Log.e(TAG, "Error unregistering GPS receiver", e)
            }
        }
    }

    private fun cleanup() {
        // Stop location updates
        try {
            if (::fusedLocationClient.isInitialized) {
                fusedLocationClient.removeLocationUpdates(locationCallback)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error stopping location updates during cleanup", e)
        }

        // Unregister GPS receiver
        unregisterGpsReceiver()

        // Cancel Firebase listeners jika ada
        firebaseListeners.forEach { listener ->
            try {
                listener.remove()
            } catch (e: Exception) {
                Log.e(TAG, "Error removing Firebase listener", e)
            }
        }
        firebaseListeners.clear()

        // Clear references
        gpsReceiver = null
        currentLocation = null
    }
}