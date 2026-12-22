package com.swu.bizmindai.models;

import com.google.firebase.firestore.Exclude;

import java.util.ArrayList;
import java.util.List;

/**
 * Produk / Menu / Layanan POS di Firestore: users/{uid}/products/{id}
 * Mendukung Multi-Barcode per Item (Retail) sekaligus Kategori & Unlimited Stock (F&B / Jasa).
 */
public class Product {
    public String id;
    public String name;
    public String category; // Makanan, Minuman, Snack, Retail, Jasa, Lainnya
    public long sellPrice;
    public long costPrice;  // HPP / modal per unit
    public int stock;
    public boolean unlimitedStock;
    public List<String> barcodes = new ArrayList<>();
    public long updatedAt;

    public Product() {
    }

    public Product(String name, String category, long sellPrice, long costPrice,
                   int stock, boolean unlimitedStock, List<String> barcodes) {
        this.name = name;
        this.category = category != null && !category.isEmpty() ? category : "Umum";
        this.sellPrice = sellPrice;
        this.costPrice = costPrice;
        this.stock = stock;
        this.unlimitedStock = unlimitedStock;
        this.barcodes = barcodes != null ? new ArrayList<>(barcodes) : new ArrayList<>();
        this.updatedAt = System.currentTimeMillis();
    }

    @Exclude
    public boolean hasBarcode(String rawCode) {
        if (rawCode == null || barcodes == null) return false;
        String target = rawCode.trim();
        if (target.isEmpty()) return false;
        for (String b : barcodes) {
            if (b != null && target.equalsIgnoreCase(b.trim())) return true;
        }
        return false;
    }

    @Exclude
    public int getBarcodeCount() {
        return barcodes == null ? 0 : barcodes.size();
    }

    @Exclude
    public long getUnitProfit() {
        return sellPrice - costPrice;
    }
}
