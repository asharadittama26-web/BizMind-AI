package com.swu.bizmindai.fragments;

import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Bundle;
import android.text.InputType;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.fragment.app.Fragment;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.swu.bizmindai.MainActivity;
import com.swu.bizmindai.PosActivity;
import com.swu.bizmindai.PosCenterActivity;
import com.swu.bizmindai.R;
import com.swu.bizmindai.data.BizUtils;
import com.swu.bizmindai.data.BusinessRepository;
import com.swu.bizmindai.data.ResultCallback;
import com.swu.bizmindai.data.UserRepository;
import com.swu.bizmindai.models.BusinessRecord;
import com.swu.bizmindai.models.UserProfile;
import com.swu.bizmindai.security.LocalSettings;
import com.swu.bizmindai.security.OwnerPinHelper;
import com.swu.bizmindai.views.BizLineChartView;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class HomeFragment extends Fragment {

    private LocalSettings settings;
    private TextView tvGreeting;
    private TextView tvBusinessName;
    private TextView tvPlanBadge;
    private TextView tvPeriodInfo;
    private TextView tvTotalRevenue;
    private TextView tvGrowth;
    private TextView tvTotalExpenses;
    private TextView tvTotalProfit;
    private TextView tvMargin;
    private TextView tvTargetProgressText;
    private ProgressBar progressTarget;
    private TextView tvBepDailyInfo;
    private TextView tvInsight;
    private TextView tvHistoryTitle;
    private MaterialCardView cardEmpty;
    private MaterialCardView cardChart;
    private MaterialCardView cardInsight;
    private BizLineChartView chart;
    private LinearLayout containerHistory;
    private ProgressBar progress;

    private int currentCount = 0;
    private List<BusinessRecord> cachedRecords = new ArrayList<>();

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        View v = inflater.inflate(R.layout.fragment_home, container, false);

        settings = new LocalSettings(requireContext());
        tvGreeting = v.findViewById(R.id.tvGreeting);
        tvBusinessName = v.findViewById(R.id.tvBusinessName);
        tvPlanBadge = v.findViewById(R.id.tvPlanBadge);
        tvPeriodInfo = v.findViewById(R.id.tvPeriodInfo);
        tvTotalRevenue = v.findViewById(R.id.tvTotalRevenue);
        tvGrowth = v.findViewById(R.id.tvGrowth);
        tvTotalExpenses = v.findViewById(R.id.tvTotalExpenses);
        tvTotalProfit = v.findViewById(R.id.tvTotalProfit);
        tvMargin = v.findViewById(R.id.tvMargin);
        tvTargetProgressText = v.findViewById(R.id.tvTargetProgressText);
        progressTarget = v.findViewById(R.id.progressTarget);
        tvBepDailyInfo = v.findViewById(R.id.tvBepDailyInfo);
        tvInsight = v.findViewById(R.id.tvInsight);
        tvHistoryTitle = v.findViewById(R.id.tvHistoryTitle);
        cardEmpty = v.findViewById(R.id.cardEmpty);
        cardChart = v.findViewById(R.id.cardChart);
        cardInsight = v.findViewById(R.id.cardInsight);
        chart = v.findViewById(R.id.chart);
        containerHistory = v.findViewById(R.id.containerHistory);
        progress = v.findViewById(R.id.progress);

        TextView btnSetTarget = v.findViewById(R.id.btnSetTarget);
        MaterialButton btnAddFirst = v.findViewById(R.id.btnAddFirst);
        View quickAdd = v.findViewById(R.id.quickAdd);
        View quickAnalysis = v.findViewById(R.id.quickAnalysis);
        View quickAi = v.findViewById(R.id.quickAi);
        View quickSimulator = v.findViewById(R.id.quickSimulator);

        btnSetTarget.setOnClickListener(view -> showSetTargetDialog());
        btnAddFirst.setOnClickListener(view -> showRecordDialog(null));
        quickAdd.setOnClickListener(view -> showInputChoiceDialog());
        quickAnalysis.setOnClickListener(view -> switchTab(R.id.nav_analysis));
        quickAi.setOnClickListener(view -> switchTab(R.id.nav_ai));
        quickSimulator.setOnClickListener(view -> {
            if (getActivity() instanceof MainActivity) {
                ((MainActivity) getActivity()).openSimulatorFragment();
            }
        });

        return v;
    }

    @Override
    public void onResume() {
        super.onResume();
        loadHomeData();
    }

    private void showSetTargetDialog() {
        if (UserRepository.get().user() == null) return;
        String uid = UserRepository.get().user().getUid();
        EditText et = new EditText(requireContext());
        et.setInputType(InputType.TYPE_CLASS_NUMBER);
        et.setHint("Target Omzet Bulanan (contoh: 30000000)");
        long curr = settings.getMonthlyTarget(uid);
        if (curr > 0) et.setText(String.valueOf(curr));
        int pad = (int) (18 * getResources().getDisplayMetrics().density);
        LinearLayout box = new LinearLayout(requireContext());
        box.setPadding(pad, pad / 2, pad, 0);
        box.addView(et, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        new AlertDialog.Builder(requireContext())
                .setTitle("Target Omzet Bulanan")
                .setMessage("Masukkan target pendapatan bulanan agar BizMind AI menghitung progres & target harian otomatis.")
                .setView(box)
                .setPositiveButton("Simpan Target", (d, w) -> {
                    long val = parseLongSafe(et.getText().toString());
                    settings.setMonthlyTarget(uid, val);
                    renderRecords(cachedRecords);
                })
                .setNegativeButton("Batal", null)
                .show();
    }

    private void showInputChoiceDialog() {
        UserProfile p = UserRepository.get().cached();
        String type = p != null ? p.getEffectiveBusinessType() : UserProfile.TYPE_RETAIL;
        String posLabel;
        if (UserProfile.TYPE_FNB.equals(type)) {
            posLabel = "Buka POS Coffee Shop & F&B (Meja, Menu & Open Bill)";
        } else if (UserProfile.TYPE_SERVICE.equals(type)) {
            posLabel = "Buka POS Layanan & Jasa (Antrian & Tiket Kerja)";
        } else {
            posLabel = "Buka POS Kasir Retail (Scan Multi-Barcode & Stok)";
        }
        String[] choices = {
                posLabel,
                "Riwayat Nota, Tutup Kasir & Buku Kasbon",
                "Input Rekap Keuangan Periode Manual"
        };
        new AlertDialog.Builder(requireContext())
                .setTitle("Menu Operasional & Input Data")
                .setItems(choices, (d, which) -> {
                    if (which == 0) {
                        startActivity(new Intent(requireContext(), PosActivity.class));
                    } else if (which == 1) {
                        startActivity(new Intent(requireContext(), PosCenterActivity.class));
                    } else {
                        showRecordDialog(null);
                    }
                })
                .show();
    }

    private void switchTab(int menuId) {
        if (getActivity() instanceof MainActivity) {
            ((MainActivity) getActivity()).selectTab(menuId);
        }
    }

    private void loadHomeData() {
        progress.setVisibility(View.VISIBLE);
        UserRepository.get().loadProfile(new ResultCallback<UserProfile>() {
            @Override
            public void onSuccess(UserProfile profile) {
                if (!isAdded()) return;
                renderHeader(profile);
                loadRecords();
            }

            @Override
            public void onError(String message) {
                if (!isAdded()) return;
                loadRecords();
            }
        });
    }

    private void renderHeader(UserProfile p) {
        if (p == null) return;
        String first = p.getFirstName();
        tvGreeting.setText("Halo, " + (first.isEmpty() ? "Pemilik Usaha" : first));
        String bName = p.businessName != null && !p.businessName.isEmpty() ? p.businessName : "UMKM Indonesia";
        tvBusinessName.setText(bName + " • " + UserProfile.businessTypeShortBadge(p.getEffectiveBusinessType()));
        tvPlanBadge.setText(p.getEffectivePlan());
    }

    private void loadRecords() {
        BusinessRepository.get().loadRecords(new ResultCallback<List<BusinessRecord>>() {
            @Override
            public void onSuccess(List<BusinessRecord> list) {
                if (!isAdded()) return;
                progress.setVisibility(View.GONE);
                cachedRecords = list != null ? list : new ArrayList<>();
                renderRecords(cachedRecords);
            }

            @Override
            public void onError(String message) {
                if (!isAdded()) return;
                progress.setVisibility(View.GONE);
                Toast.makeText(requireContext(), message, Toast.LENGTH_SHORT).show();
            }
        });
    }

    private void renderTargetAndBep(long totalRev, long totalVar, long totalFix, long totalDisc) {
        String uid = UserRepository.get().user() != null ? UserRepository.get().user().getUid() : "";
        long target = settings.getMonthlyTarget(uid);
        if (target > 0) {
            int pct = (int) Math.min(100, Math.round(totalRev * 100.0 / target));
            long dailyTarget = Math.round(target / 30.0);
            tvTargetProgressText.setText("Tercapai " + pct + "% (" + BizUtils.rupiahShort(totalRev)
                    + " dari " + BizUtils.rupiahShort(target) + " • ~" + BizUtils.rupiahShort(dailyTarget) + "/hari)");
            progressTarget.setProgress(pct);
        } else {
            tvTargetProgressText.setText("Ketuk 'Atur Target' untuk memantau progres target omzet bulanan.");
            progressTarget.setProgress(0);
        }

        // Kalkulator BEP (Break-Even Point): FixedCost / GrossMarginRatio
        double grossMarginRatio = totalRev > 0
                ? Math.max(0.05, (double) (totalRev - totalVar - totalDisc) / totalRev)
                : 0.45;
        if (totalFix > 0) {
            long bepTotal = Math.round(totalFix / grossMarginRatio);
            long bepDaily = Math.round(bepTotal / 30.0);
            tvBepDailyInfo.setText("Titik Impas (BEP): Minimal omzet " + BizUtils.rupiah(bepTotal)
                    + " (~" + BizUtils.rupiah(bepDaily) + "/hari) untuk menutup biaya tetap & operasional.");
        } else {
            tvBepDailyInfo.setText("Titik Impas (BEP): Catat biaya tetap/operasional harian agar BEP terhitung otomatis.");
        }
    }

    private void renderRecords(List<BusinessRecord> records) {
        currentCount = records != null ? records.size() : 0;

        if (records == null || records.isEmpty()) {
            cardEmpty.setVisibility(View.VISIBLE);
            cardChart.setVisibility(View.GONE);
            cardInsight.setVisibility(View.GONE);
            tvHistoryTitle.setVisibility(View.GONE);
            containerHistory.removeAllViews();

            tvPeriodInfo.setText("Belum ada data periode");
            tvTotalRevenue.setText("Rp 0");
            tvTotalExpenses.setText("Rp 0");
            tvTotalProfit.setText("Rp 0");
            tvMargin.setText("0%");
            tvGrowth.setText("");
            renderTargetAndBep(0, 0, 0, 0);
            return;
        }

        cardEmpty.setVisibility(View.GONE);
        cardChart.setVisibility(View.VISIBLE);
        cardInsight.setVisibility(View.VISIBLE);
        tvHistoryTitle.setVisibility(View.VISIBLE);

        long totalRev = 0, totalVar = 0, totalFix = 0, totalDisc = 0, totalExp = 0;
        List<Float> revSeries = new ArrayList<>();
        List<Float> profSeries = new ArrayList<>();
        List<String> labels = new ArrayList<>();

        int start = Math.max(0, records.size() - 5);
        for (int i = 0; i < records.size(); i++) {
            BusinessRecord r = records.get(i);
            totalRev += r.revenue;
            totalVar += r.variableCost;
            totalFix += r.fixedCost;
            totalDisc += r.discountAmount;
            totalExp += r.getTotalExpenses();
            if (i >= start) {
                revSeries.add(r.revenue / 1_000_000f);
                profSeries.add(r.getProfit() / 1_000_000f);
                labels.add("P" + (i + 1));
            }
        }

        renderTargetAndBep(totalRev, totalVar, totalFix, totalDisc);

        long totalProfit = totalRev - totalExp;
        double margin = totalRev > 0 ? (totalProfit * 100.0 / totalRev) : 0.0;

        tvPeriodInfo.setText(records.size() + " periode tercatat (Ketuk riwayat untuk Edit)");
        tvTotalRevenue.setText(BizUtils.rupiah(totalRev));
        tvTotalExpenses.setText(BizUtils.rupiahShort(totalExp));
        tvTotalProfit.setText(BizUtils.rupiahShort(totalProfit));
        tvMargin.setText(String.format(Locale.US, "%.1f%%", margin));

        if (records.size() >= 2) {
            BusinessRecord prev = records.get(records.size() - 2);
            BusinessRecord last = records.get(records.size() - 1);
            if (prev.revenue > 0) {
                double g = (last.revenue - prev.revenue) * 100.0 / prev.revenue;
                tvGrowth.setText(String.format(Locale.US, "%s%.0f%%", g >= 0 ? "↑ " : "↓ ", Math.abs(g)));
            } else {
                tvGrowth.setText("");
            }
        } else {
            tvGrowth.setText("");
        }

        chart.setChartData(revSeries, profSeries, labels);

        BusinessRecord latest = records.get(records.size() - 1);
        tvInsight.setText("Periode terakhir (" + latest.periodLabel + ") mencatat laba " +
                BizUtils.rupiah(latest.getProfit()) + " dengan margin " +
                String.format(Locale.US, "%.1f%%.", latest.getMarginPercent()));

        containerHistory.removeAllViews();
        int pad = (int) (14 * getResources().getDisplayMetrics().density);
        for (int i = records.size() - 1; i >= 0; i--) {
            BusinessRecord r = records.get(i);
            LinearLayout item = new LinearLayout(requireContext());
            item.setOrientation(LinearLayout.VERTICAL);
            item.setBackgroundResource(R.drawable.bg_white_round);
            item.setPadding(pad, pad, pad, pad);

            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
            );
            lp.bottomMargin = (int) (10 * getResources().getDisplayMetrics().density);
            item.setLayoutParams(lp);

            TextView title = new TextView(requireContext());
            title.setText(r.periodLabel + "  •  Margin " + String.format(Locale.US, "%.1f%%", r.getMarginPercent()) + "  [Edit]");
            title.setTextColor(Color.parseColor("#0F172A"));
            title.setTextSize(14f);
            title.setTypeface(null, Typeface.BOLD);

            TextView metrics = new TextView(requireContext());
            metrics.setText("Pendapatan: " + BizUtils.rupiah(r.revenue) +
                    "  |  Laba: " + BizUtils.rupiah(r.getProfit()));
            metrics.setTextColor(Color.parseColor("#1D4ED8"));
            metrics.setTextSize(12.5f);
            metrics.setPadding(0, 4, 0, 2);

            TextView sub = new TextView(requireContext());
            sub.setText("Biaya: " + BizUtils.rupiah(r.getTotalExpenses()) +
                    (r.note != null && !r.note.isEmpty() ? " • " + r.note : ""));
            sub.setTextColor(Color.parseColor("#64748B"));
            sub.setTextSize(11.5f);

            item.addView(title);
            item.addView(metrics);
            item.addView(sub);

            item.setOnClickListener(v -> OwnerPinHelper.guard(requireContext(), "Edit Data Keuangan", () -> showRecordDialog(r)));
            item.setOnLongClickListener(v -> {
                OwnerPinHelper.guard(requireContext(), "Hapus Data Keuangan", () -> confirmDeleteRecord(r));
                return true;
            });

            containerHistory.addView(item);
        }
    }

    private void confirmDeleteRecord(BusinessRecord r) {
        new AlertDialog.Builder(requireContext())
                .setTitle("Hapus Data Periode")
                .setMessage("Hapus data " + r.periodLabel + "?")
                .setPositiveButton("Hapus", (d, w) -> BusinessRepository.get().deleteRecord(r.id, new ResultCallback<Void>() {
                    @Override
                    public void onSuccess(Void result) {
                        loadRecords();
                    }

                    @Override
                    public void onError(String message) {
                        Toast.makeText(requireContext(), message, Toast.LENGTH_SHORT).show();
                    }
                }))
                .setNegativeButton("Batal", null)
                .show();
    }

    private void showRecordDialog(BusinessRecord existing) {
        LinearLayout layout = new LinearLayout(requireContext());
        layout.setOrientation(LinearLayout.VERTICAL);
        int pad = (int) (18 * getResources().getDisplayMetrics().density);
        layout.setPadding(pad, pad, pad, pad);

        EditText etPeriod = new EditText(requireContext());
        etPeriod.setHint("Nama Periode (contoh: Bulan " + (currentCount + 1) + ")");
        etPeriod.setText(existing != null ? existing.periodLabel : ("Periode " + (currentCount + 1)));
        layout.addView(etPeriod);

        EditText etRevenue = new EditText(requireContext());
        etRevenue.setHint("Pendapatan / Omzet (Rp)");
        etRevenue.setInputType(InputType.TYPE_CLASS_NUMBER);
        if (existing != null) etRevenue.setText(String.valueOf(existing.revenue));
        layout.addView(etRevenue);

        EditText etVarCost = new EditText(requireContext());
        etVarCost.setHint("Biaya Variabel / HPP Bahan Baku (Rp)");
        etVarCost.setInputType(InputType.TYPE_CLASS_NUMBER);
        if (existing != null) etVarCost.setText(String.valueOf(existing.variableCost));
        layout.addView(etVarCost);

        EditText etFixCost = new EditText(requireContext());
        etFixCost.setHint("Biaya Tetap / Sewa, Listrik & Gaji (Rp)");
        etFixCost.setInputType(InputType.TYPE_CLASS_NUMBER);
        if (existing != null) etFixCost.setText(String.valueOf(existing.fixedCost));
        layout.addView(etFixCost);

        EditText etDiscount = new EditText(requireContext());
        etDiscount.setHint("Total Diskon / Promo (Rp, isi 0 jika tidak ada)");
        etDiscount.setInputType(InputType.TYPE_CLASS_NUMBER);
        if (existing != null) etDiscount.setText(String.valueOf(existing.discountAmount));
        layout.addView(etDiscount);

        EditText etNote = new EditText(requireContext());
        etNote.setHint("Catatan singkat (opsional)");
        if (existing != null && existing.note != null) etNote.setText(existing.note);
        layout.addView(etNote);

        AlertDialog.Builder builder = new AlertDialog.Builder(requireContext())
                .setTitle(existing == null ? "Input Data Keuangan Usaha" : "Edit Data Periode")
                .setView(layout)
                .setPositiveButton("Simpan", (dialog, which) -> {
                    String period = etPeriod.getText().toString().trim();
                    long rev = parseLongSafe(etRevenue.getText().toString());
                    long varC = parseLongSafe(etVarCost.getText().toString());
                    long fixC = parseLongSafe(etFixCost.getText().toString());
                    long disc = parseLongSafe(etDiscount.getText().toString());
                    String note = etNote.getText().toString().trim();

                    if (period.isEmpty()) {
                        Toast.makeText(requireContext(), "Nama periode wajib diisi.", Toast.LENGTH_SHORT).show();
                        return;
                    }

                    progress.setVisibility(View.VISIBLE);
                    if (existing != null) {
                        existing.periodLabel = period;
                        existing.revenue = rev;
                        existing.variableCost = varC;
                        existing.fixedCost = fixC;
                        existing.discountAmount = disc;
                        existing.note = note;
                        BusinessRepository.get().updateRecord(existing, new ResultCallback<Void>() {
                            @Override
                            public void onSuccess(Void result) {
                                loadRecords();
                                Toast.makeText(requireContext(), "Data berhasil diperbarui!", Toast.LENGTH_SHORT).show();
                            }

                            @Override
                            public void onError(String message) {
                                progress.setVisibility(View.GONE);
                                Toast.makeText(requireContext(), message, Toast.LENGTH_LONG).show();
                            }
                        });
                    } else {
                        BusinessRecord r = new BusinessRecord(period, rev, varC, fixC, disc, note);
                        BusinessRepository.get().addRecord(r, new ResultCallback<Void>() {
                            @Override
                            public void onSuccess(Void result) {
                                loadRecords();
                                Toast.makeText(requireContext(), "Data berhasil disimpan!", Toast.LENGTH_SHORT).show();
                            }

                            @Override
                            public void onError(String message) {
                                progress.setVisibility(View.GONE);
                                Toast.makeText(requireContext(), message, Toast.LENGTH_LONG).show();
                            }
                        });
                    }
                })
                .setNegativeButton("Batal", null);

        if (existing != null) {
            builder.setNeutralButton("Hapus", (d, w) -> confirmDeleteRecord(existing));
        }

        builder.show();
    }

    private long parseLongSafe(String raw) {
        String clean = raw == null ? "" : raw.replaceAll("[^0-9]", "");
        return clean.isEmpty() ? 0L : Long.parseLong(clean);
    }
}
