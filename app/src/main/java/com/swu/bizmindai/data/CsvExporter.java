package com.swu.bizmindai.data;

import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.widget.Toast;

import androidx.core.content.FileProvider;

import com.swu.bizmindai.models.BusinessRecord;
import com.swu.bizmindai.models.PosSale;
import com.swu.bizmindai.models.UserProfile;

import java.io.File;
import java.io.FileOutputStream;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/** Export laporan keuangan & riwayat transaksi ke CSV (bisa dibuka di Excel / Google Sheets). */
public final class CsvExporter {

    private CsvExporter() {
    }

    private static String esc(String v) {
        if (v == null) return "";
        String s = v.replace("\"", "\"\"");
        if (s.contains(";") || s.contains("\n") || s.contains("\"")) return "\"" + s + "\"";
        return s;
    }

    public static void exportAndShare(Context context, UserProfile profile,
                                      List<BusinessRecord> records, List<PosSale> sales) {
        if ((records == null || records.isEmpty()) && (sales == null || sales.isEmpty())) {
            Toast.makeText(context, "Belum ada data untuk diekspor.", Toast.LENGTH_SHORT).show();
            return;
        }
        String bizName = (profile != null && profile.businessName != null) ? profile.businessName : "UMKM BizMind";
        SimpleDateFormat df = new SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.US);

        StringBuilder sb = new StringBuilder();
        sb.append('\uFEFF');
        sb.append("LAPORAN BIZMIND AI;").append(esc(bizName)).append(";Dicetak;").append(df.format(new Date())).append("\n\n");

        sb.append("REKAP KEUANGAN PER PERIODE\n");
        sb.append("Periode;Pendapatan;HPP / Biaya Variabel;Biaya Tetap & Operasional;Diskon;Laba Bersih;Margin (%)\n");
        if (records != null) {
            for (BusinessRecord r : records) {
                sb.append(esc(r.periodLabel)).append(';')
                        .append(r.revenue).append(';')
                        .append(r.variableCost).append(';')
                        .append(r.fixedCost).append(';')
                        .append(r.discountAmount).append(';')
                        .append(r.getProfit()).append(';')
                        .append(String.format(Locale.US, "%.1f", r.getMarginPercent()).replace('.', ','))
                        .append('\n');
            }
        }

        sb.append("\nRIWAYAT TRANSAKSI POS\n");
        sb.append("No. Nota;Tanggal;Status;Metode;Pelanggan;Subtotal;Diskon;Biaya Layanan;Pajak;Total;HPP;Rincian Item\n");
        if (sales != null) {
            for (PosSale s : sales) {
                StringBuilder items = new StringBuilder();
                if (s.items != null) {
                    for (int i = 0; i < s.items.size(); i++) {
                        PosSale.Item it = s.items.get(i);
                        if (i > 0) items.append(" | ");
                        items.append(it.name).append(" x").append(it.qty);
                    }
                }
                sb.append(esc(s.invoiceNo)).append(';')
                        .append(df.format(new Date(s.timestamp))).append(';')
                        .append(esc(s.status)).append(';')
                        .append(esc(s.paymentMethod)).append(';')
                        .append(esc(s.customerName)).append(';')
                        .append(s.subtotal).append(';')
                        .append(s.discount).append(';')
                        .append(s.serviceCharge).append(';')
                        .append(s.tax).append(';')
                        .append(s.grandTotal).append(';')
                        .append(s.costTotal).append(';')
                        .append(esc(items.toString()))
                        .append('\n');
            }
        }

        try {
            File dir = new File(context.getCacheDir(), "reports");
            if (!dir.exists()) dir.mkdirs();
            File csv = new File(dir, "Laporan_BizMind_AI.csv");
            try (OutputStreamWriter w = new OutputStreamWriter(new FileOutputStream(csv), StandardCharsets.UTF_8)) {
                w.write(sb.toString());
            }
            Uri uri = FileProvider.getUriForFile(context, context.getPackageName() + ".fileprovider", csv);
            Intent share = new Intent(Intent.ACTION_SEND);
            share.setType("text/csv");
            share.putExtra(Intent.EXTRA_STREAM, uri);
            share.putExtra(Intent.EXTRA_SUBJECT, "Laporan Excel/CSV " + bizName);
            share.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            context.startActivity(Intent.createChooser(share, "Bagikan Laporan Excel (CSV)"));
        } catch (Exception e) {
            Toast.makeText(context, "Gagal membuat CSV: " + e.getMessage(), Toast.LENGTH_LONG).show();
        }
    }
}
