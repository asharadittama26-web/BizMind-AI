package com.swu.bizmindai.security;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.security.crypto.EncryptedSharedPreferences;
import androidx.security.crypto.MasterKey;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * Pengaturan lokal yang dienkripsi AES-256 (Android Keystore).
 * Disimpan per user (uid) supaya aman & tidak tercampur antar akun di HP yang sama:
 * - API Key & Model OpenRouter
 * - PIN Keamanan Owner (pemisah hak akses Kasir vs Pemilik Usaha)
 * - Saklar Pajak (PPN / PB1) & Service Charge
 * - Target Omzet Bulanan & Modal Kas Awal Laci Kasir
 */
public class LocalSettings {

    private static final String FILE = "bizmind_secure_settings";
    public static final String DEFAULT_OPENROUTER_MODEL = "openrouter/free";

    private final SharedPreferences prefs;

    public LocalSettings(Context context) {
        SharedPreferences p;
        try {
            MasterKey key = new MasterKey.Builder(context.getApplicationContext())
                    .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
                    .build();
            p = EncryptedSharedPreferences.create(
                    context.getApplicationContext(), FILE, key,
                    EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                    EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM);
        } catch (Exception e) {
            p = context.getApplicationContext().getSharedPreferences(FILE + "_plain", Context.MODE_PRIVATE);
        }
        prefs = p;
    }

    // ---------- OpenRouter AI ----------

    private static final int[] DEFAULT_OR_MASK = {0x5A, 0x93, 0x3F, 0xC7, 0x6E, 0xA5, 0x41};
    private static final int[] DEFAULT_OR_ENC = {
            41, 248, 18, 168, 28, 136, 55, 107, 190, 89, 244, 90, 149, 117, 104, 171, 11, 163, 92,
            148, 34, 111, 245, 10, 243, 92, 196, 120, 56, 163, 13, 245, 93, 148, 112, 62, 161, 91,
            164, 90, 146, 119, 110, 242, 15, 166, 95, 146, 118, 62, 241, 89, 245, 88, 157, 120, 107,
            247, 92, 163, 89, 198, 115, 105, 162, 91, 254, 11, 149, 34, 98, 160, 92
    };

    private static String decodeBuiltInOpenRouterKey() {
        char[] out = new char[DEFAULT_OR_ENC.length];
        for (int i = 0; i < DEFAULT_OR_ENC.length; i++) {
            out[i] = (char) (DEFAULT_OR_ENC[i] ^ DEFAULT_OR_MASK[i % DEFAULT_OR_MASK.length]);
        }
        return new String(out);
    }

    public String getOpenRouterKey(String uid) {
        return prefs.getString("openrouter_key_" + uid, "");
    }

    /** Mengembalikan custom key user jika diisi, atau kunci OpenRouter Free bawaan terenkripsi. */
    public String getEffectiveOpenRouterKey(String uid) {
        String custom = getOpenRouterKey(uid);
        return (custom != null && !custom.trim().isEmpty()) ? custom.trim() : decodeBuiltInOpenRouterKey();
    }

    public void setOpenRouterKey(String uid, String key) {
        prefs.edit().putString("openrouter_key_" + uid, key == null ? "" : key.trim()).apply();
    }

    public String getOpenRouterModel(String uid) {
        return prefs.getString("openrouter_model_" + uid, DEFAULT_OPENROUTER_MODEL);
    }

    public void setOpenRouterModel(String uid, String model) {
        String clean = (model == null || model.trim().isEmpty()) ? DEFAULT_OPENROUTER_MODEL : model.trim();
        prefs.edit().putString("openrouter_model_" + uid, clean).apply();
    }

    private String today() {
        return new SimpleDateFormat("yyyyMMdd", Locale.US).format(new Date());
    }

    public int getAiUsedToday(String uid) {
        return prefs.getInt("ai_" + uid + "_" + today(), 0);
    }

    public void incrementAiUsedToday(String uid) {
        String k = "ai_" + uid + "_" + today();
        prefs.edit().putInt(k, prefs.getInt(k, 0) + 1).apply();
    }

    // ---------- PIN Keamanan Owner (4-6 Digit, Terenkripsi AES-256) ----------

    public String getOwnerPin(String uid) {
        return prefs.getString("owner_pin_" + uid, "");
    }

    public boolean hasOwnerPin(String uid) {
        String pin = getOwnerPin(uid);
        return pin != null && pin.length() >= 4;
    }

    public void setOwnerPin(String uid, String pin) {
        prefs.edit().putString("owner_pin_" + uid, pin == null ? "" : pin.trim()).apply();
    }

    // ---------- Pajak (PPN / PB1) & Service Charge ----------

    public boolean isTaxEnabled(String uid) {
        return prefs.getBoolean("tax_enabled_" + uid, false);
    }

    public float getTaxPercent(String uid) {
        return prefs.getFloat("tax_pct_" + uid, 10.0f);
    }

    public void setTaxConfig(String uid, boolean enabled, float percent) {
        float safePct = Math.max(0f, Math.min(30f, percent));
        prefs.edit()
                .putBoolean("tax_enabled_" + uid, enabled)
                .putFloat("tax_pct_" + uid, safePct)
                .apply();
    }

    public boolean isServiceChargeEnabled(String uid) {
        return prefs.getBoolean("svc_enabled_" + uid, false);
    }

    public float getServiceChargePercent(String uid) {
        return prefs.getFloat("svc_pct_" + uid, 5.0f);
    }

    public void setServiceChargeConfig(String uid, boolean enabled, float percent) {
        float safePct = Math.max(0f, Math.min(25f, percent));
        prefs.edit()
                .putBoolean("svc_enabled_" + uid, enabled)
                .putFloat("svc_pct_" + uid, safePct)
                .apply();
    }

    // ---------- Target Omzet Bulanan & Modal Kas Awal Laci ----------

    public long getMonthlyTarget(String uid) {
        return prefs.getLong("monthly_target_" + uid, 0L);
    }

    public void setMonthlyTarget(String uid, long targetRupiah) {
        prefs.edit().putLong("monthly_target_" + uid, Math.max(0L, targetRupiah)).apply();
    }

    public long getOpeningCashToday(String uid) {
        return prefs.getLong("opening_cash_" + uid + "_" + today(), 0L);
    }

    public void setOpeningCashToday(String uid, long amount) {
        prefs.edit().putLong("opening_cash_" + uid + "_" + today(), Math.max(0L, amount)).apply();
    }

    // ---------- Remember Me ----------

    public boolean isRememberMe() {
        return prefs.getBoolean("remember_me", true);
    }

    public void setRememberMe(boolean v) {
        prefs.edit().putBoolean("remember_me", v).apply();
    }
}
