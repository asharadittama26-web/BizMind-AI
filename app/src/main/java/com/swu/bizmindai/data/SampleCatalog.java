package com.swu.bizmindai.data;

import com.swu.bizmindai.models.Product;
import com.swu.bizmindai.models.UserProfile;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/** Contoh katalog realistis per jenis usaha untuk uji coba / demo instan (bisa dihapus kapan saja). */
public final class SampleCatalog {

    private SampleCatalog() {
    }

    public static List<Product> forSector(String businessType) {
        List<Product> list = new ArrayList<>();
        if (UserProfile.TYPE_FNB.equals(businessType)) {
            list.add(new Product("Kopi Susu Gula Aren", "Coffee & Espresso", 18000, 6500, 0, true, Collections.emptyList()));
            list.add(new Product("Americano", "Coffee & Espresso", 15000, 4500, 0, true, Collections.emptyList()));
            list.add(new Product("Matcha Latte", "Non-Coffee", 22000, 8000, 0, true, Collections.emptyList()));
            list.add(new Product("Nasi Goreng Spesial", "Makanan Utama", 25000, 11000, 20, false, Collections.emptyList()));
            list.add(new Product("Croissant Butter", "Snack & Pastry", 16000, 7000, 12, false, Collections.emptyList()));
            list.add(new Product("Paket Hemat Kopi + Croissant", "Paket Combo", 30000, 13500, 0, true, Collections.emptyList()));
        } else if (UserProfile.TYPE_SERVICE.equals(businessType)) {
            list.add(new Product("Gentleman Haircut", "Layanan Utama", 45000, 15000, 0, true, Collections.emptyList()));
            list.add(new Product("Cuci Kering Setrika (per kg)", "Layanan Utama", 8000, 3000, 0, true, Collections.emptyList()));
            list.add(new Product("Paket Cuci + Creambath", "Paket Hemat", 75000, 25000, 0, true, Collections.emptyList()));
            list.add(new Product("Hair Treatment Vitamin", "Perawatan / Treatment", 60000, 22000, 0, true, Collections.emptyList()));
            list.add(new Product("Laundry Express 6 Jam (per kg)", "Express / Kilat", 15000, 5000, 0, true, Collections.emptyList()));
            list.add(new Product("Ganti Oli + Cek Mesin", "Tambahan / Sparepart", 65000, 45000, 0, true, Collections.emptyList()));
        } else {
            list.add(new Product("Permen Yupi 1000", "Snack & Permen", 1000, 700, 48, false,
                    Arrays.asList("8992696404441", "8992696404458", "8992696404465")));
            list.add(new Product("Indomie Goreng Original", "Sembako", 3500, 2900, 80, false,
                    Collections.singletonList("089686010947")));
            list.add(new Product("Aqua Botol 600ml", "Minuman Kemasan", 4000, 2800, 4, false,
                    Collections.singletonList("8886008101053")));
            list.add(new Product("Beras Premium 5kg", "Sembako", 78000, 68000, 12, false,
                    Collections.singletonList("8997000001112")));
            list.add(new Product("Sabun Mandi Batang 75g", "Kebutuhan Rumah", 4500, 3400, 30, false,
                    Collections.singletonList("8999999002367")));
            list.add(new Product("Pulpen Standard Hitam", "ATK & Lainnya", 2500, 1500, 3, false,
                    Collections.singletonList("8993988000213")));
        }
        return list;
    }
}
