package com.swu.bizmindai.fragments;

import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Bundle;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.fragment.app.Fragment;

import com.google.android.material.button.MaterialButton;
import com.swu.bizmindai.AdminActivity;
import com.swu.bizmindai.BuildConfig;
import com.swu.bizmindai.PosCenterActivity;
import com.swu.bizmindai.R;
import com.swu.bizmindai.SplashActivity;
import com.swu.bizmindai.SubscriptionActivity;
import com.swu.bizmindai.ai.AiConsultantEngine;
import com.swu.bizmindai.data.ResultCallback;
import com.swu.bizmindai.data.UserRepository;
import com.swu.bizmindai.models.UserProfile;
import com.swu.bizmindai.security.LocalSettings;
import com.swu.bizmindai.security.OwnerPinHelper;

public class ProfileFragment extends Fragment {

    private TextView tvAvatar;
    private TextView tvName;
    private TextView tvEmail;
    private TextView tvPlan;
    private LinearLayout menuContainer;
    private LocalSettings settings;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        View v = inflater.inflate(R.layout.fragment_profile, container, false);

        settings = new LocalSettings(requireContext());
        tvAvatar = v.findViewById(R.id.tvAvatar);
        tvName = v.findViewById(R.id.tvName);
        tvEmail = v.findViewById(R.id.tvEmail);
        tvPlan = v.findViewById(R.id.tvPlan);
        menuContainer = v.findViewById(R.id.menuContainer);
        MaterialButton btnLogout = v.findViewById(R.id.btnLogout);

        btnLogout.setOnClickListener(view -> confirmLogout());

