package com.swu.bizmindai.ai;

import android.os.Handler;
import android.os.Looper;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.swu.bizmindai.data.BizUtils;
import com.swu.bizmindai.models.BusinessRecord;
import com.swu.bizmindai.models.UserProfile;

import java.io.IOException;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.TimeUnit;

import okhttp3.Call;
import okhttp3.Callback;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;

/**
 * Mesin AI Business Consultant berbasis OpenRouter API (FREE Models).
 * Menganalisis angka keuangan sekaligus data Katalog Produk POS Terlaris, Margin per Produk, & Stok Menipis!
 */
public class AiConsultantEngine {

    private static final String OPENROUTER_URL = "https://openrouter.ai/api/v1/chat/completions";

    public static final String[] FREE_MODELS = new String[]{
            "openrouter/free",
            "meta-llama/llama-3.3-70b-instruct:free",
            "google/gemma-3-27b-it:free",
            "deepseek/deepseek-chat-v3-0324:free"
    };

    public interface AiCallback {
        void onResponse(String answerText, String badgeTag);
    }

    private final OkHttpClient httpClient = new OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(35, TimeUnit.SECONDS)
            .build();
    private final Handler mainHandler = new Handler(Looper.getMainLooper());

    public void askConsultant(String userQuestion,
                              List<BusinessRecord> records,
                              String productPosContext,
                              String businessType,
                              String openRouterApiKey,
                              String preferredFreeModel,
                              AiCallback callback) {
        String finSummary = buildFinancialContextSummary(records);
        String posInfo = (productPosContext != null && !productPosContext.isEmpty())
                ? productPosContext : "Belum ada data katalog POS.";
        String fullContext = "DATA KEUANGAN:\n" + finSummary + "\n\nDATA PRODUK & TRANSAKSI POS:\n" + posInfo;
        String bizLabel = UserProfile.businessTypeLabel(businessType);

        if (openRouterApiKey != null && !openRouterApiKey.trim().isEmpty()) {
            String model = (preferredFreeModel == null || preferredFreeModel.trim().isEmpty())
                    ? "openrouter/free"
                    : preferredFreeModel.trim();
            callOpenRouterApi(userQuestion, fullContext, bizLabel, businessType, records, posInfo,
                    openRouterApiKey.trim(), model, true, callback);
        } else {
            String reply = generateContextualFallbackReply(userQuestion, records, posInfo, businessType);
            mainHandler.post(() -> callback.onResponse(reply, "OpenRouter Ready • Smart BI Engine"));
        }
    }

    private void callOpenRouterApi(String userQuestion,
                                   String fullContext,
                                   String bizLabel,
                                   String businessType,
                                   List<BusinessRecord> records,
                                   String posInfo,
                                   String apiKey,
                                   String model,
                                   boolean allowRetryFreeRouter,
                                   AiCallback callback) {

        String systemPrompt = "Anda adalah BizMind AI Consultant untuk UMKM Indonesia (Sektor Usaha Permanen: " + bizLabel + "). " +
                "Jawablah dalam bahasa Indonesia yang tajam, praktis, terstruktur poin, dan merujuk langsung pada NAMA PRODUK, SISA STOK, dan ANGKA KEUANGAN nyata usaha berikut:\n" +
                fullContext;

        JsonArray messages = new JsonArray();

        JsonObject sysMsg = new JsonObject();
        sysMsg.addProperty("role", "system");
        sysMsg.addProperty("content", systemPrompt);
        messages.add(sysMsg);

        JsonObject usrMsg = new JsonObject();
        usrMsg.addProperty("role", "user");
        usrMsg.addProperty("content", userQuestion);
        messages.add(usrMsg);

        JsonObject rootBody = new JsonObject();
        rootBody.addProperty("model", model);
        rootBody.add("messages", messages);

        RequestBody body = RequestBody.create(
                rootBody.toString(),
                MediaType.parse("application/json; charset=utf-8")
        );

        Request request = new Request.Builder()
                .url(OPENROUTER_URL)
                .addHeader("Authorization", "Bearer " + apiKey)
                .addHeader("HTTP-Referer", "https://bizmind.ai")
                .addHeader("X-Title", "BizMind AI")
                .addHeader("Content-Type", "application/json")
                .post(body)
                .build();

        httpClient.newCall(request).enqueue(new Callback() {
            @Override
            public void onFailure(Call call, IOException e) {
                String fallback = generateContextualFallbackReply(userQuestion, records, posInfo, businessType);
                mainHandler.post(() -> callback.onResponse(fallback, "Offline Contextual BI"));
            }

            @Override
            public void onResponse(Call call, Response response) throws IOException {
                String respStr = response.body() != null ? response.body().string() : "";
                if (!response.isSuccessful() || respStr.isEmpty()) {
                    if (allowRetryFreeRouter && !"openrouter/free".equals(model)) {
                        callOpenRouterApi(userQuestion, fullContext, bizLabel, businessType,
                                records, posInfo, apiKey, "openrouter/free", false, callback);
                        return;
                    }
                    String fallback = generateContextualFallbackReply(userQuestion, records, posInfo, businessType);
                    mainHandler.post(() -> callback.onResponse(fallback, "Contextual BI Fallback (HTTP " + response.code() + ")"));
                    return;
                }
                try {
                    JsonObject json = JsonParser.parseString(respStr).getAsJsonObject();
                    String usedModel = json.has("model") ? json.get("model").getAsString() : model;
                    String aiText = json.getAsJsonArray("choices")
                            .get(0).getAsJsonObject()
                            .getAsJsonObject("message")
                            .get("content").getAsString();
                    mainHandler.post(() -> callback.onResponse(aiText.trim(), "OpenRouter AI • " + usedModel));
                } catch (Exception e) {
                    String fallback = generateContextualFallbackReply(userQuestion, records, posInfo, businessType);
                    mainHandler.post(() -> callback.onResponse(fallback, "Contextual BI"));
                }
            }
        });
    }

