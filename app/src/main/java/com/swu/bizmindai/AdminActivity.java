package com.swu.bizmindai;

import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Bundle;
import android.util.Patterns;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.RadioButton;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.textfield.TextInputEditText;
import com.swu.bizmindai.data.ResultCallback;
import com.swu.bizmindai.data.SubscriptionRepository;
import com.swu.bizmindai.data.UserRepository;
import com.swu.bizmindai.models.Plan;
import com.swu.bizmindai.models.SubscriptionRequest;
import com.swu.bizmindai.models.UserProfile;

import java.util.List;

/**
 * Developer Control Center — 100% eksklusif hanya untuk akun developer (asharadittama26@gmail.com).
 * Terkunci di sisi aplikasi (UserRepository.isDeveloper()) dan server (firestore.rules isDev()).
 */
public class AdminActivity extends AppCompatActivity {

    private TextView tvStatTotalUsers;
    private TextView tvStatPaidUsers;
    private TextView tvStatPending;
    private LinearLayout containerRequests;
    private LinearLayout containerUsers;
    private TextView tvEmptyRequests;
    private TextInputEditText etManualEmail;
    private RadioButton rbPro;
    private ProgressBar progress;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        if (!UserRepository.get().isDeveloper()) {
            Toast.makeText(this, "Akses ditolak: Khusus Developer BizMind AI.", Toast.LENGTH_LONG).show();
            finish();
            return;
        }

        setContentView(R.layout.activity_admin);

        ImageButton btnBack = findViewById(R.id.btnBack);
        TextView tvDevIdentity = findViewById(R.id.tvDevIdentity);
        tvStatTotalUsers = findViewById(R.id.tvStatTotalUsers);
        tvStatPaidUsers = findViewById(R.id.tvStatPaidUsers);
        tvStatPending = findViewById(R.id.tvStatPending);
        containerRequests = findViewById(R.id.containerRequests);
        containerUsers = findViewById(R.id.containerUsers);
        tvEmptyRequests = findViewById(R.id.tvEmptyRequests);
        etManualEmail = findViewById(R.id.etManualEmail);
        rbPro = findViewById(R.id.rbPro);
        MaterialButton btnManualCreate = findViewById(R.id.btnManualCreate);
        progress = findViewById(R.id.progress);

        tvDevIdentity.setText("Ashar Adittama • " + BuildConfig.DEVELOPER_EMAIL);

        btnBack.setOnClickListener(v -> finish());
        btnManualCreate.setOnClickListener(v -> createManualCode());

