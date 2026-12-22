package com.swu.bizmindai.models;

import com.google.firebase.firestore.Exclude;

import java.util.ArrayList;
import java.util.List;

/**
 * Nota transaksi POS lengkap: users/{uid}/pos_sales/{id}
 * Menyimpan rincian item (untuk cetak ulang & void), pajak/layanan, metode bayar,
 * status kasbon/piutang, serta status pembatalan (VOID).
 */
public class PosSale {
    public static final String STATUS_PAID = "PAID";
    public static final String STATUS_KASBON = "KASBON";
    public static final String STATUS_VOID = "VOID";

    public static final String METHOD_CASH = "Tunai";
    public static final String METHOD_QRIS = "QRIS";
    public static final String METHOD_TRANSFER = "Transfer";
    public static final String METHOD_KASBON = "Kasbon";

    public String id;
    public String invoiceNo;
    public String dayKey;
    public String recordDocId;
    public String businessType;
    public String orderContext;
    public String paymentMethod;
    public String status = STATUS_PAID;
    public String cashierName;
    public String customerName;
    public String customerPhone;

    public long subtotal;
    public long discount;
    public long serviceCharge;
    public long tax;
    public double servicePercent;
    public double taxPercent;
    public long grandTotal;
    public long costTotal;
    public long cashPaid;
    public long changeAmount;
    public long downPayment;
    public long amountPaid;
    public long timestamp;

    public String settleMethod;
    public String settledDayKey;
    public long settledAmount;
    public long settledAt;

    public String voidReason;
    public long voidedAt;

    public List<Item> items = new ArrayList<>();

    public PosSale() {
    }

    public static class Item {
        public String productId;
        public String name;
        public int qty;
        public long sellPrice;
        public long costPrice;
        public boolean unlimitedStock;

        public Item() {
        }

        public Item(String productId, String name, int qty, long sellPrice, long costPrice, boolean unlimitedStock) {
            this.productId = productId;
            this.name = name;
            this.qty = qty;
            this.sellPrice = sellPrice;
            this.costPrice = costPrice;
            this.unlimitedStock = unlimitedStock;
        }
    }

    /** Sisa piutang (hanya untuk nota berstatus KASBON). */
    @Exclude
    public long getOutstanding() {
        if (!STATUS_KASBON.equals(status)) return 0L;
        return Math.max(0L, grandTotal - amountPaid);
    }

    @Exclude
    public boolean isVoided() {
        return STATUS_VOID.equals(status);
    }

    @Exclude
    public boolean isVoidable() {
        return !isVoided() && id != null && recordDocId != null && items != null && !items.isEmpty();
    }

    /** Nilai yang dicatat sebagai omzet usaha (pajak tidak termasuk omzet). */
    @Exclude
    public long getRevenueValue() {
        return subtotal + serviceCharge;
    }
}
