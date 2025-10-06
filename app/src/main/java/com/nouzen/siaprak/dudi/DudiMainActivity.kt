package com.nouzen.siaprak.dudi

import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import androidx.fragment.app.Fragment
import com.google.android.material.bottomnavigation.BottomNavigationView
import com.nouzen.siaprak.R
import com.nouzen.siaprak.dudi.fragment.GenerateAbsenFragment
import com.nouzen.siaprak.dudi.fragment.HomeDudiFragment
import com.nouzen.siaprak.dudi.fragment.InputNilaiFragment

class DudiMainActivity : AppCompatActivity() {

    private lateinit var bottomNavigationView: BottomNavigationView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_dudi_main)

        bottomNavigationView = findViewById(R.id.bottom_navigation_dudi)

        // Fragment default saat pertama kali masuk
        loadFragment(HomeDudiFragment())

        // Navigasi Bottom Nav
        bottomNavigationView.setOnItemSelectedListener { item ->
            when (item.itemId) {
                R.id.nav_home -> loadFragment(HomeDudiFragment())
                R.id.nav_qr_generator -> loadFragment(GenerateAbsenFragment())
                R.id.nav_input_nilai -> loadFragment(InputNilaiFragment())
                else -> false
            }
        }
    }

    private fun loadFragment(fragment: Fragment): Boolean {
        supportFragmentManager.beginTransaction()
            .replace(R.id.fragment_container, fragment)
            .commit()
        return true
    }
}