    private String buildFinancialContextSummary(List<BusinessRecord> records) {
        if (records == null || records.isEmpty()) return "Belum ada data rekap keuangan.";
        long totalRev = 0, totalVar = 0, totalFix = 0, totalDisc = 0;
        for (BusinessRecord r : records) {
            totalRev += r.revenue;
            totalVar += r.variableCost;
            totalFix += r.fixedCost;
            totalDisc += r.discountAmount;
        }
        long profit = totalRev - (totalVar + totalFix + totalDisc);
        return String.format(Locale.US,
                "Jumlah Periode: %d | Pendapatan: %s | HPP/Biaya Variabel: %s | Biaya Tetap & Operasional: %s | Diskon: %s | Laba Bersih: %s",
                records.size(),
                BizUtils.rupiah(totalRev),
                BizUtils.rupiah(totalVar),
                BizUtils.rupiah(totalFix),
                BizUtils.rupiah(totalDisc),
                BizUtils.rupiah(profit));
    }

    private String generateContextualFallbackReply(String question, List<BusinessRecord> records,
                                                   String posInfo, String businessType) {
        String sectorTip;
        if (UserProfile.TYPE_FNB.equals(businessType)) {
            sectorTip = "Sektor Coffee Shop & F&B: Jaga Food Cost resep di kisaran 25%–35% dan dorong bundling minuman bermargin tinggi.";
        } else if (UserProfile.TYPE_SERVICE.equals(businessType)) {
            sectorTip = "Sektor Layanan & Jasa: Tingkatkan retensi pelanggan lewat pengingat layanan berkala dan jaga rasio komisi/sewa tetap efisien.";
        } else {
            sectorTip = "Sektor Retail & Minimarket: Prioritaskan restok barang fast-moving dan satukan kemasan berbeda dengan fitur Multi-Barcode.";
        }

        String qLower = question.toLowerCase(Locale.ROOT);
        if (qLower.contains("restok") || qLower.contains("stok") || qLower.contains("laris")
                || qLower.contains("menu") || qLower.contains("barang") || qLower.contains("cuan") || qLower.contains("produk")) {
            return "Analisis Produk & Inventori POS Anda:\n\n" +
                    posInfo + "\n\n" +
                    "Rekomendasi Tindakan:\n" +
                    "• " + sectorTip + "\n" +
                    "•(Tips: Ketuk tombol 'OpenRouter AI' di kanan atas untuk memasukkan API Key gratis dari openrouter.ai/keys agar terhubung ke LLM Cloud live).";
        }

        if (records == null || records.isEmpty()) {
            return "Ringkasan Data Usaha Saat Ini:\n" + posInfo + "\n\n" +
                    "Belum ada periode rekap keuangan tercatat. Lakukan transaksi di POS Kasir atau input data di Beranda agar analisis laba bersih dan BEP dihitung otomatis.\n\n" +
                    "• " + sectorTip;
        }

        long totalRev = 0, totalVar = 0, totalFix = 0, totalDisc = 0;
        for (BusinessRecord r : records) {
            totalRev += r.revenue;
            totalVar += r.variableCost;
            totalFix += r.fixedCost;
            totalDisc += r.discountAmount;
        }
        long totalProfit = totalRev - (totalVar + totalFix + totalDisc);
        double margin = totalRev > 0 ? (totalProfit * 100.0 / totalRev) : 0;
        double varRatio = totalRev > 0 ? (totalVar * 100.0 / totalRev) : 0;
        double discRatio = totalRev > 0 ? (totalDisc * 100.0 / totalRev) : 0;

        return "Analisis Keuangan & Produk Usaha Anda:\n" +
                "• Total Pendapatan: " + BizUtils.rupiah(totalRev) + "\n" +
                "• HPP / Biaya Variabel: " + BizUtils.rupiah(totalVar) + String.format(Locale.US, " (%.1f%%)", varRatio) + "\n" +
                "• Biaya Operasional Tetap: " + BizUtils.rupiah(totalFix) + "\n" +
                "• Beban Diskon: " + BizUtils.rupiah(totalDisc) + String.format(Locale.US, " (%.1f%%)", discRatio) + "\n" +
                "• Laba Bersih: " + BizUtils.rupiah(totalProfit) + String.format(Locale.US, " (Margin %.1f%%)", margin) + "\n\n" +
                "Data POS:\n" + posInfo + "\n\n" +
                "Saran Strategis:\n• " + sectorTip;
    }
}
