package com.example.pitstoppro.boundary;

import android.app.Activity;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.view.View;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.core.content.ContextCompat;
import androidx.core.widget.ImageViewCompat;

import com.example.pitstoppro.MainActivity;
import com.example.pitstoppro.R;
import com.example.pitstoppro.utils.Constants;

/**
 * Shared 5-item bottom navigation binder used by MainActivity and detail screens
 * so active states and navigation remain uniform without duplicating Activities.
 */
public final class BottomNavHelper {
    /** Listener invoked when one of the five bottom navigation tabs is tapped. */
    public interface OnTabSelectedListener {
        /**
         * Called when the user selects a bottom navigation tab.
         *
         * @param tabIndex zero-based index of the selected tab (Home through AI)
         */
        void onTabSelected(int tabIndex);
    }

    private BottomNavHelper() {}

    /**
     * Applies active/inactive icon tints, text colors, typeface weights, and click listeners to
     * the five bottom navigation tabs inside {@code root}.
     *
     * @param root      the view hierarchy containing the bottom navigation views (no-op if {@code null})
     * @param activeTab index of the tab to highlight as active
     * @param listener  optional listener notified when a tab is tapped
     */
    public static void setup(View root, int activeTab, OnTabSelectedListener listener) {
        if (root == null) return;
        int activeColor = ContextCompat.getColor(root.getContext(), R.color.accent_lime);
        int inactiveColor = ContextCompat.getColor(root.getContext(), R.color.text_secondary);

        int[] containerIds = {R.id.navHome, R.id.navGarage, R.id.navTrips, R.id.navRecords, R.id.navAi};
        int[] iconIds = {R.id.ivNavHome, R.id.ivNavGarage, R.id.ivNavTrips, R.id.ivNavRecords, R.id.ivNavAi};
        int[] textIds = {R.id.tvNavHome, R.id.tvNavGarage, R.id.tvNavTrips, R.id.tvNavRecords, R.id.tvNavAi};

        for (int i = 0; i < containerIds.length; i++) {
            final int index = i;
            View tab = root.findViewById(containerIds[i]);
            ImageView iv = root.findViewById(iconIds[i]);
            TextView tv = root.findViewById(textIds[i]);
            boolean selected = (i == activeTab);
            int color = selected ? activeColor : inactiveColor;
            if (iv != null) {
                ImageViewCompat.setImageTintList(iv, ColorStateList.valueOf(color));
            }
            if (tv != null) {
                tv.setTextColor(color);
                tv.setTypeface(null, selected ? Typeface.BOLD : Typeface.NORMAL);
            }
            if (tab != null) {
                tab.setOnClickListener(v -> {
                    if (listener != null) {
                        listener.onTabSelected(index);
                    }
                });
            }
        }
    }

    /**
     * Configures bottom navigation for a detail activity so tapping any tab routes back to
     * {@link MainActivity} on that tab and finishes the current activity.
     *
     * @param activity  the hosting detail activity
     * @param root      the view hierarchy containing the bottom navigation views
     * @param activeTab index of the tab to highlight as active
     */
    public static void setupForDetailActivity(Activity activity, View root, int activeTab) {
        setup(root, activeTab, tabIndex -> {
            Intent intent = new Intent(activity, MainActivity.class);
            intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
            intent.putExtra(Constants.EXTRA_TARGET_TAB, tabIndex);
            activity.startActivity(intent);
            activity.finish();
        });
    }
}
