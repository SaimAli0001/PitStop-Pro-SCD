package com.example.pitstoppro.boundary.view;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.View;

import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;

import com.example.pitstoppro.R;
import com.example.pitstoppro.entity.MonthlySpendingPoint;
import com.example.pitstoppro.utils.PitStopLogger;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Dynamic monthly spending bar chart for Expenses &amp; Analytics backed by MonthlySpendingPoint domain data.
 */
public class MonthlySpendingChartView extends View {
    /** Immutable display model for a single bar in {@link MonthlySpendingChartView}. */
    public static final class BarDatum {
        public final String monthLabel;
        public final String valueLabel;
        public final float valueK;
        public final boolean isLatest;

        /**
         * Creates a bar datum representing one month's spending total.
         *
         * @param monthLabel short X-axis month label
         * @param valueLabel formatted label displayed above the bar
         * @param valueK     spending value scaled in thousands of PKR
         * @param isLatest   {@code true} to render this bar with the active highlight color
         */
        public BarDatum(String monthLabel, String valueLabel, float valueK, boolean isLatest) {
            this.monthLabel = monthLabel;
            this.valueLabel = valueLabel;
            this.valueK = valueK;
            this.isLatest = isLatest;
        }
    }

    private final Paint barInactivePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint barActivePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint topTextPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint topTextActivePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint bottomTextPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint bottomTextActivePaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    private final List<BarDatum> bars = new ArrayList<>();

    /**
     * Constructs a monthly spending chart view programmatically.
     *
     * @param context the hosting context
     */
    public MonthlySpendingChartView(Context context) {
        super(context);
        init(context);
    }

    /**
     * Constructs a monthly spending chart view from XML attributes.
     *
     * @param context the hosting context
     * @param attrs   attribute set from XML inflation
     */
    public MonthlySpendingChartView(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        init(context);
    }

    /**
     * Constructs a monthly spending chart view from XML attributes and a default style attribute.
     *
     * @param context      the hosting context
     * @param attrs        attribute set from XML inflation
     * @param defStyleAttr default style attribute in the current theme
     */
    public MonthlySpendingChartView(Context context, @Nullable AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        init(context);
    }

    private void init(Context context) {
        float sp = getResources().getDisplayMetrics().scaledDensity;
        barInactivePaint.setColor(ContextCompat.getColor(context, R.color.bar_inactive));
        barActivePaint.setColor(ContextCompat.getColor(context, R.color.accent_lime));

        topTextPaint.setColor(ContextCompat.getColor(context, R.color.text_secondary));
        topTextPaint.setTextSize(11f * sp);
        topTextPaint.setTextAlign(Paint.Align.CENTER);

        topTextActivePaint.setColor(ContextCompat.getColor(context, R.color.accent_lime));
        topTextActivePaint.setTextSize(11f * sp);
        topTextActivePaint.setFakeBoldText(true);
        topTextActivePaint.setTextAlign(Paint.Align.CENTER);

        bottomTextPaint.setColor(ContextCompat.getColor(context, R.color.text_secondary));
        bottomTextPaint.setTextSize(11.5f * sp);
        bottomTextPaint.setTextAlign(Paint.Align.CENTER);

        bottomTextActivePaint.setColor(ContextCompat.getColor(context, R.color.accent_lime));
        bottomTextActivePaint.setTextSize(11.5f * sp);
        bottomTextActivePaint.setFakeBoldText(true);
        bottomTextActivePaint.setTextAlign(Paint.Align.CENTER);
    }

    /**
     * Converts and sets the latest up to six positive monthly spending points, then redraws.
     *
     * @param rows monthly spending aggregates to plot (cleared when null or empty)
     */
    public void setMonthlyData(@Nullable List<MonthlySpendingPoint> rows) {
        bars.clear();
        bars.addAll(buildBarData(rows));
        invalidate();
    }

    /** Pure-Java helper converting MonthlySpendingPoint aggregates into sorted bar chart entries. */
    public static List<BarDatum> buildBarData(@Nullable List<MonthlySpendingPoint> rows) {
        List<BarDatum> out = new ArrayList<>();
        if (rows == null || rows.isEmpty()) return out;
        int start = Math.max(0, rows.size() - 6);
        int count = rows.size() - start;
        for (int i = start; i < rows.size(); i++) {
            MonthlySpendingPoint row = rows.get(i);
            if (row == null || row.totalAmount <= 0) continue;
            float k = (float) (row.totalAmount / 1000.0);
            String topLabel = row.totalAmount >= 1000.0
                    ? String.format(Locale.US, "%.1fk", k)
                    : String.format(Locale.US, "%.0f", row.totalAmount);
            boolean latest = (i == start + count - 1);
            out.add(new BarDatum(formatMonthKey(row.monthKey), topLabel, k, latest));
        }
        return out;
    }

    /**
     * Formats a {@code yyyy-MM} month key into a three-letter English month abbreviation, falling
     * back to the raw key if parsing fails or {@code "Month"} when blank.
     *
     * @param monthKey the month key string to format
     * @return a short month label for chart axis display
     */
    public static String formatMonthKey(@Nullable String monthKey) {
        if (monthKey == null || monthKey.trim().isEmpty()) return "Month";
        String[] parts = monthKey.trim().split("-");
        if (parts.length == 2) {
            String[] names = {"Jan", "Feb", "Mar", "Apr", "May", "Jun",
                    "Jul", "Aug", "Sep", "Oct", "Nov", "Dec"};
            try {
                int m = Integer.parseInt(parts[1]);
                if (m >= 1 && m <= 12) {
                    return names[m - 1];
                }
            } catch (NumberFormatException ex) {
                PitStopLogger.warn("PitStopChart", "Unable to parse month key '" + monthKey + "'; using raw label", ex);
            }
        }
        return monthKey;
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float w = getWidth();
        float h = getHeight();
        if (w <= 0 || h <= 0) return;

        if (bars.isEmpty()) {
            canvas.drawText("No expense data yet", w / 2f, h / 2f, bottomTextPaint);
            return;
        }

        float d = getResources().getDisplayMetrics().density;
        float topArea = 24f * d;
        float bottomArea = 26f * d;
        float maxBarH = h - topArea - bottomArea;

        float maxVal = 1f;
        for (BarDatum b : bars) {
            if (b.valueK > maxVal) maxVal = b.valueK * 1.12f;
        }

        float slotW = w / bars.size();
        float barW = Math.min(slotW * 0.65f, 56f * d);
        float radius = 8f * d;

        for (int i = 0; i < bars.size(); i++) {
            BarDatum b = bars.get(i);
            float cx = slotW * i + slotW / 2f;
            float ratio = Math.max(0.18f, b.valueK / maxVal);
            float barH = maxBarH * ratio;
            float left = cx - barW / 2f;
            float right = cx + barW / 2f;
            float bottom = h - bottomArea;
            float top = bottom - barH;

            Path barPath = new Path();
            float[] radii = {radius, radius, radius, radius, 2 * d, 2 * d, 2 * d, 2 * d};
            barPath.addRoundRect(new RectF(left, top, right, bottom), radii, Path.Direction.CW);
            canvas.drawPath(barPath, b.isLatest ? barActivePaint : barInactivePaint);

            canvas.drawText(b.valueLabel, cx, top - 7f * d, b.isLatest ? topTextActivePaint : topTextPaint);
            canvas.drawText(b.monthLabel, cx, h - 6f * d, b.isLatest ? bottomTextActivePaint : bottomTextPaint);
        }
    }
}
