package com.swu.bizmindai.models;

import com.google.firebase.Timestamp;
import com.google.firebase.firestore.Exclude;
import com.swu.bizmindai.data.UserRepository;

/** Profil user di Firestore: users/{uid} */
public class UserProfile {
    public static final String TYPE_RETAIL = "RETAIL";
    public static final String TYPE_FNB = "FNB";
    public static final String TYPE_SERVICE = "SERVICE";
    /** Hanya untuk kompatibilitas dokumen lama; otomatis dipetakan ke RETAIL. */
    public static final String TYPE_HYBRID = "HYBRID";

    public String fullName;
    public String businessName;
    public String businessType = TYPE_RETAIL;
    public String email;
    public String phone;
    public String plan = Plan.FREE;
    public Timestamp planExpiresAt;
    public String activationCode;
    public Timestamp createdAt;

    public UserProfile() {
    }

    /**
     * Mengembalikan salah satu dari 3 jenis usaha spesialis yang permanen:
     * RETAIL, FNB, atau SERVICE.
     */
    @Exclude
    public String getEffectiveBusinessType() {
        if (TYPE_FNB.equalsIgnoreCase(businessType)) return TYPE_FNB;
        if (TYPE_SERVICE.equalsIgnoreCase(businessType)) return TYPE_SERVICE;
        return TYPE_RETAIL;
    }

    @Exclude
    public static String businessTypeLabel(String type) {
        if (TYPE_FNB.equalsIgnoreCase(type)) return "Coffee Shop / Rumah Makan (F&B)";
        if (TYPE_SERVICE.equalsIgnoreCase(type)) return "Usaha Jasa / Service (Barbershop, Laundry, Bengkel)";
        return "Retail / Toko & Minimarket";
    }

    @Exclude
    public static String businessTypeShortBadge(String type) {
        if (TYPE_FNB.equalsIgnoreCase(type)) return "Coffee Shop & F&B";
        if (TYPE_SERVICE.equalsIgnoreCase(type)) return "Layanan Jasa";
        return "Retail & Minimarket";
    }

    @Exclude
    public static String businessTypePosPreview(String type) {
        if (TYPE_FNB.equalsIgnoreCase(type)) {
            return "Tampilan POS Coffee Shop & F&B:\n"
                    + "• Grid Menu Visual 2 Kolom (Kopi, Minuman, Makanan, Paket)\n"
                    + "• Mode Pesanan Dine-In / Take Away / Delivery & Pilih Nomor Meja\n"
                    + "• Catatan Barista/Dapur Cepat (Less Ice, Less Sugar, Pedas) & Open Bill Meja\n\n"
                    + "PERHATIAN: Jenis usaha bersifat PERMANEN dan tidak dapat diubah setelah daftar.";
        }
        if (TYPE_SERVICE.equalsIgnoreCase(type)) {
            return "Tampilan POS Layanan & Jasa:\n"
                    + "• Tiket Antrian Pelanggan (Walk-In / Booking / Express)\n"
                    + "• Pencatatan Nama Pelanggan, Petugas/Teknisi & Catatan Pengerjaan\n"
                    + "• Daftar Tarif Jasa Tanpa Ribet Stok Gudang + Simpan Antrian Kerja Aktif\n\n"
                    + "PERHATIAN: Jenis usaha bersifat PERMANEN dan tidak dapat diubah setelah daftar.";
        }
        return "Tampilan POS Retail & Minimarket:\n"
                + "• Scanner Kamera Cepat & Multi-Barcode (1 Barang = Banyak Barcode)\n"
                + "• Smart Scan-to-Link (Gabung barcode kemasan baru ke barang lama)\n"
                + "• Kontrol Stok Gudang Fisik, Indikator Stok Menipis & Kalkulasi HPP\n\n"
                + "PERHATIAN: Jenis usaha bersifat PERMANEN dan tidak dapat diubah setelah daftar.";
    }

    /**
     * Paket yang benar-benar berlaku:
     * - Akun Developer resmi otomatis memiliki akses penuh BUSINESS.
     * - Paket user biasa yang kedaluwarsa dianggap FREE.
     */
    @Exclude
    public String getEffectivePlan() {
        if (UserRepository.get().isDeveloper()) return Plan.BUSINESS;
        if (plan == null || Plan.FREE.equals(plan)) return Plan.FREE;
        if (planExpiresAt == null) return Plan.FREE;
        if (planExpiresAt.toDate().getTime() < System.currentTimeMillis()) return Plan.FREE;
        return plan;
    }

    @Exclude
    public boolean isPaid() {
        return !Plan.FREE.equals(getEffectivePlan());
    }

    @Exclude
    public String getFirstName() {
        if (fullName == null || fullName.trim().isEmpty()) return "";
        return fullName.trim().split("\\s+")[0];
    }
}
