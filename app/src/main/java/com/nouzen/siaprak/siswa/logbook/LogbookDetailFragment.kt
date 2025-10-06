package com.nouzen.siaprak.siswa.logbook

import android.os.Bundle
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.fragment.app.Fragment
import com.google.firebase.firestore.FirebaseFirestore
import com.nouzen.siaprak.databinding.FragmentLogbookDetailBinding
import com.nouzen.siaprak.siswa.fragment.LogbookFragment

class LogbookDetailFragment : Fragment() {

    private var _binding: FragmentLogbookDetailBinding? = null
    private val binding get() = _binding!!
    private lateinit var db: FirebaseFirestore

    companion object {
        private const val ARG_LOGBOOK_ID = "logbook_id"
        private const val ARG_TANGGAL = "tanggal"
        private const val ARG_DESKRIPSI = "deskripsi"
        private const val TAG = "LogbookDetailFragment"

        fun newInstance(id: String, tanggal: String, deskripsi: String): LogbookDetailFragment {
            val fragment = LogbookDetailFragment()
            val args = Bundle()
            args.putString(ARG_LOGBOOK_ID, id)
            args.putString(ARG_TANGGAL, tanggal)
            args.putString(ARG_DESKRIPSI, deskripsi)
            fragment.arguments = args
            return fragment
        }
    }

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentLogbookDetailBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        db = FirebaseFirestore.getInstance()

        arguments?.let {
            val logbookId = it.getString(ARG_LOGBOOK_ID, "")
            val tanggal = it.getString(ARG_TANGGAL, "")
            val deskripsi = it.getString(ARG_DESKRIPSI, "")

            binding.tvTanggalDetail.text = tanggal
            binding.tvDeskripsiDetail.text = deskripsi

            // Setup delete button
            binding.btnDelete.visibility = View.VISIBLE
            binding.btnDelete.setOnClickListener {
                deleteLogbook(logbookId)
            }
        }

        binding.btnBack.setOnClickListener {
            // Kembali ke fragment sebelumnya
            parentFragmentManager.popBackStack()
        }
    }

    private fun deleteLogbook(logbookId: String) {
        if (logbookId.isEmpty()) {
            Toast.makeText(context, "ID Logbook tidak valid", Toast.LENGTH_SHORT).show()
            return
        }

        binding.btnDelete.isEnabled = false
        binding.btnBack.isEnabled = false

        db.collection("logbook").document(logbookId)
            .delete()
            .addOnSuccessListener {
                Toast.makeText(context, "Logbook berhasil dihapus", Toast.LENGTH_SHORT).show()
                // Kembali ke fragment sebelumnya
                parentFragmentManager.popBackStack()
                // Data akan diperbarui secara otomatis melalui listener di fragment utama
            }
            .addOnFailureListener { e ->
                binding.btnDelete.isEnabled = true
                binding.btnBack.isEnabled = true
                Toast.makeText(context, "Gagal menghapus: ${e.message}", Toast.LENGTH_SHORT).show()
                Log.e(TAG, "Error deleting logbook", e)
            }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}