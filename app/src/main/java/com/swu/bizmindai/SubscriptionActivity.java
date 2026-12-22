package com.swu.bizmindai;

import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.textfield.TextInputEditText;
import com.swu.bizmindai.data.ResultCallback;
import com.swu.bizmindai.data.SubscriptionRepository;
import com.swu.bizmindai.data.UserRepository;
import com.swu.bizmindai.models.Plan;
import com.swu.bizmindai.models.SubscriptionRequest;
import com.swu.bizmindai.models.UserProfile;

import java.text.SimpleDateFormat;
import java.util.Locale;

public class SubscriptionActivity extends AppCompatActivity {

    private TextView tvCurrentPlan;
    private TextView tvCurrentPlanInfo;
    private TextView tvRequestStatus;
    private LinearLayout containerPlans;
    private TextInputEditText etActivationCode;
    private MaterialButton btnRedeem;
    private ProgressBar progress;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_subscription);

        ImageButton btnBack = findViewById(R.id.btnBack);
        tvCurrentPlan = findViewById(R.id.tvCurrentPlan);
        tvCurrentPlanInfo = findViewById(R.id.tvCurrentPlanInfo);
        tvRequestStatus = findViewById(R.id.tvRequestStatus);
        containerPlans = findViewById(R.id.containerPlans);
        etActivationCode = findViewById(R.id.etActivationCode);
        btnRedeem = findViewById(R.id.btnRedeem);
        progress = findViewById(R.id.progress);

        btnBack.setOnClickListener(v -> finish());
        btnRedeem.setOnClickListener(v -> redeemEnteredCode());

        refreshState();
    }

    private void refreshState() {
        progress.setVisibility(View.VISIBLE);
        UserRepository.get().loadProfile(new ResultCallback<UserProfile>() {
            @Override
            public void onSuccess(UserProfile profile) {
                progress.setVisibility(View.GONE);
                renderProfilePlan(profile);
                renderPlanCards(profile != null ? profile.getEffectivePlan() : Plan.FREE);
                loadLatestRequest();
            }

            @Override
            public void onError(String message) {
                progress.setVisibility(View.GONE);
                Toast.makeText(SubscriptionActivity.this, message, Toast.LENGTH_SHORT).show();
            }
        });
    }

    private void renderProfilePlan(UserProfile p) {
        String activePlan = p != null ? p.getEffectivePlan() : Plan.FREE;
        tvCurrentPlan.setText("Paket " + activePlan);
        if (p != null && p.planExpiresAt != null && !Plan.FREE.equals(activePlan)) {
            String dateStr = new SimpleDateFormat("dd MMM yyyy", new Locale("id", "ID"))
                    .format(p.planExpiresAt.toDate());
            tvCurrentPlanInfo.setText("Aktif hingga " + dateStr);
        } else {
            tvCurrentPlanInfo.setText(Plan.price(activePlan));
        }
    }

    private void loadLatestRequest() {
        SubscriptionRepository.get().loadMyLatestRequest(new ResultCallback<SubscriptionRequest>() {
            @Override
            public void onSuccess(SubscriptionRequest req) {
                if (req == null) {
                    tvRequestStatus.setVisibility(View.GONE);
                    return;
                }
                tvRequestStatus.setVisibility(View.VISIBLE);
                if ("PENDING".equals(req.status)) {
                    tvRequestStatus.setText("Status Permintaan: Menunggu persetujuan developer untuk paket " +
                            req.plan + ". Kode aktivasi akan dikirim ke email Anda.");
                } else if ("CODE_SENT".equals(req.status)) {
                    tvRequestStatus.setText("Status Permintaan: Disetujui oleh developer untuk paket " +
                            req.plan + ". Cek email Anda dan masukkan kode aktivasi di bawah.");
                } else {
                    tvRequestStatus.setText("Status Permintaan paket " + req.plan + ": Ditolak.");
                }
            }

            @Override
            public void onError(String message) {
                tvRequestStatus.setVisibility(View.GONE);
            }
        });
    }

    private void renderPlanCards(String activePlan) {
        containerPlans.removeAllViews();
        String[] plans = {Plan.FREE, Plan.PRO, Plan.BUSINESS};
        int pad = (int) (16 * getResources().getDisplayMetrics().density);

        for (String plan : plans) {
            LinearLayout card = new LinearLayout(this);
            card.setOrientation(LinearLayout.VERTICAL);
            card.setBackgroundResource(R.drawable.bg_white_round);
            card.setPadding(pad, pad, pad, pad);

            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
            );
            lp.bottomMargin = (int) (12 * getResources().getDisplayMetrics().density);
            card.setLayoutParams(lp);

            TextView tvTitle = new TextView(this);
            tvTitle.setText("Paket " + plan + "  •  " + Plan.price(plan));
            tvTitle.setTextColor(Color.parseColor("#0F172A"));
            tvTitle.setTextSize(15f);
            tvTitle.setTypeface(null, Typeface.BOLD);

            TextView tvFeatures = new TextView(this);
            tvFeatures.setText(Plan.features(plan));
            tvFeatures.setTextColor(Color.parseColor("#475569"));
            tvFeatures.setTextSize(12.5f);
            tvFeatures.setPadding(0, pad / 2, 0, pad / 2);

            card.addView(tvTitle);
            card.addView(tvFeatures);

            if (plan.equals(activePlan)) {
                TextView badge = new TextView(this);
                badge.setText("Paket Aktif Saat Ini");
                badge.setTextColor(Color.parseColor("#16A34A"));
                badge.setTypeface(null, Typeface.BOLD);
                badge.setTextSize(12f);
                card.addView(badge);
            } else if (!Plan.FREE.equals(plan)) {
                MaterialButton btnRequest = new MaterialButton(this);
                btnRequest.setText("Ajukan Langganan " + plan);
                btnRequest.setAllCaps(false);
                btnRequest.setOnClickListener(v -> requestSubscription(plan));
                card.addView(btnRequest);
            }

            containerPlans.addView(card);
        }
    }

    private void requestSubscription(String plan) {
        progress.setVisibility(View.VISIBLE);
        SubscriptionRepository.get().submitRequest(plan, new ResultCallback<Void>() {
            @Override
            public void onSuccess(Void result) {
                progress.setVisibility(View.GONE);
                loadLatestRequest();
                sendEmailToDeveloper(plan);
            }

            @Override
            public void onError(String message) {
                progress.setVisibility(View.GONE);
                Toast.makeText(SubscriptionActivity.this, message, Toast.LENGTH_LONG).show();
            }
        });
    }

    private void sendEmailToDeveloper(String plan) {
        UserProfile p = UserRepository.get().cached();
        String userEmail = UserRepository.get().email();
        String fullName = p != null && p.fullName != null ? p.fullName : "-";
        String bizName = p != null && p.businessName != null ? p.businessName : "-";

        String subject = "Permintaan Langganan BizMind AI - Paket " + plan;
        String body = "Halo Developer BizMind AI,\n\n" +
                "Saya mengajukan aktivasi langganan paket " + plan + " (" + Plan.price(plan) + ").\n\n" +
                "Detail Akun:\n" +
                "• Nama Lengkap: " + fullName + "\n" +
                "• Nama Usaha: " + bizName + "\n" +
                "• Email Akun: " + userEmail + "\n\n" +
                "Mohon kirimkan kode aktivasi ke email saya setelah disetujui.\nTerima kasih.";

        Intent mailIntent = new Intent(Intent.ACTION_SENDTO);
        mailIntent.setData(Uri.parse("mailto:"));
        mailIntent.putExtra(Intent.EXTRA_EMAIL, new String[]{BuildConfig.DEVELOPER_EMAIL});
        mailIntent.putExtra(Intent.EXTRA_SUBJECT, subject);
        mailIntent.putExtra(Intent.EXTRA_TEXT, body);

        try {
            startActivity(Intent.createChooser(mailIntent, "Kirim email pengajuan ke Developer"));
        } catch (ActivityNotFoundException e) {
            Toast.makeText(this,
                    "Permintaan tercatat di sistem. Silakan hubungi developer di " + BuildConfig.DEVELOPER_EMAIL,
                    Toast.LENGTH_LONG).show();
        }
    }

    private void redeemEnteredCode() {
        String code = etActivationCode.getText() != null ? etActivationCode.getText().toString().trim() : "";
        if (code.length() < 8) {
            etActivationCode.setError("Masukkan kode aktivasi yang valid (contoh: BZM-AB12-CD34)");
            return;
        }
        progress.setVisibility(View.VISIBLE);
        btnRedeem.setEnabled(false);

        SubscriptionRepository.get().redeemCode(code, new ResultCallback<String>() {
            @Override
            public void onSuccess(String activatedPlan) {
                progress.setVisibility(View.GONE);
                btnRedeem.setEnabled(true);
                etActivationCode.setText("");
                Toast.makeText(SubscriptionActivity.this,
                        "Selamat! Paket " + activatedPlan + " berhasil diaktifkan.",
                        Toast.LENGTH_LONG).show();
                refreshState();
            }

            @Override
            public void onError(String message) {
                progress.setVisibility(View.GONE);
                btnRedeem.setEnabled(true);
                Toast.makeText(SubscriptionActivity.this, message, Toast.LENGTH_LONG).show();
            }
        });
    }
}
