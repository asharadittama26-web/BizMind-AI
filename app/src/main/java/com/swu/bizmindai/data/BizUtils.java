package com.swu.bizmindai.data;

import android.content.Context;
import android.net.ConnectivityManager;
import android.net.NetworkCapabilities;
import android.net.NetworkInfo;
import android.os.Build;

import com.google.firebase.FirebaseApp;
import com.google.firebase.firestore.FirebaseFirestoreException;

import java.text.NumberFormat;
import java.util.Locale;

/** Fungsi bantu umum. */
public final class BizUtils {

    private BizUtils() {
    }

    public static boolean isFirebaseReady(Context context) {
        try {
            return !FirebaseApp.getApps(context).isEmpty();
        } catch (Exception e) {
            return false;
        }
    }

    /** Cek status koneksi internet untuk menampilkan badge Mode Kasir Offline / Cloud Sync. */
    public static boolean isOnline(Context context) {
        try {
            ConnectivityManager cm = (ConnectivityManager) context.getSystemService(Context.CONNECTIVITY_SERVICE);
            if (cm == null) return false;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                NetworkCapabilities cap = cm.getNetworkCapabilities(cm.getActiveNetwork());
                return cap != null && (cap.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
                        || cap.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)
                        || cap.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET));
            } else {
                NetworkInfo ni = cm.getActiveNetworkInfo();
                return ni != null && ni.isConnected();
            }
        } catch (Exception e) {
            return true;
        }
    }

    public static String rupiah(long amount) {
        NumberFormat nf = NumberFormat.getNumberInstance(new Locale("id", "ID"));
        String sign = amount < 0 ? "-" : "";
        return sign + "Rp " + nf.format(Math.abs(amount));
    }

    public static String rupiahShort(long amount) {
        double abs = Math.abs(amount);
        String sign = amount < 0 ? "-" : "";
        if (abs >= 1_000_000_000) return sign + String.format(Locale.US, "Rp %.1f M", abs / 1_000_000_000);
        if (abs >= 1_000_000) return sign + String.format(Locale.US, "Rp %.1f jt", abs / 1_000_000);
        if (abs >= 1_000) return sign + String.format(Locale.US, "Rp %.0f rb", abs / 1_000);
        return rupiah(amount);
    }

    /** Ubah error Firebase menjadi pesan bahasa Indonesia yang mudah dipahami. */
    public static String readable(Exception e) {
        if (e == null) return "Terjadi kesalahan.";
        if (e instanceof FirebaseFirestoreException) {
            FirebaseFirestoreException.Code c = ((FirebaseFirestoreException) e).getCode();
            if (c == FirebaseFirestoreException.Code.PERMISSION_DENIED) return "Akses ditolak.";
            if (c == FirebaseFirestoreException.Code.UNAVAILABLE) return "Tidak ada koneksi internet.";
        }
        String msg = e.getMessage() != null ? e.getMessage() : "";
        if (msg.contains("email address is already in use")) return "Email sudah terdaftar. Silakan masuk.";
        if (msg.contains("password is invalid") || msg.contains("INVALID_LOGIN_CREDENTIALS")
                || msg.contains("credential is incorrect")) return "Email atau password salah.";
        if (msg.contains("no user record")) return "Akun tidak ditemukan. Silakan daftar dulu.";
        if (msg.contains("badly formatted")) return "Format email tidak valid.";
        if (msg.contains("network")) return "Tidak ada koneksi internet.";
        if (msg.contains("blocked all requests") || msg.contains("too many")) return "Terlalu banyak percobaan. Coba lagi nanti.";
        return msg.isEmpty() ? "Terjadi kesalahan." : msg;
    }
}
