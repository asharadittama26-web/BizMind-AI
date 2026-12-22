package com.swu.bizmindai;

import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.button.MaterialButton;
import com.swu.bizmindai.data.BizUtils;
import com.swu.bizmindai.data.BusinessRepository;
import com.swu.bizmindai.data.ReceiptPrinterHelper;
import com.swu.bizmindai.data.ResultCallback;
import com.swu.bizmindai.data.UserRepository;
import com.swu.bizmindai.models.Expense;
import com.swu.bizmindai.models.PosSale;
import com.swu.bizmindai.models.Product;
import com.swu.bizmindai.models.UserProfile;
import com.swu.bizmindai.security.LocalSettings;
import com.swu.bizmindai.security.OwnerPinHelper;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Pusat Operasional Kasir 3-in-1:
 * Tab 0: Riwayat Nota Hari Ini (Cetak Ulang Semua Struk & Void Transaksi Otomatis Balik Stok).
 * Tab 1: Rekap Tutup Kasir / Closing Shift (Pisah Uang Fisik Tunai Laci vs QRIS vs Transfer vs Biaya).
 * Tab 2: Buku Kasbon & Piutang Pelanggan (Tagih Sopan via WhatsApp 1-Klik & Tandai Lunas).
 */
public class PosCenterActivity extends AppCompatActivity {

    private LocalSettings settings;
    private TextView tabHistory;
    private TextView tabClosing;
    private TextView tabKasbon;
    private LinearLayout containerContent;
    private ProgressBar progress;

