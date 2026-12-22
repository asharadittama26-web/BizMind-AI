package com.swu.bizmindai.data;

import android.util.Log;

import com.google.firebase.firestore.CollectionReference;
import com.google.firebase.firestore.DocumentReference;
import com.google.firebase.firestore.FieldValue;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.Query;
import com.google.firebase.firestore.QueryDocumentSnapshot;
import com.google.firebase.firestore.SetOptions;
import com.google.firebase.firestore.WriteBatch;
import com.swu.bizmindai.models.BusinessRecord;
import com.swu.bizmindai.models.ChatMessage;
import com.swu.bizmindai.models.Expense;
import com.swu.bizmindai.models.OpenBill;
import com.swu.bizmindai.models.PosSale;
import com.swu.bizmindai.models.Product;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Data bisnis milik user yang login: rekap keuangan, produk POS multi-barcode, open bill,
 * nota transaksi (void, kasbon, cetak ulang), pengeluaran harian, chat AI, & keputusan.
 *
 * Penulisan transaksi kasir bersifat OFFLINE-FIRST: data langsung tersimpan di cache lokal
 * Firestore dan otomatis tersinkron ke server saat internet kembali tersedia.
 */
public class BusinessRepository {

    private static final String TAG = "BizMindRepo";
    private static BusinessRepository instance;
    private final FirebaseFirestore db = FirebaseFirestore.getInstance();

    public static synchronized BusinessRepository get() {
        if (instance == null) instance = new BusinessRepository();
        return instance;
    }

    private CollectionReference sub(String name) {
        return UserRepository.get().doc().collection(name);
    }

    public static String dayKey(long ts) {
        return new SimpleDateFormat("yyyyMMdd", Locale.US).format(new Date(ts));
    }

    public static String posRecordId(String dayKey) {
        return "pos_" + dayKey;
    }

    private static String posLabel(long ts) {
        return "POS " + new SimpleDateFormat("dd MMM yyyy", new Locale("id", "ID")).format(new Date(ts));
    }

    private void commitQuietly(WriteBatch batch) {
        batch.commit().addOnFailureListener(e -> Log.w(TAG, "Sinkronisasi gagal: " + e.getMessage()));
    }

    // ---------- Data keuangan ----------

    public void loadRecords(ResultCallback<List<BusinessRecord>> cb) {
        sub("records").orderBy("timestamp", Query.Direction.ASCENDING).get()
                .addOnSuccessListener(qs -> {
                    List<BusinessRecord> list = new ArrayList<>();
                    for (QueryDocumentSnapshot d : qs) {
                        BusinessRecord r = d.toObject(BusinessRecord.class);
                        r.id = d.getId();
                        list.add(r);
                    }
                    cb.onSuccess(list);
                })
                .addOnFailureListener(e -> cb.onError(BizUtils.readable(e)));
    }

    public void addRecord(BusinessRecord r, ResultCallback<Void> cb) {
        DocumentReference ref = sub("records").document();
        r.id = ref.getId();
        ref.set(r)
                .addOnSuccessListener(v -> cb.onSuccess(null))
                .addOnFailureListener(e -> cb.onError(BizUtils.readable(e)));
    }

    public void updateRecord(BusinessRecord r, ResultCallback<Void> cb) {
        if (r.id == null || r.id.isEmpty()) {
            addRecord(r, cb);
            return;
        }
        sub("records").document(r.id).set(r)
                .addOnSuccessListener(v -> cb.onSuccess(null))
                .addOnFailureListener(e -> cb.onError(BizUtils.readable(e)));
    }

    public void deleteRecord(String id, ResultCallback<Void> cb) {
        sub("records").document(id).delete()
                .addOnSuccessListener(v -> cb.onSuccess(null))
                .addOnFailureListener(e -> cb.onError(BizUtils.readable(e)));
    }

    // ---------- Produk POS ----------

