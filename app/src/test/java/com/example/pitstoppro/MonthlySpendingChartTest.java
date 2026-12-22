package com.example.pitstoppro;

import com.example.pitstoppro.boundary.view.MonthlySpendingChartView;
import com.example.pitstoppro.entity.MonthlySpendingPoint;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/** Unit test for monthly expense bar chart aggregation and formatting. */
public class MonthlySpendingChartTest {

    @Test
    public void monthlyChartBuilder_formatsDynamicRowsAndSkipsEmpty() {
        assertTrue(MonthlySpendingChartView.buildBarData(Collections.emptyList()).isEmpty());

        MonthlySpendingPoint r1 = new MonthlySpendingPoint("2026-09", 850.0);
        MonthlySpendingPoint r2 = new MonthlySpendingPoint("2026-10", 12500.0);

        List<MonthlySpendingChartView.BarDatum> bars = MonthlySpendingChartView.buildBarData(Arrays.asList(r1, r2));
        assertEquals(2, bars.size());
        assertEquals("Sep", bars.get(0).monthLabel);
        assertEquals("850", bars.get(0).valueLabel);
        assertFalse(bars.get(0).isLatest);
        assertEquals("Oct", bars.get(1).monthLabel);
        assertEquals("12.5k", bars.get(1).valueLabel);
        assertTrue(bars.get(1).isLatest);
    }
}