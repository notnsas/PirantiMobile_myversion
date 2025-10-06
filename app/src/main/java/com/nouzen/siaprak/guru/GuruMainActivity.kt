package com.nouzen.siaprak.guru

import android.content.Intent
import android.os.Bundle
import android.view.Menu
import android.view.MenuItem
import androidx.appcompat.app.AppCompatActivity
import androidx.fragment.app.Fragment
import com.nouzen.siaprak.R
import com.nouzen.siaprak.databinding.ActivityGuruMainBinding
import com.nouzen.siaprak.guru.fragment.HomeGuruFragment
import com.nouzen.siaprak.guru.fragment.ReviewJurnalFragment
import com.nouzen.siaprak.guru.fragment.SiswaBimbinganFragment
import com.nouzen.siaprak.landing.LoginActivity
import com.nouzen.siprak.guru.fragment.LaporanSiswaFragment

class GuruMainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityGuruMainBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityGuruMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        // Set initial fragment
        if (savedInstanceState == null) {
            replaceFragment(HomeGuruFragment())
        }

        // Setup bottom navigation
        setupBottomNavigation()
    }

    private fun setupBottomNavigation() {
        binding.bottomNavigation.setOnItemSelectedListener { item ->
            when (item.itemId) {
                R.id.menu_home -> {
                    replaceFragment(HomeGuruFragment())
                    true
                }
                R.id.menu_students -> {
                    replaceFragment(SiswaBimbinganFragment())
                    true
                }
                R.id.menu_reports -> {
                    replaceFragment(LaporanSiswaFragment())
                    true
                }
                else -> false
            }
        }
    }

    private fun replaceFragment(fragment: Fragment) {
        supportFragmentManager.beginTransaction()
            .replace(R.id.fragmentContainer, fragment)
            .commit()
    }

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        menuInflater.inflate(R.menu.menu_guru_action, menu)
        return true
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        return when (item.itemId) {
            R.id.action_logout -> {
                logout()
                true
            }
            else -> super.onOptionsItemSelected(item)
        }
    }

    private fun logout() {
        // Clear session
        val sharedPref = getSharedPreferences("UserPrefs", MODE_PRIVATE)
        with(sharedPref.edit()) {
            clear()
            apply()
        }

        // Navigate to login
        val intent = Intent(this, LoginActivity::class.java)
        intent.flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
        startActivity(intent)
        finish()
    }
}