    public void loadProducts(ResultCallback<List<Product>> cb) {
        sub("products").orderBy("name", Query.Direction.ASCENDING).get()
                .addOnSuccessListener(qs -> {
                    List<Product> list = new ArrayList<>();
                    for (QueryDocumentSnapshot d : qs) {
                        Product p = d.toObject(Product.class);
                        p.id = d.getId();
                        if (p.barcodes == null) p.barcodes = new ArrayList<>();
                        list.add(p);
                    }
                    cb.onSuccess(list);
                })
                .addOnFailureListener(e -> cb.onError(BizUtils.readable(e)));
    }

    public void saveProduct(Product p, ResultCallback<Void> cb) {
        p.updatedAt = System.currentTimeMillis();
        DocumentReference ref = (p.id == null || p.id.isEmpty())
                ? sub("products").document()
                : sub("products").document(p.id);
        p.id = ref.getId();
        ref.set(p).addOnFailureListener(e -> Log.w(TAG, "saveProduct: " + e.getMessage()));
        cb.onSuccess(null);
    }

    /** Menyimpan banyak produk sekaligus (dipakai fitur Isi Contoh Katalog 1-Klik). */
    public void saveProductsBatch(List<Product> products, ResultCallback<Void> cb) {
        try {
            WriteBatch batch = db.batch();
            for (Product p : products) {
                DocumentReference ref = sub("products").document();
                p.id = ref.getId();
                p.updatedAt = System.currentTimeMillis();
                batch.set(ref, p);
            }
            commitQuietly(batch);
            cb.onSuccess(null);
        } catch (Exception e) {
            cb.onError(BizUtils.readable(e));
        }
    }

    public void deleteProduct(String id, ResultCallback<Void> cb) {
        sub("products").document(id).delete()
                .addOnFailureListener(e -> Log.w(TAG, "deleteProduct: " + e.getMessage()));
        cb.onSuccess(null);
    }

    /** Restok cepat barang: menambah stok gudang (opsional memperbarui harga modal). */
    public void restockProduct(Product p, int addQty, long newCostPrice, ResultCallback<Void> cb) {
        if (p == null || p.id == null) {
            cb.onError("Produk tidak valid.");
            return;
        }
        Map<String, Object> m = new HashMap<>();
        m.put("stock", FieldValue.increment(addQty));
        m.put("updatedAt", System.currentTimeMillis());
        if (newCostPrice > 0) m.put("costPrice", newCostPrice);
        sub("products").document(p.id).update(m)
                .addOnFailureListener(e -> Log.w(TAG, "restock: " + e.getMessage()));
        p.stock += addQty;
        if (newCostPrice > 0) p.costPrice = newCostPrice;
        cb.onSuccess(null);
    }

    // ---------- Open Bill (Meja F&B / Antrian Jasa) ----------

    public void loadOpenBills(ResultCallback<List<OpenBill>> cb) {
        sub("open_bills").orderBy("createdAt", Query.Direction.DESCENDING).get()
                .addOnSuccessListener(qs -> {
                    List<OpenBill> list = new ArrayList<>();
                    for (QueryDocumentSnapshot d : qs) {
                        OpenBill b = d.toObject(OpenBill.class);
                        b.id = d.getId();
                        list.add(b);
                    }
                    cb.onSuccess(list);
                })
                .addOnFailureListener(e -> cb.onError(BizUtils.readable(e)));
    }

    public void saveOpenBill(OpenBill bill, ResultCallback<Void> cb) {
        if (bill.createdAt <= 0) bill.createdAt = System.currentTimeMillis();
        DocumentReference ref = (bill.id == null || bill.id.isEmpty())
                ? sub("open_bills").document()
                : sub("open_bills").document(bill.id);
        bill.id = ref.getId();
        ref.set(bill).addOnFailureListener(e -> Log.w(TAG, "saveOpenBill: " + e.getMessage()));
        cb.onSuccess(null);
    }

