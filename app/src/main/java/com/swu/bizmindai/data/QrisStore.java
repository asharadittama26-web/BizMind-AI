package com.swu.bizmindai.data;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;

/** Penyimpanan gambar QRIS statis toko di penyimpanan internal aplikasi (per akun). */
public final class QrisStore {

    private QrisStore() {
    }

    private static File file(Context c, String uid) {
        return new File(c.getFilesDir(), "qris_" + uid + ".jpg");
    }

    public static boolean has(Context c, String uid) {
        return uid != null && !uid.isEmpty() && file(c, uid).exists();
    }

    public static Bitmap load(Context c, String uid) {
        if (!has(c, uid)) return null;
        try {
            return BitmapFactory.decodeFile(file(c, uid).getAbsolutePath());
        } catch (Exception e) {
            return null;
        }
    }

    public static boolean saveFromUri(Context c, String uid, Uri uri) {
        if (uid == null || uid.isEmpty() || uri == null) return false;
        try {
            BitmapFactory.Options bounds = new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            try (InputStream in = c.getContentResolver().openInputStream(uri)) {
                BitmapFactory.decodeStream(in, null, bounds);
            }
            int sample = 1;
            int max = Math.max(bounds.outWidth, bounds.outHeight);
            while (max > 0 && max / sample > 1400) sample *= 2;

            BitmapFactory.Options opts = new BitmapFactory.Options();
            opts.inSampleSize = sample;
            Bitmap bmp;
            try (InputStream in2 = c.getContentResolver().openInputStream(uri)) {
                bmp = BitmapFactory.decodeStream(in2, null, opts);
            }
            if (bmp == null) return false;
            try (FileOutputStream fos = new FileOutputStream(file(c, uid))) {
                bmp.compress(Bitmap.CompressFormat.JPEG, 92, fos);
            }
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    public static void delete(Context c, String uid) {
        if (uid == null || uid.isEmpty()) return;
        File f = file(c, uid);
        if (f.exists()) f.delete();
    }
}
