package com.swu.bizmindai.security;

import android.content.Context;
import android.text.InputFilter;
import android.text.InputType;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;

import com.swu.bizmindai.data.UserRepository;

/**
 * Pelindung PIN Owner (Pemisah Hak Akses Kasir vs Pemilik Usaha):
 * - Jika Owner belum mengaktifkan PIN, aksi langsung dijalankan tanpa hambatan.
 * - Jika PIN aktif, aksi sensitif (Void Struk, Edit/Hapus Keuangan, Hapus Produk, Ubah PIN)
 *   wajib memasukkan PIN Owner yang benar.
 */
public final class OwnerPinHelper {

    private OwnerPinHelper() {
    }

    public static void guard(Context context, String actionLabel, Runnable onAuthorized) {
        if (UserRepository.get().user() == null) return;
        String uid = UserRepository.get().user().getUid();
        LocalSettings settings = new LocalSettings(context);
        if (!settings.hasOwnerPin(uid)) {
            onAuthorized.run();
            return;
        }

        int pad = (int) (18 * context.getResources().getDisplayMetrics().density);
        LinearLayout box = new LinearLayout(context);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(pad, pad / 2, pad, 0);

        EditText etPin = new EditText(context);
        etPin.setHint("Masukkan PIN Owner (4–6 digit)");
        etPin.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_VARIATION_PASSWORD);
        etPin.setFilters(new InputFilter[]{new InputFilter.LengthFilter(6)});
        box.addView(etPin);

        new AlertDialog.Builder(context)
                .setTitle("Otorisasi Pemilik Usaha")
                .setMessage("Aksi '" + actionLabel + "' dilindungi PIN Owner.")
                .setView(box)
                .setPositiveButton("Verifikasi", (d, w) -> {
                    String entered = etPin.getText().toString().trim();
                    if (entered.equals(settings.getOwnerPin(uid))) {
                        onAuthorized.run();
                    } else {
                        Toast.makeText(context, "PIN Owner salah! Akses ditolak.", Toast.LENGTH_LONG).show();
                    }
                })
                .setNegativeButton("Batal", null)
                .show();
    }

    public static void showConfigurePinDialog(Context context, Runnable onChanged) {
        if (UserRepository.get().user() == null) return;
        String uid = UserRepository.get().user().getUid();
        LocalSettings settings = new LocalSettings(context);

        Runnable openSetup = () -> {
            int pad = (int) (18 * context.getResources().getDisplayMetrics().density);
            LinearLayout layout = new LinearLayout(context);
            layout.setOrientation(LinearLayout.VERTICAL);
            layout.setPadding(pad, pad / 2, pad, 0);

            TextView tvInfo = new TextView(context);
            tvInfo.setText("Lindungi aksi Void Struk, Edit/Hapus Keuangan, dan Hapus Produk agar aman saat HP dipegang karyawan kasir.");
            tvInfo.setTextSize(12f);
            tvInfo.setPadding(0, 0, 0, pad / 2);
            layout.addView(tvInfo);

            EditText etNewPin = new EditText(context);
            etNewPin.setHint("PIN Owner Baru (4–6 angka)");
            etNewPin.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_VARIATION_PASSWORD);
            etNewPin.setFilters(new InputFilter[]{new InputFilter.LengthFilter(6)});
            layout.addView(etNewPin);

            AlertDialog.Builder b = new AlertDialog.Builder(context)
                    .setTitle(settings.hasOwnerPin(uid) ? "Ubah / Nonaktifkan PIN Owner" : "Aktifkan PIN Keamanan Owner")
                    .setView(layout)
                    .setPositiveButton("Simpan PIN", (d, w) -> {
                        String p = etNewPin.getText().toString().trim();
                        if (p.length() < 4) {
                            Toast.makeText(context, "PIN minimal 4 angka.", Toast.LENGTH_SHORT).show();
                            return;
                        }
                        settings.setOwnerPin(uid, p);
                        Toast.makeText(context, "PIN Keamanan Owner aktif!", Toast.LENGTH_SHORT).show();
                        if (onChanged != null) onChanged.run();
                    })
                    .setNegativeButton("Batal", null);

            if (settings.hasOwnerPin(uid)) {
                b.setNeutralButton("Matikan PIN", (d, w) -> {
                    settings.setOwnerPin(uid, "");
                    Toast.makeText(context, "PIN Owner dinonaktifkan.", Toast.LENGTH_SHORT).show();
                    if (onChanged != null) onChanged.run();
                });
            }
            b.show();
        };

        if (settings.hasOwnerPin(uid)) {
            guard(context, "Pengaturan PIN Owner", openSetup);
        } else {
            openSetup.run();
        }
    }
}
