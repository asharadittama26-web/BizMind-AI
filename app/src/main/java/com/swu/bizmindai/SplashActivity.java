package com.swu.bizmindai;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.button.MaterialButton;
import com.swu.bizmindai.data.BizUtils;
import com.swu.bizmindai.data.ResultCallback;
import com.swu.bizmindai.data.UserRepository;
import com.swu.bizmindai.models.UserProfile;
import com.swu.bizmindai.security.LocalSettings;

public class SplashActivity extends AppCompatActivity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_splash);

        TextView tvWarning = findViewById(R.id.tvFirebaseWarning);
        MaterialButton btnGoLogin = findViewById(R.id.btnGoLogin);
        MaterialButton btnGoRegister = findViewById(R.id.btnGoRegister);

        boolean firebaseReady = BizUtils.isFirebaseReady(this);
        if (!firebaseReady) {
            tvWarning.setVisibility(View.VISIBLE);
        }

        btnGoLogin.setOnClickListener(v -> startActivity(new Intent(this, LoginActivity.class)));
        btnGoRegister.setOnClickListener(v -> startActivity(new Intent(this, RegisterActivity.class)));

        if (firebaseReady) {
            LocalSettings settings = new LocalSettings(this);
            UserRepository users = UserRepository.get();
            if (users.user() != null) {
                if (!settings.isRememberMe()) {
                    users.signOut();
                    return;
                }
                users.loadProfile(new ResultCallback<UserProfile>() {
                    @Override
                    public void onSuccess(UserProfile profile) {
                        if (profile != null) {
                            startActivity(new Intent(SplashActivity.this, MainActivity.class));
                            finish();
                        } else {
                            Intent i = new Intent(SplashActivity.this, RegisterActivity.class);
                            i.putExtra("complete_google_profile", true);
                            startActivity(i);
                            finish();
                        }
                    }

                    @Override
                    public void onError(String message) {
                        // Stay on splash so user can login manually
                    }
                });
            }
        }
    }
}
