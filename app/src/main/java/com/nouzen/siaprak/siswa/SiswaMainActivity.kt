package com.nouzen.siaprak.siswa

import android.content.Intent
import android.os.Bundle
import android.view.Menu
import android.view.MenuItem
import androidx.appcompat.app.AppCompatActivity
import androidx.fragment.app.Fragment
import com.nouzen.siaprak.R
import com.nouzen.siaprak.databinding.ActivitySiswaMainBinding
import com.nouzen.siaprak.siswa.fragment.AbsensiFragment
import com.nouzen.siaprak.siswa.fragment.BerandaFragment
import com.nouzen.siaprak.siswa.fragment.LaporanFragment
import com.nouzen.siaprak.siswa.fragment.LogbookFragment
import com.nouzen.siaprak.siswa.fragment.ProfileFragment
import com.nouzen.siaprak.landing.LoginActivity

class SiswaMainActivity : AppCompatActivity() {

    private lateinit var binding: ActivitySiswaMainBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivitySiswaMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        // Set initial fragment
        if (savedInstanceState == null) {
            replaceFragment(BerandaFragment())
        }

        // Setup bottom navigation
        setupBottomNavigation()
    }

    private fun setupBottomNavigation() {
        binding.bottomNavigationSiswa.setOnItemSelectedListener { item ->
            when (item.itemId) {
                R.id.nav_beranda -> {
                    replaceFragment(BerandaFragment())
                    true
                }

                R.id.nav_logbook -> {
                    replaceFragment(LogbookFragment())
                    true
                }

                R.id.nav_absensi -> {
                    replaceFragment(AbsensiFragment())
                    true
                }

                R.id.nav_laporan -> {
                    replaceFragment(LaporanFragment())
                    true
                }

                R.id.nav_profil -> {
                    replaceFragment(ProfileFragment())
                    true
                }

                else -> false
            }
        }
    }

    private fun replaceFragment(fragment: Fragment) {
        supportFragmentManager.beginTransaction()
            .replace(R.id.fragment_container, fragment)
            .commit()
    }
}

