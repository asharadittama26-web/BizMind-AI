package com.swu.bizmindai.models;

/** Pengeluaran operasional harian: users/{uid}/expenses/{id} */
public class Expense {
    public String id;
    public String category;
    public String note;
    public String dayKey;
    public long amount;
    public long timestamp;
    /** true = dibayar tunai dari laci kasir (mengurangi uang laci saat tutup kasir). */
    public boolean fromDrawer;

    public Expense() {
    }
}
