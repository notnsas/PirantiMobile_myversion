package com.nouzen.siaprak.siswa.fragment

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.recyclerview.widget.LinearLayoutManager
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.nouzen.siaprak.databinding.FragmentLaporanBinding
import com.nouzen.siaprak.siswa.laporan.LaporanAdapter
import com.nouzen.siaprak.siswa.laporan.LaporanDetailActivity
import com.nouzen.siaprak.siswa.laporan.LaporanPKL
import com.nouzen.siaprak.siswa.laporan.UploadLaporanActivity

class LaporanFragment : Fragment() {

    private var _binding: FragmentLaporanBinding? = null
    private val binding get() = _binding!!

    private lateinit var laporanAdapter: LaporanAdapter
    private val db = FirebaseFirestore.getInstance()
    private val laporanList = mutableListOf<LaporanPKL>()

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentLaporanBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        // Setup RecyclerView
        laporanAdapter = LaporanAdapter(laporanList) { laporan ->
            // Handle item click (view laporan detail)
            viewLaporanDetail(laporan)
        }

        binding.recyclerView.apply {
            layoutManager = LinearLayoutManager(requireContext())
            adapter = laporanAdapter
        }

        // Add new laporan button
        binding.fabAddLaporan.setOnClickListener {
            val intent = Intent(requireContext(), UploadLaporanActivity::class.java)
            startActivity(intent)
        }

        // Load data
        loadLaporanData()
    }

    override fun onResume() {
        super.onResume()
        // Refresh data when returning to fragment
        loadLaporanData()
    }

    private fun loadLaporanData() {
        // Check if fragment is still attached and binding is not null
        if (!isAdded || _binding == null) {
            return
        }

        // Get user ID from SharedPreferences to be consistent with UploadLaporanActivity
        val sharedPref = requireActivity().getSharedPreferences("UserPrefs",
            Context.MODE_PRIVATE)
        val userId = sharedPref.getString("userId", "")

        if (userId.isNullOrEmpty()) {
            // Check binding before using it
            if (_binding != null) {
                Toast.makeText(requireContext(), "Silahkan login terlebih dahulu",
                    Toast.LENGTH_SHORT).show()
            }
            return
        }

        // Check binding before using it
        _binding?.let { safeBinding ->
            safeBinding.progressBar.visibility = View.VISIBLE
            safeBinding.tvEmptyList.visibility = View.GONE
        }

        db.collection("laporan")
            .whereEqualTo("studentId", userId)
            .orderBy("uploadDate", Query.Direction.DESCENDING)
            .get()
            .addOnSuccessListener { documents ->
                // Check if fragment is still attached and binding is not null before proceeding
                if (!isAdded || _binding == null) {
                    return@addOnSuccessListener
                }

                _binding?.let { safeBinding ->
                    safeBinding.progressBar.visibility = View.GONE

                    laporanList.clear()
                    for (document in documents) {
                        val laporan = document.toObject(LaporanPKL::class.java).apply {
                            // Tetapkan ID dokumen ke objek laporan
                            id = document.id
                        }
                        laporanList.add(laporan)
                    }

                    laporanAdapter.notifyDataSetChanged()

                    if (laporanList.isEmpty()) {
                        safeBinding.tvEmptyList.visibility = View.VISIBLE
                    } else {
                        safeBinding.tvEmptyList.visibility = View.GONE
                    }
                }
            }
            .addOnFailureListener { e ->
                // Check if fragment is still attached and binding is not null before proceeding
                if (!isAdded || _binding == null) {
                    return@addOnFailureListener
                }

                _binding?.let { safeBinding ->
                    safeBinding.progressBar.visibility = View.GONE
                }

                if (e.message?.contains("FAILED_PRECONDITION") == true ||
                    e.message?.contains("requires an index") == true) {
                    // Pesan yang lebih informatif untuk pengguna
                    if (isAdded) {
                        Toast.makeText(requireContext(),
                            "Sedang mempersiapkan data untuk pertama kali. Mohon tunggu beberapa menit dan coba lagi.",
                            Toast.LENGTH_LONG).show()
                    }

                    // Log untuk developer
                    Log.e("LaporanFragment", "Index error: ${e.message}")
                } else {
                    if (isAdded) {
                        Toast.makeText(requireContext(), "Error loading data: ${e.message}",
                            Toast.LENGTH_SHORT).show()
                    }
                }
            }
    }

    private fun viewLaporanDetail(laporan: LaporanPKL) {
        // Check if fragment is still attached before navigating
        if (!isAdded) {
            return
        }

        // Navigate to laporan detail screen
        val intent = Intent(requireContext(), LaporanDetailActivity::class.java)
        intent.putExtra("LAPORAN_ID", laporan.id)
        startActivity(intent)
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}