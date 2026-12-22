package com.swu.bizmindai;

import android.content.Intent;
import android.os.Bundle;
import android.text.InputType;
import android.util.Patterns;
import android.view.View;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;

import com.google.android.gms.auth.api.signin.GoogleSignIn;
import com.google.android.gms.auth.api.signin.GoogleSignInAccount;
import com.google.android.gms.auth.api.signin.GoogleSignInClient;
import com.google.android.gms.auth.api.signin.GoogleSignInOptions;
import com.google.android.gms.common.api.ApiException;
import com.google.android.gms.tasks.Task;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.textfield.TextInputEditText;
import com.google.firebase.auth.AuthCredential;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.GoogleAuthProvider;
import com.swu.bizmindai.data.BizUtils;
import com.swu.bizmindai.data.ResultCallback;
import com.swu.bizmindai.data.UserRepository;
import com.swu.bizmindai.models.UserProfile;
import com.swu.bizmindai.security.LocalSettings;

public class LoginActivity extends AppCompatActivity {

    private TextInputEditText etEmail;
    private TextInputEditText etPassword;
    private CheckBox cbRemember;
    private ProgressBar progress;
    private MaterialButton btnLogin;
    private MaterialButton btnGoogleLogin;

    private LocalSettings settings;
    private GoogleSignInClient googleClient;

    private final ActivityResultLauncher<Intent> googleLauncher =
            registerForActivityResult(new ActivityResultContracts.StartActivityForResult(), result -> {
                Task<GoogleSignInAccount> task = GoogleSignIn.getSignedInAccountFromIntent(result.getData());
                try {
                    GoogleSignInAccount account = task.getResult(ApiException.class);
                    if (account != null && account.getIdToken() != null) {
                        firebaseAuthWithGoogle(account.getIdToken());
                    } else {
                        setLoading(false);
                        Toast.makeText(this, "Token Google tidak ditemukan. Pastikan Web Client ID aktif di Firebase.", Toast.LENGTH_LONG).show();
                    }
                } catch (ApiException e) {
                    setLoading(false);
                    Toast.makeText(this, "Login Google gagal (kode " + e.getStatusCode() + "). Gunakan email & password.", Toast.LENGTH_LONG).show();
                }
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_login);

        settings = new LocalSettings(this);

        ImageButton btnBack = findViewById(R.id.btnBack);
        etEmail = findViewById(R.id.etEmail);
        etPassword = findViewById(R.id.etPassword);
        cbRemember = findViewById(R.id.cbRemember);
        TextView tvForgotPassword = findViewById(R.id.tvForgotPassword);
        TextView tvGoRegister = findViewById(R.id.tvGoRegister);
        btnLogin = findViewById(R.id.btnLogin);
        btnGoogleLogin = findViewById(R.id.btnGoogleLogin);
        progress = findViewById(R.id.progress);

        cbRemember.setChecked(settings.isRememberMe());

        btnBack.setOnClickListener(v -> finish());
        tvGoRegister.setOnClickListener(v -> {
            startActivity(new Intent(this, RegisterActivity.class));
            finish();
        });
        tvForgotPassword.setOnClickListener(v -> showForgotPasswordDialog());
        btnLogin.setOnClickListener(v -> attemptEmailLogin());
        btnGoogleLogin.setOnClickListener(v -> startGoogleSignIn());
    }

    private void attemptEmailLogin() {
        if (!BizUtils.isFirebaseReady(this)) {
            Toast.makeText(this, "Tambahkan file google-services.json ke folder app/ terlebih dahulu.", Toast.LENGTH_LONG).show();
            return;
        }

        String email = etEmail.getText() != null ? etEmail.getText().toString().trim() : "";
        String pass = etPassword.getText() != null ? etPassword.getText().toString() : "";

        if (email.isEmpty() || !Patterns.EMAIL_ADDRESS.matcher(email).matches()) {
            etEmail.setError("Masukkan alamat email yang valid");
            etEmail.requestFocus();
            return;
        }
        if (pass.isEmpty()) {
            etPassword.setError("Masukkan password Anda");
            etPassword.requestFocus();
            return;
        }

        settings.setRememberMe(cbRemember.isChecked());
        setLoading(true);

        FirebaseAuth.getInstance().signInWithEmailAndPassword(email, pass)
                .addOnSuccessListener(authResult -> checkProfileAfterAuth())
                .addOnFailureListener(e -> {
                    setLoading(false);
                    Toast.makeText(this, BizUtils.readable(e), Toast.LENGTH_LONG).show();
                });
    }

