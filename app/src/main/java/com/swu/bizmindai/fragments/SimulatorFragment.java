package com.swu.bizmindai.fragments;

import android.content.Intent;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

import com.google.android.material.button.MaterialButton;
import com.swu.bizmindai.MainActivity;
import com.swu.bizmindai.R;
import com.swu.bizmindai.SubscriptionActivity;
import com.swu.bizmindai.data.BizUtils;
import com.swu.bizmindai.data.BusinessRepository;
import com.swu.bizmindai.data.ResultCallback;
import com.swu.bizmindai.data.UserRepository;
import com.swu.bizmindai.models.BusinessRecord;
import com.swu.bizmindai.models.UserProfile;

import java.util.List;
import java.util.Locale;

public class SimulatorFragment extends Fragment {

    private ScrollView scrollContent;
    private LinearLayout layoutLocked;
    private TextView tvLockedTitle;
    private TextView tvLockedDesc;
    private MaterialButton btnLockedAction;

    private TextView tvBaseInfo;
    private TextView tvLabelPrice;
    private TextView tvLabelPromo;
    private TextView tvLabelEfficiency;
    private TextView tvSimRevenue;
    private TextView tvSimExpenses;
    private TextView tvSimProfit;
    private TextView tvSimAdvice;
    private SeekBar seekPrice;
    private SeekBar seekPromo;
    private SeekBar seekEfficiency;

    private long baseRevenue = 0;
    private long baseVarCost = 0;
    private long baseFixCost = 0;
    private long baseDiscount = 0;
    private String latestSummary = "";

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        View v = inflater.inflate(R.layout.fragment_simulator, container, false);

        scrollContent = v.findViewById(R.id.scrollContent);
        layoutLocked = v.findViewById(R.id.layoutLocked);
        tvLockedTitle = v.findViewById(R.id.tvLockedTitle);
        tvLockedDesc = v.findViewById(R.id.tvLockedDesc);
        btnLockedAction = v.findViewById(R.id.btnLockedAction);

        tvBaseInfo = v.findViewById(R.id.tvBaseInfo);
        tvLabelPrice = v.findViewById(R.id.tvLabelPrice);
        tvLabelPromo = v.findViewById(R.id.tvLabelPromo);
        tvLabelEfficiency = v.findViewById(R.id.tvLabelEfficiency);
        tvSimRevenue = v.findViewById(R.id.tvSimRevenue);
        tvSimExpenses = v.findViewById(R.id.tvSimExpenses);
        tvSimProfit = v.findViewById(R.id.tvSimProfit);
        tvSimAdvice = v.findViewById(R.id.tvSimAdvice);

        seekPrice = v.findViewById(R.id.seekPrice);
        seekPromo = v.findViewById(R.id.seekPromo);
        seekEfficiency = v.findViewById(R.id.seekEfficiency);
        TextView btnReset = v.findViewById(R.id.btnReset);
        MaterialButton btnSaveDecision = v.findViewById(R.id.btnSaveDecision);

