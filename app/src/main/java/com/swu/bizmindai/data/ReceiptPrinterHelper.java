package com.swu.bizmindai.data;

import android.Manifest;
import android.annotation.SuppressLint;
import android.app.Activity;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothSocket;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.graphics.pdf.PdfDocument;
import android.os.Build;
import android.os.Bundle;
import android.os.CancellationSignal;
import android.os.ParcelFileDescriptor;
import android.print.PageRange;
import android.print.PrintAttributes;
import android.print.PrintDocumentAdapter;
import android.print.PrintDocumentInfo;
import android.print.PrintManager;
import android.print.pdf.PrintedPdfDocument;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;

import com.swu.bizmindai.models.PosSale;
import com.swu.bizmindai.models.UserProfile;

import java.io.ByteArrayOutputStream;
import java.io.FileOutputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

/**
 * Mesin Cetak Struk Kasir Lengkap (Bluetooth ESC/POS 58mm, Android System Print / PDF, & WhatsApp).
 * Mendukung rincian Pajak PPN/PB1, Service Charge, status Kasbon/DP (Sisa Piutang), dan watermark VOID.
 */
public class ReceiptPrinterHelper {

    public static final int REQ_BLUETOOTH_PERMISSION = 4102;
    private static final UUID SPP_UUID = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB");
    private static final int THERMAL_WIDTH = 32;

    public static class ReceiptLine {
        public final String name;
        public final int qty;
        public final long unitPrice;

        public ReceiptLine(String name, int qty, long unitPrice) {
            this.name = name;
            this.qty = qty;
            this.unitPrice = unitPrice;
        }

        public long lineTotal() {
            return unitPrice * qty;
        }
    }

    public static class ReceiptData {
        public String invoiceNo;
        public String businessName;
        public String businessType;
        public String cashiersName;
        public String timestamp;
        public String orderContext;
        public String customerName;
        public String customerPhone;
        public String status = PosSale.STATUS_PAID;
        public String voidReason;
        public List<ReceiptLine> lines = new ArrayList<>();
        public long subtotal;
        public long discount;
        public long serviceCharge;
        public double servicePercent;
        public long tax;
        public double taxPercent;
        public long grandTotal;
        public String paymentMethod;
        public long cashPaid;
        public long changeAmount;
        public long amountPaid;
        public long outstanding;

        public String sectorHeaderTag() {
            if (PosSale.STATUS_VOID.equals(status)) return "*** NOTA DIBATALKAN (VOID) ***";
            if (PosSale.STATUS_KASBON.equals(status)) return "NOTA KASBON / BELUM LUNAS";
            if (UserProfile.TYPE_FNB.equals(businessType)) return "STRUK PESANAN F&B";
            if (UserProfile.TYPE_SERVICE.equals(businessType)) return "NOTA LAYANAN JASA";
            return "STRUK BELANJA RETAIL";
        }

        public String sectorFooterNote() {
            if (PosSale.STATUS_VOID.equals(status)) {
                return "Transaksi ini telah di-VOID.\nStok & pembukuan telah dikoreksi.";
            }
            if (PosSale.STATUS_KASBON.equals(status)) {
                return "Harap simpan bukti kasbon ini.\nTerima kasih atas kerjasamanya.";
            }
            if (UserProfile.TYPE_FNB.equals(businessType)) {
                return "Selamat menikmati hidangan Anda!\nTerima kasih telah berkunjung.";
            }
            if (UserProfile.TYPE_SERVICE.equals(businessType)) {
                return "Simpan nota ini sebagai bukti\nlayanan & garansi pengerjaan.";
            }
            return "Terima kasih telah berbelanja!\nBarang yang dibeli telah dicek.";
        }
    }

