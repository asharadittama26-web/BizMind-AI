package com.swu.bizmindai.fragments;

import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

import com.google.android.material.button.MaterialButton;
import com.swu.bizmindai.R;
import com.swu.bizmindai.data.BizUtils;
import com.swu.bizmindai.data.BusinessRepository;
import com.swu.bizmindai.data.CsvExporter;
import com.swu.bizmindai.data.PdfReportExporter;
import com.swu.bizmindai.data.ProductInsights;
import com.swu.bizmindai.data.ResultCallback;
import com.swu.bizmindai.data.UserRepository;
import com.swu.bizmindai.models.BusinessRecord;
import com.swu.bizmindai.models.PosSale;
import com.swu.bizmindai.models.Product;
import com.swu.bizmindai.models.UserProfile;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class AnalysisFragment extends Fragment {

    private TextView tvHealthTitle;
    private TextView tvHealthSummary;
    private TextView tvHealthScore;
    private TextView tvEmpty;
    private LinearLayout containerFindings;
    private ProgressBar progress;

    private List<BusinessRecord> latestRecords = new ArrayList<>();
    private List<PosSale> latestSales = new ArrayList<>();
    private List<Product> latestProducts = new ArrayList<>();

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        View v = inflater.inflate(R.layout.fragment_analysis, container, false);

        tvHealthTitle = v.findViewById(R.id.tvHealthTitle);
        tvHealthSummary = v.findViewById(R.id.tvHealthSummary);
        tvHealthScore = v.findViewById(R.id.tvHealthScore);
        tvEmpty = v.findViewById(R.id.tvEmpty);
        containerFindings = v.findViewById(R.id.containerFindings);
        progress = v.findViewById(R.id.progress);
        MaterialButton btnExportPdf = v.findViewById(R.id.btnExportPdf);
        MaterialButton btnExportCsv = v.findViewById(R.id.btnExportCsv);

        btnExportPdf.setOnClickListener(view ->
                PdfReportExporter.exportAndShare(requireContext(), UserRepository.get().cached(), latestRecords));

        btnExportCsv.setOnClickListener(view ->
                CsvExporter.exportAndShare(requireContext(), UserRepository.get().cached(), latestRecords, latestSales));

        loadAnalysis();
        return v;
    }

    private void loadAnalysis() {
        progress.setVisibility(View.VISIBLE);
        BusinessRepository.get().loadProducts(new ResultCallback<List<Product>>() {
            @Override
            public void onSuccess(List<Product> prods) {
                latestProducts = prods != null ? prods : new ArrayList<>();
            }
            @Override public void onError(String message) {}
        });

        BusinessRepository.get().loadRecentSales(200, new ResultCallback<List<PosSale>>() {
            @Override
            public void onSuccess(List<PosSale> sales) {
                latestSales = sales != null ? sales : new ArrayList<>();
            }
            @Override public void onError(String message) {}
        });

        BusinessRepository.get().loadRecords(new ResultCallback<List<BusinessRecord>>() {
            @Override
            public void onSuccess(List<BusinessRecord> records) {
                if (!isAdded()) return;
                latestRecords = records != null ? records : new ArrayList<>();
                BusinessRepository.get().loadDecisions(new ResultCallback<List<String>>() {
                    @Override
                    public void onSuccess(List<String> decisions) {
                        if (!isAdded()) return;
                        progress.setVisibility(View.GONE);
                        renderAnalysis(latestRecords, decisions);
                    }

                    @Override
                    public void onError(String message) {
                        if (!isAdded()) return;
                        progress.setVisibility(View.GONE);
                        renderAnalysis(latestRecords, null);
                    }
                });
            }

            @Override
            public void onError(String message) {
                if (!isAdded()) return;
                progress.setVisibility(View.GONE);
                tvEmpty.setVisibility(View.VISIBLE);
            }
        });
    }

    private void renderAnalysis(List<BusinessRecord> records, List<String> decisions) {
        containerFindings.removeAllViews();

        if (records == null || records.isEmpty()) {
            tvEmpty.setVisibility(View.VISIBLE);
            tvHealthTitle.setText("Belum Ada Data");
            tvHealthSummary.setText("Lakukan penjualan di POS Kasir atau input data di Beranda.");
            tvHealthScore.setText("-");
            return;
        }
        tvEmpty.setVisibility(View.GONE);

        long totalRev = 0, totalVar = 0, totalFix = 0, totalDisc = 0;
        for (BusinessRecord r : records) {
            totalRev += r.revenue;
            totalVar += r.variableCost;
            totalFix += r.fixedCost;
            totalDisc += r.discountAmount;
        }
        long totalProfit = totalRev - (totalVar + totalFix + totalDisc);
        double netMargin = totalRev > 0 ? (totalProfit * 100.0 / totalRev) : 0;
        double varRatio = totalRev > 0 ? (totalVar * 100.0 / totalRev) : 0;
        double discRatio = totalRev > 0 ? (totalDisc * 100.0 / totalRev) : 0;

        int score = (int) Math.min(98, Math.max(25, 50 + netMargin));
        tvHealthScore.setText(String.valueOf(score));
        if (netMargin >= 35) {
            tvHealthTitle.setText("Kondisi Bisnis: Sehat & Produktif");
        } else if (netMargin >= 18) {
            tvHealthTitle.setText("Kondisi Bisnis: Cukup Stabil");
        } else {
            tvHealthTitle.setText("Kondisi Bisnis: Perlu Evaluasi Biaya");
        }
        tvHealthSummary.setText(String.format(Locale.US,
                "Margin laba bersih rata-rata %.1f%% dari %d periode data.", netMargin, records.size()));

        // 1. Top Produk Terlaris & Penyumbang Profit (Dari POS)
        List<ProductInsights.Stat> topStats = ProductInsights.aggregate(latestSales);
        if (!topStats.isEmpty()) {
            StringBuilder prodSb = new StringBuilder();
            for (int i = 0; i < Math.min(5, topStats.size()); i++) {
                ProductInsights.Stat st = topStats.get(i);
                prodSb.append(i + 1).append(". ").append(st.name)
                        .append(" — ").append(st.qty).append("x terjual • Laba ")
                        .append(BizUtils.rupiah(st.grossProfit))
                        .append(String.format(Locale.US, " (%.0f%%)\n", st.marginPct()));
            }
            addCard("Produk Terlaris & Penyumbang Laba POS",
                    prodSb.toString().trim(),
                    "Dihitung otomatis dari transaksi nota POS Kasir yang aktif.");
        }

        // 2. Peringatan Stok Menipis
        List<Product> lowList = ProductInsights.lowStock(latestProducts);
        if (!lowList.isEmpty()) {
            StringBuilder lowSb = new StringBuilder();
            for (int i = 0; i < Math.min(6, lowList.size()); i++) {
                Product lp = lowList.get(i);
                lowSb.append("• ").append(lp.name).append(" — sisa stok: ").append(lp.stock).append("\n");
            }
            addCard("Peringatan Inventori & Restok Segera",
                    lowSb.toString().trim(),
                    "Segera lakukan Restok Cepat di menu POS Kasir agar tidak kehilangan penjualan.");
        }

        // 3. Kalkulator BEP (Break-Even Point)
        double grossMarginRatio = totalRev > 0
                ? Math.max(0.05, (double) (totalRev - totalVar - totalDisc) / totalRev)
                : 0.45;
        long bepOmzet = totalFix > 0 ? Math.round(totalFix / grossMarginRatio) : 0L;
        addCard("Kalkulator Titik Impas (Break-Even Point)",
                totalFix > 0
                        ? ("• Total Biaya Tetap & Operasional: " + BizUtils.rupiah(totalFix) + "\n"
                        + "• Gross Margin Ratio Usaha: " + String.format(Locale.US, "%.1f%%", grossMarginRatio * 100) + "\n"
                        + "• Minimal Omzet Impas (BEP): " + BizUtils.rupiah(bepOmzet) + " (~" + BizUtils.rupiah(Math.round(bepOmzet / 30.0)) + "/hari)")
                        : "Catat biaya tetap/operasional harian (listrik, gaji, sewa) di POS atau Beranda untuk melihat angka titik impas (BEP).",
                totalRev >= bepOmzet && bepOmzet > 0
                        ? "Status: Omzet sudah melampaui titik impas (BEP Terlampaui)."
                        : "Gunakan patokan BEP harian sebagai target minimal kasir setiap hari.");

        BusinessRecord first = records.get(0);
        BusinessRecord last = records.get(records.size() - 1);
        double growth = first.revenue > 0 ? ((last.revenue - first.revenue) * 100.0 / first.revenue) : 0;

        addCard("Pola Pertumbuhan & Deteksi Biaya",
                String.format(Locale.US,
                        "• Pertumbuhan Omzet: %+.1f%% (%s → %s)\n" +
                        "• Rasio HPP / Variabel: %.1f%% (%s)\n" +
                        "• Rasio Diskon Promo: %.1f%% (%s)",
                        growth, first.periodLabel, last.periodLabel,
                        varRatio, BizUtils.rupiah(totalVar),
                        discRatio, BizUtils.rupiah(totalDisc)),
                varRatio > 45 || discRatio > 8
                        ? "Peringatan: HPP atau diskon cukup tinggi, evaluasi efisiensi bahan atau batasi diskon langsung."
                        : "Struktur HPP dan diskon berada di zona sehat.");

        UserProfile prof = UserRepository.get().cached();
        String bType = prof != null ? prof.getEffectiveBusinessType() : UserProfile.TYPE_RETAIL;
        StringBuilder recBuilder = new StringBuilder();
        if (totalProfit < 0) {
            recBuilder.append("1. Prioritas Darurat: Usaha rugi bersih. Evaluasi harga jual vs HPP dan tekan biaya operasional.\n");
        } else if (discRatio > 7) {
            recBuilder.append("1. Ganti diskon potongan harga dengan promo paket bundling agar margin terjaga.\n");
        } else {
            recBuilder.append("1. Fokuskan promosi pada 3 item penyumbang laba kotor terbesar di atas.\n");
        }

        if (UserProfile.TYPE_FNB.equals(bType)) {
            recBuilder.append("2. Sektor F&B: Jaga Food Cost resep di 25%–35% dan tawarkan add-on/upsell minuman.\n");
        } else if (UserProfile.TYPE_SERVICE.equals(bType)) {
            recBuilder.append("2. Sektor Jasa: Hubungi kembali pelanggan lama via WhatsApp untuk paket perawatan rutin.\n");
        } else {
            recBuilder.append("2. Sektor Retail: Jaga ketersediaan stok barang fast-moving & gunakan fitur Multi-Barcode.\n");
        }
        recBuilder.append("3. Unduh Laporan PDF atau Excel (CSV) di atas untuk arsip pembukuan resmi.");

        addCard("Rekomendasi Strategis (" + UserProfile.businessTypeShortBadge(bType) + ")",
                recBuilder.toString(),
                "Dihasilkan dari data aktual keuangan & POS usaha Anda.");

        if (decisions != null && !decisions.isEmpty()) {
            StringBuilder sb = new StringBuilder();
            for (String d : decisions) sb.append("• ").append(d).append("\n");
            addCard("Riwayat Skenario Keputusan (Simulator)",
                    sb.toString().trim(),
                    "Disimpan dari menu Simulator Keputusan.");
        }
    }

    private void addCard(String title, String body, String footer) {
        int pad = (int) (16 * getResources().getDisplayMetrics().density);
        LinearLayout card = new LinearLayout(requireContext());
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackgroundResource(R.drawable.bg_white_round);
        card.setPadding(pad, pad, pad, pad);

        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        );
        lp.bottomMargin = (int) (12 * getResources().getDisplayMetrics().density);
        card.setLayoutParams(lp);

        TextView tvTitle = new TextView(requireContext());
        tvTitle.setText(title);
        tvTitle.setTextColor(Color.parseColor("#1D4ED8"));
        tvTitle.setTextSize(14f);
        tvTitle.setTypeface(null, Typeface.BOLD);

        TextView tvBody = new TextView(requireContext());
        tvBody.setText(body);
        tvBody.setTextColor(Color.parseColor("#0F172A"));
        tvBody.setTextSize(13f);
        tvBody.setPadding(0, 8, 0, 8);

        TextView tvFooter = new TextView(requireContext());
        tvFooter.setText(footer);
        tvFooter.setTextColor(Color.parseColor("#64748B"));
        tvFooter.setTextSize(11.5f);

        card.addView(tvTitle);
        card.addView(tvBody);
        card.addView(tvFooter);
        containerFindings.addView(card);
    }
}
