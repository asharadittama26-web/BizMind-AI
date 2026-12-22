package com.swu.bizmindai.fragments;

import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Bundle;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.fragment.app.Fragment;

import com.swu.bizmindai.R;
import com.swu.bizmindai.SubscriptionActivity;
import com.swu.bizmindai.ai.AiConsultantEngine;
import com.swu.bizmindai.data.BusinessRepository;
import com.swu.bizmindai.data.ProductInsights;
import com.swu.bizmindai.data.ResultCallback;
import com.swu.bizmindai.data.UserRepository;
import com.swu.bizmindai.models.BusinessRecord;
import com.swu.bizmindai.models.ChatMessage;
import com.swu.bizmindai.models.Plan;
import com.swu.bizmindai.models.PosSale;
import com.swu.bizmindai.models.Product;
import com.swu.bizmindai.models.UserProfile;
import com.swu.bizmindai.security.LocalSettings;

import java.util.ArrayList;
import java.util.List;

public class ConsultantFragment extends Fragment {

    private LinearLayout containerChat;
    private ScrollView scrollChat;
    private EditText etMessage;
    private TextView tvQuota;
    private ImageButton btnSend;
    private TextView chip1;
    private TextView chip2;
    private TextView chip3;

    private LocalSettings settings;
    private AiConsultantEngine aiEngine;
    private List<BusinessRecord> cachedRecords = new ArrayList<>();
    private List<Product> cachedProducts = new ArrayList<>();
    private List<PosSale> cachedSales = new ArrayList<>();
    private final List<ChatMessage> messages = new ArrayList<>();
    private boolean waitingReply = false;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        View v = inflater.inflate(R.layout.fragment_consultant, container, false);

        settings = new LocalSettings(requireContext());
        aiEngine = new AiConsultantEngine();

        containerChat = v.findViewById(R.id.containerChat);
        scrollChat = v.findViewById(R.id.scrollChat);
        etMessage = v.findViewById(R.id.etMessage);
        tvQuota = v.findViewById(R.id.tvQuota);
        TextView btnOpenRouter = v.findViewById(R.id.btnGeminiKey);
        TextView btnClearChat = v.findViewById(R.id.btnClearChat);
        btnSend = v.findViewById(R.id.btnSend);

        chip1 = v.findViewById(R.id.chip1);
        chip2 = v.findViewById(R.id.chip2);
        chip3 = v.findViewById(R.id.chip3);

        applySectorChips();

        chip1.setOnClickListener(view -> askQuestion(chip1.getText().toString()));
        chip2.setOnClickListener(view -> askQuestion(chip2.getText().toString()));
        chip3.setOnClickListener(view -> askQuestion(chip3.getText().toString()));

        btnSend.setOnClickListener(view -> {
            String q = etMessage.getText().toString().trim();
            if (!q.isEmpty()) {
                etMessage.setText("");
                askQuestion(q);
            }
        });

        btnOpenRouter.setOnClickListener(view -> showOpenRouterDialog());
        btnClearChat.setOnClickListener(view -> confirmClearChat());

