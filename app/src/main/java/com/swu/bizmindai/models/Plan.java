package com.swu.bizmindai.models;

/** Daftar paket langganan. Ubah harga / fitur di sini. */
public final class Plan {
    public static final String FREE = "FREE";
    public static final String PRO = "PRO";
    public static final String BUSINESS = "BUSINESS";

    /** Lama langganan setelah kode aktivasi dipakai. */
    public static final int DURATION_DAYS = 30;

    /** Batas pertanyaan Asisten AI per hari untuk paket FREE. */
    public static final int FREE_AI_DAILY_LIMIT = 5;

    private Plan() {
    }

    public static String price(String plan) {
        switch (plan) {
            case PRO:
                return "Rp 49.000 / bulan";
            case BUSINESS:
                return "Rp 149.000 / bulan";
            default:
                return "Gratis";
        }
    }

    public static String features(String plan) {
        switch (plan) {
            case PRO:
                return "• Asisten AI tanpa batas\n• Analisis bisnis lengkap\n• Simulator keputusan";
            case BUSINESS:
                return "• Semua fitur PRO\n• Riwayat skenario keputusan tanpa batas\n• Prioritas dukungan developer";
            default:
                return "• Dashboard & input data bisnis\n• Analisis dasar\n• Asisten AI " + FREE_AI_DAILY_LIMIT + " pertanyaan/hari";
        }
    }
}
