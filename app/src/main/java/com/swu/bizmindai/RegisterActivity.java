package com.swu.bizmindai;

import android.content.Intent;
import android.os.Bundle;
import android.util.Patterns;
import android.view.View;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.CheckBox;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.Spinner;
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
import com.google.android.material.textfield.TextInputLayout;
import com.google.firebase.auth.AuthCredential;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.auth.GoogleAuthProvider;
import com.swu.bizmindai.data.BizUtils;
import com.swu.bizmindai.data.ResultCallback;
import com.swu.bizmindai.data.UserRepository;
import com.swu.bizmindai.models.UserProfile;

public class RegisterActivity extends AppCompatActivity {

    private TextInputEditText etFullName;
    private TextInputEditText etBusinessName;
    private Spinner spBusinessType;
    private TextView tvBusinessTypePreview;

    // 3 Jenis Usaha Spesialis (Permanen & Tidak Dapat Diubah Setelah Daftar)
    private static final String[] BIZ_TYPE_CODES = {
            UserProfile.TYPE_RETAIL,
            UserProfile.TYPE_FNB,
            UserProfile.TYPE_SERVICE
    };

    private TextInputEditText etEmail;
    private TextInputEditText etPhone;
    private TextInputEditText etPassword;
    private TextInputEditText etConfirmPassword;
    private TextInputLayout layoutEmail;
    private TextInputLayout layoutPassword;
    private TextInputLayout layoutConfirm;
    private CheckBox cbAgree;
    private MaterialButton btnRegister;
    private MaterialButton btnGoogleRegister;
    private ProgressBar progress;

    private boolean completeGoogleMode = false;

