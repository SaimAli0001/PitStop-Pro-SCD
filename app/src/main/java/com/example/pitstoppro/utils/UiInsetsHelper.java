package com.example.pitstoppro.utils;

import android.app.Activity;
import android.view.View;
import android.view.Window;

import androidx.core.content.ContextCompat;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowInsetsControllerCompat;

import com.example.pitstoppro.R;

/**
 * Shared helper to apply dark status/navigation bar appearance, safe system-bar padding,
 * and IME keyboard inset resizing so forms never clip behind the soft keyboard in edge-to-edge mode.
 */
public final class UiInsetsHelper {
    private UiInsetsHelper() {}

    /**
     * Configures edge-to-edge dark system bars and applies system-bar and IME bottom padding to
     * {@code rootView}.
     *
     * @param activity host activity whose window is configured
     * @param rootView optional root view receiving inset padding
     */
    public static void setupEdgeToEdge(Activity activity, View rootView) {
        setupEdgeToEdge(activity, rootView, null);
    }

    /**
     * Configures edge-to-edge dark system bars, applies system-bar and IME bottom padding to
     * {@code rootView}, and optionally hides {@code hideWhenKeyboardOpen} while the soft keyboard
     * is visible.
     *
     * @param activity host activity whose window is configured
     * @param rootView optional root view receiving inset padding
     * @param hideWhenKeyboardOpen optional view toggled between {@link View#GONE} and {@link View#VISIBLE} with IME visibility
     */
    public static void setupEdgeToEdge(Activity activity, View rootView, View hideWhenKeyboardOpen) {
        Window window = activity.getWindow();
        WindowCompat.enableEdgeToEdge(window);
        window.setStatusBarColor(ContextCompat.getColor(activity, R.color.bg_header));
        window.setNavigationBarColor(ContextCompat.getColor(activity, R.color.bg_bottom_nav));
        WindowInsetsControllerCompat controller =
                WindowCompat.getInsetsController(window, window.getDecorView());
        if (controller != null) {
            controller.setAppearanceLightStatusBars(false);
            controller.setAppearanceLightNavigationBars(false);
        }
        if (rootView != null) {
            ViewCompat.setOnApplyWindowInsetsListener(rootView, (v, insets) -> {
                Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
                Insets ime = insets.getInsets(WindowInsetsCompat.Type.ime());
                boolean imeVisible = insets.isVisible(WindowInsetsCompat.Type.ime()) || ime.bottom > bars.bottom;
                int bottomPadding = Math.max(bars.bottom, ime.bottom);
                v.setPadding(bars.left, bars.top, bars.right, bottomPadding);
                if (hideWhenKeyboardOpen != null) {
                    hideWhenKeyboardOpen.setVisibility(imeVisible ? View.GONE : View.VISIBLE);
                }
                return insets;
            });
            ViewCompat.requestApplyInsets(rootView);
        }
    }
}