    /** Konversi langsung dari PosSale (dipakai saat selesai bayar maupun cetak ulang dari Riwayat/Kasbon). */
    public static ReceiptData fromPosSale(UserProfile profile, PosSale sale) {
        ReceiptData d = new ReceiptData();
        d.invoiceNo = sale.invoiceNo != null ? sale.invoiceNo : "INV-POS";
        d.timestamp = new SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.US)
                .format(new Date(sale.timestamp > 0 ? sale.timestamp : System.currentTimeMillis()));
        d.businessType = sale.businessType != null
                ? sale.businessType
                : (profile != null ? profile.getEffectiveBusinessType() : UserProfile.TYPE_RETAIL);
        d.businessName = (profile != null && profile.businessName != null && !profile.businessName.trim().isEmpty())
                ? profile.businessName.trim() : "BizMind UMKM";
        d.cashiersName = (sale.cashierName != null && !sale.cashierName.isEmpty())
                ? sale.cashierName
                : ((profile != null && !profile.getFirstName().isEmpty()) ? profile.getFirstName() : "Kasir");
        d.orderContext = sale.orderContext != null ? sale.orderContext : "";
        d.customerName = sale.customerName != null ? sale.customerName : "";
        d.customerPhone = sale.customerPhone != null ? sale.customerPhone : "";
        d.status = sale.status != null ? sale.status : PosSale.STATUS_PAID;
        d.voidReason = sale.voidReason != null ? sale.voidReason : "";
        d.subtotal = sale.subtotal;
        d.discount = sale.discount;
        d.serviceCharge = sale.serviceCharge;
        d.servicePercent = sale.servicePercent;
        d.tax = sale.tax;
        d.taxPercent = sale.taxPercent;
        d.grandTotal = sale.grandTotal;
        d.paymentMethod = sale.paymentMethod != null ? sale.paymentMethod : PosSale.METHOD_CASH;
        d.cashPaid = sale.cashPaid;
        d.changeAmount = sale.changeAmount;
        d.amountPaid = sale.amountPaid;
        d.outstanding = sale.getOutstanding();