        return v;
    }

    @Override
    public void onResume() {
        super.onResume();
        refreshProfile();
    }

    private void refreshProfile() {
        UserRepository.get().loadProfile(new ResultCallback<UserProfile>() {
            @Override
            public void onSuccess(UserProfile p) {
                if (!isAdded()) return;
                renderProfile(p);
            }

            @Override
            public void onError(String message) {
                if (!isAdded()) return;
                renderProfile(UserRepository.get().cached());
            }
        });
    }

    private void renderProfile(UserProfile p) {
        String name = (p != null && p.fullName != null && !p.fullName.isEmpty()) ? p.fullName : "Pengguna BizMind";
        String email = UserRepository.get().email();
        String plan = p != null ? p.getEffectivePlan() : "FREE";
        String bizType = p != null ? p.getEffectiveBusinessType() : UserProfile.TYPE_RETAIL;

        tvAvatar.setText(name.substring(0, 1).toUpperCase());
        tvName.setText(name);
        tvEmail.setText(email);
        tvPlan.setText("Paket " + plan + " • " + UserProfile.businessTypeShortBadge(bizType));

        menuContainer.removeAllViews();

        String bizInfo = (p != null && p.businessName != null ? p.businessName : "Usaha UMKM")
                + " • Terkunci: " + UserProfile.businessTypeShortBadge(bizType);

        addMenuRow(R.drawable.ic_person, "Informasi Akun & Profil Usaha",
                bizInfo,
                () -> showEditAccountDialog(p));

        String uid = UserRepository.get().user() != null ? UserRepository.get().user().getUid() : "";
        boolean pinActive = settings.hasOwnerPin(uid);
        addMenuRow(R.drawable.ic_lock, "PIN Keamanan Owner (Kasir vs Owner)",
                pinActive ? "Aktif • Melindungi Void, Hapus Data & Edit HPP" : "Belum aktif • Ketuk untuk mengunci fitur sensitif",
                () -> OwnerPinHelper.showConfigurePinDialog(requireContext(), () -> renderProfile(p)));

        addMenuRow(R.drawable.ic_store, "Riwayat Nota, Tutup Kasir & Buku Kasbon",
                "Rekap laci tunai vs QRIS, void struk & penagihan piutang WA",
                () -> startActivity(new Intent(requireContext(), PosCenterActivity.class)));

        addMenuRow(R.drawable.ic_crown, "Langganan Paket",
                "Paket aktif: " + plan + " (Persetujuan via email developer)",
                () -> startActivity(new Intent(requireContext(), SubscriptionActivity.class)));

        // EKSKLUSIF HANYA MUNCUL UNTUK DEVELOPER (asharadittama26@gmail.com)
        if (UserRepository.get().isDeveloper()) {
            addMenuRow(R.drawable.ic_admin, "Developer Control Center",
                    "Eksklusif Developer: Statistik user, lisensi & kode aktivasi",
                    () -> startActivity(new Intent(requireContext(), AdminActivity.class)));
        }

        addMenuRow(R.drawable.ic_ai, "Preferensi AI (OpenRouter FREE)",
                "Atur API Key & model gratis OpenRouter",
                this::showOpenRouterDialog);

        addMenuRow(R.drawable.ic_shield, "Keamanan & Privasi",
                "Enkripsi AES-256 & Isolasi Akun Firebase",
                this::showSecurityInfoDialog);

        addMenuRow(R.drawable.ic_info, "Tentang BizMind AI",
                "Ashar Adittama • " + BuildConfig.DEVELOPER_EMAIL,
                this::showAboutDialog);
    }

    private void addMenuRow(int iconRes, String title, String subtitle, Runnable onClick) {
        int pad = (int) (15 * getResources().getDisplayMetrics().density);
        LinearLayout row = new LinearLayout(requireContext());
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(pad, pad, pad, pad);
        row.setOnClickListener(v -> onClick.run());

        ImageView icon = new ImageView(requireContext());
        int iconSize = (int) (22 * getResources().getDisplayMetrics().density);
        icon.setLayoutParams(new LinearLayout.LayoutParams(iconSize, iconSize));
        icon.setImageResource(iconRes);
        icon.setColorFilter(Color.parseColor("#1D4ED8"));

        LinearLayout texts = new LinearLayout(requireContext());
        texts.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams tLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        tLp.leftMargin = pad;
        texts.setLayoutParams(tLp);

        TextView tvTitle = new TextView(requireContext());
        tvTitle.setText(title);
        tvTitle.setTextColor(Color.parseColor("#0F172A"));
        tvTitle.setTextSize(14f);
        tvTitle.setTypeface(null, Typeface.BOLD);

        TextView tvSub = new TextView(requireContext());
        tvSub.setText(subtitle);
        tvSub.setTextColor(Color.parseColor("#64748B"));
        tvSub.setTextSize(11.5f);

        texts.addView(tvTitle);
        texts.addView(tvSub);

        ImageView chevron = new ImageView(requireContext());
        chevron.setLayoutParams(new LinearLayout.LayoutParams(iconSize, iconSize));
        chevron.setImageResource(R.drawable.ic_chevron_right);
        chevron.setColorFilter(Color.parseColor("#94A3B8"));

        row.addView(icon);
        row.addView(texts);
        row.addView(chevron);
        menuContainer.addView(row);
    }

    /**
     * Dialog Edit Profil: Nama Lengkap, Nama Usaha, dan No. HP dapat diperbarui,
     * namun Jenis Usaha ditampilkan READ-ONLY & TERKUNCI PERMANEN sejak pendaftaran.
     */
    private void showEditAccountDialog(UserProfile p) {
        LinearLayout layout = new LinearLayout(requireContext());
        layout.setOrientation(LinearLayout.VERTICAL);
        int pad = (int) (18 * getResources().getDisplayMetrics().density);
        layout.setPadding(pad, pad, pad, pad);

        EditText etName = new EditText(requireContext());
        etName.setHint("Nama Lengkap");
        if (p != null) etName.setText(p.fullName);
        layout.addView(etName);

        EditText etBiz = new EditText(requireContext());
        etBiz.setHint("Nama Usaha");
        if (p != null) etBiz.setText(p.businessName);
        layout.addView(etBiz);

        EditText etPhone = new EditText(requireContext());
        etPhone.setHint("Nomor HP");
        if (p != null) etPhone.setText(p.phone);
        layout.addView(etPhone);

        String currentType = p != null ? p.getEffectiveBusinessType() : UserProfile.TYPE_RETAIL;
        TextView tvLockedBadge = new TextView(requireContext());
        tvLockedBadge.setText("Jenis Usaha Terkunci (Permanen):\n"
                + UserProfile.businessTypeLabel(currentType)
                + "\n(Tidak dapat diubah setelah pendaftaran akun)");
        tvLockedBadge.setTextSize(12f);
        tvLockedBadge.setTextColor(Color.parseColor("#1E3A8A"));
        tvLockedBadge.setBackgroundResource(R.drawable.bg_soft_blue);
        tvLockedBadge.setPadding(pad / 2, pad / 2, pad / 2, pad / 2);
        LinearLayout.LayoutParams badgeLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        badgeLp.topMargin = pad / 2;
        tvLockedBadge.setLayoutParams(badgeLp);
        layout.addView(tvLockedBadge);

        new AlertDialog.Builder(requireContext())
                .setTitle("Informasi Akun")
                .setView(layout)
                .setPositiveButton("Simpan", (d, w) -> {
                    String name = etName.getText().toString().trim();
                    String biz = etBiz.getText().toString().trim();
                    String phone = etPhone.getText().toString().trim();
                    if (name.isEmpty() || biz.isEmpty()) {
                        Toast.makeText(requireContext(), "Nama dan nama usaha tidak boleh kosong.", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    UserRepository.get().updateBasicInfo(name, biz, phone, new ResultCallback<Void>() {
                        @Override
                        public void onSuccess(Void result) {
                            refreshProfile();
                            Toast.makeText(requireContext(), "Informasi profil berhasil diperbarui!", Toast.LENGTH_SHORT).show();
                        }

                        @Override
                        public void onError(String message) {
                            Toast.makeText(requireContext(), message, Toast.LENGTH_SHORT).show();
                        }
                    });
                })
                .setNegativeButton("Batal", null)
                .show();
    }

    private void showOpenRouterDialog() {
        String uid = UserRepository.get().user().getUid();
        LinearLayout layout = new LinearLayout(requireContext());
        layout.setOrientation(LinearLayout.VERTICAL);
        int pad = (int) (18 * getResources().getDisplayMetrics().density);
        layout.setPadding(pad, pad, pad, pad);

        EditText inputKey = new EditText(requireContext());
        inputKey.setHint("OpenRouter API Key (sk-or-v1-...)");
        inputKey.setText(settings.getOpenRouterKey(uid));
        layout.addView(inputKey);

        Spinner spModel = new Spinner(requireContext());
        spModel.setAdapter(new ArrayAdapter<>(requireContext(),
                android.R.layout.simple_spinner_dropdown_item, AiConsultantEngine.FREE_MODELS));
        String curr = settings.getOpenRouterModel(uid);
        for (int i = 0; i < AiConsultantEngine.FREE_MODELS.length; i++) {
            if (AiConsultantEngine.FREE_MODELS[i].equals(curr)) {
                spModel.setSelection(i);
                break;
            }
        }
        layout.addView(spModel);

        new AlertDialog.Builder(requireContext())
                .setTitle("Preferensi AI (OpenRouter FREE)")
                .setMessage("API Key OpenRouter disimpan secara terenkripsi AES-256 di perangkat Anda.")
                .setView(layout)
                .setPositiveButton("Simpan", (d, w) -> {
                    settings.setOpenRouterKey(uid, inputKey.getText().toString());
                    settings.setOpenRouterModel(uid, AiConsultantEngine.FREE_MODELS[spModel.getSelectedItemPosition()]);
                    Toast.makeText(requireContext(), "Preferensi OpenRouter AI tersimpan.", Toast.LENGTH_SHORT).show();
                })
                .setNegativeButton("Batal", null)
                .show();
    }

    private void showSecurityInfoDialog() {
        String msg = "• Autentikasi: Firebase Authentication (Email/Password & Google Sign-In)\n" +
                "• Isolasi Data: Setiap akun hanya dapat mengakses dokumen miliknya sendiri melalui Firestore Security Rules\n" +
                "• Mode Usaha Permanen: Jenis usaha dikunci satu kali saat registrasi di tingkat aplikasi & database\n" +
                "• Penyimpanan Lokal: Enkripsi AES-256-GCM (Android Keystore)\n" +
                "• Aktivasi Langganan: Diverifikasi dengan kode unik sekali pakai melalui persetujuan developer (" +
                BuildConfig.DEVELOPER_EMAIL + ")";
        new AlertDialog.Builder(requireContext())
                .setTitle("Keamanan & Privasi Data")
                .setMessage(msg)
                .setPositiveButton("Tutup", null)
                .show();
    }

    private void showAboutDialog() {
        String msg = "BizMind AI — Think Smarter. Grow Better.\n" +
                "Platform POS Spesialis (Retail, F&B, Jasa), Analisis Bisnis, dan Pendukung Pengambilan Keputusan Berbasis AI untuk UMKM Indonesia.\n\n" +
                "Pengembang: Ashar Adittama\n" +
                "Email: " + BuildConfig.DEVELOPER_EMAIL;
        new AlertDialog.Builder(requireContext())
                .setTitle("Tentang BizMind AI")
                .setMessage(msg)
                .setPositiveButton("Tutup", null)
                .show();
    }

    private void confirmLogout() {
        new AlertDialog.Builder(requireContext())
                .setTitle("Keluar dari Akun")
                .setMessage("Apakah Anda yakin ingin keluar?")
                .setPositiveButton("Keluar", (d, w) -> {
                    UserRepository.get().signOut();
                    Intent i = new Intent(requireContext(), SplashActivity.class);
                    i.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
                    startActivity(i);
                })
                .setNegativeButton("Batal", null)
                .show();
    }
}
