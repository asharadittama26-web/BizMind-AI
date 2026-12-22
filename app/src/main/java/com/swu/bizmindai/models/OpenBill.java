package com.swu.bizmindai.models;

import java.util.ArrayList;
import java.util.List;

/** Tagihan Tersimpan (Open Bill) untuk Rumah Makan / Coffee Shop: users/{uid}/open_bills/{id} */
public class OpenBill {
    public String id;
    public String customerOrTable; // mis. "Meja 4 - Budi (Dine-In)"
    public String orderNote;       // mis. "Less ice, pedas level 2"
    public List<CartLine> items = new ArrayList<>();
    public long createdAt;

    public static class CartLine {
        public String productId;
        public String productName;
        public long sellPrice;
        public long costPrice;
        public int qty;

        public CartLine() {
        }

        public CartLine(String productId, String productName, long sellPrice, long costPrice, int qty) {
            this.productId = productId;
            this.productName = productName;
            this.sellPrice = sellPrice;
            this.costPrice = costPrice;
            this.qty = qty;
        }
    }

    public OpenBill() {
    }
}