        if (sale.items != null) {
            for (PosSale.Item it : sale.items) {
                d.lines.add(new ReceiptLine(it.name, it.qty, it.sellPrice));
            }
        }
        return d;
    }

    public static String formatMonospaceReceipt(ReceiptData d) {
        StringBuilder sb = new StringBuilder();
        String sepDash = repeat('-', THERMAL_WIDTH);
        String sepEq = repeat('=', THERMAL_WIDTH);

        sb.append(centerText(d.businessName.toUpperCase(Locale.ROOT), THERMAL_WIDTH)).append("\n");
        sb.append(centerText(d.sectorHeaderTag(), THERMAL_WIDTH)).append("\n");
        sb.append(sepEq).append("\n");
        sb.append(twoCol("No", d.invoiceNo)).append("\n");
        sb.append(twoCol("Waktu", d.timestamp)).append("\n");
        sb.append(twoCol("Kasir", d.cashiersName)).append("\n");

        if (d.customerName != null && !d.customerName.isEmpty()) {
            sb.append(twoCol("Pelanggan", d.customerName)).append("\n");
        }
        if (d.orderContext != null && !d.orderContext.isEmpty()) {
            sb.append(sepDash).append("\n");
            for (String wrapped : wrapText(d.orderContext, THERMAL_WIDTH)) {
                sb.append(wrapped).append("\n");
            }
        }

        sb.append(sepDash).append("\n");
        for (ReceiptLine line : d.lines) {
            sb.append(truncate(line.name, THERMAL_WIDTH)).append("\n");
            String leftQty = "  " + line.qty + " x " + shortNum(line.unitPrice);
            sb.append(twoCol(leftQty, shortNum(line.lineTotal()))).append("\n");
        }
        sb.append(sepDash).append("\n");

        sb.append(twoCol("Subtotal", BizUtils.rupiah(d.subtotal))).append("\n");
        if (d.discount > 0) {
            sb.append(twoCol("Diskon", "-" + BizUtils.rupiah(d.discount))).append("\n");
        }
        if (d.serviceCharge > 0) {
            sb.append(twoCol(String.format(Locale.US, "Layanan (%.0f%%)", d.servicePercent),
                    BizUtils.rupiah(d.serviceCharge))).append("\n");
        }
        if (d.tax > 0) {
            sb.append(twoCol(String.format(Locale.US, "Pajak (%.0f%%)", d.taxPercent),
                    BizUtils.rupiah(d.tax))).append("\n");
        }

        sb.append(sepEq).append("\n");
        sb.append(twoCol("TOTAL TAGIHAN", BizUtils.rupiah(d.grandTotal))).append("\n");
        sb.append(twoCol("Metode", d.paymentMethod)).append("\n");

        if (PosSale.STATUS_KASBON.equals(d.status)) {
            sb.append(twoCol("DP Dibayar", BizUtils.rupiah(d.amountPaid))).append("\n");
            sb.append(twoCol("SISA KASBON", BizUtils.rupiah(d.outstanding))).append("\n");
        } else if (PosSale.METHOD_CASH.equalsIgnoreCase(d.paymentMethod)) {
            sb.append(twoCol("Tunai", BizUtils.rupiah(d.cashPaid))).append("\n");
            sb.append(twoCol("Kembalian", BizUtils.rupiah(d.changeAmount))).append("\n");
        }

        if (PosSale.STATUS_VOID.equals(d.status) && d.voidReason != null && !d.voidReason.isEmpty()) {
            sb.append(sepDash).append("\n");
            for (String w : wrapText("Alasan Void: " + d.voidReason, THERMAL_WIDTH)) {
                sb.append(w).append("\n");
            }
        }

        sb.append(sepEq).append("\n");
        for (String fLine : d.sectorFooterNote().split("\n")) {
            sb.append(centerText(fLine.trim(), THERMAL_WIDTH)).append("\n");
        }
        return sb.toString();
    }

    @SuppressLint("MissingPermission")
    public static void printBluetoothThermal(Activity activity, ReceiptData data) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            if (ContextCompat.checkSelfPermission(activity, Manifest.permission.BLUETOOTH_CONNECT)
                    != PackageManager.PERMISSION_GRANTED) {
                ActivityCompat.requestPermissions(
                        activity,
                        new String[]{Manifest.permission.BLUETOOTH_CONNECT, Manifest.permission.BLUETOOTH_SCAN},
                        REQ_BLUETOOTH_PERMISSION);
                Toast.makeText(activity, "Izinkan akses Bluetooth lalu tekan Cetak Bluetooth kembali.", Toast.LENGTH_LONG).show();
                return;
            }
        }

        BluetoothAdapter adapter = BluetoothAdapter.getDefaultAdapter();
        if (adapter == null) {
            Toast.makeText(activity, "Perangkat ini tidak mendukung Bluetooth. Membuka Cetak Sistem / PDF.", Toast.LENGTH_LONG).show();
            printSystemOrPdf(activity, data);
            return;
        }

        if (!adapter.isEnabled()) {
            new AlertDialog.Builder(activity)
                    .setTitle("Bluetooth Belum Aktif")
                    .setMessage("Nyalakan Bluetooth HP dan sambungkan ke Printer Thermal 58mm/80mm Anda, atau gunakan Cetak Sistem / Simpan PDF.")
                    .setPositiveButton("Pengaturan Bluetooth", (d, w) ->
                            activity.startActivity(new Intent(android.provider.Settings.ACTION_BLUETOOTH_SETTINGS)))
                    .setNeutralButton("Cetak PDF / Wi-Fi", (d, w) -> printSystemOrPdf(activity, data))
                    .setNegativeButton("Batal", null)
                    .show();
            return;
        }

        Set<BluetoothDevice> bonded = adapter.getBondedDevices();
        if (bonded == null || bonded.isEmpty()) {
            new AlertDialog.Builder(activity)
                    .setTitle("Belum Ada Printer Bluetooth Tersambung")
                    .setMessage("Pair printer kasir Bluetooth di Pengaturan Bluetooth HP terlebih dahulu, atau cetak ke PDF / Printer Wi-Fi sekarang.")
                    .setPositiveButton("Pengaturan Bluetooth", (d, w) ->
                            activity.startActivity(new Intent(android.provider.Settings.ACTION_BLUETOOTH_SETTINGS)))
                    .setNeutralButton("Cetak PDF / Wi-Fi", (d, w) -> printSystemOrPdf(activity, data))
                    .setNegativeButton("Tutup", null)
                    .show();
            return;
        }

        final List<BluetoothDevice> deviceList = new ArrayList<>(bonded);
        String[] labels = new String[deviceList.size()];
        for (int i = 0; i < deviceList.size(); i++) {
            BluetoothDevice dev = deviceList.get(i);
            String devName = dev.getName() != null ? dev.getName() : "Perangkat Bluetooth";
            labels[i] = devName + " (" + dev.getAddress() + ")";
        }

        new AlertDialog.Builder(activity)
                .setTitle("Pilih Printer Thermal Bluetooth")
                .setItems(labels, (d, idx) -> sendEscPosToBluetoothDevice(activity, deviceList.get(idx), data))
                .setNegativeButton("Batal", null)
                .show();
    }

    @SuppressLint("MissingPermission")
    private static void sendEscPosToBluetoothDevice(Activity activity, BluetoothDevice device, ReceiptData data) {
        Toast.makeText(activity, "Menghubungkan ke printer " + device.getName() + "...", Toast.LENGTH_SHORT).show();
        new Thread(() -> {
            BluetoothSocket socket = null;
            try {
                socket = device.createRfcommSocketToServiceRecord(SPP_UUID);
                socket.connect();
                OutputStream os = socket.getOutputStream();
                os.write(buildEscPosBytes(data));
                os.flush();
                Thread.sleep(350);
                activity.runOnUiThread(() ->
                        Toast.makeText(activity, "Struk berhasil dicetak di " + device.getName() + "!", Toast.LENGTH_LONG).show());
            } catch (Exception e) {
                activity.runOnUiThread(() ->
                        Toast.makeText(activity, "Gagal mencetak ke " + device.getName()
                                + ". Pastikan printer menyala & kertas tersedia.", Toast.LENGTH_LONG).show());
            } finally {
                if (socket != null) {
                    try { socket.close(); } catch (Exception ignored) {}
                }
            }
        }).start();
    }

    private static byte[] buildEscPosBytes(ReceiptData d) throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.write(new byte[]{0x1B, 0x40});
        out.write(new byte[]{0x1B, 0x61, 0x00});
        out.write((formatMonospaceReceipt(d) + "\n\n\n").getBytes(StandardCharsets.UTF_8));
        out.write(new byte[]{0x1D, 0x56, 0x42, 0x00});
        return out.toByteArray();
    }

    public static void printSystemOrPdf(Activity activity, ReceiptData data) {
        PrintManager pm = (PrintManager) activity.getSystemService(Context.PRINT_SERVICE);
        if (pm == null) {
            Toast.makeText(activity, "Layanan cetak sistem tidak tersedia.", Toast.LENGTH_SHORT).show();
            return;
        }

        final String[] monoLines = formatMonospaceReceipt(data).split("\n");
        String jobName = "Struk_" + data.invoiceNo;

        PrintAttributes attrs = new PrintAttributes.Builder()
                .setMediaSize(PrintAttributes.MediaSize.ISO_A6)
                .setColorMode(PrintAttributes.COLOR_MODE_MONOCHROME)
                .setMinMargins(PrintAttributes.Margins.NO_MARGINS)
                .build();

        pm.print(jobName, new PrintDocumentAdapter() {
            private PrintAttributes printAttributes;

            @Override
            public void onLayout(PrintAttributes oldAttributes, PrintAttributes newAttributes,
                                 CancellationSignal cancellationSignal,
                                 LayoutResultCallback callback, Bundle extras) {
                this.printAttributes = newAttributes;
                if (cancellationSignal.isCanceled()) {
                    callback.onLayoutCancelled();
                    return;
                }
                PrintDocumentInfo info = new PrintDocumentInfo.Builder(jobName + ".pdf")
                        .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
                        .setPageCount(1)
                        .build();
                callback.onLayoutFinished(info, true);
            }

            @Override
            public void onWrite(PageRange[] pages, ParcelFileDescriptor destination,
                                CancellationSignal cancellationSignal,
                                WriteResultCallback callback) {
                PrintedPdfDocument pdf = new PrintedPdfDocument(activity, printAttributes);
                try {
                    PdfDocument.Page page = pdf.startPage(0);
                    Canvas canvas = page.getCanvas();

                    int pageW = canvas.getWidth();
                    Paint cardBg = new Paint(Paint.ANTI_ALIAS_FLAG);
                    cardBg.setColor(Color.WHITE);
                    canvas.drawRect(0, 0, pageW, canvas.getHeight(), cardBg);

                    Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
                    textPaint.setTypeface(Typeface.MONOSPACE);
                    textPaint.setColor(Color.parseColor("#0F172A"));

                    float marginX = pageW * 0.08f;
                    float usableW = pageW - (marginX * 2f);
                    float charSize = Math.min(12.5f, (usableW / 32f) * 1.55f);
                    textPaint.setTextSize(charSize);

                    float y = 34f;
                    float lineStep = charSize * 1.45f;

                    for (int i = 0; i < monoLines.length; i++) {
                        String ln = monoLines[i];
                        boolean boldLine = (i <= 1) || ln.startsWith("TOTAL") || ln.startsWith("SISA KASBON");
                        textPaint.setTypeface(Typeface.create(Typeface.MONOSPACE,
                                boldLine ? Typeface.BOLD : Typeface.NORMAL));
                        canvas.drawText(ln, marginX, y, textPaint);
                        y += lineStep;
                    }

                    pdf.finishPage(page);
                    try (FileOutputStream fos = new FileOutputStream(destination.getFileDescriptor())) {
                        pdf.writeTo(fos);
                    }
                    callback.onWriteFinished(new PageRange[]{PageRange.ALL_PAGES});
                } catch (Exception e) {
                    callback.onWriteFailed(e.getMessage());
                } finally {
                    pdf.close();
                }
            }
        }, attrs);
    }

    public static void shareDigitalReceipt(Activity activity, ReceiptData data) {
        String text = formatMonospaceReceipt(data);
        Intent send = new Intent(Intent.ACTION_SEND);
        send.setType("text/plain");
        send.putExtra(Intent.EXTRA_SUBJECT, "Struk " + data.businessName + " (" + data.invoiceNo + ")");
        send.putExtra(Intent.EXTRA_TEXT, "```\n" + text + "```");
        activity.startActivity(Intent.createChooser(send, "Kirim / Bagikan Struk"));
    }

    private static String repeat(char c, int count) {
        StringBuilder sb = new StringBuilder(count);
        for (int i = 0; i < count; i++) sb.append(c);
        return sb.toString();
    }

    private static String truncate(String s, int max) {
        if (s == null) return "";
        return s.length() <= max ? s : s.substring(0, max - 1) + "…";
    }

    private static String centerText(String s, int width) {
        if (s == null) return "";
        String clean = s.length() > width ? s.substring(0, width) : s;
        int padLeft = Math.max(0, (width - clean.length()) / 2);
        return repeat(' ', padLeft) + clean;
    }

    private static String twoCol(String left, String right) {
        String l = left == null ? "" : left;
        String r = right == null ? "" : right;
        int maxLeft = Math.max(4, THERMAL_WIDTH - r.length() - 1);
        if (l.length() > maxLeft) l = l.substring(0, maxLeft);
        int spaces = Math.max(1, THERMAL_WIDTH - l.length() - r.length());
        return l + repeat(' ', spaces) + r;
    }

    private static List<String> wrapText(String text, int width) {
        List<String> lines = new ArrayList<>();
        if (text == null || text.isEmpty()) return lines;
        String remaining = text.trim();
        while (remaining.length() > width) {
            int splitAt = remaining.lastIndexOf(' ', width);
            if (splitAt <= 0) splitAt = width;
            lines.add(remaining.substring(0, splitAt).trim());
            remaining = remaining.substring(splitAt).trim();
        }
        if (!remaining.isEmpty()) lines.add(remaining);
        return lines;
    }

    private static String shortNum(long val) {
        return String.format(Locale.US, "%,d", val).replace(',', '.');
    }
}