    public void deleteOpenBill(String id, ResultCallback<Void> cb) {
        if (id == null || id.isEmpty()) {
            cb.onSuccess(null);
            return;
        }
        sub("open_bills").document(id).delete()
                .addOnFailureListener(e -> Log.w(TAG, "deleteOpenBill: " + e.getMessage()));
        cb.onSuccess(null);
    }

    // ---------- Transaksi POS (Nota lengkap, Void, Kasbon) ----------

    /**
     * Mencatat transaksi POS secara atomik & offline-first:
     * 1. Mengurangi stok produk (kecuali stok fleksibel/unlimited).
     * 2. Menambah omzet (subtotal + biaya layanan), HPP, dan diskon ke rekap harian records/pos_YYYYMMDD.
     * 3. Menyimpan nota lengkap (rincian item, pajak, metode bayar, kasbon) ke pos_sales.
     * 4. Menghapus Open Bill jika transaksi berasal dari meja/antrian tersimpan.
     */
    public void recordPosCheckout(PosSale sale, Map<Product, Integer> cart, String openBillIdToClear,
                                  ResultCallback<PosSale> cb) {
        try {
            WriteBatch batch = db.batch();

            for (Map.Entry<Product, Integer> entry : cart.entrySet()) {
                Product prod = entry.getKey();
                int qty = entry.getValue();
                if (!prod.unlimitedStock && prod.id != null) {
                    batch.update(sub("products").document(prod.id), "stock", FieldValue.increment(-qty));
                    prod.stock = Math.max(0, prod.stock - qty);
                }
            }

            if (sale.dayKey == null) sale.dayKey = dayKey(sale.timestamp);
            if (sale.recordDocId == null) sale.recordDocId = posRecordId(sale.dayKey);

            Map<String, Object> rec = new HashMap<>();
            rec.put("id", sale.recordDocId);
            rec.put("periodLabel", posLabel(sale.timestamp));
            rec.put("revenue", FieldValue.increment(sale.getRevenueValue()));
            rec.put("variableCost", FieldValue.increment(sale.costTotal));
            rec.put("discountAmount", FieldValue.increment(sale.discount));
            rec.put("timestamp", sale.timestamp);
            rec.put("note", "Akumulasi Kasir POS otomatis");
            batch.set(sub("records").document(sale.recordDocId), rec, SetOptions.merge());

            DocumentReference saleRef = sub("pos_sales").document();
            sale.id = saleRef.getId();
            batch.set(saleRef, sale);

            if (openBillIdToClear != null && !openBillIdToClear.isEmpty()) {
                batch.delete(sub("open_bills").document(openBillIdToClear));
            }

            commitQuietly(batch);
            cb.onSuccess(sale);
        } catch (Exception e) {
            cb.onError(BizUtils.readable(e));
        }
    }

    private List<PosSale> toSales(Iterable<QueryDocumentSnapshot> docs) {
        List<PosSale> list = new ArrayList<>();
        for (QueryDocumentSnapshot d : docs) {
            try {
                PosSale s = d.toObject(PosSale.class);
                s.id = d.getId();
                if (s.items == null) s.items = new ArrayList<>();
                list.add(s);
            } catch (Exception ignored) {
            }
        }
        return list;
    }

    /** Semua nota pada satu hari (urut terbaru di atas). */
    public void loadSalesByDay(String dayKey, ResultCallback<List<PosSale>> cb) {
        sub("pos_sales").whereEqualTo("dayKey", dayKey).get()
                .addOnSuccessListener(qs -> {
                    List<PosSale> list = toSales(qs);
                    Collections.sort(list, (a, b) -> Long.compare(b.timestamp, a.timestamp));
                    cb.onSuccess(list);
                })
                .addOnFailureListener(e -> cb.onError(BizUtils.readable(e)));
    }

    /** Pelunasan kasbon yang diterima pada hari tertentu (untuk rekap uang laci). */
    public void loadSettledKasbonByDay(String dayKey, ResultCallback<List<PosSale>> cb) {
        sub("pos_sales").whereEqualTo("settledDayKey", dayKey).get()
                .addOnSuccessListener(qs -> cb.onSuccess(toSales(qs)))
                .addOnFailureListener(e -> cb.onError(BizUtils.readable(e)));
    }