        SeekBar.OnSeekBarChangeListener listener = new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                recalculate();
            }

            @Override
            public void onStartTrackingTouch(SeekBar seekBar) {
            }

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {
            }
        };

        seekPrice.setOnSeekBarChangeListener(listener);
        seekPromo.setOnSeekBarChangeListener(listener);
        seekEfficiency.setOnSeekBarChangeListener(listener);

        btnReset.setOnClickListener(view -> {
            seekPrice.setProgress(30);
            seekPromo.setProgress(20);
            seekEfficiency.setProgress(0);
            recalculate();
        });

        btnSaveDecision.setOnClickListener(view -> {
            if (latestSummary.isEmpty()) return;
            BusinessRepository.get().saveDecision(latestSummary, new ResultCallback<Void>() {
                @Override
                public void onSuccess(Void result) {
                    Toast.makeText(requireContext(), "Skenario disimpan ke riwayat keputusan!", Toast.LENGTH_SHORT).show();
                }

                @Override
                public void onError(String message) {
                    Toast.makeText(requireContext(), message, Toast.LENGTH_SHORT).show();
                }
            });
        });

        return v;
    }

    @Override
    public void onResume() {
        super.onResume();
        checkAccessAndLoad();
    }

    private void checkAccessAndLoad() {
        UserProfile p = UserRepository.get().cached();
        if ((p == null || !p.isPaid()) && !UserRepository.get().isDeveloper()) {
            scrollContent.setVisibility(View.GONE);
            layoutLocked.setVisibility(View.VISIBLE);
            tvLockedTitle.setText("Fitur Paket PRO & BUSINESS");
            tvLockedDesc.setText("Simulator Pengambilan Keputusan memerlukan langganan paket PRO atau BUSINESS yang disetujui developer.");
            btnLockedAction.setText("Ajukan Langganan");
            btnLockedAction.setOnClickListener(v ->
                    startActivity(new Intent(requireContext(), SubscriptionActivity.class)));
            return;
        }

        BusinessRepository.get().loadRecords(new ResultCallback<List<BusinessRecord>>() {
            @Override
            public void onSuccess(List<BusinessRecord> list) {
                if (!isAdded()) return;
                if (list == null || list.isEmpty()) {
                    scrollContent.setVisibility(View.GONE);
                    layoutLocked.setVisibility(View.VISIBLE);
                    tvLockedTitle.setText("Belum Ada Data Dasar");
                    tvLockedDesc.setText("Masukkan minimal 1 periode data keuangan di Beranda untuk menjalankan simulasi.");
                    btnLockedAction.setText("Ke Beranda");
                    btnLockedAction.setOnClickListener(v -> {
                        if (getActivity() instanceof MainActivity) {
                            ((MainActivity) getActivity()).selectTab(R.id.nav_home);
                        }
                    });
                    return;
                }

                scrollContent.setVisibility(View.VISIBLE);
                layoutLocked.setVisibility(View.GONE);

                BusinessRecord latest = list.get(list.size() - 1);
                baseRevenue = latest.revenue;
                baseVarCost = latest.variableCost;
                baseFixCost = latest.fixedCost;
                baseDiscount = latest.discountAmount;
                tvBaseInfo.setText("Basis simulasi: " + latest.periodLabel +
                        " • Pendapatan " + BizUtils.rupiah(baseRevenue) +
                        " • Laba " + BizUtils.rupiah(latest.getProfit()));
                recalculate();
            }

            @Override
            public void onError(String message) {
            }
        });
    }

    private void recalculate() {
        if (baseRevenue <= 0) return;

        int pricePct = seekPrice.getProgress() - 30;
        int promoPct = seekPromo.getProgress() - 20;
        int effPct = seekEfficiency.getProgress();

        tvLabelPrice.setText(String.format(Locale.US, "Perubahan Harga Jual: %+d%%", pricePct));
        tvLabelPromo.setText(String.format(Locale.US, "Perubahan Anggaran Promosi: %+d%%", promoPct));
        tvLabelEfficiency.setText(String.format(Locale.US, "Efisiensi Biaya Variabel: -%d%%", effPct));

        double volumeFactor = 1.0 - (pricePct * 0.004) + (promoPct * 0.007);
        double priceFactor = 1.0 + (pricePct / 100.0);

        long projRev = Math.round(baseRevenue * priceFactor * volumeFactor);
        long projVar = Math.round(baseVarCost * volumeFactor * (1.0 - (effPct / 100.0)));
        long projPromo = Math.round(baseDiscount * (1.0 + (promoPct / 100.0)));
        long projExp = projVar + baseFixCost + projPromo;
        long projProfit = projRev - projExp;

        long baseProfit = baseRevenue - (baseVarCost + baseFixCost + baseDiscount);
        long diff = projProfit - baseProfit;

        tvSimRevenue.setText(BizUtils.rupiahShort(projRev));
        tvSimExpenses.setText(BizUtils.rupiahShort(projExp));
        tvSimProfit.setText(BizUtils.rupiahShort(projProfit));

        if (diff > 0) {
            tvSimAdvice.setText("Proyeksi positif: Laba bersih meningkat sebesar " +
                    BizUtils.rupiah(diff) + " dibanding periode terakhir. Pastikan kualitas produk terjaga saat melakukan efisiensi.");
        } else if (diff == 0) {
            tvSimAdvice.setText("Laba bersih proyeksi setara dengan kondisi saat ini (" +
                    BizUtils.rupiah(projProfit) + ").");
        } else {
            tvSimAdvice.setText("Perhatian: Skenario ini berpotensi menurunkan laba sebesar " +
                    BizUtils.rupiah(Math.abs(diff)) + ". Pertimbangkan efisiensi biaya variabel sebelum menurunkan harga.");
        }

        latestSummary = String.format(Locale.US,
                "Harga %+d%%, Promo %+d%%, Efisiensi -%d%% → Proyeksi Laba %s (%s%s)",
                pricePct, promoPct, effPct,
                BizUtils.rupiah(projProfit),
                diff >= 0 ? "+" : "",
                BizUtils.rupiah(diff));
    }
}
