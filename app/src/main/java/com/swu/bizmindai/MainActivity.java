package com.swu.bizmindai;

import android.content.Intent;
import android.os.Bundle;

import androidx.appcompat.app.AppCompatActivity;
import androidx.fragment.app.Fragment;

import com.google.android.material.bottomnavigation.BottomNavigationView;
import com.swu.bizmindai.data.BizUtils;
import com.swu.bizmindai.data.UserRepository;
import com.swu.bizmindai.fragments.AnalysisFragment;
import com.swu.bizmindai.fragments.ConsultantFragment;
import com.swu.bizmindai.fragments.HomeFragment;
import com.swu.bizmindai.fragments.ProfileFragment;
import com.swu.bizmindai.fragments.SimulatorFragment;

public class MainActivity extends AppCompatActivity {

    private BottomNavigationView bottomNav;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        if (!BizUtils.isFirebaseReady(this) || UserRepository.get().user() == null) {
            startActivity(new Intent(this, SplashActivity.class));
            finish();
            return;
        }

        setContentView(R.layout.activity_main);
        bottomNav = findViewById(R.id.bottomNavigation);

        bottomNav.setOnItemSelectedListener(item -> {
            int id = item.getItemId();
            if (id == R.id.nav_pos) {
                // Buka Mode Kasir Fokus Full-Screen tanpa memindahkan tab aktif
                startActivity(new Intent(this, PosActivity.class));
                return false;
            }
            Fragment selected;
            if (id == R.id.nav_analysis) {
                selected = new AnalysisFragment();
            } else if (id == R.id.nav_ai) {
                selected = new ConsultantFragment();
            } else if (id == R.id.nav_profile) {
                selected = new ProfileFragment();
            } else {
                selected = new HomeFragment();
            }
            loadFragment(selected);
            return true;
        });

        if (savedInstanceState == null) {
            loadFragment(new HomeFragment());
        }
    }

    public void selectTab(int menuItemId) {
        if (bottomNav != null) {
            bottomNav.setSelectedItemId(menuItemId);
        }
    }

    public void openSimulatorFragment() {
        loadFragment(new SimulatorFragment());
    }

    private void loadFragment(Fragment fragment) {
        getSupportFragmentManager()
                .beginTransaction()
                .replace(R.id.fragmentContainer, fragment)
                .commit();
    }
}
