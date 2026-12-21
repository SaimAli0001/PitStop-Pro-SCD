package com.example.pitstoppro.boundary.view;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.DashPathEffect;
import android.graphics.Paint;
import android.graphics.Path;
import android.util.AttributeSet;
import android.view.View;

import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;

import com.example.pitstoppro.R;

/**
 * Lime-accented fuel economy line trend chart for Screen 08 (Fuel Overview).
 */
public class FuelEconomyChartView extends View {
    private final Paint gridPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint linePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint dotPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint dotInnerPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint labelPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint labelActivePaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    private float[] values = new float[0];
    private String[] labels = new String[0];

    /**
     * Constructs a fuel economy chart view programmatically.
     *
     * @param context the hosting context
     */
    public FuelEconomyChartView(Context context) {
        super(context);
        init(context);
    }

    /**
     * Constructs a fuel economy chart view from XML attributes.
     *
     * @param context the hosting context
     * @param attrs   attribute set from XML inflation
     */
    public FuelEconomyChartView(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        init(context);
    }

    /**
     * Constructs a fuel economy chart view from XML attributes and a default style attribute.
     *
     * @param context      the hosting context
     * @param attrs        attribute set from XML inflation
     * @param defStyleAttr default style attribute in the current theme
     */
    public FuelEconomyChartView(Context context, @Nullable AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        init(context);
    }

    /**
     * Replaces the plotted fuel-cycle economy values and X-axis labels, then requests a redraw.
     *
     * @param cycleValues economy values in km/L ordered oldest to newest (cleared if null or empty)
     * @param cycleLabels corresponding X-axis labels for each plotted cycle
     */
    public void setCycleData(java.util.List<Float> cycleValues, java.util.List<String> cycleLabels) {
        if (cycleValues == null || cycleValues.isEmpty()) {
            this.values = new float[0];
            this.labels = new String[0];
        } else {
            this.values = new float[cycleValues.size()];
            this.labels = new String[cycleValues.size()];
            for (int i = 0; i < cycleValues.size(); i++) {
                this.values[i] = cycleValues.get(i);
                this.labels[i] = (cycleLabels != null && i < cycleLabels.size()) ? cycleLabels.get(i) : "";
            }
        }
        invalidate();
    }

    private void init(Context context) {
        float d = getResources().getDisplayMetrics().density;
        float sp = getResources().getDisplayMetrics().scaledDensity;

        gridPaint.setColor(0xFF283442);
        gridPaint.setStyle(Paint.Style.STROKE);
        gridPaint.setStrokeWidth(1f * d);
        gridPaint.setPathEffect(new DashPathEffect(new float[]{4 * d, 4 * d}, 0));

        linePaint.setColor(ContextCompat.getColor(context, R.color.accent_lime));
        linePaint.setStyle(Paint.Style.STROKE);
        linePaint.setStrokeWidth(3f * d);
        linePaint.setStrokeCap(Paint.Cap.ROUND);
        linePaint.setStrokeJoin(Paint.Join.ROUND);

        dotPaint.setColor(ContextCompat.getColor(context, R.color.accent_lime));
        dotPaint.setStyle(Paint.Style.FILL);

        dotInnerPaint.setColor(ContextCompat.getColor(context, R.color.bg_card));
        dotInnerPaint.setStyle(Paint.Style.STROKE);
        dotInnerPaint.setStrokeWidth(1.8f * d);

        labelPaint.setColor(ContextCompat.getColor(context, R.color.text_secondary));
        labelPaint.setTextSize(10.5f * sp);
        labelPaint.setTextAlign(Paint.Align.CENTER);

        labelActivePaint.setColor(ContextCompat.getColor(context, R.color.accent_lime));
        labelActivePaint.setTextSize(10.5f * sp);
        labelActivePaint.setFakeBoldText(true);
        labelActivePaint.setTextAlign(Paint.Align.CENTER);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float w = getWidth();
        float h = getHeight();
        if (w <= 0 || h <= 0) return;

        float d = getResources().getDisplayMetrics().density;
        float leftPad = 36f * d;
        float rightPad = 36f * d;
        float topPad = 14f * d;
        float bottomPad = 28f * d;
        float chartH = h - topPad - bottomPad;
        float chartW = w - leftPad - rightPad;

        for (int i = 0; i < 4; i++) {
            float y = topPad + (chartH * i / 3f);
            canvas.drawLine(8 * d, y, w - 8 * d, y, gridPaint);
        }
        if (values.length == 0) return;

        float minVal = values[0];
        float maxVal = values[0];
        for (float v : values) {
            if (v < minVal) minVal = v;
            if (v > maxVal) maxVal = v;
        }
        if (Math.abs(maxVal - minVal) < 0.5f) {
            minVal -= 1.0f;
            maxVal += 1.0f;
        } else {
            float pad = (maxVal - minVal) * 0.2f;
            minVal -= pad;
            maxVal += pad;
        }

        float[] xs = new float[values.length];
        float[] ys = new float[values.length];
        for (int i = 0; i < values.length; i++) {
            xs[i] = values.length == 1
                    ? (leftPad + rightPad + chartW) / 2f
                    : leftPad + (chartW * i / (values.length - 1f));
            float norm = (values[i] - minVal) / (maxVal - minVal);
            ys[i] = topPad + chartH * (1f - norm);
        }

        if (values.length > 1) {
            Path path = new Path();
            path.moveTo(xs[0], ys[0]);
            for (int i = 1; i < values.length; i++) {
                path.lineTo(xs[i], ys[i]);
            }
            canvas.drawPath(path, linePaint);
        }

        for (int i = 0; i < values.length; i++) {
            float radius = (i == values.length - 1) ? 5f * d : 4.2f * d;
            canvas.drawCircle(xs[i], ys[i], radius, dotPaint);
            if (i == values.length - 1) {
                canvas.drawCircle(xs[i], ys[i], radius + 1.5f * d, dotInnerPaint);
            }
            Paint tp = (i == values.length - 1) ? labelActivePaint : labelPaint;
            canvas.drawText(labels[i], xs[i], h - 6f * d, tp);
        }
    }
}