    /** Buku Kasbon: semua nota yang belum lunas (urut paling lama di atas). */
    public void loadKasbonSales(ResultCallback<List<PosSale>> cb) {
        sub("pos_sales").whereEqualTo("status", PosSale.STATUS_KASBON).get()
                .addOnSuccessListener(qs -> {
                    List<PosSale> list = toSales(qs);
                    Collections.sort(list, (a, b) -> Long.compare(a.timestamp, b.timestamp));
                    cb.onSuccess(list);
                })
                .addOnFailureListener(e -> cb.onError(BizUtils.readable(e)));
    }

    /** Nota terbaru (untuk analisis produk terlaris, konteks AI, & export CSV). */
    public void loadRecentSales(int limit, ResultCallback<List<PosSale>> cb) {
        sub("pos_sales").orderBy("timestamp", Query.Direction.DESCENDING).limit(limit).get()
                .addOnSuccessListener(qs -> cb.onSuccess(toSales(qs)))
                .addOnFailureListener(e -> cb.onError(BizUtils.readable(e)));
    }

    /**
     * VOID / Pembatalan transaksi:
     * mengembalikan stok barang, mengoreksi omzet/HPP/diskon harian, dan menandai nota sebagai VOID.
     */
    public void voidSale(PosSale sale, String reason, Set<String> existingProductIds, ResultCallback<Void> cb) {
        if (sale == null || !sale.isVoidable()) {
            cb.onError("Nota ini tidak dapat dibatalkan.");
            return;
        }
        try {
            WriteBatch batch = db.batch();

            for (PosSale.Item it : sale.items) {
                if (it.unlimitedStock || it.productId == null) continue;
                if (existingProductIds != null && !existingProductIds.contains(it.productId)) continue;
                batch.update(sub("products").document(it.productId), "stock", FieldValue.increment(it.qty));
            }

            Map<String, Object> rec = new HashMap<>();
            rec.put("revenue", FieldValue.increment(-sale.getRevenueValue()));
            rec.put("variableCost", FieldValue.increment(-sale.costTotal));
            rec.put("discountAmount", FieldValue.increment(-sale.discount));
            batch.set(sub("records").document(sale.recordDocId), rec, SetOptions.merge());

            Map<String, Object> upd = new HashMap<>();
            upd.put("status", PosSale.STATUS_VOID);
            upd.put("voidReason", reason == null ? "" : reason);
            upd.put("voidedAt", System.currentTimeMillis());
            batch.update(sub("pos_sales").document(sale.id), upd);

            commitQuietly(batch);
            sale.status = PosSale.STATUS_VOID;
            sale.voidReason = reason;
            cb.onSuccess(null);
        } catch (Exception e) {
            cb.onError(BizUtils.readable(e));
        }
    }

    /** Menandai kasbon/piutang lunas dan mencatat uang masuk pada hari pelunasan. */
    public void settleKasbon(PosSale sale, String method, ResultCallback<Void> cb) {
        if (sale == null || sale.id == null || !PosSale.STATUS_KASBON.equals(sale.status)) {
            cb.onError("Nota kasbon tidak valid.");
            return;
        }
        long now = System.currentTimeMillis();
        long remaining = sale.getOutstanding();
        Map<String, Object> m = new HashMap<>();
        m.put("status", PosSale.STATUS_PAID);
        m.put("amountPaid", sale.grandTotal);
        m.put("settledAmount", remaining);
        m.put("settleMethod", method);
        m.put("settledDayKey", dayKey(now));
        m.put("settledAt", now);
        sub("pos_sales").document(sale.id).update(m)
                .addOnFailureListener(e -> Log.w(TAG, "settleKasbon: " + e.getMessage()));
        sale.status = PosSale.STATUS_PAID;
        sale.amountPaid = sale.grandTotal;
        sale.settledAmount = remaining;
        sale.settleMethod = method;
        cb.onSuccess(null);
    }

