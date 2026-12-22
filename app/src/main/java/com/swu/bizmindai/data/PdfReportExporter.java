package com.swu.bizmindai.data;

import android.content.Context;
import android.content.Intent;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.graphics.pdf.PdfDocument;
import android.net.Uri;
import android.widget.Toast;

import androidx.core.content.FileProvider;

import com.swu.bizmindai.models.BusinessRecord;
import com.swu.bizmindai.models.UserProfile;

import java.io.File;
import java.io.FileOutputStream;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/** Generator Laporan Eksekutif Keuangan PDF 1-Klik menggunakan PdfDocument bawaan Android. */
public final class PdfReportExporter {

    private PdfReportExporter() {}

    public static void exportAndShare(Context context, UserProfile profile, List<BusinessRecord> records) {
        if (records == null || records.isEmpty()) {
            Toast.makeText(context, "Belum ada data keuangan untuk diekspor.", Toast.LENGTH_SHORT).show();
            return;
        }

        PdfDocument doc = new PdfDocument();
        PdfDocument.PageInfo pageInfo = new PdfDocument.PageInfo.Builder(595, 842, 1).create();
        PdfDocument.Page page = doc.startPage(pageInfo);
        Canvas c = page.getCanvas();

        Paint titlePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        titlePaint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));

        Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        textPaint.setColor(Color.parseColor("#0F172A"));
        textPaint.setTextSize(11f);

        Paint boxPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

        // Header Banner
        boxPaint.setColor(Color.parseColor("#1D4ED8"));
        c.drawRect(0, 0, 595, 92, boxPaint);

        titlePaint.setColor(Color.WHITE);
        titlePaint.setTextSize(20f);
        c.drawText("BIZMIND AI — LAPORAN EKSEKUTIF USAHA", 36, 42, titlePaint);

        textPaint.setColor(Color.parseColor("#DBEAFE"));
        textPaint.setTextSize(11f);
        String bizName = (profile != null && profile.businessName != null) ? profile.businessName : "UMKM BizMind";
        String owner = (profile != null && profile.fullName != null) ? profile.fullName : "-";
        String dateStr = new SimpleDateFormat("dd MMMM yyyy HH:mm", new Locale("id", "ID")).format(new Date());
        c.drawText("Usaha: " + bizName + " (" + owner + ")  •  Dicetak: " + dateStr, 36, 68, textPaint);

        long totalRev = 0, totalVar = 0, totalFix = 0, totalDisc = 0;
        for (BusinessRecord r : records) {
            totalRev += r.revenue;
            totalVar += r.variableCost;
            totalFix += r.fixedCost;
            totalDisc += r.discountAmount;
        }
        long totalExp = totalVar + totalFix + totalDisc;
        long totalProfit = totalRev - totalExp;
        double netMargin = totalRev > 0 ? (totalProfit * 100.0 / totalRev) : 0;

        // Summary Box
        boxPaint.setColor(Color.parseColor("#EFF6FF"));
        c.drawRoundRect(36, 112, 559, 220, 12, 12, boxPaint);

        titlePaint.setColor(Color.parseColor("#1E3A8A"));
        titlePaint.setTextSize(13f);
        c.drawText("Ringkasan Akumulasi (" + records.size() + " Periode)", 52, 136, titlePaint);

        textPaint.setColor(Color.parseColor("#0F172A"));
        textPaint.setTextSize(11.5f);
        c.drawText("Total Pendapatan (Omzet) : " + BizUtils.rupiah(totalRev), 52, 158, textPaint);
        c.drawText("Total Pengeluaran & HPP  : " + BizUtils.rupiah(totalExp) +
                " (Diskon: " + BizUtils.rupiah(totalDisc) + ")", 52, 178, textPaint);
        titlePaint.setColor(totalProfit >= 0 ? Color.parseColor("#15803D") : Color.parseColor("#DC2626"));
        c.drawText("Total Laba Bersih        : " + BizUtils.rupiah(totalProfit) +
                String.format(Locale.US, " (Net Margin %.1f%%)", netMargin), 52, 200, titlePaint);

        // Table Header
        int y = 254;
        titlePaint.setColor(Color.parseColor("#0F172A"));
        titlePaint.setTextSize(13f);
        c.drawText("Rincian Per Periode / Rekap Kasir POS", 36, y, titlePaint);

        y += 18;
        boxPaint.setColor(Color.parseColor("#E2E8F0"));
        c.drawRect(36, y, 559, y + 24, boxPaint);
        titlePaint.setTextSize(10.5f);
        c.drawText("Periode", 44, y + 16, titlePaint);
        c.drawText("Pendapatan", 200, y + 16, titlePaint);
        c.drawText("Total Biaya", 320, y + 16, titlePaint);
        c.drawText("Laba Bersih", 440, y + 16, titlePaint);

        y += 38;
        textPaint.setTextSize(10.5f);
        int startIdx = Math.max(0, records.size() - 16);
        for (int i = startIdx; i < records.size(); i++) {
            BusinessRecord r = records.get(i);
            String label = r.periodLabel != null ? r.periodLabel : ("Periode " + (i + 1));
            if (label.length() > 22) label = label.substring(0, 22) + "...";
            c.drawText(label, 44, y, textPaint);
            c.drawText(BizUtils.rupiah(r.revenue), 200, y, textPaint);
            c.drawText(BizUtils.rupiah(r.getTotalExpenses()), 320, y, textPaint);
            c.drawText(BizUtils.rupiah(r.getProfit()), 440, y, textPaint);
            y += 22;
            if (y > 770) break;
        }

        // Footer
        textPaint.setColor(Color.parseColor("#64748B"));
        textPaint.setTextSize(9.5f);
        c.drawText("Dokumen dihasilkan otomatis oleh BizMind AI — Think Smarter. Grow Better.", 36, 816, textPaint);

        doc.finishPage(page);

        try {
            File dir = new File(context.getCacheDir(), "reports");
            if (!dir.exists()) dir.mkdirs();
            File pdfFile = new File(dir, "Laporan_BizMind_AI.pdf");
            try (FileOutputStream fos = new FileOutputStream(pdfFile)) {
                doc.writeTo(fos);
            }
            doc.close();

            Uri uri = FileProvider.getUriForFile(context, context.getPackageName() + ".fileprovider", pdfFile);
            Intent share = new Intent(Intent.ACTION_SEND);
            share.setType("application/pdf");
            share.putExtra(Intent.EXTRA_STREAM, uri);
            share.putExtra(Intent.EXTRA_SUBJECT, "Laporan Keuangan " + bizName);
            share.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            context.startActivity(Intent.createChooser(share, "Bagikan Laporan PDF BizMind AI"));
        } catch (Exception e) {
            doc.close();
            Toast.makeText(context, "Gagal membuat PDF: " + e.getMessage(), Toast.LENGTH_LONG).show();
        }
    }
}
