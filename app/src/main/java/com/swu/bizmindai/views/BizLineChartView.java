package com.swu.bizmindai.views;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.util.AttributeSet;
import android.view.View;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Grafik Garis Ganda Adaptif (Revenue Biru & Profit Hijau/Merah):
 * Menyesuaikan skala otomatis dari UMKM mikro (ratusan ribu) hingga ratusan juta.
 */
public class BizLineChartView extends View {

    private final Paint gridPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint labelPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint revenueLinePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint profitLinePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint dotPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    private List<Float> revenueSeries = new ArrayList<>();
    private List<Float> profitSeries = new ArrayList<>();
    private List<String> xLabels = new ArrayList<>();

    public BizLineChartView(Context context) {
        super(context);
        init();
    }

    public BizLineChartView(Context context, AttributeSet attrs) {
        super(context, attrs);
        init();
    }

    private void init() {
        gridPaint.setColor(Color.parseColor("#E2E8F0"));
        gridPaint.setStrokeWidth(2f);

        labelPaint.setColor(Color.parseColor("#64748B"));
        labelPaint.setTextSize(26f);

        revenueLinePaint.setColor(Color.parseColor("#2563EB"));
        revenueLinePaint.setStrokeWidth(7f);
        revenueLinePaint.setStyle(Paint.Style.STROKE);
        revenueLinePaint.setStrokeCap(Paint.Cap.ROUND);
        revenueLinePaint.setStrokeJoin(Paint.Join.ROUND);

        profitLinePaint.setColor(Color.parseColor("#10B981"));
        profitLinePaint.setStrokeWidth(7f);
        profitLinePaint.setStyle(Paint.Style.STROKE);
        profitLinePaint.setStrokeCap(Paint.Cap.ROUND);
        profitLinePaint.setStrokeJoin(Paint.Join.ROUND);

        dotPaint.setStyle(Paint.Style.FILL);
    }

    public void setChartData(List<Float> revenuesInMillions, List<Float> profitsInMillions, List<String> labels) {
        this.revenueSeries = new ArrayList<>(revenuesInMillions);
        this.profitSeries = new ArrayList<>(profitsInMillions);
        this.xLabels = new ArrayList<>(labels);
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);

        int width = getWidth();
        int height = getHeight();
        if (width <= 0 || height <= 0 || revenueSeries.isEmpty()) return;

        float leftPad = 86f;
        float rightPad = 36f;
        float topPad = 42f;
        float bottomPad = 54f;

        float chartW = width - leftPad - rightPad;
        float chartH = height - topPad - bottomPad;

        // Skala maksimum & minimum adaptif (mendukung mikro < 1 juta maupun rugi negatif)
        float maxVal = 0.5f;
        float minVal = 0f;
        for (float v : revenueSeries) {
            if (v > maxVal) maxVal = v;
            if (v < minVal) minVal = v;
        }
        for (float v : profitSeries) {
            if (v > maxVal) maxVal = v;
            if (v < minVal) minVal = v;
        }
        maxVal = maxVal * 1.15f;
        if (minVal < 0f) minVal = minVal * 1.15f;
        float range = Math.max(0.1f, maxVal - minVal);

        int steps = 4;
        for (int i = 0; i <= steps; i++) {
            float fraction = i / (float) steps;
            float y = topPad + chartH - (fraction * chartH);
            float labelValue = minVal + fraction * range;

            canvas.drawLine(leftPad, y, width - rightPad, y, gridPaint);
            String fmt = maxVal < 2.0f ? "%.2f" : (maxVal < 10.0f ? "%.1f" : "%.0f");
            String yText = String.format(Locale.US, fmt, labelValue);
            canvas.drawText(yText, 12f, y + 8f, labelPaint);
        }

        int count = revenueSeries.size();
        Path revPath = new Path();
        Path profPath = new Path();

        for (int i = 0; i < count; i++) {
            float x = count == 1 ? leftPad + chartW / 2f : leftPad + (i * chartW / (count - 1));
            float revVal = revenueSeries.get(i);
            float profVal = profitSeries.get(i);

            float yRev = topPad + chartH - (((revVal - minVal) / range) * chartH);
            float yProf = topPad + chartH - (((profVal - minVal) / range) * chartH);

            if (i == 0) {
                revPath.moveTo(x, yRev);
                profPath.moveTo(x, yProf);
            } else {
                revPath.lineTo(x, yRev);
                profPath.lineTo(x, yProf);
            }

            String xLabel = i < xLabels.size() ? xLabels.get(i) : String.valueOf(i + 1);
            float textWidth = labelPaint.measureText(xLabel);
            canvas.drawText(xLabel, x - textWidth / 2f, height - 14f, labelPaint);
        }

        canvas.drawPath(revPath, revenueLinePaint);
        canvas.drawPath(profPath, profitLinePaint);

        for (int i = 0; i < count; i++) {
            float x = count == 1 ? leftPad + chartW / 2f : leftPad + (i * chartW / (count - 1));
            float revVal = revenueSeries.get(i);
            float profVal = profitSeries.get(i);

            float yRev = topPad + chartH - (((revVal - minVal) / range) * chartH);
            float yProf = topPad + chartH - (((profVal - minVal) / range) * chartH);

            dotPaint.setColor(Color.parseColor("#2563EB"));
            canvas.drawCircle(x, yRev, 10f, dotPaint);

            dotPaint.setColor(profVal >= 0 ? Color.parseColor("#10B981") : Color.parseColor("#DC2626"));
            canvas.drawCircle(x, yProf, 10f, dotPaint);
        }

        dotPaint.setColor(Color.parseColor("#2563EB"));
        canvas.drawCircle(leftPad + 10f, 18f, 8f, dotPaint);
        canvas.drawText("Revenue", leftPad + 26f, 26f, labelPaint);

        dotPaint.setColor(Color.parseColor("#10B981"));
        canvas.drawCircle(leftPad + 175f, 18f, 8f, dotPaint);
        canvas.drawText("Profit", leftPad + 191f, 26f, labelPaint);
    }
}