    private final ActivityResultLauncher<Intent> googleLauncher =
            registerForActivityResult(new ActivityResultContracts.StartActivityForResult(), result -> {
                Task<GoogleSignInAccount> task = GoogleSignIn.getSignedInAccountFromIntent(result.getData());
                try {
                    GoogleSignInAccount account = task.getResult(ApiException.class);
                    if (account != null && account.getIdToken() != null) {
                        AuthCredential cred = GoogleAuthProvider.getCredential(account.getIdToken(), null);
                        FirebaseAuth.getInstance().signInWithCredential(cred)
                                .addOnSuccessListener(r -> switchToGoogleCompletionMode())
                                .addOnFailureListener(e -> {
                                    setLoading(false);
                                    Toast.makeText(this, BizUtils.readable(e), Toast.LENGTH_LONG).show();
                                });
                    } else {
                        setLoading(false);
                        Toast.makeText(this, "Token Google tidak ditemukan.", Toast.LENGTH_LONG).show();
                    }
                } catch (ApiException e) {
                    setLoading(false);
                    Toast.makeText(this, "Daftar Google gagal (kode " + e.getStatusCode() + ").", Toast.LENGTH_LONG).show();
                }
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_register);

        ImageButton btnBack = findViewById(R.id.btnBack);
        etFullName = findViewById(R.id.etFullName);
        etBusinessName = findViewById(R.id.etBusinessName);
        spBusinessType = findViewById(R.id.spBusinessType);
        tvBusinessTypePreview = findViewById(R.id.tvBusinessTypePreview);

        String[] typeLabels = new String[]{
                UserProfile.businessTypeLabel(UserProfile.TYPE_RETAIL),
                UserProfile.businessTypeLabel(UserProfile.TYPE_FNB),
                UserProfile.businessTypeLabel(UserProfile.TYPE_SERVICE)
        };
        spBusinessType.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, typeLabels));
        spBusinessType.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                String code = BIZ_TYPE_CODES[Math.max(0, Math.min(position, BIZ_TYPE_CODES.length - 1))];
                tvBusinessTypePreview.setText(UserProfile.businessTypePosPreview(code));
            }

            @Override
            public void onNothingSelected(AdapterView<?> parent) {}
        });
        tvBusinessTypePreview.setText(UserProfile.businessTypePosPreview(BIZ_TYPE_CODES[0]));

        etEmail = findViewById(R.id.etEmail);
        etPhone = findViewById(R.id.etPhone);
        etPassword = findViewById(R.id.etPassword);
        etConfirmPassword = findViewById(R.id.etConfirmPassword);
        layoutEmail = findViewById(R.id.layoutEmail);
        layoutPassword = findViewById(R.id.layoutPassword);
        layoutConfirm = findViewById(R.id.layoutConfirm);
        cbAgree = findViewById(R.id.cbAgree);
        btnRegister = findViewById(R.id.btnRegister);
        btnGoogleRegister = findViewById(R.id.btnGoogleRegister);
        TextView tvGoLogin = findViewById(R.id.tvGoLogin);
        progress = findViewById(R.id.progress);

        btnBack.setOnClickListener(v -> finish());
        tvGoLogin.setOnClickListener(v -> {
            startActivity(new Intent(this, LoginActivity.class));
            finish();
        });

        btnRegister.setOnClickListener(v -> attemptRegister());
        btnGoogleRegister.setOnClickListener(v -> startGoogleSignUp());

        if (getIntent().getBooleanExtra("complete_google_profile", false)) {
            switchToGoogleCompletionMode();
        }
    }

    private void switchToGoogleCompletionMode() {
        setLoading(false);
        completeGoogleMode = true;
        TextView tvTitle = findViewById(R.id.tvRegisterTitle);
        TextView tvSub = findViewById(R.id.tvRegisterSubtitle);
        LinearLayout layoutGoogle = findViewById(R.id.layoutGoogleSection);
        LinearLayout layoutHaveAccount = findViewById(R.id.layoutHaveAccount);

        tvTitle.setText("Pilih Jenis Usaha Permanen");
        tvSub.setText("Tentukan jenis usaha Anda — tampilan POS akan menyesuaikan & dikunci permanen");
        layoutPassword.setVisibility(View.GONE);
        layoutConfirm.setVisibility(View.GONE);
        layoutGoogle.setVisibility(View.GONE);
        layoutHaveAccount.setVisibility(View.GONE);
        btnRegister.setText("Kunci Jenis Usaha & Masuk");

        FirebaseUser u = FirebaseAuth.getInstance().getCurrentUser();
        if (u != null) {
            if (u.getDisplayName() != null && !u.getDisplayName().isEmpty()) {
                etFullName.setText(u.getDisplayName());
            }
            if (u.getEmail() != null) {
                etEmail.setText(u.getEmail());
                etEmail.setEnabled(false);
                layoutEmail.setEnabled(false);
            }
        }
    }

    private void attemptRegister() {
        if (!BizUtils.isFirebaseReady(this)) {
            Toast.makeText(this, "Tambahkan file google-services.json ke folder app/ terlebih dahulu.", Toast.LENGTH_LONG).show();
            return;
        }

        String fullName = etFullName.getText() != null ? etFullName.getText().toString().trim() : "";
        String bizName = etBusinessName.getText() != null ? etBusinessName.getText().toString().trim() : "";
        String email = etEmail.getText() != null ? etEmail.getText().toString().trim().toLowerCase() : "";
        String phone = etPhone.getText() != null ? etPhone.getText().toString().trim() : "";
        String pass = etPassword.getText() != null ? etPassword.getText().toString() : "";
        String confirm = etConfirmPassword.getText() != null ? etConfirmPassword.getText().toString() : "";

        if (fullName.isEmpty()) {
            etFullName.setError("Nama lengkap wajib diisi");
            etFullName.requestFocus();
            return;
        }
        if (bizName.isEmpty()) {
            etBusinessName.setError("Nama usaha wajib diisi");
            etBusinessName.requestFocus();
            return;
        }
        if (email.isEmpty() || !Patterns.EMAIL_ADDRESS.matcher(email).matches()) {
            etEmail.setError("Masukkan alamat email yang valid");
            etEmail.requestFocus();
            return;
        }
        if (phone.length() < 9) {
            etPhone.setError("Masukkan nomor HP aktif yang valid");
            etPhone.requestFocus();
            return;
        }

        if (!completeGoogleMode) {
            if (pass.length() < 8) {
                etPassword.setError("Password minimal 8 karakter");
                etPassword.requestFocus();
                return;
            }
            if (!pass.equals(confirm)) {
                etConfirmPassword.setError("Konfirmasi password tidak cocok");
                etConfirmPassword.requestFocus();
                return;
            }
        }

        if (!cbAgree.isChecked()) {
            Toast.makeText(this, "Centang persetujuan terlebih dahulu.", Toast.LENGTH_SHORT).show();
            return;
        }

        int idx = spBusinessType != null ? spBusinessType.getSelectedItemPosition() : 0;
        String chosenCode = (idx >= 0 && idx < BIZ_TYPE_CODES.length) ? BIZ_TYPE_CODES[idx] : UserProfile.TYPE_RETAIL;
        String chosenLabel = UserProfile.businessTypeLabel(chosenCode);

        new AlertDialog.Builder(this)
                .setTitle("Konfirmasi Jenis Usaha Permanen")
                .setMessage("Anda memilih:\n• " + chosenLabel + "\n\n"
                        + "Setelah akun terdaftar, tampilan fitur POS Kasir akan dikhususkan untuk jenis usaha ini dan TIDAK DAPAT diubah lagi.\n\n"
                        + "Yakin pilihan jenis usaha sudah benar?")
                .setPositiveButton("Ya, Kunci & Daftar", (d, w) -> proceedCreateAccount(fullName, bizName, chosenCode, email, phone, pass))
                .setNegativeButton("Ubah Pilihan", null)
                .show();
    }

    private void proceedCreateAccount(String fullName, String bizName, String bizType,
                                      String email, String phone, String pass) {
        setLoading(true);

        if (completeGoogleMode && FirebaseAuth.getInstance().getCurrentUser() != null) {
            saveUserProfile(fullName, bizName, bizType, phone);
            return;
        }

        FirebaseAuth.getInstance().createUserWithEmailAndPassword(email, pass)
                .addOnSuccessListener(authResult -> {
                    FirebaseUser u = authResult.getUser();
                    if (u != null) {
                        u.sendEmailVerification();
                    }
                    saveUserProfile(fullName, bizName, bizType, phone);
                })
                .addOnFailureListener(e -> {
                    setLoading(false);
                    Toast.makeText(this, BizUtils.readable(e), Toast.LENGTH_LONG).show();
                });
    }

    private void saveUserProfile(String fullName, String bizName, String bizType, String phone) {
        UserRepository.get().createProfile(fullName, bizName, bizType, phone, new ResultCallback<Void>() {
            @Override
            public void onSuccess(Void result) {
                setLoading(false);
                Toast.makeText(RegisterActivity.this,
                        "Akun berhasil dibuat! Mode " + UserProfile.businessTypeShortBadge(bizType) + " telah aktif.",
                        Toast.LENGTH_LONG).show();
                Intent i = new Intent(RegisterActivity.this, MainActivity.class);
                i.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
                startActivity(i);
            }

            @Override
            public void onError(String message) {
                setLoading(false);
                Toast.makeText(RegisterActivity.this, message, Toast.LENGTH_LONG).show();
            }
        });
    }

    private void startGoogleSignUp() {
        if (!BizUtils.isFirebaseReady(this)) {
            Toast.makeText(this, "Tambahkan file google-services.json ke folder app/ terlebih dahulu.", Toast.LENGTH_LONG).show();
            return;
        }
        int webClientIdRes = getResources().getIdentifier("default_web_client_id", "string", getPackageName());
        if (webClientIdRes == 0) {
            Toast.makeText(this, "Aktifkan Google Sign-In di Firebase Console terlebih dahulu.", Toast.LENGTH_LONG).show();
            return;
        }
        GoogleSignInOptions gso = new GoogleSignInOptions.Builder(GoogleSignInOptions.DEFAULT_SIGN_IN)
                .requestIdToken(getString(webClientIdRes))
                .requestEmail()
                .build();
        GoogleSignInClient client = GoogleSignIn.getClient(this, gso);
        setLoading(true);
        googleLauncher.launch(client.getSignInIntent());
    }

    private void setLoading(boolean loading) {
        progress.setVisibility(loading ? View.VISIBLE : View.GONE);
        btnRegister.setEnabled(!loading);
        btnGoogleRegister.setEnabled(!loading);
    }
}
