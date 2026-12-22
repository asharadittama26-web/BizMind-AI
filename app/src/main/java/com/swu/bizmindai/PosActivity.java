package com.swu.bizmindai;

import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.widget.ArrayAdapter;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.button.MaterialButton;
import com.journeyapps.barcodescanner.ScanContract;
import com.journeyapps.barcodescanner.ScanOptions;
import com.swu.bizmindai.data.BizUtils;
import com.swu.bizmindai.data.BusinessRepository;
import com.swu.bizmindai.data.QrisStore;
import com.swu.bizmindai.data.ReceiptPrinterHelper;
import com.swu.bizmindai.data.ResultCallback;
import com.swu.bizmindai.data.SampleCatalog;
import com.swu.bizmindai.data.UserRepository;
import com.swu.bizmindai.models.Expense;
import com.swu.bizmindai.models.OpenBill;
import com.swu.bizmindai.models.PosSale;
import com.swu.bizmindai.models.Product;
import com.swu.bizmindai.models.UserProfile;
import com.swu.bizmindai.security.LocalSettings;
import com.swu.bizmindai.security.OwnerPinHelper;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Mode Kasir Fokus (3 Antarmuka Spesialis Permanen: RETAIL, FNB, SERVICE) Kelas Komersial:
 * - Tampil Gambar QRIS Toko otomatis saat pelanggan bayar QRIS.
 * - Metode Bayar ke-4: Kasbon / DP (otomatis masuk Buku Kasbon + pengingat WA).
 * - Saklar Pajak PPN/PB1 & Service Charge opsional.
 * - Pembatalan/Hapus Open Bill Meja & Antrian Jasa.
 * - Restok Cepat Barang Retail + Proteksi PIN Owner saat hapus/ubah modal sensitif.
 * - Tombol Muat Contoh Katalog 1-Klik saat toko baru didaftarkan + Indikator Mode Kasir Offline.
 */
public class PosActivity extends AppCompatActivity {

    private static final String[] CATS_RETAIL = {
            "Semua", "Sembako", "Minuman Kemasan", "Snack & Permen", "Kebutuhan Rumah", "ATK & Lainnya"
    };
    private static final String[] CATS_FNB = {
            "Semua", "Coffee & Espresso", "Non-Coffee", "Makanan Utama", "Snack & Pastry", "Paket Combo"
    };
    private static final String[] CATS_SERVICE = {
            "Semua", "Layanan Utama", "Paket Hemat", "Perawatan / Treatment", "Express / Kilat", "Tambahan / Sparepart"
    };

    private static final String[] FNB_ORDER_MODES = {"Dine-In", "Take Away", "Delivery"};
    private static final String[] FNB_QUICK_TABLES = {"Meja 1", "Meja 2", "Meja 3", "Meja 4", "Meja 5", "VIP"};
    private static final String[] FNB_MODIFIERS = {"Less Ice", "Less Sugar", "Normal", "Hot", "Pedas", "Pisah Kuah"};
    private static final String[] SERVICE_QUEUE_MODES = {"Walk-In", "Booking", "Express"};

    private int colorHeaderDark = Color.parseColor("#1E3A8A");
    private int colorAccent = Color.parseColor("#1D4ED8");
    private int colorSoftBg = Color.parseColor("#EFF6FF");

    private LocalSettings settings;
    private LinearLayout layoutPosHeader;
    private TextView tvPosHeaderTitle;
    private TextView tvPosModeSubtitle;
    private MaterialButton btnReprintLast;
    private MaterialButton btnOpenBills;
    private MaterialButton btnAddProduct;
    private TextView tvSyncStatusBadge;
    private TextView btnNavKasbon;

    // Retail exclusive views
    private View panelRetailTools;
    private EditText etRetailBarcodeSearch;
    private MaterialButton btnScanCamera;
    private TextView tvRetailSkuStats;
    private TextView btnRetailLowStockFilter;
    private boolean filterLowStockOnly = false;

    // F&B exclusive views
    private View panelFnbTools;
    private LinearLayout containerFnbOrderModes;
    private LinearLayout containerFnbTables;
    private LinearLayout containerFnbModifiers;
    private EditText etFnbTableOrGuest;
    private EditText etFnbKitchenNote;
    private EditText etFnbMenuSearch;
    private String selectedFnbOrderMode = "Dine-In";

    // Service exclusive views
    private View panelServiceTools;
    private LinearLayout containerServiceModes;
    private EditText etServiceCustomer;
    private EditText etServiceStaffNote;
    private EditText etServiceSearch;
    private String selectedServiceMode = "Walk-In";

    private LinearLayout containerCategories;
    private View layoutEmptyCatalog;
    private TextView tvEmptyCatalog;
    private MaterialButton btnLoadSampleCatalog;
    private LinearLayout containerProducts;
    private LinearLayout containerCartPreview;
    private TextView tvCartCount;
    private TextView tvCartTotal;
    private MaterialButton btnSaveOpenBill;
    private MaterialButton btnCheckout;

    private final List<Product> allProducts = new ArrayList<>();
    private final List<OpenBill> openBills = new ArrayList<>();
    private final Map<String, Integer> cartQtyByProductId = new LinkedHashMap<>();

    private String selectedCategory = "Semua";
    private String searchQuery = "";
    private String businessType = UserProfile.TYPE_RETAIL;
    private String activeOpenBillId = null;
    private EditText pendingBarcodeEditTarget = null;
    private ReceiptPrinterHelper.ReceiptData lastReceiptData = null;

    private final ActivityResultLauncher<ScanOptions> barcodeLauncher =
            registerForActivityResult(new ScanContract(), result -> {
                if (result.getContents() == null || result.getContents().trim().isEmpty()) {
                    pendingBarcodeEditTarget = null;
                    return;
                }
                String code = result.getContents().trim();
                if (pendingBarcodeEditTarget != null) {
                    appendBarcodeToEditText(pendingBarcodeEditTarget, code);
                    pendingBarcodeEditTarget = null;
                } else {
                    handleScannedOrTypedBarcode(code);
                }
            });

    private final ActivityResultLauncher<String> qrisPickerLauncher =
            registerForActivityResult(new ActivityResultContracts.GetContent(), uri -> {
                if (uri == null || UserRepository.get().user() == null) return;
                String uid = UserRepository.get().user().getUid();
                if (QrisStore.saveFromUri(this, uid, uri)) {
                    Toast.makeText(this, "Gambar QRIS Toko tersimpan! Otomatis tampil saat bayar QRIS.", Toast.LENGTH_LONG).show();
                } else {
                    Toast.makeText(this, "Gagal menyimpan gambar QRIS.", Toast.LENGTH_SHORT).show();
                }
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_pos);

        settings = new LocalSettings(this);
        bindViews();
        resolveAndApplyPermanentSectorUI();
    }

    @Override
    protected void onResume() {
        super.onResume();
        refreshSyncBadge();
        if (UserRepository.get().cached() != null) {
            loadPosData();
        }
    }

    private String uid() {
        return UserRepository.get().user() != null ? UserRepository.get().user().getUid() : "";
    }

    private void refreshSyncBadge() {
        boolean online = BizUtils.isOnline(this);
        tvSyncStatusBadge.setText(online ? "● Cloud Sync Aktif" : "● Mode Kasir Offline");
        tvSyncStatusBadge.setTextColor(online ? Color.parseColor("#059669") : Color.parseColor("#D97706"));
    }

