package com.swu.bizmindai.data;

import com.swu.bizmindai.models.PosSale;
import com.swu.bizmindai.models.Product;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Analitik level produk dari nota POS: terlaris, paling cuan, stok menipis, & margin tipis. */
public final class ProductInsights {

    private ProductInsights() {
    }

    public static class Stat {
        public String name;
        public int qty;
        public long revenue;
        public long grossProfit;

        public double marginPct() {
            return revenue > 0 ? grossProfit * 100.0 / revenue : 0.0;
        }
    }

    public static int countValidSales(List<PosSale> sales) {
        int n = 0;
        if (sales == null) return 0;
        for (PosSale s : sales) {
            if (s != null && !s.isVoided() && s.items != null && !s.items.isEmpty()) n++;
        }
        return n;
    }

    /** Agregasi penjualan per produk (urut berdasarkan jumlah terjual). */
    public static List<Stat> aggregate(List<PosSale> sales) {
        Map<String, Stat> map = new LinkedHashMap<>();
        if (sales != null) {
            for (PosSale s : sales) {
                if (s == null || s.isVoided() || s.items == null) continue;
                for (PosSale.Item it : s.items) {
                    if (it == null || it.name == null) continue;
                    String key = it.productId != null ? it.productId : it.name;
                    Stat st = map.get(key);
                    if (st == null) {
                        st = new Stat();
                        map.put(key, st);
                    }
                    st.name = it.name;
                    st.qty += it.qty;
                    st.revenue += it.sellPrice * it.qty;
                    st.grossProfit += (it.sellPrice - it.costPrice) * it.qty;
                }
            }
        }
        List<Stat> list = new ArrayList<>(map.values());
        Collections.sort(list, (a, b) -> Integer.compare(b.qty, a.qty));
        return list;
    }

    public static List<Stat> sortByProfit(List<Stat> stats) {
        List<Stat> copy = new ArrayList<>(stats);
        Collections.sort(copy, (a, b) -> Long.compare(b.grossProfit, a.grossProfit));
        return copy;
    }

    public static List<Product> lowStock(List<Product> products) {
        List<Product> out = new ArrayList<>();
        if (products == null) return out;
        for (Product p : products) {
            if (!p.unlimitedStock && p.stock <= 5) out.add(p);
        }
        return out;
    }

    /** Ringkasan teks untuk konteks AI OpenRouter & jawaban fallback lokal. */
    public static String buildAiContext(List<Product> products, List<PosSale> sales) {
        StringBuilder sb = new StringBuilder();
        int productCount = products != null ? products.size() : 0;
        sb.append("Jumlah item di katalog POS: ").append(productCount).append("\n");

        List<Stat> stats = aggregate(sales);
        int trx = countValidSales(sales);
        if (!stats.isEmpty()) {
            sb.append("Produk terlaris (dari ").append(trx).append(" transaksi POS terakhir):\n");
            for (int i = 0; i < Math.min(5, stats.size()); i++) {
                Stat st = stats.get(i);
                sb.append(String.format(Locale.US, "%d. %s — terjual %d, omzet %s, laba kotor %s (margin %.0f%%)\n",
                        i + 1, st.name, st.qty, BizUtils.rupiah(st.revenue),
                        BizUtils.rupiah(st.grossProfit), st.marginPct()));
            }
            List<Stat> byProfit = sortByProfit(stats);
            sb.append("Penyumbang laba kotor terbesar: ");
            for (int i = 0; i < Math.min(3, byProfit.size()); i++) {
                if (i > 0) sb.append(", ");
                sb.append(byProfit.get(i).name).append(" (").append(BizUtils.rupiah(byProfit.get(i).grossProfit)).append(")");
            }
            sb.append("\n");
        } else {
            sb.append("Belum ada riwayat penjualan item di POS.\n");
        }

        List<Product> low = lowStock(products);
        if (!low.isEmpty()) {
            sb.append("Stok menipis (perlu restok): ");
            for (int i = 0; i < Math.min(8, low.size()); i++) {
                if (i > 0) sb.append(", ");
                sb.append(low.get(i).name).append(" (sisa ").append(low.get(i).stock).append(")");
            }
            sb.append("\n");
        }

        if (products != null) {
            List<String> thin = new ArrayList<>();
            for (Product p : products) {
                if (p.sellPrice > 0 && (p.sellPrice - p.costPrice) * 100.0 / p.sellPrice < 15.0) {
                    thin.add(p.name + String.format(Locale.US, " (margin %.0f%%)", (p.sellPrice - p.costPrice) * 100.0 / p.sellPrice));
                }
                if (thin.size() >= 5) break;
            }
            if (!thin.isEmpty()) {
                sb.append("Item bermargin tipis (<15%): ").append(android.text.TextUtils.join(", ", thin)).append("\n");
            }
        }
        return sb.toString().trim();
    }
}