        loadInitialData();
        return v;
    }

    private void applySectorChips() {
        UserProfile p = UserRepository.get().cached();
        String type = p != null ? p.getEffectiveBusinessType() : UserProfile.TYPE_RETAIL;
        if (UserProfile.TYPE_FNB.equals(type)) {
            chip1.setText("Menu F&B mana paling laris & paling cuan?");
            chip2.setText("Apakah Food Cost usaha saya sudah sehat?");
            chip3.setText("Strategi paket bundling jam ramai vs sepi");
        } else if (UserProfile.TYPE_SERVICE.equals(type)) {
            chip1.setText("Layanan jasa mana penyumbang laba terbesar?");
            chip2.setText("Evaluasi efisiensi biaya tetap & komisi");
            chip3.setText("Strategi agar pelanggan rutin kembali");
        } else {
            chip1.setText("Barang apa yang paling laris & wajib direstok?");
            chip2.setText("Cek kebocoran HPP & barang margin tipis");
            chip3.setText("Cara menaikkan laba bersih bulan ini");
        }
    }

    private void confirmClearChat() {
        new AlertDialog.Builder(requireContext())
                .setTitle("Bersihkan Riwayat Chat AI")
                .setMessage("Hapus seluruh percakapan di layar ini dan mulai sesi konsultasi baru?")
                .setPositiveButton("Bersihkan", (d, w) ->
                        BusinessRepository.get().clearChats(new ResultCallback<Void>() {
                            @Override
                            public void onSuccess(Void result) {
                                messages.clear();
                                messages.add(new ChatMessage("AI",
                                        "Riwayat chat telah dibersihkan. Saya siap menganalisis data penjualan, stok produk POS, dan laporan keuangan usaha Anda!",
                                        "OpenRouter AI Consultant"));
                                renderMessages();
                            }

                            @Override
                            public void onError(String message) {
                                Toast.makeText(requireContext(), message, Toast.LENGTH_SHORT).show();
                            }
                        }))
                .setNegativeButton("Batal", null)
                .show();
    }

    private void loadInitialData() {
        updateQuotaLabel();
        BusinessRepository.get().loadRecords(new ResultCallback<List<BusinessRecord>>() {
            @Override
            public void onSuccess(List<BusinessRecord> result) {
                cachedRecords = result != null ? result : new ArrayList<>();
            }
            @Override public void onError(String message) {}
        });

        BusinessRepository.get().loadProducts(new ResultCallback<List<Product>>() {
            @Override
            public void onSuccess(List<Product> result) {
                cachedProducts = result != null ? result : new ArrayList<>();
            }
            @Override public void onError(String message) {}
        });

        BusinessRepository.get().loadRecentSales(120, new ResultCallback<List<PosSale>>() {
            @Override
            public void onSuccess(List<PosSale> result) {
                cachedSales = result != null ? result : new ArrayList<>();
            }
            @Override public void onError(String message) {}
        });

        BusinessRepository.get().loadChats(new ResultCallback<List<ChatMessage>>() {
            @Override
            public void onSuccess(List<ChatMessage> list) {
                if (!isAdded()) return;
                messages.clear();
                if (list == null || list.isEmpty()) {
                    messages.add(new ChatMessage("AI",
                            "Halo! Saya BizMind AI (terhubung OpenRouter Free AI + Data Produk POS). Tanyakan produk terlaris, stok menipis, atau strategi menaikkan laba bersih Anda!",
                            "OpenRouter AI Consultant"));
                } else {
                    messages.addAll(list);
                }
                renderMessages();
            }

            @Override
            public void onError(String message) {
            }
        });
    }

    private void updateQuotaLabel() {
        UserProfile p = UserRepository.get().cached();
        String uid = UserRepository.get().user().getUid();
        boolean customKey = !settings.getOpenRouterKey(uid).isEmpty();
        String keyBadge = customKey ? "Custom Key Aktif" : "OpenRouter Cloud Aktif";
        if ((p != null && p.isPaid()) || UserRepository.get().isDeveloper()) {
            String plan = p != null ? p.getEffectivePlan() : Plan.BUSINESS;
            tvQuota.setText("Paket " + plan + " • Tanpa Batas • " + keyBadge);
        } else {
            int used = settings.getAiUsedToday(uid);
            int left = Math.max(0, Plan.FREE_AI_DAILY_LIMIT - used);
            tvQuota.setText("FREE (" + left + "/" + Plan.FREE_AI_DAILY_LIMIT + " hari ini) • " + keyBadge);
        }
    }

    private void askQuestion(String question) {
        if (waitingReply) return;

        UserProfile p = UserRepository.get().cached();
        String uid = UserRepository.get().user().getUid();
        boolean paid = (p != null && p.isPaid()) || UserRepository.get().isDeveloper();
        String bizType = p != null ? p.getEffectiveBusinessType() : UserProfile.TYPE_RETAIL;

        if (!paid && settings.getAiUsedToday(uid) >= Plan.FREE_AI_DAILY_LIMIT) {
            new AlertDialog.Builder(requireContext())
                    .setTitle("Batas Konsultasi Harian Tercapai")
                    .setMessage("Paket FREE dibatasi " + Plan.FREE_AI_DAILY_LIMIT +
                            " pertanyaan per hari. Tingkatkan ke paket PRO untuk konsultasi AI tanpa batas.")
                    .setPositiveButton("Lihat Paket", (d, w) ->
                            startActivity(new Intent(requireContext(), SubscriptionActivity.class)))
                    .setNegativeButton("Tutup", null)
                    .show();
            return;
        }

        if (!paid) {
            settings.incrementAiUsedToday(uid);
            updateQuotaLabel();
        }

        ChatMessage userMsg = new ChatMessage("USER", question, "Pemilik Usaha");
        messages.add(userMsg);
        BusinessRepository.get().addChat(userMsg);

        waitingReply = true;
        btnSend.setEnabled(false);
        ChatMessage typingPlaceholder = new ChatMessage("AI",
                "Menganalisis laporan keuangan, produk terlaris & stok POS Anda...", "Memproses...");
        messages.add(typingPlaceholder);
        renderMessages();

        String posProductCtx = ProductInsights.buildAiContext(cachedProducts, cachedSales);

        aiEngine.askConsultant(
                question,
                cachedRecords,
                posProductCtx,
                bizType,
                settings.getEffectiveOpenRouterKey(uid),
                settings.getOpenRouterModel(uid),
                (answerText, badgeTag) -> {
                    waitingReply = false;
                    if (!isAdded()) return;
                    btnSend.setEnabled(true);
                    messages.remove(typingPlaceholder);
                    ChatMessage aiMsg = new ChatMessage("AI", answerText, badgeTag);
                    messages.add(aiMsg);
                    BusinessRepository.get().addChat(aiMsg);
                    renderMessages();
                }
        );
    }

    private void renderMessages() {
        containerChat.removeAllViews();
        int pad = (int) (14 * getResources().getDisplayMetrics().density);

        for (ChatMessage m : messages) {
            LinearLayout bubble = new LinearLayout(requireContext());
            bubble.setOrientation(LinearLayout.VERTICAL);
            bubble.setPadding(pad, pad, pad, pad);

            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
            );
            lp.bottomMargin = (int) (10 * getResources().getDisplayMetrics().density);

            if (m.fromUser()) {
                lp.leftMargin = (int) (48 * getResources().getDisplayMetrics().density);
                bubble.setBackgroundResource(R.drawable.bg_chat_user);
            } else {
                lp.rightMargin = (int) (32 * getResources().getDisplayMetrics().density);
                bubble.setBackgroundResource(R.drawable.bg_chat_ai);
            }
            bubble.setLayoutParams(lp);

            TextView tvBody = new TextView(requireContext());
            tvBody.setText(m.message);
            tvBody.setTextSize(13.5f);
            tvBody.setTextColor(m.fromUser() ? Color.WHITE : Color.parseColor("#0F172A"));

            TextView tvTag = new TextView(requireContext());
            tvTag.setText(m.tag != null ? m.tag : "");
            tvTag.setTextSize(10.5f);
            tvTag.setTypeface(null, Typeface.ITALIC);
            tvTag.setGravity(Gravity.END);
            tvTag.setPadding(0, 6, 0, 0);
            tvTag.setTextColor(m.fromUser() ? Color.parseColor("#C7D7FE") : Color.parseColor("#64748B"));

            bubble.addView(tvBody);
            bubble.addView(tvTag);
            containerChat.addView(bubble);
        }

        scrollChat.post(() -> scrollChat.fullScroll(View.FOCUS_DOWN));
    }

    private void showOpenRouterDialog() {
        String uid = UserRepository.get().user().getUid();
        LinearLayout layout = new LinearLayout(requireContext());
        layout.setOrientation(LinearLayout.VERTICAL);
        int pad = (int) (18 * getResources().getDisplayMetrics().density);
        layout.setPadding(pad, pad, pad, pad);

        EditText inputKey = new EditText(requireContext());
        inputKey.setHint("Opsional: Custom Key (Kosong = Pakai Cloud Bawaan)");
        inputKey.setText(settings.getOpenRouterKey(uid));
        layout.addView(inputKey);

        TextView tvModelLabel = new TextView(requireContext());
        tvModelLabel.setText("Pilih Model OpenRouter (FREE):");
        tvModelLabel.setPadding(0, pad / 2, 0, 6);
        layout.addView(tvModelLabel);

        Spinner spModel = new Spinner(requireContext());
        spModel.setAdapter(new ArrayAdapter<>(requireContext(),
                android.R.layout.simple_spinner_dropdown_item, AiConsultantEngine.FREE_MODELS));
        String currentModel = settings.getOpenRouterModel(uid);
        for (int i = 0; i < AiConsultantEngine.FREE_MODELS.length; i++) {
            if (AiConsultantEngine.FREE_MODELS[i].equals(currentModel)) {
                spModel.setSelection(i);
                break;
            }
        }
        layout.addView(spModel);

        new AlertDialog.Builder(requireContext())
                .setTitle("Konfigurasi OpenRouter AI (FREE)")
                .setMessage("Buat API Key gratis di openrouter.ai/keys. Kunci disimpan terenkripsi AES-256 di perangkat Anda.")
                .setView(layout)
                .setPositiveButton("Simpan", (d, w) -> {
                    settings.setOpenRouterKey(uid, inputKey.getText().toString());
                    String chosen = AiConsultantEngine.FREE_MODELS[spModel.getSelectedItemPosition()];
                    settings.setOpenRouterModel(uid, chosen);
                    updateQuotaLabel();
                    Toast.makeText(requireContext(), "Konfigurasi OpenRouter AI tersimpan!", Toast.LENGTH_SHORT).show();
                })
                .setNegativeButton("Batal", null)
                .show();
    }
}