    private void startGoogleSignIn() {
        if (!BizUtils.isFirebaseReady(this)) {
            Toast.makeText(this, "Tambahkan file google-services.json ke folder app/ terlebih dahulu.", Toast.LENGTH_LONG).show();
            return;
        }
        int webClientIdRes = getResources().getIdentifier("default_web_client_id", "string", getPackageName());
        if (webClientIdRes == 0) {
            Toast.makeText(this, "Aktifkan Google Sign-In di Firebase Console lalu perbarui google-services.json.", Toast.LENGTH_LONG).show();
            return;
        }
        GoogleSignInOptions gso = new GoogleSignInOptions.Builder(GoogleSignInOptions.DEFAULT_SIGN_IN)
                .requestIdToken(getString(webClientIdRes))
                .requestEmail()
                .build();
        googleClient = GoogleSignIn.getClient(this, gso);
        setLoading(true);
        googleLauncher.launch(googleClient.getSignInIntent());
    }

    private void firebaseAuthWithGoogle(String idToken) {
        AuthCredential credential = GoogleAuthProvider.getCredential(idToken, null);
        FirebaseAuth.getInstance().signInWithCredential(credential)
                .addOnSuccessListener(result -> checkProfileAfterAuth())
                .addOnFailureListener(e -> {
                    setLoading(false);
                    Toast.makeText(this, BizUtils.readable(e), Toast.LENGTH_LONG).show();
                });
    }

    private void checkProfileAfterAuth() {
        UserRepository.get().loadProfile(new ResultCallback<UserProfile>() {
            @Override
            public void onSuccess(UserProfile profile) {
                setLoading(false);
                if (profile != null) {
                    Intent i = new Intent(LoginActivity.this, MainActivity.class);
                    i.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
                    startActivity(i);
                } else {
                    Intent i = new Intent(LoginActivity.this, RegisterActivity.class);
                    i.putExtra("complete_google_profile", true);
                    startActivity(i);
                    finish();
                }
            }

            @Override
            public void onError(String message) {
                setLoading(false);
                Toast.makeText(LoginActivity.this, message, Toast.LENGTH_LONG).show();
            }
        });
    }

    private void showForgotPasswordDialog() {
        if (!BizUtils.isFirebaseReady(this)) {
            Toast.makeText(this, "Tambahkan file google-services.json terlebih dahulu.", Toast.LENGTH_LONG).show();
            return;
        }
        EditText input = new EditText(this);
        input.setInputType(InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS);
        input.setHint("Masukkan email akun Anda");
        if (etEmail.getText() != null) {
            input.setText(etEmail.getText().toString().trim());
        }
        int pad = (int) (18 * getResources().getDisplayMetrics().density);
        input.setPadding(pad, pad, pad, pad);

        new AlertDialog.Builder(this)
                .setTitle("Reset Password")
                .setMessage("Link untuk membuat password baru akan dikirim ke email Anda.")
                .setView(input)
                .setPositiveButton("Kirim Link", (d, w) -> {
                    String mail = input.getText().toString().trim();
                    if (mail.isEmpty() || !Patterns.EMAIL_ADDRESS.matcher(mail).matches()) {
                        Toast.makeText(this, "Masukkan email yang valid.", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    FirebaseAuth.getInstance().sendPasswordResetEmail(mail)
                            .addOnSuccessListener(v -> Toast.makeText(this, "Email reset password telah dikirim ke " + mail, Toast.LENGTH_LONG).show())
                            .addOnFailureListener(e -> Toast.makeText(this, BizUtils.readable(e), Toast.LENGTH_LONG).show());
                })
                .setNegativeButton("Batal", null)
                .show();
    }

    private void setLoading(boolean loading) {
        progress.setVisibility(loading ? View.VISIBLE : View.GONE);
        btnLogin.setEnabled(!loading);
        btnGoogleLogin.setEnabled(!loading);
    }
}