    // ---------- Pengeluaran Harian ----------

    public void addExpense(Expense e, ResultCallback<Void> cb) {
        try {
            long now = System.currentTimeMillis();
            e.timestamp = now;
            e.dayKey = dayKey(now);
            WriteBatch batch = db.batch();

            DocumentReference ref = sub("expenses").document();
            e.id = ref.getId();
            batch.set(ref, e);

            String recId = posRecordId(e.dayKey);
            Map<String, Object> rec = new HashMap<>();
            rec.put("id", recId);
            rec.put("periodLabel", posLabel(now));
            rec.put("fixedCost", FieldValue.increment(e.amount));
            rec.put("timestamp", now);
            rec.put("note", "Akumulasi Kasir POS & Pengeluaran Harian");
            batch.set(sub("records").document(recId), rec, SetOptions.merge());

            commitQuietly(batch);
            cb.onSuccess(null);
        } catch (Exception ex) {
            cb.onError(BizUtils.readable(ex));
        }
    }

    public void loadExpensesByDay(String dayKey, ResultCallback<List<Expense>> cb) {
        sub("expenses").whereEqualTo("dayKey", dayKey).get()
                .addOnSuccessListener(qs -> {
                    List<Expense> list = new ArrayList<>();
                    for (QueryDocumentSnapshot d : qs) {
                        Expense x = d.toObject(Expense.class);
                        x.id = d.getId();
                        list.add(x);
                    }
                    Collections.sort(list, (a, b) -> Long.compare(b.timestamp, a.timestamp));
                    cb.onSuccess(list);
                })
                .addOnFailureListener(e -> cb.onError(BizUtils.readable(e)));
    }

    // ---------- Chat Asisten AI ----------

    public void loadChats(ResultCallback<List<ChatMessage>> cb) {
        sub("chats").orderBy("timestamp", Query.Direction.ASCENDING).limitToLast(100).get()
                .addOnSuccessListener(qs -> {
                    List<ChatMessage> list = new ArrayList<>();
                    for (QueryDocumentSnapshot d : qs) list.add(d.toObject(ChatMessage.class));
                    cb.onSuccess(list);
                })
                .addOnFailureListener(e -> cb.onError(BizUtils.readable(e)));
    }

    public void addChat(ChatMessage m) {
        sub("chats").add(m);
    }

    /** Menghapus seluruh riwayat chat AI milik user. */
    public void clearChats(ResultCallback<Void> cb) {
        sub("chats").get()
                .addOnSuccessListener(qs -> {
                    WriteBatch batch = db.batch();
                    int count = 0;
                    for (QueryDocumentSnapshot d : qs) {
                        batch.delete(d.getReference());
                        count++;
                        if (count % 400 == 0) {
                            commitQuietly(batch);
                            batch = db.batch();
                        }
                    }
                    commitQuietly(batch);
                    cb.onSuccess(null);
                })
                .addOnFailureListener(e -> cb.onError(BizUtils.readable(e)));
    }

    // ---------- Skenario keputusan ----------

    public void saveDecision(String summary, ResultCallback<Void> cb) {
        Map<String, Object> m = new HashMap<>();
        m.put("summary", summary);
        m.put("timestamp", System.currentTimeMillis());
        sub("decisions").add(m)
                .addOnSuccessListener(v -> cb.onSuccess(null))
                .addOnFailureListener(e -> cb.onError(BizUtils.readable(e)));
    }

    public void loadDecisions(ResultCallback<List<String>> cb) {
        sub("decisions").orderBy("timestamp", Query.Direction.DESCENDING).limit(10).get()
                .addOnSuccessListener(qs -> {
                    List<String> list = new ArrayList<>();
                    for (QueryDocumentSnapshot d : qs) {
                        String s = d.getString("summary");
                        if (s != null) list.add(s);
                    }
                    cb.onSuccess(list);
                })
                .addOnFailureListener(e -> cb.onError(BizUtils.readable(e)));
    }
}