        refreshDashboard();
    }

    private void refreshDashboard() {
        progress.setVisibility(View.VISIBLE);
        SubscriptionRepository.get().loadPendingRequests(new ResultCallback<List<SubscriptionRequest>>() {
            @Override
            public void onSuccess(List<SubscriptionRequest> list) {
                progress.setVisibility(View.GONE);
                tvStatPending.setText(String.valueOf(list != null ? list.size() : 0));
                renderRequests(list);
            }

            @Override
            public void onError(String message) {
                progress.setVisibility(View.GONE);
                Toast.makeText(AdminActivity.this, message, Toast.LENGTH_LONG).show();
            }
        });

        UserRepository.get().loadAllUsersForDeveloper(new ResultCallback<List<UserProfile>>() {
            @Override
            public void onSuccess(List<UserProfile> users) {
                renderUsersAndStats(users);
            }

            @Override
            public void onError(String message) {}
        });
    }

    private void renderUsersAndStats(List<UserProfile> users) {
        containerUsers.removeAllViews();
        if (users == null) return;

        int paidCount = 0;
        for (UserProfile u : users) {
            if (u.isPaid()) paidCount++;
        }
        tvStatTotalUsers.setText(String.valueOf(users.size()));
        tvStatPaidUsers.setText(String.valueOf(paidCount));

        int pad = (int) (13 * getResources().getDisplayMetrics().density);
        for (UserProfile u : users) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setBackgroundResource(R.drawable.bg_white_round);
            row.setPadding(pad, pad, pad, pad);

            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.bottomMargin = (int) (8 * getResources().getDisplayMetrics().density);
            row.setLayoutParams(lp);

            LinearLayout info = new LinearLayout(this);
            info.setOrientation(LinearLayout.VERTICAL);
            info.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            TextView tvName = new TextView(this);
            tvName.setText((u.fullName != null ? u.fullName : "-") + " • " + (u.businessName != null ? u.businessName : "-"));
            tvName.setTextColor(Color.parseColor("#0F172A"));
            tvName.setTextSize(13.5f);
            tvName.setTypeface(null, Typeface.BOLD);

            TextView tvMeta = new TextView(this);
            tvMeta.setText((u.email != null ? u.email : "-") + " • Paket " + u.getEffectivePlan() + " • " + u.getEffectiveBusinessType());
            tvMeta.setTextColor(Color.parseColor("#64748B"));
            tvMeta.setTextSize(11.5f);

            info.addView(tvName);
            info.addView(tvMeta);

            TextView btnQuickCode = new TextView(this);
            btnQuickCode.setText("+ Kirim Kode");
            btnQuickCode.setTextColor(Color.parseColor("#1D4ED8"));
            btnQuickCode.setTextSize(11.5f);
            btnQuickCode.setTypeface(null, Typeface.BOLD);
            btnQuickCode.setPadding(pad / 2, pad / 2, pad / 2, pad / 2);
            btnQuickCode.setOnClickListener(v -> {
                if (u.email != null && !u.email.isEmpty()) {
                    String[] opts = {"Paket PRO (" + Plan.price(Plan.PRO) + ")", "Paket BUSINESS (" + Plan.price(Plan.BUSINESS) + ")"};
                    new AlertDialog.Builder(this)
                            .setTitle("Buat & Kirim Kode ke " + u.email)
                            .setItems(opts, (d, which) ->
                                    approveAndSendCode(u.email, which == 0 ? Plan.PRO : Plan.BUSINESS, null))
                            .setNegativeButton("Batal", null)
                            .show();
                }
            });

            row.addView(info);
            row.addView(btnQuickCode);
            containerUsers.addView(row);
        }
    }

    private void renderRequests(List<SubscriptionRequest> list) {
        containerRequests.removeAllViews();
        if (list == null || list.isEmpty()) {
            tvEmptyRequests.setVisibility(View.VISIBLE);
            return;
        }
        tvEmptyRequests.setVisibility(View.GONE);
        int pad = (int) (14 * getResources().getDisplayMetrics().density);

        for (SubscriptionRequest req : list) {
            LinearLayout card = new LinearLayout(this);
            card.setOrientation(LinearLayout.VERTICAL);
            card.setBackgroundResource(R.drawable.bg_white_round);
            card.setPadding(pad, pad, pad, pad);

            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
            );
            lp.bottomMargin = (int) (10 * getResources().getDisplayMetrics().density);
            card.setLayoutParams(lp);

            TextView tvTitle = new TextView(this);
            tvTitle.setText(req.fullName + " (" + req.businessName + ")");
            tvTitle.setTextColor(Color.parseColor("#0F172A"));
            tvTitle.setTextSize(14f);
            tvTitle.setTypeface(null, Typeface.BOLD);

            TextView tvDetail = new TextView(this);
            tvDetail.setText("Email: " + req.email + "\nPaket diajukan: " + req.plan + " (" + Plan.price(req.plan) + ")");
            tvDetail.setTextColor(Color.parseColor("#475569"));
            tvDetail.setTextSize(12.5f);
            tvDetail.setPadding(0, 6, 0, 10);

            LinearLayout actions = new LinearLayout(this);
            actions.setOrientation(LinearLayout.HORIZONTAL);

            MaterialButton btnApprove = new MaterialButton(this);
            btnApprove.setText("Setujui & Kirim Kode");
            btnApprove.setAllCaps(false);
            btnApprove.setOnClickListener(v -> approveAndSendCode(req.email, req.plan, req.id));

            MaterialButton btnReject = new MaterialButton(this, null, com.google.android.material.R.attr.borderlessButtonStyle);
            btnReject.setText("Tolak");
            btnReject.setAllCaps(false);
            btnReject.setTextColor(Color.parseColor("#DC2626"));
            btnReject.setOnClickListener(v -> rejectRequest(req.id));

            actions.addView(btnApprove);
            actions.addView(btnReject);

            card.addView(tvTitle);
            card.addView(tvDetail);
            card.addView(actions);
            containerRequests.addView(card);
        }
    }

    private void createManualCode() {
        String email = etManualEmail.getText() != null ? etManualEmail.getText().toString().trim().toLowerCase() : "";
        if (email.isEmpty() || !Patterns.EMAIL_ADDRESS.matcher(email).matches()) {
            etManualEmail.setError("Masukkan email user yang valid");
            return;
        }
        String plan = rbPro.isChecked() ? Plan.PRO : Plan.BUSINESS;
        approveAndSendCode(email, plan, null);
    }

    private void approveAndSendCode(String userEmail, String plan, String requestId) {
        progress.setVisibility(View.VISIBLE);
        SubscriptionRepository.get().createActivationCode(userEmail, plan, requestId, new ResultCallback<String>() {
            @Override
            public void onSuccess(String code) {
                progress.setVisibility(View.GONE);
                etManualEmail.setText("");
                refreshDashboard();
                sendActivationCodeEmail(userEmail, plan, code);
            }

            @Override
            public void onError(String message) {
                progress.setVisibility(View.GONE);
                Toast.makeText(AdminActivity.this, message, Toast.LENGTH_LONG).show();
            }
        });
    }

    private void rejectRequest(String requestId) {
        progress.setVisibility(View.VISIBLE);
        SubscriptionRepository.get().rejectRequest(requestId, new ResultCallback<Void>() {
            @Override
            public void onSuccess(Void result) {
                progress.setVisibility(View.GONE);
                refreshDashboard();
            }

            @Override
            public void onError(String message) {
                progress.setVisibility(View.GONE);
                Toast.makeText(AdminActivity.this, message, Toast.LENGTH_SHORT).show();
            }
        });
    }

    private void sendActivationCodeEmail(String userEmail, String plan, String code) {
        String subject = "Kode Aktivasi Langganan BizMind AI - Paket " + plan;
        String body = "Halo,\n\n" +
                "Permintaan langganan BizMind AI untuk paket " + plan + " telah disetujui.\n\n" +
                "Kode Aktivasi Anda:\n" +
                code + "\n\n" +
                "Cara mengaktifkan:\n" +
                "1. Buka aplikasi BizMind AI dan login dengan akun " + userEmail + "\n" +
                "2. Buka menu Profil > Langganan Paket\n" +
                "3. Masukkan kode aktivasi di atas lalu klik 'Aktifkan Paket'\n\n" +
                "Catatan: Kode ini hanya berlaku untuk akun " + userEmail + " dan hanya dapat digunakan satu kali.\n\n" +
                "Salam,\nAshar Adittama\nDeveloper BizMind AI";

        Intent mailIntent = new Intent(Intent.ACTION_SENDTO);
        mailIntent.setData(Uri.parse("mailto:"));
        mailIntent.putExtra(Intent.EXTRA_EMAIL, new String[]{userEmail});
        mailIntent.putExtra(Intent.EXTRA_SUBJECT, subject);
        mailIntent.putExtra(Intent.EXTRA_TEXT, body);

        try {
            startActivity(Intent.createChooser(mailIntent, "Kirim Kode Aktivasi ke User"));
        } catch (ActivityNotFoundException e) {
            Toast.makeText(this, "Kode dibuat: " + code, Toast.LENGTH_LONG).show();
        }
    }
}