    private void bindViews() {
        ImageButton btnBack = findViewById(R.id.btnBack);
        layoutPosHeader = findViewById(R.id.layoutPosHeader);
        tvPosHeaderTitle = findViewById(R.id.tvPosHeaderTitle);
        tvPosModeSubtitle = findViewById(R.id.tvPosModeSubtitle);
        btnReprintLast = findViewById(R.id.btnReprintLast);
        btnOpenBills = findViewById(R.id.btnOpenBills);
        btnAddProduct = findViewById(R.id.btnAddProduct);

        tvSyncStatusBadge = findViewById(R.id.tvSyncStatusBadge);
        TextView btnNavHistoryClosing = findViewById(R.id.btnNavHistoryClosing);
        btnNavKasbon = findViewById(R.id.btnNavKasbon);
        TextView btnQuickExpense = findViewById(R.id.btnQuickExpense);
        TextView btnPosSettings = findViewById(R.id.btnPosSettings);

        panelRetailTools = findViewById(R.id.panelRetailTools);
        etRetailBarcodeSearch = findViewById(R.id.etRetailBarcodeSearch);
        btnScanCamera = findViewById(R.id.btnScanCamera);
        tvRetailSkuStats = findViewById(R.id.tvRetailSkuStats);
        btnRetailLowStockFilter = findViewById(R.id.btnRetailLowStockFilter);

        panelFnbTools = findViewById(R.id.panelFnbTools);
        containerFnbOrderModes = findViewById(R.id.containerFnbOrderModes);
        containerFnbTables = findViewById(R.id.containerFnbTables);
        containerFnbModifiers = findViewById(R.id.containerFnbModifiers);
        etFnbTableOrGuest = findViewById(R.id.etFnbTableOrGuest);
        etFnbKitchenNote = findViewById(R.id.etFnbKitchenNote);
        etFnbMenuSearch = findViewById(R.id.etFnbMenuSearch);

        panelServiceTools = findViewById(R.id.panelServiceTools);
        containerServiceModes = findViewById(R.id.containerServiceModes);
        etServiceCustomer = findViewById(R.id.etServiceCustomer);
        etServiceStaffNote = findViewById(R.id.etServiceStaffNote);
        etServiceSearch = findViewById(R.id.etServiceSearch);

        containerCategories = findViewById(R.id.containerCategories);
        layoutEmptyCatalog = findViewById(R.id.layoutEmptyCatalog);
        tvEmptyCatalog = findViewById(R.id.tvEmptyCatalog);
        btnLoadSampleCatalog = findViewById(R.id.btnLoadSampleCatalog);
        containerProducts = findViewById(R.id.containerProducts);
        containerCartPreview = findViewById(R.id.containerCartPreview);
        tvCartCount = findViewById(R.id.tvCartCount);
        tvCartTotal = findViewById(R.id.tvCartTotal);
        btnSaveOpenBill = findViewById(R.id.btnSaveOpenBill);
        btnCheckout = findViewById(R.id.btnCheckout);

        btnBack.setOnClickListener(v -> finish());
        btnReprintLast.setOnClickListener(v -> {
            if (lastReceiptData != null) showReceiptAndPrintDialog(lastReceiptData);
        });
        btnAddProduct.setOnClickListener(v -> showSectorItemEditorDialog(null, null));
        btnScanCamera.setOnClickListener(v -> launchCameraScanner(null));
        btnOpenBills.setOnClickListener(v -> showOpenBillsDialog());
        btnSaveOpenBill.setOnClickListener(v -> saveCurrentCartAsOpenBill());
        btnCheckout.setOnClickListener(v -> showCheckoutDialog());

        btnNavHistoryClosing.setOnClickListener(v -> {
            Intent i = new Intent(this, PosCenterActivity.class);
            i.putExtra("initial_tab", 0);
            startActivity(i);
        });
        btnNavKasbon.setOnClickListener(v -> {
            Intent i = new Intent(this, PosCenterActivity.class);
            i.putExtra("initial_tab", 2);
            startActivity(i);
        });
        btnQuickExpense.setOnClickListener(v -> showQuickExpenseDialog());
        btnPosSettings.setOnClickListener(v -> showPosConfigDialog());
        btnLoadSampleCatalog.setOnClickListener(v -> confirmLoadSampleCatalog());

        btnRetailLowStockFilter.setOnClickListener(v -> {
            filterLowStockOnly = !filterLowStockOnly;
            updateRetailStatsBar();
            renderProductCatalog();
        });

        TextWatcher searchWatcher = new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                searchQuery = s != null ? s.toString().trim() : "";
                renderProductCatalog();
            }
            @Override public void afterTextChanged(Editable s) {}
        };
        etRetailBarcodeSearch.addTextChangedListener(searchWatcher);
        etFnbMenuSearch.addTextChangedListener(searchWatcher);
        etServiceSearch.addTextChangedListener(searchWatcher);

        etRetailBarcodeSearch.setOnEditorActionListener((v, actionId, event) -> {
            boolean enterPressed = event != null
                    && event.getKeyCode() == KeyEvent.KEYCODE_ENTER
                    && event.getAction() == KeyEvent.ACTION_DOWN;
            if (actionId == EditorInfo.IME_ACTION_DONE || enterPressed) {
                String text = etRetailBarcodeSearch.getText().toString().trim();
                if (!text.isEmpty()) {
                    etRetailBarcodeSearch.setText("");
                    handleScannedOrTypedBarcode(text);
                    return true;
                }
            }
            return false;
        });
    }

    private void resolveAndApplyPermanentSectorUI() {
        UserProfile cached = UserRepository.get().cached();
        if (cached != null) {
            businessType = cached.getEffectiveBusinessType();
            setupSectorWorkspace();
            loadPosData();
        } else {
            UserRepository.get().loadProfile(new ResultCallback<UserProfile>() {
                @Override
                public void onSuccess(UserProfile profile) {
                    businessType = profile != null ? profile.getEffectiveBusinessType() : UserProfile.TYPE_RETAIL;
                    setupSectorWorkspace();
                    loadPosData();
                }

                @Override
                public void onError(String message) {
                    businessType = UserProfile.TYPE_RETAIL;
                    setupSectorWorkspace();
                    loadPosData();
                }
            });
        }
    }

    private String[] getActiveSectorCategories() {
        if (UserProfile.TYPE_FNB.equals(businessType)) return CATS_FNB;
        if (UserProfile.TYPE_SERVICE.equals(businessType)) return CATS_SERVICE;
        return CATS_RETAIL;
    }

    private void setupSectorWorkspace() {
        panelRetailTools.setVisibility(View.GONE);
        panelFnbTools.setVisibility(View.GONE);
        panelServiceTools.setVisibility(View.GONE);

        if (UserProfile.TYPE_FNB.equals(businessType)) {
            colorHeaderDark = Color.parseColor("#7C2D12");
            colorAccent = Color.parseColor("#C2410C");
            colorSoftBg = Color.parseColor("#FFEDD5");

            tvPosHeaderTitle.setText("POS Coffee Shop & F&B");
            tvPosModeSubtitle.setText("Mode F&B Terkunci • Meja, Racikan & Open Bill");
            tvPosModeSubtitle.setTextColor(Color.parseColor("#FED7AA"));
            btnAddProduct.setText("+ Menu");
            btnOpenBills.setVisibility(View.VISIBLE);
            btnSaveOpenBill.setVisibility(View.VISIBLE);
            btnSaveOpenBill.setText("Simpan Meja");
            btnCheckout.setText("Bayar Pesanan");
            tvEmptyCatalog.setText("Belum ada menu makanan/minuman.\nKetuk '+ Menu' di kanan atas atau muat contoh menu F&B otomatis di bawah.");

            panelFnbTools.setVisibility(View.VISIBLE);
            renderFnbOrderModePills();
            renderFnbTableChips();
            renderFnbModifierChips();

        } else if (UserProfile.TYPE_SERVICE.equals(businessType)) {
            colorHeaderDark = Color.parseColor("#064E3B");
            colorAccent = Color.parseColor("#0D9488");
            colorSoftBg = Color.parseColor("#CCFBF1");

            tvPosHeaderTitle.setText("POS Layanan & Jasa");
            tvPosModeSubtitle.setText("Mode Jasa Terkunci • Tiket Antrian & Petugas");
            tvPosModeSubtitle.setTextColor(Color.parseColor("#A7F3D0"));
            btnAddProduct.setText("+ Layanan");
            btnOpenBills.setVisibility(View.VISIBLE);
            btnSaveOpenBill.setVisibility(View.VISIBLE);
            btnSaveOpenBill.setText("Simpan Antrian");
            btnCheckout.setText("Selesai & Bayar");
            tvEmptyCatalog.setText("Belum ada daftar layanan jasa.\nKetuk '+ Layanan' di kanan atas atau muat contoh paket jasa otomatis di bawah.");

            panelServiceTools.setVisibility(View.VISIBLE);
            renderServiceQueuePills();

        } else {
            colorHeaderDark = Color.parseColor("#1E3A8A");
            colorAccent = Color.parseColor("#1D4ED8");
            colorSoftBg = Color.parseColor("#DBEAFE");

            tvPosHeaderTitle.setText("POS Kasir Retail");
            tvPosModeSubtitle.setText("Mode Retail Terkunci • Multi-Barcode & Stok Fisik");
            tvPosModeSubtitle.setTextColor(Color.parseColor("#BFDBFE"));
            btnAddProduct.setText("+ Barang");
            btnOpenBills.setVisibility(View.GONE);
            btnSaveOpenBill.setVisibility(View.GONE);
            btnCheckout.setText("Bayar Cepat");
            tvEmptyCatalog.setText("Belum ada stok barang retail.\nKetuk '+ Barang', scan kamera, atau muat contoh barang ber-barcode otomatis di bawah.");

            panelRetailTools.setVisibility(View.VISIBLE);
        }

        layoutPosHeader.setBackgroundColor(colorHeaderDark);
        btnAddProduct.setBackgroundTintList(ColorStateList.valueOf(colorAccent));
        btnCheckout.setBackgroundTintList(ColorStateList.valueOf(colorAccent));
        btnSaveOpenBill.setStrokeColor(ColorStateList.valueOf(colorAccent));
        btnSaveOpenBill.setTextColor(colorAccent);
        btnLoadSampleCatalog.setStrokeColor(ColorStateList.valueOf(colorAccent));
        btnLoadSampleCatalog.setTextColor(colorAccent);
        getWindow().setStatusBarColor(colorHeaderDark);

        selectedCategory = "Semua";
        renderCategoryChips();
    }

    private void confirmLoadSampleCatalog() {
        List<Product> samples = SampleCatalog.forSector(businessType);
        new AlertDialog.Builder(this)
                .setTitle("Muat Contoh Katalog " + UserProfile.businessTypeShortBadge(businessType))
                .setMessage("Tambahkan " + samples.size() + " item contoh realistis ke katalog Anda untuk uji coba cepat? (Item dapat diedit atau dihapus kapan saja).")
                .setPositiveButton("Muat Sekarang", (d, w) ->
                        BusinessRepository.get().saveProductsBatch(samples, new ResultCallback<Void>() {
                            @Override
                            public void onSuccess(Void result) {
                                loadPosData();
                                Toast.makeText(PosActivity.this, "Contoh katalog berhasil dimuat!", Toast.LENGTH_SHORT).show();
                            }

                            @Override
                            public void onError(String message) {
                                Toast.makeText(PosActivity.this, message, Toast.LENGTH_SHORT).show();
                            }
                        }))
                .setNegativeButton("Batal", null)
                .show();
    }

    /** Dialog Input Cepat Pengeluaran Operasional Harian (Listrik, Es Batu, Plastik, Gaji, dll.) */
    private void showQuickExpenseDialog() {
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(18);
        layout.setPadding(pad, pad, pad, pad);

        String[] expCats = {"Bahan Pendukung / Es / Plastik", "Listrik / Air / Internet", "Gaji / Upah Harian", "Sewa & Kebersihan", "Operasional Lainnya"};
        Spinner spCat = new Spinner(this);
        spCat.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, expCats));
        layout.addView(spCat);

        EditText etAmount = new EditText(this);
        etAmount.setHint("Nominal Pengeluaran (Rp)");
        etAmount.setInputType(InputType.TYPE_CLASS_NUMBER);
        layout.addView(etAmount);

        EditText etNote = new EditText(this);
        etNote.setHint("Keterangan (mis. Beli es batu & plastik)");
        layout.addView(etNote);

        CheckBox cbDrawer = new CheckBox(this);
        cbDrawer.setText("Diambil tunai dari laci kasir (kurangi uang laci)");
        cbDrawer.setChecked(true);
        layout.addView(cbDrawer);

        new AlertDialog.Builder(this)
                .setTitle("Catat Pengeluaran Operasional Harian")
                .setView(layout)
                .setPositiveButton("Simpan Biaya", (d, w) -> {
                    long amt = parseLongSafe(etAmount.getText().toString());
                    if (amt <= 0) {
                        Toast.makeText(this, "Masukkan nominal pengeluaran yang valid.", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    Expense exp = new Expense();
                    exp.category = expCats[spCat.getSelectedItemPosition()];
                    exp.amount = amt;
                    exp.note = etNote.getText().toString().trim();
                    exp.fromDrawer = cbDrawer.isChecked();
                    BusinessRepository.get().addExpense(exp, new ResultCallback<Void>() {
                        @Override
                        public void onSuccess(Void result) {
                            Toast.makeText(PosActivity.this,
                                    "Pengeluaran " + BizUtils.rupiah(amt) + " tercatat ke rekap harian & laci kasir!",
                                    Toast.LENGTH_LONG).show();
                        }

                        @Override
                        public void onError(String message) {
                            Toast.makeText(PosActivity.this, message, Toast.LENGTH_SHORT).show();
                        }
                    });
                })
                .setNegativeButton("Batal", null)
                .show();
    }

    /** Pengaturan QRIS Statis Toko, Pajak PPN/PB1, & Service Charge */
    private void showPosConfigDialog() {
        OwnerPinHelper.guard(this, "Pengaturan QRIS & Pajak Toko", () -> {
            String u = uid();
            ScrollView scroll = new ScrollView(this);
            LinearLayout layout = new LinearLayout(this);
            layout.setOrientation(LinearLayout.VERTICAL);
            int pad = dp(18);
            layout.setPadding(pad, pad, pad, pad);
            scroll.addView(layout);

            // QRIS Image Section
            TextView tvQrisStatus = new TextView(this);
            boolean hasQris = QrisStore.has(this, u);
            tvQrisStatus.setText(hasQris
                    ? "✓ Gambar QRIS Toko sudah tersimpan (otomatis tampil saat bayar QRIS)"
                    : "Belum ada gambar QRIS Toko. Upload foto/screenshot barcode QRIS merchant Anda.");
            tvQrisStatus.setTextSize(12f);
            tvQrisStatus.setTextColor(hasQris ? Color.parseColor("#059669") : Color.parseColor("#64748B"));
            layout.addView(tvQrisStatus);

            if (hasQris) {
                Bitmap bmp = QrisStore.load(this, u);
                if (bmp != null) {
                    ImageView iv = new ImageView(this);
                    iv.setImageBitmap(bmp);
                    iv.setAdjustViewBounds(true);
                    iv.setMaxHeight(dp(170));
                    iv.setPadding(0, dp(8), 0, dp(8));
                    layout.addView(iv);
                }
            }

            MaterialButton btnUploadQris = new MaterialButton(this, null,
                    com.google.android.material.R.attr.materialButtonOutlinedStyle);
            btnUploadQris.setText(hasQris ? "Ganti Gambar QRIS Toko" : "Upload Gambar Barcode QRIS Toko");
            btnUploadQris.setAllCaps(false);
            btnUploadQris.setOnClickListener(v -> qrisPickerLauncher.launch("image/*"));
            layout.addView(btnUploadQris);

            // Tax PPN / PB1 Toggle
            CheckBox cbTax = new CheckBox(this);
            cbTax.setText("Aktifkan Pajak (PPN / PB1 Resto)");
            cbTax.setChecked(settings.isTaxEnabled(u));
            cbTax.setPadding(0, dp(10), 0, 0);
            layout.addView(cbTax);

            EditText etTaxPct = new EditText(this);
            etTaxPct.setHint("Persentase Pajak % (contoh: 10 atau 11)");
            etTaxPct.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
            etTaxPct.setText(String.format(Locale.US, "%.0f", settings.getTaxPercent(u)));
            layout.addView(etTaxPct);

            // Service Charge Toggle
            CheckBox cbSvc = new CheckBox(this);
            cbSvc.setText("Aktifkan Service Charge / Biaya Layanan");
            cbSvc.setChecked(settings.isServiceChargeEnabled(u));
            layout.addView(cbSvc);

            EditText etSvcPct = new EditText(this);
            etSvcPct.setHint("Persentase Service Charge % (contoh: 5)");
            etSvcPct.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
            etSvcPct.setText(String.format(Locale.US, "%.0f", settings.getServiceChargePercent(u)));
            layout.addView(etSvcPct);

            AlertDialog.Builder b = new AlertDialog.Builder(this)
                    .setTitle("Pengaturan QRIS, Pajak & Layanan")
                    .setView(scroll)
                    .setPositiveButton("Simpan", (d, w) -> {
                        float taxP = parseFloatSafe(etTaxPct.getText().toString(), 10f);
                        float svcP = parseFloatSafe(etSvcPct.getText().toString(), 5f);
                        settings.setTaxConfig(u, cbTax.isChecked(), taxP);
                        settings.setServiceChargeConfig(u, cbSvc.isChecked(), svcP);
                        renderCartSummary();
                        Toast.makeText(this, "Pengaturan POS tersimpan!", Toast.LENGTH_SHORT).show();
                    })
                    .setNegativeButton("Tutup", null);

            if (hasQris) {
                b.setNeutralButton("Hapus QRIS", (d, w) -> {
                    QrisStore.delete(this, u);
                    Toast.makeText(this, "Gambar QRIS dihapus.", Toast.LENGTH_SHORT).show();
                });
            }
            b.show();
        });
    }

    private void renderFnbOrderModePills() {
        containerFnbOrderModes.removeAllViews();
        int padV = dp(7);
        for (int i = 0; i < FNB_ORDER_MODES.length; i++) {
            String mode = FNB_ORDER_MODES[i];
            boolean active = mode.equals(selectedFnbOrderMode);
            TextView pill = new TextView(this);
            pill.setText(mode);
            pill.setGravity(Gravity.CENTER);
            pill.setTextSize(12f);
            pill.setTypeface(null, Typeface.BOLD);
            pill.setPadding(dp(8), padV, dp(8), padV);
            pill.setBackground(makeRoundedDrawable(
                    active ? colorAccent : Color.WHITE,
                    active ? colorAccent : Color.parseColor("#FDBA74"),
                    dp(10)));
            pill.setTextColor(active ? Color.WHITE : colorHeaderDark);

            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            if (i > 0) lp.leftMargin = dp(6);
            pill.setLayoutParams(lp);
            pill.setOnClickListener(v -> {
                selectedFnbOrderMode = mode;
                if ("Take Away".equals(mode) && etFnbTableOrGuest.getText().toString().startsWith("Meja ")) {
                    etFnbTableOrGuest.setText("Take Away");
                }
                renderFnbOrderModePills();
            });
            containerFnbOrderModes.addView(pill);
        }
    }

    private void renderFnbTableChips() {
        containerFnbTables.removeAllViews();
        for (String tbl : FNB_QUICK_TABLES) {
            TextView chip = new TextView(this);
            chip.setText(tbl);
            chip.setTextSize(11.5f);
            chip.setTypeface(null, Typeface.BOLD);
            chip.setPadding(dp(12), dp(5), dp(12), dp(5));
            chip.setBackground(makeRoundedDrawable(Color.WHITE, Color.parseColor("#FED7AA"), dp(99)));
            chip.setTextColor(colorHeaderDark);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.rightMargin = dp(6);
            chip.setLayoutParams(lp);
            chip.setOnClickListener(v -> {
                selectedFnbOrderMode = "Dine-In";
                etFnbTableOrGuest.setText(tbl);
                renderFnbOrderModePills();
            });
            containerFnbTables.addView(chip);
        }
    }

    private void renderFnbModifierChips() {
        containerFnbModifiers.removeAllViews();
        for (String mod : FNB_MODIFIERS) {
            TextView chip = new TextView(this);
            chip.setText("+ " + mod);
            chip.setTextSize(11f);
            chip.setTypeface(null, Typeface.BOLD);
            chip.setPadding(dp(10), dp(4), dp(10), dp(4));
            chip.setBackground(makeRoundedDrawable(colorSoftBg, Color.parseColor("#FDBA74"), dp(99)));
            chip.setTextColor(colorAccent);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.rightMargin = dp(6);
            chip.setLayoutParams(lp);
            chip.setOnClickListener(v -> {
                String curr = etFnbKitchenNote.getText().toString().trim();
                if (curr.isEmpty()) {
                    etFnbKitchenNote.setText(mod);
                } else if (!curr.contains(mod)) {
                    etFnbKitchenNote.setText(curr + ", " + mod);
                }
            });
            containerFnbModifiers.addView(chip);
        }
    }

    private void renderServiceQueuePills() {
        containerServiceModes.removeAllViews();
        for (int i = 0; i < SERVICE_QUEUE_MODES.length; i++) {
            String mode = SERVICE_QUEUE_MODES[i];
            boolean active = mode.equals(selectedServiceMode);
            TextView pill = new TextView(this);
            pill.setText(mode);
            pill.setGravity(Gravity.CENTER);
            pill.setTextSize(12f);
            pill.setTypeface(null, Typeface.BOLD);
            pill.setPadding(dp(8), dp(7), dp(8), dp(7));
            pill.setBackground(makeRoundedDrawable(
                    active ? colorAccent : Color.WHITE,
                    active ? colorAccent : Color.parseColor("#99F6E4"),
                    dp(10)));
            pill.setTextColor(active ? Color.WHITE : colorHeaderDark);

            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            if (i > 0) lp.leftMargin = dp(6);
            pill.setLayoutParams(lp);
            pill.setOnClickListener(v -> {
                selectedServiceMode = mode;
                renderServiceQueuePills();
            });
            containerServiceModes.addView(pill);
        }
    }

    private void loadPosData() {
        BusinessRepository.get().loadProducts(new ResultCallback<List<Product>>() {
            @Override
            public void onSuccess(List<Product> result) {
                allProducts.clear();
                if (result != null) allProducts.addAll(result);
                updateRetailStatsBar();
                renderProductCatalog();
                renderCartSummary();
            }

            @Override
            public void onError(String message) {
                Toast.makeText(PosActivity.this, message, Toast.LENGTH_SHORT).show();
            }
        });

        if (!UserProfile.TYPE_RETAIL.equals(businessType)) {
            BusinessRepository.get().loadOpenBills(new ResultCallback<List<OpenBill>>() {
                @Override
                public void onSuccess(List<OpenBill> result) {
                    openBills.clear();
                    if (result != null) openBills.addAll(result);
                    String prefix = UserProfile.TYPE_FNB.equals(businessType) ? "Meja (" : "Antrian (";
                    btnOpenBills.setText(prefix + openBills.size() + ")");
                }

                @Override
                public void onError(String message) {}
            });
        }

        BusinessRepository.get().loadKasbonSales(new ResultCallback<List<PosSale>>() {
            @Override
            public void onSuccess(List<PosSale> list) {
                int count = list != null ? list.size() : 0;
                btnNavKasbon.setText(count > 0 ? ("Buku Kasbon (" + count + ")") : "Buku Kasbon");
            }

            @Override
            public void onError(String message) {}
        });
    }

    private void updateRetailStatsBar() {
        if (!UserProfile.TYPE_RETAIL.equals(businessType)) return;
        int multiCount = 0;
        int lowStockCount = 0;
        for (Product p : allProducts) {
            if (p.getBarcodeCount() > 1) multiCount++;
            if (!p.unlimitedStock && p.stock <= 5) lowStockCount++;
        }
        tvRetailSkuStats.setText(allProducts.size() + " SKU Barang • " + multiCount + " Multi-Barcode");
        btnRetailLowStockFilter.setText(filterLowStockOnly
                ? ("✓ Stok Menipis (" + lowStockCount + ")")
                : ("Stok Menipis (" + lowStockCount + ")"));
        btnRetailLowStockFilter.setBackground(makeRoundedDrawable(
                filterLowStockOnly ? Color.parseColor("#FEE2E2") : colorSoftBg,
                filterLowStockOnly ? Color.parseColor("#EF4444") : colorAccent,
                dp(99)));
        btnRetailLowStockFilter.setTextColor(filterLowStockOnly
                ? Color.parseColor("#B91C1C")
                : colorAccent);
    }

    private void launchCameraScanner(EditText targetInput) {
        this.pendingBarcodeEditTarget = targetInput;
        ScanOptions options = new ScanOptions();
        options.setPrompt("Arahkan kamera ke Barcode Barang Retail");
        options.setBeepEnabled(true);
        options.setOrientationLocked(true);
        barcodeLauncher.launch(options);
    }

    private void appendBarcodeToEditText(EditText et, String newCode) {
        Product conflict = findProductByBarcode(newCode);
        if (conflict != null) {
            Toast.makeText(this, "Perhatian: Barcode " + newCode + " sudah terdaftar pada '" + conflict.name + "'", Toast.LENGTH_LONG).show();
        }
        String curr = et.getText().toString().trim();
        if (curr.isEmpty()) {
            et.setText(newCode);
        } else if (!curr.contains(newCode)) {
            et.setText(curr + ", " + newCode);
        }
    }

    private Product findProductByBarcode(String rawCode) {
        if (rawCode == null || rawCode.trim().isEmpty()) return null;
        for (Product p : allProducts) {
            if (p.hasBarcode(rawCode)) return p;
        }
        return null;
    }

    private Product findProductById(String id) {
        for (Product p : allProducts) {
            if (p.id != null && p.id.equals(id)) return p;
        }
        return null;
    }

    private void handleScannedOrTypedBarcode(String code) {
        Product matched = findProductByBarcode(code);
        if (matched != null) {
            addToCart(matched, 1);
            Toast.makeText(this, "+1 " + matched.name + " (Barcode cocok!)", Toast.LENGTH_SHORT).show();
            return;
        }

        String[] options = allProducts.isEmpty()
                ? new String[]{"Buat Barang Retail Baru dengan Barcode Ini"}
                : new String[]{
                        "Gabungkan ke Barang yang Sudah Ada (Multi-Barcode)",
                        "Buat Barang Retail Baru dengan Barcode Ini"
                };

        new AlertDialog.Builder(this)
                .setTitle("Barcode Baru Terdeteksi: " + code)
                .setItems(options, (dialog, which) -> {
                    if (!allProducts.isEmpty() && which == 0) {
                        showLinkBarcodeToExistingProductDialog(code);
                    } else {
                        showSectorItemEditorDialog(null, code);
                    }
                })
                .setNegativeButton("Batal", null)
                .show();
    }

    private void showLinkBarcodeToExistingProductDialog(String newBarcode) {
        String[] productNames = new String[allProducts.size()];
        for (int i = 0; i < allProducts.size(); i++) {
            Product p = allProducts.get(i);
            productNames[i] = p.name + " (" + BizUtils.rupiah(p.sellPrice) + " • " + p.getBarcodeCount() + " barcode)";
        }

        new AlertDialog.Builder(this)
                .setTitle("Gabungkan Barcode " + newBarcode + " ke Barang:")
                .setItems(productNames, (d, idx) -> {
                    Product target = allProducts.get(idx);
                    if (target.barcodes == null) target.barcodes = new ArrayList<>();
                    if (!target.hasBarcode(newBarcode)) {
                        target.barcodes.add(newBarcode);
                    }
                    BusinessRepository.get().saveProduct(target, new ResultCallback<Void>() {
                        @Override
                        public void onSuccess(Void result) {
                            addToCart(target, 1);
                            updateRetailStatsBar();
                            renderProductCatalog();
                            Toast.makeText(PosActivity.this,
                                    "Barcode digabungkan ke '" + target.name + "' (Total " + target.getBarcodeCount() + " barcode)!",
                                    Toast.LENGTH_LONG).show();
                        }

                        @Override
                        public void onError(String message) {
                            Toast.makeText(PosActivity.this, message, Toast.LENGTH_SHORT).show();
                        }
                    });
                })
                .show();
    }

    private void renderCategoryChips() {
        containerCategories.removeAllViews();
        String[] cats = getActiveSectorCategories();
        for (String cat : cats) {
            TextView chip = new TextView(this);
            chip.setText(cat);
            boolean active = cat.equals(selectedCategory);
            chip.setBackground(makeRoundedDrawable(
                    active ? colorAccent : colorSoftBg,
                    colorAccent,
                    dp(99)));
            chip.setTextColor(active ? Color.WHITE : colorAccent);
            chip.setTextSize(12f);
            chip.setTypeface(null, Typeface.BOLD);
            chip.setPadding(dp(14), dp(6), dp(14), dp(6));

            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.rightMargin = dp(6);
            chip.setLayoutParams(lp);

            chip.setOnClickListener(v -> {
                selectedCategory = cat;
                renderCategoryChips();
                renderProductCatalog();
            });
            containerCategories.addView(chip);
        }
    }

    private void renderProductCatalog() {
        containerProducts.removeAllViews();
        List<Product> filtered = new ArrayList<>();
        String q = searchQuery.toLowerCase(Locale.ROOT);

        for (Product p : allProducts) {
            boolean catOk = "Semua".equals(selectedCategory)
                    || (p.category != null && p.category.equalsIgnoreCase(selectedCategory));
            boolean qOk = q.isEmpty()
                    || (p.name != null && p.name.toLowerCase(Locale.ROOT).contains(q))
                    || p.hasBarcode(searchQuery);
            boolean stockFilterOk = !UserProfile.TYPE_RETAIL.equals(businessType)
                    || !filterLowStockOnly
                    || (!p.unlimitedStock && p.stock <= 5);
            if (catOk && qOk && stockFilterOk) filtered.add(p);
        }

        if (filtered.isEmpty()) {
            layoutEmptyCatalog.setVisibility(View.VISIBLE);
            btnLoadSampleCatalog.setVisibility(allProducts.isEmpty() ? View.VISIBLE : View.GONE);
            return;
        }
        layoutEmptyCatalog.setVisibility(View.GONE);

        if (UserProfile.TYPE_FNB.equals(businessType)) {
            renderFnbTwoColumnMenuGrid(filtered);
        } else if (UserProfile.TYPE_SERVICE.equals(businessType)) {
            renderServiceTicketCatalog(filtered);
        } else {
            renderRetailInventoryCatalog(filtered);
        }
    }

    /** Dialog Restok Cepat Barang Retail saat kiriman supplier datang */
    private void showQuickRestockDialog(Product p) {
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(18);
        layout.setPadding(pad, pad, pad, pad);

        TextView tvCurr = new TextView(this);
        tvCurr.setText("Stok saat ini: " + p.stock + " pcs • HPP: " + BizUtils.rupiah(p.costPrice));
        tvCurr.setPadding(0, 0, 0, dp(8));
        layout.addView(tvCurr);

        EditText etAddQty = new EditText(this);
        etAddQty.setHint("Jumlah Stok Masuk (+ pcs)");
        etAddQty.setInputType(InputType.TYPE_CLASS_NUMBER);
        etAddQty.setText("24");
        layout.addView(etAddQty);

        EditText etNewCost = new EditText(this);
        etNewCost.setHint("HPP Baru per Pcs (opsional)");
        etNewCost.setInputType(InputType.TYPE_CLASS_NUMBER);
        etNewCost.setText(String.valueOf(p.costPrice));
        layout.addView(etNewCost);

        new AlertDialog.Builder(this)
                .setTitle("Restok Cepat: " + p.name)
                .setView(layout)
                .setPositiveButton("Tambah Stok", (d, w) -> {
                    int add = (int) parseLongSafe(etAddQty.getText().toString());
                    long cost = parseLongSafe(etNewCost.getText().toString());
                    if (add <= 0) {
                        Toast.makeText(this, "Masukkan jumlah stok masuk > 0.", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    BusinessRepository.get().restockProduct(p, add, cost, new ResultCallback<Void>() {
                        @Override
                        public void onSuccess(Void result) {
                            updateRetailStatsBar();
                            renderProductCatalog();
                            Toast.makeText(PosActivity.this, "Stok '" + p.name + "' bertambah +" + add + "!", Toast.LENGTH_SHORT).show();
                        }

                        @Override
                        public void onError(String message) {
                            Toast.makeText(PosActivity.this, message, Toast.LENGTH_SHORT).show();
                        }
                    });
                })
                .setNegativeButton("Batal", null)
                .show();
    }

    private void renderRetailInventoryCatalog(List<Product> items) {
        for (Product p : items) {
            LinearLayout card = new LinearLayout(this);
            card.setOrientation(LinearLayout.HORIZONTAL);
            card.setGravity(Gravity.CENTER_VERTICAL);
            card.setBackground(makeRoundedDrawable(Color.WHITE, Color.parseColor("#E2E8F0"), dp(14)));
            card.setPadding(dp(12), dp(11), dp(12), dp(11));

            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.bottomMargin = dp(8);
            card.setLayoutParams(lp);

            LinearLayout info = new LinearLayout(this);
            info.setOrientation(LinearLayout.VERTICAL);
            info.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            TextView tvName = new TextView(this);
            tvName.setText(p.name);
            tvName.setTextColor(Color.parseColor("#0F172A"));
            tvName.setTextSize(14f);
            tvName.setTypeface(null, Typeface.BOLD);

            TextView tvPrice = new TextView(this);
            tvPrice.setText(BizUtils.rupiah(p.sellPrice) + " • Margin " + BizUtils.rupiah(p.getUnitProfit()));
            tvPrice.setTextColor(colorAccent);
            tvPrice.setTextSize(12f);
            tvPrice.setTypeface(null, Typeface.BOLD);

            LinearLayout badgeRow = new LinearLayout(this);
            badgeRow.setOrientation(LinearLayout.HORIZONTAL);
            badgeRow.setGravity(Gravity.CENTER_VERTICAL);
            badgeRow.setPadding(0, dp(5), 0, 0);

            boolean low = !p.unlimitedStock && p.stock <= 5;
            TextView badgeStock = new TextView(this);
            badgeStock.setText(p.unlimitedStock ? "Stok Fleksibel"
                    : (p.stock <= 0 ? "HABIS (0) • +Restok" : (low ? ("Sisa " + p.stock + " • +Restok") : ("Stok: " + p.stock + " • +Stok"))));
            badgeStock.setTextSize(10.5f);
            badgeStock.setTypeface(null, Typeface.BOLD);
            badgeStock.setPadding(dp(8), dp(3), dp(8), dp(3));
            badgeStock.setBackground(makeRoundedDrawable(
                    low ? Color.parseColor("#FEE2E2") : Color.parseColor("#ECFDF5"),
                    low ? Color.parseColor("#FCA5A5") : Color.parseColor("#6EE7B7"),
                    dp(6)));
            badgeStock.setTextColor(low ? Color.parseColor("#B91C1C") : Color.parseColor("#047857"));
            badgeStock.setOnClickListener(v -> showQuickRestockDialog(p));
            badgeRow.addView(badgeStock);

            TextView badgeBarcode = new TextView(this);
            badgeBarcode.setText(p.getBarcodeCount() > 0 ? (p.getBarcodeCount() + " Barcode") : "Non-Barcode");
            badgeBarcode.setTextSize(10.5f);
            badgeBarcode.setTypeface(null, Typeface.BOLD);
            badgeBarcode.setPadding(dp(8), dp(3), dp(8), dp(3));
            badgeBarcode.setBackground(makeRoundedDrawable(colorSoftBg, Color.parseColor("#BFDBFE"), dp(6)));
            badgeBarcode.setTextColor(colorAccent);
            LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            blp.leftMargin = dp(6);
            badgeBarcode.setLayoutParams(blp);
            badgeRow.addView(badgeBarcode);

            info.addView(tvName);
            info.addView(tvPrice);
            info.addView(badgeRow);

            TextView btnEdit = new TextView(this);
            btnEdit.setText("Edit");
            btnEdit.setTextColor(Color.parseColor("#64748B"));
            btnEdit.setTextSize(11.5f);
            btnEdit.setTypeface(null, Typeface.BOLD);
            btnEdit.setPadding(dp(6), dp(8), dp(8), dp(8));
            btnEdit.setOnClickListener(v -> OwnerPinHelper.guard(this, "Edit Produk & HPP", () -> showSectorItemEditorDialog(p, null)));

            MaterialButton btnAdd = new MaterialButton(this);
            int inCart = cartQtyByProductId.containsKey(p.id) ? cartQtyByProductId.get(p.id) : 0;
            btnAdd.setText(inCart > 0 ? ("+ (" + inCart + ")") : "+ Beli");
            btnAdd.setAllCaps(false);
            btnAdd.setTextSize(11.5f);
            btnAdd.setBackgroundTintList(ColorStateList.valueOf(colorAccent));
            btnAdd.setOnClickListener(v -> addToCart(p, 1));

            card.addView(info);
            card.addView(btnEdit);
            card.addView(btnAdd);
            card.setOnClickListener(v -> addToCart(p, 1));
            containerProducts.addView(card);
        }
    }

    private void renderFnbTwoColumnMenuGrid(List<Product> items) {
        for (int i = 0; i < items.size(); i += 2) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            rlp.bottomMargin = dp(10);
            row.setLayoutParams(rlp);

            View card1 = buildFnbMenuCard(items.get(i));
            LinearLayout.LayoutParams lp1 = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            lp1.rightMargin = dp(5);
            card1.setLayoutParams(lp1);
            row.addView(card1);

            if (i + 1 < items.size()) {
                View card2 = buildFnbMenuCard(items.get(i + 1));
                LinearLayout.LayoutParams lp2 = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
                lp2.leftMargin = dp(5);
                card2.setLayoutParams(lp2);
                row.addView(card2);
            } else {
                View spacer = new View(this);
                LinearLayout.LayoutParams lp2 = new LinearLayout.LayoutParams(0, 1, 1f);
                lp2.leftMargin = dp(5);
                spacer.setLayoutParams(lp2);
                row.addView(spacer);
            }
            containerProducts.addView(row);
        }
    }

    private View buildFnbMenuCard(Product p) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(makeRoundedDrawable(Color.WHITE, Color.parseColor("#FED7AA"), dp(16)));
        card.setPadding(dp(12), dp(12), dp(12), dp(12));

        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);

        TextView tvCat = new TextView(this);
        tvCat.setText(p.category != null ? p.category : "Menu F&B");
        tvCat.setTextSize(10f);
        tvCat.setTypeface(null, Typeface.BOLD);
        tvCat.setTextColor(colorAccent);
        tvCat.setBackground(makeRoundedDrawable(colorSoftBg, Color.parseColor("#FDBA74"), dp(8)));
        tvCat.setPadding(dp(8), dp(3), dp(8), dp(3));
        top.addView(tvCat);

        View flex = new View(this);
        flex.setLayoutParams(new LinearLayout.LayoutParams(0, 1, 1f));
        top.addView(flex);

        TextView tvEdit = new TextView(this);
        tvEdit.setText("Edit");
        tvEdit.setTextSize(11f);
        tvEdit.setTypeface(null, Typeface.BOLD);
        tvEdit.setTextColor(Color.parseColor("#9A3412"));
        tvEdit.setOnClickListener(v -> OwnerPinHelper.guard(this, "Edit Menu F&B", () -> showSectorItemEditorDialog(p, null)));
        top.addView(tvEdit);

        TextView tvName = new TextView(this);
        tvName.setText(p.name);
        tvName.setTextColor(Color.parseColor("#1C1917"));
        tvName.setTextSize(14f);
        tvName.setTypeface(null, Typeface.BOLD);
        tvName.setPadding(0, dp(8), 0, dp(2));

        TextView tvPrice = new TextView(this);
        tvPrice.setText(BizUtils.rupiah(p.sellPrice));
        tvPrice.setTextColor(colorAccent);
        tvPrice.setTextSize(13.5f);
        tvPrice.setTypeface(null, Typeface.BOLD);

        TextView tvPortion = new TextView(this);
        tvPortion.setText(p.unlimitedStock ? "Tersedia (Racikan Fresh)" : ("Sisa Porsi: " + p.stock));
        tvPortion.setTextColor(Color.parseColor("#78716C"));
        tvPortion.setTextSize(11f);
        tvPortion.setPadding(0, dp(2), 0, dp(8));

        int inCart = cartQtyByProductId.containsKey(p.id) ? cartQtyByProductId.get(p.id) : 0;
        MaterialButton btnOrder = new MaterialButton(this);
        btnOrder.setText(inCart > 0 ? ("Dipesan (" + inCart + ")  +") : "+ Pesan Menu");
        btnOrder.setAllCaps(false);
        btnOrder.setTextSize(12f);
        btnOrder.setBackgroundTintList(ColorStateList.valueOf(colorAccent));
        btnOrder.setCornerRadius(dp(10));
        btnOrder.setOnClickListener(v -> addToCart(p, 1));

        card.addView(top);
        card.addView(tvName);
        card.addView(tvPrice);
        card.addView(tvPortion);
        card.addView(btnOrder);
        card.setOnClickListener(v -> addToCart(p, 1));
        return card;
    }

    private void renderServiceTicketCatalog(List<Product> items) {
        for (Product p : items) {
            LinearLayout wrapper = new LinearLayout(this);
            wrapper.setOrientation(LinearLayout.HORIZONTAL);
            wrapper.setBackground(makeRoundedDrawable(Color.WHITE, Color.parseColor("#99F6E4"), dp(14)));
            LinearLayout.LayoutParams wlp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            wlp.bottomMargin = dp(9);
            wrapper.setLayoutParams(wlp);

            View stripe = new View(this);
            stripe.setLayoutParams(new LinearLayout.LayoutParams(dp(7), ViewGroup.LayoutParams.MATCH_PARENT));
            stripe.setBackground(makeRoundedDrawable(colorAccent, colorAccent, dp(6)));
            wrapper.addView(stripe);

            LinearLayout body = new LinearLayout(this);
            body.setOrientation(LinearLayout.HORIZONTAL);
            body.setGravity(Gravity.CENTER_VERTICAL);
            body.setPadding(dp(12), dp(12), dp(12), dp(12));
            body.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            LinearLayout info = new LinearLayout(this);
            info.setOrientation(LinearLayout.VERTICAL);
            info.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            TextView tvTag = new TextView(this);
            tvTag.setText((p.category != null ? p.category.toUpperCase(Locale.ROOT) : "PAKET JASA"));
            tvTag.setTextSize(10f);
            tvTag.setTypeface(null, Typeface.BOLD);
            tvTag.setTextColor(colorAccent);

            TextView tvName = new TextView(this);
            tvName.setText(p.name);
            tvName.setTextColor(Color.parseColor("#0F172A"));
            tvName.setTextSize(14.5f);
            tvName.setTypeface(null, Typeface.BOLD);
            tvName.setPadding(0, dp(2), 0, dp(2));

            TextView tvTariff = new TextView(this);
            tvTariff.setText("Tarif Jasa: " + BizUtils.rupiah(p.sellPrice)
                    + (p.costPrice > 0 ? (" • Komisi/Modal " + BizUtils.rupiah(p.costPrice)) : ""));
            tvTariff.setTextColor(colorHeaderDark);
            tvTariff.setTextSize(12f);
            tvTariff.setTypeface(null, Typeface.BOLD);

            info.addView(tvTag);
            info.addView(tvName);
            info.addView(tvTariff);

            TextView btnEdit = new TextView(this);
            btnEdit.setText("Edit");
            btnEdit.setTextColor(Color.parseColor("#64748B"));
            btnEdit.setTextSize(11.5f);
            btnEdit.setTypeface(null, Typeface.BOLD);
            btnEdit.setPadding(dp(8), dp(8), dp(10), dp(8));
            btnEdit.setOnClickListener(v -> OwnerPinHelper.guard(this, "Edit Tarif Jasa", () -> showSectorItemEditorDialog(p, null)));

            int inCart = cartQtyByProductId.containsKey(p.id) ? cartQtyByProductId.get(p.id) : 0;
            MaterialButton btnPick = new MaterialButton(this);
            btnPick.setText(inCart > 0 ? ("Dipilih (" + inCart + ")") : "+ Pilih Jasa");
            btnPick.setAllCaps(false);
            btnPick.setTextSize(11.5f);
            btnPick.setBackgroundTintList(ColorStateList.valueOf(colorAccent));
            btnPick.setOnClickListener(v -> addToCart(p, 1));

            body.addView(info);
            body.addView(btnEdit);
            body.addView(btnPick);
            wrapper.addView(body);
            wrapper.setOnClickListener(v -> addToCart(p, 1));
            containerProducts.addView(wrapper);
        }
    }

    private void addToCart(Product p, int delta) {
        if (p == null || p.id == null) return;
        int curr = cartQtyByProductId.containsKey(p.id) ? cartQtyByProductId.get(p.id) : 0;
        int next = curr + delta;
        if (!p.unlimitedStock && next > p.stock) {
            Toast.makeText(this, "Stok '" + p.name + "' tersisa " + p.stock, Toast.LENGTH_SHORT).show();
            return;
        }
        if (next <= 0) {
            cartQtyByProductId.remove(p.id);
        } else {
            cartQtyByProductId.put(p.id, next);
        }
        renderProductCatalog();
        renderCartSummary();
    }

    private void renderCartSummary() {
        containerCartPreview.removeAllViews();
        int totalItems = 0;
        long subtotal = 0L;

        for (Map.Entry<String, Integer> entry : new ArrayList<>(cartQtyByProductId.entrySet())) {
            Product p = findProductById(entry.getKey());
            if (p == null) continue;
            int qty = entry.getValue();
            totalItems += qty;
            subtotal += p.sellPrice * qty;

            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(0, dp(2), 0, dp(2));

            TextView tvLine = new TextView(this);
            tvLine.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            tvLine.setText(p.name + " × " + qty + " (" + BizUtils.rupiah(p.sellPrice * qty) + ")");
            tvLine.setTextColor(Color.parseColor("#0F172A"));
            tvLine.setTextSize(12.5f);

            TextView btnMinus = new TextView(this);
            btnMinus.setText(" − ");
            btnMinus.setTextSize(16f);
            btnMinus.setTypeface(null, Typeface.BOLD);
            btnMinus.setTextColor(Color.parseColor("#DC2626"));
            btnMinus.setPadding(dp(6), 0, dp(6), 0);
            btnMinus.setOnClickListener(v -> addToCart(p, -1));

            TextView btnPlus = new TextView(this);
            btnPlus.setText(" + ");
            btnPlus.setTextSize(16f);
            btnPlus.setTypeface(null, Typeface.BOLD);
            btnPlus.setTextColor(colorAccent);
            btnPlus.setPadding(dp(6), 0, dp(6), 0);
            btnPlus.setOnClickListener(v -> addToCart(p, 1));

            row.addView(tvLine);
            row.addView(btnMinus);
            row.addView(btnPlus);
            containerCartPreview.addView(row);
        }

        String u = uid();
        long svc = settings.isServiceChargeEnabled(u)
                ? Math.round(subtotal * (settings.getServiceChargePercent(u) / 100.0)) : 0L;
        long tax = settings.isTaxEnabled(u)
                ? Math.round((subtotal + svc) * (settings.getTaxPercent(u) / 100.0)) : 0L;
        long estTotal = subtotal + svc + tax;

        String taxBadge = (svc > 0 || tax > 0) ? " (termasuk Pajak/Layanan)" : "";
        String emptyLabel = UserProfile.TYPE_FNB.equals(businessType)
                ? "Belum ada pesanan meja (0 menu)"
                : (UserProfile.TYPE_SERVICE.equals(businessType)
                        ? "Belum ada layanan dipilih (0 jasa)"
                        : "Keranjang belanja kosong (0 barang)");
        tvCartCount.setText(totalItems == 0
                ? emptyLabel
                : (totalItems + " item" + taxBadge + (activeOpenBillId != null ? " • Tagihan Aktif" : "")));
        tvCartTotal.setText(BizUtils.rupiah(estTotal));
        btnCheckout.setEnabled(totalItems > 0);
        btnSaveOpenBill.setEnabled(totalItems > 0);
    }

    private void showSectorItemEditorDialog(Product existing, String initialBarcode) {
        boolean isRetail = UserProfile.TYPE_RETAIL.equals(businessType);
        boolean isFnb = UserProfile.TYPE_FNB.equals(businessType);
        boolean isService = UserProfile.TYPE_SERVICE.equals(businessType);

        ScrollView scroll = new ScrollView(this);
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(18);
        layout.setPadding(pad, pad, pad, pad);
        scroll.addView(layout);

        EditText etName = new EditText(this);
        etName.setHint(isFnb
                ? "Nama Menu (mis. Kopi Susu Gula Aren)"
                : (isService ? "Nama Layanan Jasa (mis. Gentleman Haircut)" : "Nama Barang Retail (mis. Permen Yupi 1000)"));
        if (existing != null) etName.setText(existing.name);
        layout.addView(etName);

        String[] activeCats = getActiveSectorCategories();
        String[] formCats = new String[activeCats.length - 1];
        System.arraycopy(activeCats, 1, formCats, 0, formCats.length);

        Spinner spCategory = new Spinner(this);
        spCategory.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, formCats));
        if (existing != null && existing.category != null) {
            for (int i = 0; i < formCats.length; i++) {
                if (formCats[i].equalsIgnoreCase(existing.category)) {
                    spCategory.setSelection(i);
                    break;
                }
            }
        }
        layout.addView(spCategory);

        EditText etSell = new EditText(this);
        etSell.setHint(isService ? "Tarif Jasa (Rp)" : (isFnb ? "Harga Menu (Rp)" : "Harga Jual Barang (Rp)"));
        etSell.setInputType(InputType.TYPE_CLASS_NUMBER);
        if (existing != null) etSell.setText(String.valueOf(existing.sellPrice));
        layout.addView(etSell);

        EditText etCost = new EditText(this);
        etCost.setHint(isService
                ? "Komisi Petugas / Modal Bahan per Jasa (Rp)"
                : (isFnb ? "HPP Resep / Bahan Baku per Porsi (Rp)" : "HPP Modal Beli Barang per Pcs (Rp)"));
        etCost.setInputType(InputType.TYPE_CLASS_NUMBER);
        if (existing != null) etCost.setText(String.valueOf(existing.costPrice));
        layout.addView(etCost);

        CheckBox cbLimitPortion = new CheckBox(this);
        EditText etStock = new EditText(this);
        etStock.setInputType(InputType.TYPE_CLASS_NUMBER);

        if (isRetail) {
            etStock.setHint("Jumlah Stok Gudang Fisik (Pcs)");
            etStock.setText(existing != null ? String.valueOf(existing.stock) : "50");
            layout.addView(etStock);
        } else if (isFnb) {
            cbLimitPortion.setText("Batasi Kuota Porsi Harian Menu Ini");
            boolean limited = existing != null && !existing.unlimitedStock;
            cbLimitPortion.setChecked(limited);
            layout.addView(cbLimitPortion);

            etStock.setHint("Kuota Porsi Tersedia Hari Ini");
            etStock.setText(existing != null && !existing.unlimitedStock ? String.valueOf(existing.stock) : "30");
            etStock.setVisibility(limited ? View.VISIBLE : View.GONE);
            cbLimitPortion.setOnCheckedChangeListener((b, checked) ->
                    etStock.setVisibility(checked ? View.VISIBLE : View.GONE));
            layout.addView(etStock);
        }

        EditText etBarcodes = new EditText(this);
        if (isRetail) {
            TextView tvBarcodeHelp = new TextView(this);
            tvBarcodeHelp.setText("Multi-Barcode Barang (Pisahkan koma jika 1 barang punya banyak barcode):");
            tvBarcodeHelp.setTextSize(12f);
            tvBarcodeHelp.setPadding(0, dp(10), 0, dp(4));
            layout.addView(tvBarcodeHelp);

            etBarcodes.setHint("Contoh: 8991001, 8991002, 8991003");
            if (existing != null && existing.barcodes != null && !existing.barcodes.isEmpty()) {
                StringBuilder sb = new StringBuilder();
                for (int i = 0; i < existing.barcodes.size(); i++) {
                    if (i > 0) sb.append(", ");
                    sb.append(existing.barcodes.get(i));
                }
                etBarcodes.setText(sb.toString());
            } else if (initialBarcode != null) {
                etBarcodes.setText(initialBarcode);
            }
            layout.addView(etBarcodes);

            MaterialButton btnScanAddBarcode = new MaterialButton(this, null,
                    com.google.android.material.R.attr.materialButtonOutlinedStyle);
            btnScanAddBarcode.setText("+ Scan Kamera Tambah Barcode Kemasan");
            btnScanAddBarcode.setAllCaps(false);
            btnScanAddBarcode.setOnClickListener(v -> launchCameraScanner(etBarcodes));
            layout.addView(btnScanAddBarcode);
        }

        String dialogTitle = existing == null
                ? (isFnb ? "Tambah Menu F&B Baru" : (isService ? "Tambah Paket Layanan Jasa" : "Tambah Barang Retail (Multi-Barcode)"))
                : (isFnb ? "Edit Menu F&B" : (isService ? "Edit Paket Layanan Jasa" : "Edit Barang & Multi-Barcode"));

        AlertDialog.Builder builder = new AlertDialog.Builder(this)
                .setTitle(dialogTitle)
                .setView(scroll)
                .setPositiveButton("Simpan", (d, w) -> {
                    String name = etName.getText().toString().trim();
                    long sell = parseLongSafe(etSell.getText().toString());
                    long cost = parseLongSafe(etCost.getText().toString());
                    String cat = formCats[spCategory.getSelectedItemPosition()];

                    if (name.isEmpty() || sell <= 0) {
                        Toast.makeText(this, "Nama dan harga wajib diisi.", Toast.LENGTH_SHORT).show();
                        return;
                    }

                    boolean unlim;
                    int stock;
                    if (isService) {
                        unlim = true;
                        stock = 0;
                    } else if (isFnb) {
                        unlim = !cbLimitPortion.isChecked();
                        stock = unlim ? 0 : (int) parseLongSafe(etStock.getText().toString());
                    } else {
                        unlim = false;
                        stock = (int) parseLongSafe(etStock.getText().toString());
                    }

                    List<String> codes = new ArrayList<>();
                    if (isRetail) {
                        String rawCodes = etBarcodes.getText().toString();
                        for (String part : rawCodes.split("[,\\n]+")) {
                            String clean = part.trim();
                            if (!clean.isEmpty() && !codes.contains(clean)) {
                                Product owner = findProductByBarcode(clean);
                                if (owner != null && (existing == null || !owner.id.equals(existing.id))) {
                                    Toast.makeText(this,
                                            "Barcode " + clean + " sudah terdaftar pada '" + owner.name + "'!",
                                            Toast.LENGTH_LONG).show();
                                    return;
                                }
                                codes.add(clean);
                            }
                        }
                    }

                    Product target = existing != null ? existing : new Product();
                    target.name = name;
                    target.category = cat;
                    target.sellPrice = sell;
                    target.costPrice = cost;
                    target.unlimitedStock = unlim;
                    target.stock = stock;
                    target.barcodes = codes;

                    BusinessRepository.get().saveProduct(target, new ResultCallback<Void>() {
                        @Override
                        public void onSuccess(Void result) {
                            if (initialBarcode != null) {
                                cartQtyByProductId.put(target.id, 1);
                            }
                            loadPosData();
                            Toast.makeText(PosActivity.this, "Data berhasil disimpan!", Toast.LENGTH_SHORT).show();
                        }

                        @Override
                        public void onError(String message) {
                            Toast.makeText(PosActivity.this, message, Toast.LENGTH_SHORT).show();
                        }
                    });
                })
                .setNegativeButton("Batal", null);

        if (existing != null) {
            builder.setNeutralButton("Hapus", (d, w) ->
                    OwnerPinHelper.guard(this, "Hapus Item Katalog", () ->
                            BusinessRepository.get().deleteProduct(existing.id, new ResultCallback<Void>() {
                                @Override
                                public void onSuccess(Void result) {
                                    cartQtyByProductId.remove(existing.id);
                                    loadPosData();
                                    Toast.makeText(PosActivity.this, "Item dihapus.", Toast.LENGTH_SHORT).show();
                                }

                                @Override
                                public void onError(String message) {
                                    Toast.makeText(PosActivity.this, message, Toast.LENGTH_SHORT).show();
                                }
                            })));
        }

        builder.show();
    }

    private String buildSectorOrderContextLabel() {
        if (UserProfile.TYPE_FNB.equals(businessType)) {
            String tbl = etFnbTableOrGuest.getText().toString().trim();
            String note = etFnbKitchenNote.getText().toString().trim();
            String head = "[" + selectedFnbOrderMode + "] " + (tbl.isEmpty() ? ("Meja #" + (openBills.size() + 1)) : tbl);
            return note.isEmpty() ? head : (head + " • Racikan: " + note);
        }
        if (UserProfile.TYPE_SERVICE.equals(businessType)) {
            String cust = etServiceCustomer.getText().toString().trim();
            String staff = etServiceStaffNote.getText().toString().trim();
            String head = "[" + selectedServiceMode + "] " + (cust.isEmpty() ? ("Pelanggan #" + (openBills.size() + 1)) : cust);
            return staff.isEmpty() ? head : (head + " • Petugas: " + staff);
        }
        return "";
    }

    private void clearSectorContextInputs() {
        etFnbTableOrGuest.setText("");
        etFnbKitchenNote.setText("");
        etServiceCustomer.setText("");
        etServiceStaffNote.setText("");
    }

    private void saveCurrentCartAsOpenBill() {
        if (cartQtyByProductId.isEmpty()) return;
        String label = buildSectorOrderContextLabel();

        OpenBill bill = new OpenBill();
        bill.id = activeOpenBillId;
        bill.customerOrTable = label;
        bill.orderNote = label;
        bill.createdAt = System.currentTimeMillis();
        for (Map.Entry<String, Integer> entry : cartQtyByProductId.entrySet()) {
            Product p = findProductById(entry.getKey());
            if (p != null) {
                bill.items.add(new OpenBill.CartLine(p.id, p.name, p.sellPrice, p.costPrice, entry.getValue()));
            }
        }

        BusinessRepository.get().saveOpenBill(bill, new ResultCallback<Void>() {
            @Override
            public void onSuccess(Void result) {
                cartQtyByProductId.clear();
                activeOpenBillId = null;
                clearSectorContextInputs();
                loadPosData();
                Toast.makeText(PosActivity.this,
                        UserProfile.TYPE_FNB.equals(businessType) ? "Pesanan Meja disimpan!" : "Antrian Jasa disimpan!",
                        Toast.LENGTH_SHORT).show();
            }

            @Override
            public void onError(String message) {
                Toast.makeText(PosActivity.this, message, Toast.LENGTH_SHORT).show();
            }
        });
    }

    /** Daftar Open Bill Meja / Antrian Jasa dengan opsi Buka ke Keranjang ATAU Batalkan/Hapus! */
    private void showOpenBillsDialog() {
        if (openBills.isEmpty()) {
            Toast.makeText(this,
                    UserProfile.TYPE_FNB.equals(businessType) ? "Belum ada Meja / Open Bill aktif." : "Belum ada Antrian Jasa aktif.",
                    Toast.LENGTH_SHORT).show();
            return;
        }
        String[] labels = new String[openBills.size()];
        for (int i = 0; i < openBills.size(); i++) {
            OpenBill b = openBills.get(i);
            long sum = 0;
            if (b.items != null) {
                for (OpenBill.CartLine cl : b.items) sum += cl.sellPrice * cl.qty;
            }
            labels[i] = b.customerOrTable + " • " + BizUtils.rupiah(sum);
        }

        new AlertDialog.Builder(this)
                .setTitle(UserProfile.TYPE_FNB.equals(businessType)
                        ? "Daftar Meja Aktif"
                        : "Daftar Antrian Kerja Aktif")
                .setItems(labels, (d, idx) -> {
                    OpenBill chosen = openBills.get(idx);
                    String[] actions = {
                            "Buka ke Keranjang (Tambah Menu / Bayar)",
                            "Batalkan / Hapus " + (UserProfile.TYPE_FNB.equals(businessType) ? "Pesanan Meja Ini" : "Antrian Jasa Ini")
                    };
                    new AlertDialog.Builder(this)
                            .setTitle(chosen.customerOrTable)
                            .setItems(actions, (d2, actIdx) -> {
                                if (actIdx == 0) {
                                    cartQtyByProductId.clear();
                                    if (chosen.items != null) {
                                        for (OpenBill.CartLine cl : chosen.items) {
                                            cartQtyByProductId.put(cl.productId, cl.qty);
                                        }
                                    }
                                    activeOpenBillId = chosen.id;
                                    if (UserProfile.TYPE_FNB.equals(businessType)) {
                                        etFnbTableOrGuest.setText(chosen.customerOrTable);
                                    } else if (UserProfile.TYPE_SERVICE.equals(businessType)) {
                                        etServiceCustomer.setText(chosen.customerOrTable);
                                    }
                                    renderProductCatalog();
                                    renderCartSummary();
                                } else {
                                    BusinessRepository.get().deleteOpenBill(chosen.id, new ResultCallback<Void>() {
                                        @Override
                                        public void onSuccess(Void result) {
                                            if (chosen.id != null && chosen.id.equals(activeOpenBillId)) {
                                                activeOpenBillId = null;
                                            }
                                            loadPosData();
                                            Toast.makeText(PosActivity.this, "Open Bill dibatalkan & dihapus.", Toast.LENGTH_SHORT).show();
                                        }

                                        @Override
                                        public void onError(String message) {
                                            Toast.makeText(PosActivity.this, message, Toast.LENGTH_SHORT).show();
                                        }
                                    });
                                }
                            })
                            .show();
                })
                .setNegativeButton("Tutup", null)
                .show();
    }

    // =========================================================================
    // CHECKOUT KOMPLIT: TUNAI | QRIS (TAMPIL GAMBAR QRIS TOKO) | TRANSFER | KASBON/DP
    // =========================================================================
    private void showCheckoutDialog() {
        if (cartQtyByProductId.isEmpty()) return;

        Map<Product, Integer> resolvedCart = new LinkedHashMap<>();
        long gross = 0L;
        long totalHpp = 0L;
        List<PosSale.Item> saleItems = new ArrayList<>();

        for (Map.Entry<String, Integer> entry : cartQtyByProductId.entrySet()) {
            Product p = findProductById(entry.getKey());
            if (p == null) continue;
            int qty = entry.getValue();
            resolvedCart.put(p, qty);
            gross += p.sellPrice * qty;
            totalHpp += p.costPrice * qty;
            saleItems.add(new PosSale.Item(p.id, p.name, qty, p.sellPrice, p.costPrice, p.unlimitedStock));
        }

        final long finalSubtotal = gross;
        final long finalHpp = totalHpp;
        final String u = uid();
        final boolean taxOn = settings.isTaxEnabled(u);
        final float taxPct = settings.getTaxPercent(u);
        final boolean svcOn = settings.isServiceChargeEnabled(u);
        final float svcPct = settings.getServiceChargePercent(u);

        ScrollView scroll = new ScrollView(this);
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(18);
        layout.setPadding(pad, pad, pad, pad);
        scroll.addView(layout);

        TextView tvSummary = new TextView(this);
        tvSummary.setTextSize(16.5f);
        tvSummary.setTypeface(null, Typeface.BOLD);
        tvSummary.setTextColor(colorHeaderDark);
        layout.addView(tvSummary);

        TextView tvBreakdown = new TextView(this);
        tvBreakdown.setTextSize(11.5f);
        tvBreakdown.setTextColor(Color.parseColor("#64748B"));
        tvBreakdown.setPadding(0, dp(2), 0, dp(6));
        layout.addView(tvBreakdown);

        EditText etDiscount = new EditText(this);
        etDiscount.setHint("Potongan Diskon / Promo (Rp, opsional)");
        etDiscount.setInputType(InputType.TYPE_CLASS_NUMBER);
        layout.addView(etDiscount);

        // 4 Metode Pembayaran: Tunai | QRIS | Transfer | Kasbon
        RadioGroup rgPay = new RadioGroup(this);
        rgPay.setOrientation(LinearLayout.HORIZONTAL);
        RadioButton rbCash = new RadioButton(this);
        rbCash.setText("Tunai");
        rbCash.setTextSize(12f);
        rbCash.setChecked(true);
        RadioButton rbQris = new RadioButton(this);
        rbQris.setText("QRIS");
        rbQris.setTextSize(12f);
        RadioButton rbTransfer = new RadioButton(this);
        rbTransfer.setText("Transfer");
        rbTransfer.setTextSize(12f);
        RadioButton rbKasbon = new RadioButton(this);
        rbKasbon.setText("Kasbon");
        rbKasbon.setTextSize(12f);
        rgPay.addView(rbCash);
        rgPay.addView(rbQris);
        rgPay.addView(rbTransfer);
        rgPay.addView(rbKasbon);
        layout.addView(rgPay);

        // Panel A: Tunai
        LinearLayout boxCash = new LinearLayout(this);
        boxCash.setOrientation(LinearLayout.VERTICAL);

        EditText etCashReceived = new EditText(this);
        etCashReceived.setHint("Uang Tunai Diterima (Rp)");
        etCashReceived.setInputType(InputType.TYPE_CLASS_NUMBER);
        boxCash.addView(etCashReceived);

        LinearLayout quickCashRow = new LinearLayout(this);
        quickCashRow.setOrientation(LinearLayout.HORIZONTAL);
        quickCashRow.setPadding(0, dp(4), 0, dp(4));
        long[] denoms = {0L, 50000L, 100000L};
        String[] denomLabels = {"Uang Pas", "Rp 50rb", "Rp 100rb"};
        for (int i = 0; i < denoms.length; i++) {
            final long val = denoms[i];
            TextView qChip = new TextView(this);
            qChip.setText(denomLabels[i]);
            qChip.setTextSize(11f);
            qChip.setTypeface(null, Typeface.BOLD);
            qChip.setTextColor(colorAccent);
            qChip.setBackground(makeRoundedDrawable(colorSoftBg, colorAccent, dp(8)));
            qChip.setPadding(dp(10), dp(4), dp(10), dp(4));
            LinearLayout.LayoutParams qlp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            qlp.rightMargin = dp(6);
            qChip.setLayoutParams(qlp);
            qChip.setOnClickListener(v -> {
                long[] calc = computeTotals(finalSubtotal, parseLongSafe(etDiscount.getText().toString()), svcOn, svcPct, taxOn, taxPct);
                etCashReceived.setText(String.valueOf(val == 0L ? calc[2] : val));
            });
            quickCashRow.addView(qChip);
        }
        boxCash.addView(quickCashRow);

        TextView tvChange = new TextView(this);
        tvChange.setText("Kembalian: Rp 0");
        tvChange.setTextColor(Color.parseColor("#16A34A"));
        tvChange.setTypeface(null, Typeface.BOLD);
        boxCash.addView(tvChange);
        layout.addView(boxCash);

        // Panel B: QRIS Toko Otomatis Tampil di Layar!
        LinearLayout boxQris = new LinearLayout(this);
        boxQris.setOrientation(LinearLayout.VERTICAL);
        boxQris.setGravity(Gravity.CENTER_HORIZONTAL);
        boxQris.setPadding(dp(10), dp(10), dp(10), dp(10));
        boxQris.setBackground(makeRoundedDrawable(Color.parseColor("#F8FAFC"), Color.parseColor("#CBD5E1"), dp(12)));
        boxQris.setVisibility(View.GONE);

        Bitmap qrisBmp = QrisStore.load(this, u);
        if (qrisBmp != null) {
            TextView tvQrisGuide = new TextView(this);
            tvQrisGuide.setText("Tunjukkan Barcode QRIS Toko di bawah untuk di-scan pembeli:");
            tvQrisGuide.setTextSize(11.5f);
            tvQrisGuide.setTypeface(null, Typeface.BOLD);
            tvQrisGuide.setGravity(Gravity.CENTER);
            boxQris.addView(tvQrisGuide);

            ImageView ivQris = new ImageView(this);
            ivQris.setImageBitmap(qrisBmp);
            ivQris.setAdjustViewBounds(true);
            ivQris.setMaxHeight(dp(240));
            ivQris.setPadding(0, dp(8), 0, dp(4));
            boxQris.addView(ivQris);
        } else {
            TextView tvNoQris = new TextView(this);
            tvNoQris.setText("Gambar QRIS Toko belum di-upload.\nAnda tetap bisa menyelesaikan transaksi QRIS atau upload gambar QRIS di menu 'QRIS & Pajak'.");
            tvNoQris.setTextSize(11.5f);
            tvNoQris.setGravity(Gravity.CENTER);
            boxQris.addView(tvNoQris);

            MaterialButton btnUpNow = new MaterialButton(this, null,
                    com.google.android.material.R.attr.materialButtonOutlinedStyle);
            btnUpNow.setText("Upload Gambar QRIS Sekarang");
            btnUpNow.setAllCaps(false);
            btnUpNow.setOnClickListener(v -> qrisPickerLauncher.launch("image/*"));
            boxQris.addView(btnUpNow);
        }
        layout.addView(boxQris);

        // Panel C: Buku Kasbon / DP Pelanggan
        LinearLayout boxKasbon = new LinearLayout(this);
        boxKasbon.setOrientation(LinearLayout.VERTICAL);
        boxKasbon.setVisibility(View.GONE);

        EditText etKasbonName = new EditText(this);
        etKasbonName.setHint("Nama Pelanggan Kasbon (Wajib)");
        if (UserProfile.TYPE_SERVICE.equals(businessType)) {
            etKasbonName.setText(etServiceCustomer.getText().toString().trim());
        }
        boxKasbon.addView(etKasbonName);

        EditText etKasbonPhone = new EditText(this);
        etKasbonPhone.setHint("No. WhatsApp Pelanggan (mis. 08123456789)");
        etKasbonPhone.setInputType(InputType.TYPE_CLASS_PHONE);
        boxKasbon.addView(etKasbonPhone);

        EditText etDownPayment = new EditText(this);
        etDownPayment.setHint("Uang DP / Bayar Sebagian (Rp, isi 0 jika belum bayar)");
        etDownPayment.setInputType(InputType.TYPE_CLASS_NUMBER);
        etDownPayment.setText("0");
        boxKasbon.addView(etDownPayment);

        TextView tvRemainingKasbon = new TextView(this);
        tvRemainingKasbon.setTextColor(Color.parseColor("#B45309"));
        tvRemainingKasbon.setTypeface(null, Typeface.BOLD);
        tvRemainingKasbon.setPadding(0, dp(4), 0, 0);
        boxKasbon.addView(tvRemainingKasbon);
        layout.addView(boxKasbon);

        Runnable refreshAmounts = () -> {
            long disc = parseLongSafe(etDiscount.getText().toString());
            long[] calc = computeTotals(finalSubtotal, disc, svcOn, svcPct, taxOn, taxPct);
            long svcAmt = calc[0];
            long taxAmt = calc[1];
            long grand = calc[2];

            tvSummary.setText("Total Tagihan: " + BizUtils.rupiah(grand));
            StringBuilder bd = new StringBuilder("Subtotal " + BizUtils.rupiah(finalSubtotal));
            if (disc > 0) bd.append(" • Diskon -").append(BizUtils.rupiah(disc));
            if (svcAmt > 0) bd.append(" • Layanan +").append(BizUtils.rupiah(svcAmt));
            if (taxAmt > 0) bd.append(" • Pajak +").append(BizUtils.rupiah(taxAmt));
            tvBreakdown.setText(bd.toString());

            long paid = parseLongSafe(etCashReceived.getText().toString());
            tvChange.setText("Kembalian: " + BizUtils.rupiah(Math.max(0, paid - grand)));

            long dpVal = Math.min(grand, parseLongSafe(etDownPayment.getText().toString()));
            tvRemainingKasbon.setText("Sisa Piutang Kasbon: " + BizUtils.rupiah(Math.max(0, grand - dpVal)));
        };

        long[] initCalc = computeTotals(finalSubtotal, 0L, svcOn, svcPct, taxOn, taxPct);
        etCashReceived.setText(String.valueOf(initCalc[2]));
        refreshAmounts.run();

        TextWatcher watcher = new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) { refreshAmounts.run(); }
            @Override public void afterTextChanged(Editable s) {}
        };
        etDiscount.addTextChangedListener(watcher);
        etCashReceived.addTextChangedListener(watcher);
        etDownPayment.addTextChangedListener(watcher);

        rgPay.setOnCheckedChangeListener((g, checkedId) -> {
            boxCash.setVisibility(checkedId == rbCash.getId() ? View.VISIBLE : View.GONE);
            boxQris.setVisibility(checkedId == rbQris.getId() ? View.VISIBLE : View.GONE);
            boxKasbon.setVisibility(checkedId == rbKasbon.getId() ? View.VISIBLE : View.GONE);
        });

        String payTitle = UserProfile.TYPE_FNB.equals(businessType)
                ? "Pembayaran Pesanan F&B"
                : (UserProfile.TYPE_SERVICE.equals(businessType) ? "Penyelesaian Nota Jasa" : "Pembayaran Kasir Retail");

        new AlertDialog.Builder(this)
                .setTitle(payTitle)
                .setView(scroll)
                .setPositiveButton("Selesaikan Transaksi", (d, w) -> {
                    long disc = parseLongSafe(etDiscount.getText().toString());
                    long[] calc = computeTotals(finalSubtotal, disc, svcOn, svcPct, taxOn, taxPct);
                    long svcAmt = calc[0];
                    long taxAmt = calc[1];
                    long grandTotal = calc[2];

                    String method = rbCash.isChecked() ? PosSale.METHOD_CASH
                            : (rbQris.isChecked() ? PosSale.METHOD_QRIS
                            : (rbTransfer.isChecked() ? PosSale.METHOD_TRANSFER : PosSale.METHOD_KASBON));

                    long cashPaid = grandTotal;
                    long change = 0L;
                    long dpPaid = 0L;
                    long amountPaid = grandTotal;
                    String status = PosSale.STATUS_PAID;
                    String custName = "";
                    String custPhone = "";

                    if (PosSale.METHOD_CASH.equals(method)) {
                        cashPaid = parseLongSafe(etCashReceived.getText().toString());
                        if (cashPaid < grandTotal) {
                            Toast.makeText(this, "Uang tunai kurang dari total tagihan!", Toast.LENGTH_LONG).show();
                            return;
                        }
                        change = cashPaid - grandTotal;
                    } else if (PosSale.METHOD_KASBON.equals(method)) {
                        custName = etKasbonName.getText().toString().trim();
                        custPhone = etKasbonPhone.getText().toString().trim();
                        if (custName.isEmpty()) {
                            Toast.makeText(this, "Nama pelanggan wajib diisi untuk pencatatan Kasbon!", Toast.LENGTH_LONG).show();
                            return;
                        }
                        dpPaid = Math.min(grandTotal, parseLongSafe(etDownPayment.getText().toString()));
                        amountPaid = dpPaid;
                        cashPaid = dpPaid;
                        status = (dpPaid >= grandTotal) ? PosSale.STATUS_PAID : PosSale.STATUS_KASBON;
                    }

                    long now = System.currentTimeMillis();
                    UserProfile prof = UserRepository.get().cached();
                    PosSale sale = new PosSale();
                    sale.invoiceNo = "INV-" + new SimpleDateFormat("yyMMdd-HHmmss", Locale.US).format(new Date(now));
                    sale.timestamp = now;
                    sale.dayKey = BusinessRepository.dayKey(now);
                    sale.recordDocId = BusinessRepository.posRecordId(sale.dayKey);
                    sale.businessType = businessType;
                    sale.orderContext = buildSectorOrderContextLabel();
                    sale.paymentMethod = method;
                    sale.status = status;
                    sale.cashierName = (prof != null && !prof.getFirstName().isEmpty()) ? prof.getFirstName() : "Kasir";
                    sale.customerName = custName;
                    sale.customerPhone = custPhone;
                    sale.subtotal = finalSubtotal;
                    sale.discount = Math.min(finalSubtotal, disc);
                    sale.serviceCharge = svcAmt;
                    sale.servicePercent = svcOn ? svcPct : 0;
                    sale.tax = taxAmt;
                    sale.taxPercent = taxOn ? taxPct : 0;
                    sale.grandTotal = grandTotal;
                    sale.costTotal = finalHpp;
                    sale.cashPaid = cashPaid;
                    sale.changeAmount = change;
                    sale.downPayment = dpPaid;
                    sale.amountPaid = amountPaid;
                    sale.items = saleItems;

                    BusinessRepository.get().recordPosCheckout(sale, resolvedCart, activeOpenBillId,
                            new ResultCallback<PosSale>() {
                                @Override
                                public void onSuccess(PosSale savedSale) {
                                    cartQtyByProductId.clear();
                                    activeOpenBillId = null;
                                    clearSectorContextInputs();
                                    lastReceiptData = ReceiptPrinterHelper.fromPosSale(prof, savedSale);
                                    btnReprintLast.setVisibility(View.VISIBLE);
                                    loadPosData();
                                    showReceiptAndPrintDialog(lastReceiptData);
                                }

                                @Override
                                public void onError(String message) {
                                    Toast.makeText(PosActivity.this, message, Toast.LENGTH_LONG).show();
                                }
                            });
                })
                .setNegativeButton("Batal", null)
                .show();
    }

    /** Mengembalikan [serviceCharge, tax, grandTotal] */
    private long[] computeTotals(long subtotal, long discount, boolean svcOn, float svcPct, boolean taxOn, float taxPct) {
        long netSub = Math.max(0L, subtotal - Math.min(subtotal, discount));
        long svc = svcOn ? Math.round(netSub * (svcPct / 100.0)) : 0L;
        long tax = taxOn ? Math.round((netSub + svc) * (taxPct / 100.0)) : 0L;
        return new long[]{svc, tax, netSub + svc + tax};
    }

    private void showReceiptAndPrintDialog(ReceiptPrinterHelper.ReceiptData data) {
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
        tvPaper.setBackground(makeRoundedDrawable(
                Color.parseColor("#F8FAFC"),
                Color.parseColor("#CBD5E1"),
                dp(10)));
        LinearLayout.LayoutParams paperLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        paperLp.bottomMargin = dp(14);
        tvPaper.setLayoutParams(paperLp);
        root.addView(tvPaper);

        MaterialButton btnPrintBt = new MaterialButton(this);
        btnPrintBt.setText("Cetak Printer Thermal (Bluetooth)");
        btnPrintBt.setAllCaps(false);
        btnPrintBt.setTextSize(13f);
        btnPrintBt.setTypeface(null, Typeface.BOLD);
        btnPrintBt.setBackgroundTintList(ColorStateList.valueOf(colorAccent));
        btnPrintBt.setCornerRadius(dp(10));
        btnPrintBt.setOnClickListener(v -> ReceiptPrinterHelper.printBluetoothThermal(this, data));
        root.addView(btnPrintBt);

        MaterialButton btnPrintPdf = new MaterialButton(this, null,
                com.google.android.material.R.attr.materialButtonOutlinedStyle);
        btnPrintPdf.setText("Cetak Wi-Fi / Simpan PDF Struk");
        btnPrintPdf.setAllCaps(false);
        btnPrintPdf.setTextSize(12.5f);
        btnPrintPdf.setTypeface(null, Typeface.BOLD);
        btnPrintPdf.setTextColor(colorAccent);
        btnPrintPdf.setStrokeColor(ColorStateList.valueOf(colorAccent));
        btnPrintPdf.setCornerRadius(dp(10));
        btnPrintPdf.setOnClickListener(v -> ReceiptPrinterHelper.printSystemOrPdf(this, data));
        root.addView(btnPrintPdf);

        MaterialButton btnShareWa = new MaterialButton(this, null,
                com.google.android.material.R.attr.materialButtonOutlinedStyle);
        btnShareWa.setText("Kirim Struk Digital (WhatsApp)");
        btnShareWa.setAllCaps(false);
        btnShareWa.setTextSize(12.5f);
        btnShareWa.setTypeface(null, Typeface.BOLD);
        btnShareWa.setTextColor(Color.parseColor("#059669"));
        btnShareWa.setStrokeColor(ColorStateList.valueOf(Color.parseColor("#059669")));
        btnShareWa.setCornerRadius(dp(10));
        btnShareWa.setOnClickListener(v -> ReceiptPrinterHelper.shareDigitalReceipt(this, data));
        root.addView(btnShareWa);

        new AlertDialog.Builder(this)
                .setTitle("Struk Transaksi • " + data.invoiceNo)
                .setView(scroll)
                .setPositiveButton("Selesai / Transaksi Baru", null)
                .show();
    }

    private GradientDrawable makeRoundedDrawable(int fillColor, int strokeColor, int radiusPx) {
        GradientDrawable gd = new GradientDrawable();
        gd.setColor(fillColor);
        gd.setCornerRadius(radiusPx);
        gd.setStroke(dp(1), strokeColor);
        return gd;
    }

    private int dp(int val) {
        return (int) (val * getResources().getDisplayMetrics().density);
    }

    private long parseLongSafe(String raw) {
        String clean = raw == null ? "" : raw.replaceAll("[^0-9]", "");
        return clean.isEmpty() ? 0L : Long.parseLong(clean);
    }

    private float parseFloatSafe(String raw, float fallback) {
        try {
            return Float.parseFloat(raw.trim().replace(',', '.'));
        } catch (Exception e) {
            return fallback;
        }
    }
}