    private int activeTab = 0;
    private final List<PosSale> todaySales = new ArrayList<>();
    private final List<PosSale> todaySettledKasbon = new ArrayList<>();
    private final List<PosSale> unpaidKasbonList = new ArrayList<>();
    private final List<Expense> todayExpenses = new ArrayList<>();
    private final Set<String> existingProductIds = new HashSet<>();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_pos_center);

        settings = new LocalSettings(this);
        activeTab = getIntent().getIntExtra("initial_tab", 0);

        ImageButton btnBack = findViewById(R.id.btnBack);
        TextView tvCenterDateInfo = findViewById(R.id.tvCenterDateInfo);
        tabHistory = findViewById(R.id.tabHistory);
        tabClosing = findViewById(R.id.tabClosing);
        tabKasbon = findViewById(R.id.tabKasbon);
        containerContent = findViewById(R.id.containerContent);
        progress = findViewById(R.id.progress);

        String todayStr = new SimpleDateFormat("EEEE, dd MMMM yyyy", new Locale("id", "ID")).format(new Date());
        tvCenterDateInfo.setText(todayStr);

        btnBack.setOnClickListener(v -> finish());
        tabHistory.setOnClickListener(v -> switchTab(0));
        tabClosing.setOnClickListener(v -> switchTab(1));
        tabKasbon.setOnClickListener(v -> switchTab(2));

        updateTabStyles();
        reloadAllCenterData();
    }

    private String uid() {
        return UserRepository.get().user() != null ? UserRepository.get().user().getUid() : "";
    }

    private void switchTab(int tab) {
        activeTab = tab;
        updateTabStyles();
        renderActiveTab();
    }

    private void updateTabStyles() {
        TextView[] tabs = {tabHistory, tabClosing, tabKasbon};
        for (int i = 0; i < tabs.length; i++) {
            boolean sel = (i == activeTab);
            tabs[i].setBackground(makeRounded(
                    sel ? Color.parseColor("#1D4ED8") : Color.parseColor("#EFF6FF"),
                    sel ? Color.parseColor("#1D4ED8") : Color.parseColor("#BFDBFE"),
                    dp(10)));
            tabs[i].setTextColor(sel ? Color.WHITE : Color.parseColor("#1E3A8A"));
        }
    }

    private void reloadAllCenterData() {
        progress.setVisibility(View.VISIBLE);
        String todayKey = BusinessRepository.dayKey(System.currentTimeMillis());

        BusinessRepository.get().loadProducts(new ResultCallback<List<Product>>() {
            @Override
            public void onSuccess(List<Product> prods) {
                existingProductIds.clear();
                if (prods != null) {
                    for (Product p : prods) {
                        if (p.id != null) existingProductIds.add(p.id);
                    }
                }
            }
            @Override public void onError(String message) {}
        });

        BusinessRepository.get().loadSalesByDay(todayKey, new ResultCallback<List<PosSale>>() {
            @Override
            public void onSuccess(List<PosSale> sList) {
                todaySales.clear();
                if (sList != null) todaySales.addAll(sList);

                BusinessRepository.get().loadSettledKasbonByDay(todayKey, new ResultCallback<List<PosSale>>() {
                    @Override
                    public void onSuccess(List<PosSale> settled) {
                        todaySettledKasbon.clear();
                        if (settled != null) todaySettledKasbon.addAll(settled);

                        BusinessRepository.get().loadExpensesByDay(todayKey, new ResultCallback<List<Expense>>() {
                            @Override
                            public void onSuccess(List<Expense> exps) {
                                todayExpenses.clear();
                                if (exps != null) todayExpenses.addAll(exps);

                                BusinessRepository.get().loadKasbonSales(new ResultCallback<List<PosSale>>() {
                                    @Override
                                    public void onSuccess(List<PosSale> kasbons) {
                                        progress.setVisibility(View.GONE);
                                        unpaidKasbonList.clear();
                                        if (kasbons != null) unpaidKasbonList.addAll(kasbons);
                                        tabKasbon.setText(unpaidKasbonList.isEmpty()
                                                ? "Buku Kasbon"
                                                : ("Kasbon (" + unpaidKasbonList.size() + ")"));
                                        renderActiveTab();
                                    }

                                    @Override
                                    public void onError(String message) {
                                        progress.setVisibility(View.GONE);
                                        renderActiveTab();
                                    }
                                });
                            }

                            @Override
                            public void onError(String message) {
                                progress.setVisibility(View.GONE);
                                renderActiveTab();
                            }
                        });
                    }

                    @Override
                    public void onError(String message) {
                        progress.setVisibility(View.GONE);
                        renderActiveTab();
                    }
                });
            }

            @Override
            public void onError(String message) {
                progress.setVisibility(View.GONE);
                Toast.makeText(PosCenterActivity.this, message, Toast.LENGTH_SHORT).show();
                renderActiveTab();
            }
        });
    }

    private void renderActiveTab() {
        containerContent.removeAllViews();
        if (activeTab == 0) {
            renderHistoryTab();
        } else if (activeTab == 1) {
            renderClosingShiftTab();
        } else {
            renderKasbonBookTab();
        }
    }

    // =========================================================================
    // TAB 0: RIWAYAT NOTA HARI INI (CETAK ULANG SEMUA STRUK & VOID TRANSAKSI)
    // =========================================================================
    private void renderHistoryTab() {
        if (todaySales.isEmpty()) {
            containerContent.addView(buildEmptyCard("Belum ada transaksi kasir tercatat hari ini."));
            return;
        }

        SimpleDateFormat tf = new SimpleDateFormat("HH:mm", Locale.US);
        UserProfile prof = UserRepository.get().cached();

        for (PosSale s : todaySales) {
            LinearLayout card = new LinearLayout(this);
            card.setOrientation(LinearLayout.VERTICAL);
            card.setBackground(makeRounded(
                    s.isVoided() ? Color.parseColor("#FEF2F2") : Color.WHITE,
                    s.isVoided() ? Color.parseColor("#FCA5A5") : Color.parseColor("#E2E8F0"),
                    dp(14)));
            card.setPadding(dp(14), dp(12), dp(14), dp(12));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.bottomMargin = dp(10);
            card.setLayoutParams(lp);

            // Top line: Invoice + Time | Status Badge
            LinearLayout top = new LinearLayout(this);
            top.setOrientation(LinearLayout.HORIZONTAL);
            top.setGravity(Gravity.CENTER_VERTICAL);

            TextView tvInv = new TextView(this);
            tvInv.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            tvInv.setText((s.invoiceNo != null ? s.invoiceNo : "Nota POS") + "  •  " + tf.format(new Date(s.timestamp)));
            tvInv.setTextSize(13.5f);
            tvInv.setTypeface(null, Typeface.BOLD);
            tvInv.setTextColor(Color.parseColor("#0F172A"));

            TextView badge = new TextView(this);
            String badgeTxt = s.isVoided() ? "VOID / BATAL"
                    : (PosSale.STATUS_KASBON.equals(s.status) ? ("KASBON • " + BizUtils.rupiah(s.getOutstanding()))
                    : ("LUNAS • " + (s.paymentMethod != null ? s.paymentMethod : "Tunai")));
            badge.setText(badgeTxt);
            badge.setTextSize(10.5f);
            badge.setTypeface(null, Typeface.BOLD);
            badge.setPadding(dp(8), dp(3), dp(8), dp(3));
            int badgeBg = s.isVoided() ? Color.parseColor("#FEE2E2")
                    : (PosSale.STATUS_KASBON.equals(s.status) ? Color.parseColor("#FEF3C7") : Color.parseColor("#DCFCE7"));
            int badgeFg = s.isVoided() ? Color.parseColor("#B91C1C")
                    : (PosSale.STATUS_KASBON.equals(s.status) ? Color.parseColor("#B45309") : Color.parseColor("#15803D"));
            badge.setBackground(makeRounded(badgeBg, badgeFg, dp(8)));
            badge.setTextColor(badgeFg);

            top.addView(tvInv);
            top.addView(badge);
            card.addView(top);

            // Items preview
            StringBuilder itemsSb = new StringBuilder();
            if (s.items != null) {
                for (int i = 0; i < s.items.size(); i++) {
                    PosSale.Item it = s.items.get(i);
                    if (i > 0) itemsSb.append(", ");
                    itemsSb.append(it.name).append(" ×").append(it.qty);
                }
            }
            TextView tvItems = new TextView(this);
            tvItems.setText(itemsSb.length() > 0 ? itemsSb.toString() : "Transaksi Kasir POS");
            tvItems.setTextSize(12f);
            tvItems.setTextColor(Color.parseColor("#475569"));
            tvItems.setPadding(0, dp(4), 0, dp(4));
            card.addView(tvItems);

            TextView tvTotal = new TextView(this);
            tvTotal.setText("Total Tagihan: " + BizUtils.rupiah(s.grandTotal)
                    + (s.orderContext != null && !s.orderContext.isEmpty() ? (" • " + s.orderContext) : ""));
            tvTotal.setTextSize(13f);
            tvTotal.setTypeface(null, Typeface.BOLD);
            tvTotal.setTextColor(Color.parseColor("#1D4ED8"));
            card.addView(tvTotal);

            if (s.isVoided() && s.voidReason != null && !s.voidReason.isEmpty()) {
                TextView tvVoidInfo = new TextView(this);
                tvVoidInfo.setText("Alasan Void: " + s.voidReason);
                tvVoidInfo.setTextSize(11.5f);
                tvVoidInfo.setTextColor(Color.parseColor("#B91C1C"));
                tvVoidInfo.setPadding(0, dp(3), 0, 0);
                card.addView(tvVoidInfo);
            }

            // Action row: Cetak Struk | Void Transaksi
            LinearLayout actions = new LinearLayout(this);
            actions.setOrientation(LinearLayout.HORIZONTAL);
            actions.setPadding(0, dp(8), 0, 0);

            MaterialButton btnPrint = new MaterialButton(this, null,
                    com.google.android.material.R.attr.materialButtonOutlinedStyle);
            btnPrint.setText("Cetak / Lihat Struk");
            btnPrint.setAllCaps(false);
            btnPrint.setTextSize(11.5f);
            btnPrint.setOnClickListener(v -> showReceiptDialog(ReceiptPrinterHelper.fromPosSale(prof, s)));
            actions.addView(btnPrint);

            if (s.isVoidable()) {
                MaterialButton btnVoid = new MaterialButton(this, null,
                        com.google.android.material.R.attr.borderlessButtonStyle);
                btnVoid.setText("Void / Batalkan");
                btnVoid.setAllCaps(false);
                btnVoid.setTextSize(11.5f);
                btnVoid.setTextColor(Color.parseColor("#DC2626"));
                btnVoid.setOnClickListener(v -> promptVoidSale(s));
                actions.addView(btnVoid);
            }

            card.addView(actions);
            containerContent.addView(card);
        }
    }

    private void promptVoidSale(PosSale sale) {
        OwnerPinHelper.guard(this, "Void / Pembatalan Struk " + sale.invoiceNo, () -> {
            EditText etReason = new EditText(this);
            etReason.setHint("Alasan pembatalan (mis. Salah input pesanan)");
            int pad = dp(18);
            LinearLayout box = new LinearLayout(this);
            box.setPadding(pad, pad / 2, pad, 0);
            box.addView(etReason, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

            new AlertDialog.Builder(this)
                    .setTitle("Konfirmasi Void " + sale.invoiceNo)
                    .setMessage("Stok produk pada nota ini akan otomatis dikembalikan ke gudang dan omzet harian akan dikoreksi.")
                    .setView(box)
                    .setPositiveButton("Ya, Void Sekarang", (d, w) -> {
                        String reason = etReason.getText().toString().trim();
                        if (reason.isEmpty()) reason = "Koreksi kasir";
                        BusinessRepository.get().voidSale(sale, reason, existingProductIds, new ResultCallback<Void>() {
                            @Override
                            public void onSuccess(Void result) {
                                Toast.makeText(PosCenterActivity.this,
                                        "Nota di-VOID! Stok & omzet harian berhasil dikoreksi.",
                                        Toast.LENGTH_LONG).show();
                                reloadAllCenterData();
                            }

                            @Override
                            public void onError(String message) {
                                Toast.makeText(PosCenterActivity.this, message, Toast.LENGTH_LONG).show();
                            }
                        });
                    })
                    .setNegativeButton("Batal", null)
                    .show();
        });
    }

    // =========================================================================
    // TAB 1: REKAP TUTUP KASIR / CLOSING SHIFT (TUNAI LACI vs QRIS vs TRANSFER)
    // =========================================================================
    private void renderClosingShiftTab() {
        String u = uid();
        long openingCash = settings.getOpeningCashToday(u);

        long cashSalesIn = 0L;
        long qrisIn = 0L;
        long transferIn = 0L;
        long newKasbonUnpaid = 0L;
        int validCount = 0;
        int voidCount = 0;

        for (PosSale s : todaySales) {
            if (s.isVoided()) {
                voidCount++;
                continue;
            }
            validCount++;
            if (PosSale.METHOD_CASH.equalsIgnoreCase(s.paymentMethod)) {
                cashSalesIn += s.grandTotal;
            } else if (PosSale.METHOD_QRIS.equalsIgnoreCase(s.paymentMethod)) {
                qrisIn += s.grandTotal;
            } else if (PosSale.METHOD_TRANSFER.equalsIgnoreCase(s.paymentMethod)) {
                transferIn += s.grandTotal;
            } else if (PosSale.METHOD_KASBON.equalsIgnoreCase(s.paymentMethod)) {
                cashSalesIn += s.downPayment; // DP kasbon masuk laci tunai
                newKasbonUnpaid += s.getOutstanding();
            }
        }

        // Tambahkan pelunasan kasbon hari ini (jika nota dibuat di hari sebelumnya / hari ini)
        long settledCashToday = 0L;
        for (PosSale sk : todaySettledKasbon) {
            if (sk.isVoided()) continue;
            String sm = sk.settleMethod != null ? sk.settleMethod : PosSale.METHOD_CASH;
            if (PosSale.METHOD_CASH.equalsIgnoreCase(sm)) {
                settledCashToday += sk.settledAmount;
            } else if (PosSale.METHOD_QRIS.equalsIgnoreCase(sm)) {
                qrisIn += sk.settledAmount;
            } else if (PosSale.METHOD_TRANSFER.equalsIgnoreCase(sm)) {
                transferIn += sk.settledAmount;
            }
        }

        long drawerExpenseOut = 0L;
        long totalExpenseToday = 0L;
        for (Expense ex : todayExpenses) {
            totalExpenseToday += ex.amount;
            if (ex.fromDrawer) drawerExpenseOut += ex.amount;
        }

        final long expectedDrawerCash = openingCash + cashSalesIn + settledCashToday - drawerExpenseOut;
        final long fCashSales = cashSalesIn;
        final long fSettledCash = settledCashToday;
        final long fDrawerExp = drawerExpenseOut;
        final long fQris = qrisIn;
        final long fTransfer = transferIn;
        final long fKasbonOut = newKasbonUnpaid;
        final long fTotalExp = totalExpenseToday;
        final int fValid = validCount;
        final int fVoid = voidCount;

        // Card 1: Laci Kasir Fisik
        LinearLayout drawerCard = new LinearLayout(this);
        drawerCard.setOrientation(LinearLayout.VERTICAL);
        drawerCard.setBackground(makeRounded(Color.parseColor("#EFF6FF"), Color.parseColor("#93C5FD"), dp(16)));
        drawerCard.setPadding(dp(16), dp(16), dp(16), dp(16));

        TextView tvDrawerTitle = new TextView(this);
        tvDrawerTitle.setText("REKONSILIASI UANG TUNAI LACI KASIR");
        tvDrawerTitle.setTextSize(11.5f);
        tvDrawerTitle.setTypeface(null, Typeface.BOLD);
        tvDrawerTitle.setTextColor(Color.parseColor("#1D4ED8"));
        drawerCard.addView(tvDrawerTitle);

        TextView tvExpected = new TextView(this);
        tvExpected.setText(BizUtils.rupiah(expectedDrawerCash));
        tvExpected.setTextSize(24f);
        tvExpected.setTypeface(null, Typeface.BOLD);
        tvExpected.setTextColor(Color.parseColor("#0F172A"));
        tvExpected.setPadding(0, dp(4), 0, dp(8));
        drawerCard.addView(tvExpected);

        TextView tvDrawerRows = new TextView(this);
        tvDrawerRows.setText(
                "• Modal Kas Awal Laci   : " + BizUtils.rupiah(openingCash) + "\n" +
                "• Penjualan Tunai & DP  : +" + BizUtils.rupiah(cashSalesIn) + "\n" +
                "• Pelunasan Kasbon Tunai: +" + BizUtils.rupiah(settledCashToday) + "\n" +
                "• Biaya Diambil dr Laci : -" + BizUtils.rupiah(drawerExpenseOut));
        tvDrawerRows.setTextSize(12.5f);
        tvDrawerRows.setTextColor(Color.parseColor("#334155"));
        tvDrawerRows.setLineSpacing(dp(3), 1f);
        drawerCard.addView(tvDrawerRows);

        MaterialButton btnSetOpening = new MaterialButton(this, null,
                com.google.android.material.R.attr.materialButtonOutlinedStyle);
        btnSetOpening.setText("Atur Modal Kas Awal Laci");
        btnSetOpening.setAllCaps(false);
        btnSetOpening.setOnClickListener(v -> showSetOpeningCashDialog());
        drawerCard.addView(btnSetOpening);

        LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        dlp.bottomMargin = dp(12);
        drawerCard.setLayoutParams(dlp);
        containerContent.addView(drawerCard);

        // Card 2: Non-Tunai (QRIS & Transfer) + Piutang + Ringkasan
        LinearLayout nonCashCard = new LinearLayout(this);
        nonCashCard.setOrientation(LinearLayout.VERTICAL);
        nonCashCard.setBackground(makeRounded(Color.WHITE, Color.parseColor("#E2E8F0"), dp(16)));
        nonCashCard.setPadding(dp(16), dp(14), dp(16), dp(14));
        nonCashCard.setLayoutParams(dlp);

        TextView tvNcTitle = new TextView(this);
        tvNcTitle.setText("RINCIAN PEMBAYARAN NON-TUNAI & SHIFT");
        tvNcTitle.setTextSize(11.5f);
        tvNcTitle.setTypeface(null, Typeface.BOLD);
        tvNcTitle.setTextColor(Color.parseColor("#059669"));
        nonCashCard.addView(tvNcTitle);

        TextView tvNcBody = new TextView(this);
        tvNcBody.setText(
                "• Total Masuk QRIS          : " + BizUtils.rupiah(qrisIn) + "\n" +
                "• Total Masuk Transfer Bank : " + BizUtils.rupiah(transferIn) + "\n" +
                "• Piutang Kasbon Baru       : " + BizUtils.rupiah(newKasbonUnpaid) + "\n" +
                "• Total Pengeluaran Harian  : " + BizUtils.rupiah(totalExpenseToday) + "\n" +
                "• Jumlah Transaksi Sukses   : " + validCount + " nota (Void: " + voidCount + ")");
        tvNcBody.setTextSize(12.5f);
        tvNcBody.setTextColor(Color.parseColor("#0F172A"));
        tvNcBody.setPadding(0, dp(8), 0, dp(10));
        tvNcBody.setLineSpacing(dp(3), 1f);
        nonCashCard.addView(tvNcBody);

        MaterialButton btnShareClosing = new MaterialButton(this);
        btnShareClosing.setText("Kirim / Cetak Laporan Tutup Kasir (WA)");
        btnShareClosing.setAllCaps(false);
        btnShareClosing.setBackgroundTintList(ColorStateList.valueOf(Color.parseColor("#1D4ED8")));
        btnShareClosing.setOnClickListener(v -> {
            UserProfile p = UserRepository.get().cached();
            String biz = (p != null && p.businessName != null) ? p.businessName : "BizMind UMKM";
            String dateStr = new SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.US).format(new Date());
            String report = "=== LAPORAN TUTUP KASIR (CLOSING) ===\n" +
                    "Usaha : " + biz + "\n" +
                    "Waktu : " + dateStr + "\n" +
                    "-------------------------------------\n" +
                    "Modal Kas Awal Laci   : " + BizUtils.rupiah(openingCash) + "\n" +
                    "Penjualan Tunai & DP  : +" + BizUtils.rupiah(fCashSales) + "\n" +
                    "Pelunasan Kasbon Tunai: +" + BizUtils.rupiah(fSettledCash) + "\n" +
                    "Biaya Tunai dari Laci : -" + BizUtils.rupiah(fDrawerExp) + "\n" +
                    "UANG FISIK WAJIB LACI : " + BizUtils.rupiah(expectedDrawerCash) + "\n" +
                    "-------------------------------------\n" +
                    "Total Masuk QRIS      : " + BizUtils.rupiah(fQris) + "\n" +
                    "Total Masuk Transfer  : " + BizUtils.rupiah(fTransfer) + "\n" +
                    "Piutang Kasbon Baru   : " + BizUtils.rupiah(fKasbonOut) + "\n" +
                    "Total Biaya Harian    : " + BizUtils.rupiah(fTotalExp) + "\n" +
                    "Transaksi: " + fValid + " sukses | " + fVoid + " void\n" +
                    "=====================================";
            Intent send = new Intent(Intent.ACTION_SEND);
            send.setType("text/plain");
            send.putExtra(Intent.EXTRA_TEXT, report);
            startActivity(Intent.createChooser(send, "Bagikan Laporan Tutup Kasir"));
        });
        nonCashCard.addView(btnShareClosing);
        containerContent.addView(nonCashCard);
    }

    private void showSetOpeningCashDialog() {
        String u = uid();
        EditText et = new EditText(this);
        et.setInputType(InputType.TYPE_CLASS_NUMBER);
        et.setHint("Modal uang kembalian di laci pagi ini (Rp)");
        et.setText(String.valueOf(settings.getOpeningCashToday(u)));
        int pad = dp(18);
        LinearLayout box = new LinearLayout(this);
        box.setPadding(pad, pad / 2, pad, 0);
        box.addView(et, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        new AlertDialog.Builder(this)
                .setTitle("Modal Kas Awal Laci Hari Ini")
                .setView(box)
                .setPositiveButton("Simpan", (d, w) -> {
                    long val = parseLongSafe(et.getText().toString());
                    settings.setOpeningCashToday(u, val);
                    renderActiveTab();
                })
                .setNegativeButton("Batal", null)
                .show();
    }

    // =========================================================================
    // TAB 2: BUKU KASBON & PIUTANG PELANGGAN (TAGIH SOPAN WA & TANDAI LUNAS)
    // =========================================================================
    private void renderKasbonBookTab() {
        long totalReceivable = 0L;
        for (PosSale k : unpaidKasbonList) totalReceivable += k.getOutstanding();

        LinearLayout summary = new LinearLayout(this);
        summary.setOrientation(LinearLayout.VERTICAL);
        summary.setBackground(makeRounded(Color.parseColor("#FFFBEB"), Color.parseColor("#FCD34D"), dp(14)));
        summary.setPadding(dp(16), dp(14), dp(16), dp(14));
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        slp.bottomMargin = dp(12);
        summary.setLayoutParams(slp);

        TextView tvSumLabel = new TextView(this);
        tvSumLabel.setText("TOTAL PIUTANG KASBON BELUM LUNAS (" + unpaidKasbonList.size() + " NOTA)");
        tvSumLabel.setTextSize(11f);
        tvSumLabel.setTypeface(null, Typeface.BOLD);
        tvSumLabel.setTextColor(Color.parseColor("#B45309"));

        TextView tvSumVal = new TextView(this);
        tvSumVal.setText(BizUtils.rupiah(totalReceivable));
        tvSumVal.setTextSize(22f);
        tvSumVal.setTypeface(null, Typeface.BOLD);
        tvSumVal.setTextColor(Color.parseColor("#78350F"));

        summary.addView(tvSumLabel);
        summary.addView(tvSumVal);
        containerContent.addView(summary);

        if (unpaidKasbonList.isEmpty()) {
            containerContent.addView(buildEmptyCard("Tidak ada piutang kasbon yang belum lunas. Arus kas sehat!"));
            return;
        }

        SimpleDateFormat df = new SimpleDateFormat("dd MMM yyyy HH:mm", new Locale("id", "ID"));
        UserProfile prof = UserRepository.get().cached();

        for (PosSale k : unpaidKasbonList) {
            LinearLayout card = new LinearLayout(this);
            card.setOrientation(LinearLayout.VERTICAL);
            card.setBackground(makeRounded(Color.WHITE, Color.parseColor("#FDE68A"), dp(14)));
            card.setPadding(dp(14), dp(12), dp(14), dp(12));
            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            clp.bottomMargin = dp(10);
            card.setLayoutParams(clp);

            TextView tvCust = new TextView(this);
            tvCust.setText((k.customerName != null && !k.customerName.isEmpty() ? k.customerName : "Pelanggan")
                    + (k.customerPhone != null && !k.customerPhone.isEmpty() ? (" • " + k.customerPhone) : ""));
            tvCust.setTextSize(14.5f);
            tvCust.setTypeface(null, Typeface.BOLD);
            tvCust.setTextColor(Color.parseColor("#0F172A"));

            TextView tvDate = new TextView(this);
            tvDate.setText(k.invoiceNo + " • " + df.format(new Date(k.timestamp)));
            tvDate.setTextSize(11.5f);
            tvDate.setTextColor(Color.parseColor("#64748B"));

            TextView tvDebt = new TextView(this);
            tvDebt.setText("Sisa Tagihan: " + BizUtils.rupiah(k.getOutstanding())
                    + " (Total " + BizUtils.rupiah(k.grandTotal) + " • DP " + BizUtils.rupiah(k.amountPaid) + ")");
            tvDebt.setTextSize(13f);
            tvDebt.setTypeface(null, Typeface.BOLD);
            tvDebt.setTextColor(Color.parseColor("#B45309"));
            tvDebt.setPadding(0, dp(4), 0, dp(8));

            LinearLayout rowBtns = new LinearLayout(this);
            rowBtns.setOrientation(LinearLayout.HORIZONTAL);

            MaterialButton btnWa = new MaterialButton(this, null,
                    com.google.android.material.R.attr.materialButtonOutlinedStyle);
            btnWa.setText("Tagih Sopan WA");
            btnWa.setAllCaps(false);
            btnWa.setTextSize(11.5f);
            btnWa.setTextColor(Color.parseColor("#059669"));
            btnWa.setStrokeColor(ColorStateList.valueOf(Color.parseColor("#059669")));
            btnWa.setOnClickListener(v -> sendPoliteWhatsAppReminder(prof, k));

            MaterialButton btnSettle = new MaterialButton(this);
            btnSettle.setText("Tandai Lunas");
            btnSettle.setAllCaps(false);
            btnSettle.setTextSize(11.5f);
            btnSettle.setBackgroundTintList(ColorStateList.valueOf(Color.parseColor("#1D4ED8")));
            LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            blp.leftMargin = dp(8);
            btnSettle.setLayoutParams(blp);
            btnSettle.setOnClickListener(v -> promptSettleKasbon(k));

            rowBtns.addView(btnWa);
            rowBtns.addView(btnSettle);

            card.addView(tvCust);
            card.addView(tvDate);
            card.addView(tvDebt);
            card.addView(rowBtns);
            containerContent.addView(card);
        }
    }

    private void sendPoliteWhatsAppReminder(UserProfile prof, PosSale k) {
        String biz = (prof != null && prof.businessName != null) ? prof.businessName : "Usaha Kami";
        String cust = (k.customerName != null && !k.customerName.isEmpty()) ? k.customerName : "Bapak/Ibu";
        String msg = "Halo Kak " + cust + ", semoga sehat & lancar selalu 🙏\n\n" +
                "Izin mengingatkan dengan sopan rincian nota di *" + biz + "* (" + k.invoiceNo + "):\n" +
                "• Total Transaksi: " + BizUtils.rupiah(k.grandTotal) + "\n" +
                "• Sudah Dibayar (DP): " + BizUtils.rupiah(k.amountPaid) + "\n" +
                "• *Sisa Tagihan: " + BizUtils.rupiah(k.getOutstanding()) + "*\n\n" +
                "Pembayaran dapat dilakukan via Tunai, QRIS, atau Transfer saat berkenan. Terima kasih banyak atas kepercayaannya! 🙏";

        String rawPhone = k.customerPhone != null ? k.customerPhone.replaceAll("[^0-9]", "") : "";
        if (rawPhone.startsWith("0")) {
            rawPhone = "62" + rawPhone.substring(1);
        }
        if (rawPhone.length() >= 10) {
            try {
                Uri uri = Uri.parse("https://wa.me/" + rawPhone + "?text=" + Uri.encode(msg));
                startActivity(new Intent(Intent.ACTION_VIEW, uri));
                return;
            } catch (Exception ignored) {}
        }
        Intent send = new Intent(Intent.ACTION_SEND);
        send.setType("text/plain");
        send.putExtra(Intent.EXTRA_TEXT, msg);
        startActivity(Intent.createChooser(send, "Kirim Pengingat Kasbon"));
    }

    private void promptSettleKasbon(PosSale k) {
        String[] methods = {"Tunai (Masuk Laci Kasir Hari Ini)", "QRIS", "Transfer Bank"};
        String[] codes = {PosSale.METHOD_CASH, PosSale.METHOD_QRIS, PosSale.METHOD_TRANSFER};
        new AlertDialog.Builder(this)
                .setTitle("Pelunasan Kasbon " + BizUtils.rupiah(k.getOutstanding()))
                .setItems(methods, (d, idx) ->
                        BusinessRepository.get().settleKasbon(k, codes[idx], new ResultCallback<Void>() {
                            @Override
                            public void onSuccess(Void result) {
                                Toast.makeText(PosCenterActivity.this,
                                        "Kasbon lunas via " + codes[idx] + " & tercatat di Tutup Kasir hari ini!",
                                        Toast.LENGTH_LONG).show();
                                reloadAllCenterData();
                            }

                            @Override
                            public void onError(String message) {
                                Toast.makeText(PosCenterActivity.this, message, Toast.LENGTH_LONG).show();
                            }
                        }))
                .setNegativeButton("Batal", null)
                .show();
    }

    private void showReceiptDialog(ReceiptPrinterHelper.ReceiptData data) {
        ScrollView scroll = new ScrollView(this);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(16);
        root.setPadding(pad, pad, pad, pad);
        scroll.addView(root);

        TextView tvPaper = new TextView(this);
        tvPaper.setText(ReceiptPrinterHelper.formatMonospaceReceipt(data));
        tvPaper.setTypeface(Typeface.MONOSPACE);
        tvPaper.setTextSize(11.5f);
        tvPaper.setTextColor(Color.parseColor("#0F172A"));
        tvPaper.setGravity(Gravity.CENTER_HORIZONTAL);
        tvPaper.setPadding(dp(12), dp(14), dp(12), dp(14));
        tvPaper.setBackground(makeRounded(Color.parseColor("#F8FAFC"), Color.parseColor("#CBD5E1"), dp(10)));
        root.addView(tvPaper);

        MaterialButton btnBt = new MaterialButton(this);
        btnBt.setText("Cetak Printer Thermal (Bluetooth)");
        btnBt.setAllCaps(false);
        btnBt.setOnClickListener(v -> ReceiptPrinterHelper.printBluetoothThermal(this, data));
        root.addView(btnBt);

        MaterialButton btnPdf = new MaterialButton(this, null,
                com.google.android.material.R.attr.materialButtonOutlinedStyle);
        btnPdf.setText("Cetak Wi-Fi / Simpan PDF Struk");
        btnPdf.setAllCaps(false);
        btnPdf.setOnClickListener(v -> ReceiptPrinterHelper.printSystemOrPdf(this, data));
        root.addView(btnPdf);

        MaterialButton btnWa = new MaterialButton(this, null,
                com.google.android.material.R.attr.materialButtonOutlinedStyle);
        btnWa.setText("Kirim Struk (WhatsApp)");
        btnWa.setAllCaps(false);
        btnWa.setOnClickListener(v -> ReceiptPrinterHelper.shareDigitalReceipt(this, data));
        root.addView(btnWa);

        new AlertDialog.Builder(this)
                .setTitle("Struk • " + data.invoiceNo)
                .setView(scroll)
                .setPositiveButton("Tutup", null)
                .show();
    }

    private View buildEmptyCard(String text) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setGravity(Gravity.CENTER);
        tv.setTextSize(13f);
        tv.setTextColor(Color.parseColor("#64748B"));
        tv.setPadding(dp(20), dp(24), dp(20), dp(24));
        tv.setBackground(makeRounded(Color.WHITE, Color.parseColor("#E2E8F0"), dp(14)));
        return tv;
    }

    private GradientDrawable makeRounded(int fill, int stroke, int radius) {
        GradientDrawable gd = new GradientDrawable();
        gd.setColor(fill);
        gd.setCornerRadius(radius);
        gd.setStroke(dp(1), stroke);
        return gd;
    }

    private int dp(int val) {
        return (int) (val * getResources().getDisplayMetrics().density);
    }

    private long parseLongSafe(String raw) {
        String clean = raw == null ? "" : raw.replaceAll("[^0-9]", "");
        return clean.isEmpty() ? 0L : Long.parseLong(clean);
    }
}
