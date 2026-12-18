package com.yrandev.gtavbr;

import android.app.Activity;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.lang.reflect.Field;
import java.util.HashSet;

/**
 * Floating native Android quick-access icon ("★ PM") + full-name Police BR panel
 * attached directly into dev.muguet.GameActivity.overlay (the TYPE_APPLICATION_PANEL HUD window)
 * so touches are ALWAYS received above TouchControls!
 */
public class PoliceOverlay {

    private static final String TAG = "GTAVBR-PM";
    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    public static void attach(final Activity act) {
        if (act == null) return;
        try { GameTelemetry.start(act); } catch (Throwable ignored) {}
        MAIN.post(() -> {
            try {
                if (act.getWindow() != null) {
                    act.getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
                    View decor = act.getWindow().getDecorView();
                    if (decor != null) decor.setKeepScreenOn(true);
                }
            } catch (Throwable ignored) {}
            waitForHudOverlayAndInstall(act, 0);
        });
    }

    private static ViewGroup findHudOverlay(Activity act) {
        try {
            Field f = act.getClass().getDeclaredField("overlay");
            f.setAccessible(true);
            Object obj = f.get(act);
            if (obj instanceof ViewGroup) {
                return (ViewGroup) obj;
            }
        } catch (Throwable ignored) {}
        return null;
    }

    /**
     * GameActivity creates `this.overlay` inside onAttachedToWindow() -> attachHud()
     * in a TYPE_APPLICATION_PANEL window sitting ABOVE DecorView.
     * We MUST attach into `this.overlay` (not DecorView) so TouchControls never steals taps!
     */
    private static void waitForHudOverlayAndInstall(final Activity act, final int attempt) {
        if (act == null || act.isFinishing() || act.isDestroyed()) return;
        ViewGroup hudRoot = findHudOverlay(act);
        if (hudRoot != null) {
            installIntoContainer(act, hudRoot);
            return;
        }
        if (attempt < 60) { // retry up to 15s while attachHud initializes
            MAIN.postDelayed(() -> waitForHudOverlayAndInstall(act, attempt + 1), 250);
        } else {
            // Fallback only if overlay field was somehow absent
            try {
                ViewGroup decor = (ViewGroup) act.getWindow().getDecorView();
                if (decor != null) installIntoContainer(act, decor);
            } catch (Throwable ignored) {}
        }
    }

    private static int dp(Activity act, int v) {
        return Math.round(v * act.getResources().getDisplayMetrics().density);
    }

    private static GradientDrawable makeCircleBg(Activity act, int fill, int stroke) {
        GradientDrawable gd = new GradientDrawable();
        gd.setShape(GradientDrawable.OVAL);
        gd.setColor(fill);
        gd.setStroke(dp(act, 2), stroke);
        return gd;
    }

    private static GradientDrawable makeRoundBg(Activity act, int fill, int stroke, int radiusDp) {
        GradientDrawable gd = new GradientDrawable();
        gd.setColor(fill);
        gd.setCornerRadius(dp(act, radiusDp));
        if (stroke != 0) gd.setStroke(dp(act, 1), stroke);
        return gd;
    }

    @SuppressWarnings("unchecked")
    private static void sendGameKey(final Activity act, final String domCode, final String label) {
        try {
            Field f = act.getClass().getDeclaredField("keyboardKeys");
            f.setAccessible(true);
            final HashSet<String> keys = (HashSet<String>) f.get(act);
            if (keys != null) {
                keys.add(domCode);
                Log.i(TAG, "sendGameKey DOWN: " + domCode + " (" + label + ")");
                MAIN.postDelayed(() -> {
                    try {
                        keys.remove(domCode);
                        Log.i(TAG, "sendGameKey UP: " + domCode);
                    } catch (Throwable ignored) {}
                }, 220);
            } else {
                Log.w(TAG, "keyboardKeys was null!");
            }
        } catch (Throwable t) {
            Log.e(TAG, "sendGameKey error: " + t.getMessage());
        }
    }

    private static void installIntoContainer(final Activity act, final ViewGroup root) {
        if (root == null) return;

        // Prevent duplicate overlay if called twice
        View existing = root.findViewWithTag("gtavbr_pm_overlay");
        if (existing != null) {
            existing.bringToFront();
            return;
        }

        final FrameLayout overlay = new FrameLayout(act);
        overlay.setTag("gtavbr_pm_overlay");
        overlay.setKeepScreenOn(true);
        overlay.setClickable(false);
        overlay.setFocusable(false);
        if (Build.VERSION.SDK_INT >= 21) {
            overlay.setElevation(dp(act, 32));
            overlay.setTranslationZ(dp(act, 32));
        }

        // 1. Dedicated Police BR quick-access toggle button (right next to the top gear button)
        final Button pmToggle = new Button(act);
        pmToggle.setText("★ PM");
        pmToggle.setTextColor(Color.WHITE);
        pmToggle.setTextSize(11);
        pmToggle.setTypeface(null, Typeface.BOLD);
        pmToggle.setAllCaps(false);
        pmToggle.setPadding(0, 0, 0, 0);
        pmToggle.setMinWidth(0);
        pmToggle.setMinimumWidth(0);
        pmToggle.setMinHeight(0);
        pmToggle.setMinimumHeight(0);
        pmToggle.setFocusable(false);
        pmToggle.setBackground(makeCircleBg(act, Color.parseColor("#DD1D4ED8"), Color.parseColor("#EE93C5FD")));

        int btnSize = dp(act, 46);
        FrameLayout.LayoutParams toggleLp = new FrameLayout.LayoutParams(btnSize, btnSize);
        toggleLp.gravity = Gravity.TOP | Gravity.CENTER_HORIZONTAL;
        toggleLp.topMargin = dp(act, 10);
        pmToggle.setTranslationX(dp(act, 134));
        overlay.addView(pmToggle, toggleLp);

        // 2. Expandable Full-Name Police BR Panel (Abordagem & Apoio)
        final LinearLayout panel = new LinearLayout(act);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setBackground(makeRoundBg(act, Color.parseColor("#EB0B1220"), Color.parseColor("#CC3B82F6"), 12));
        panel.setPadding(dp(act, 12), dp(act, 10), dp(act, 12), dp(act, 12));
        panel.setVisibility(View.GONE);
        panel.setClickable(true);
        panel.setFocusable(false);

        // Header bar
        LinearLayout header = new LinearLayout(act);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(dp(act, 4), 0, dp(act, 2), dp(act, 8));

        TextView title = new TextView(act);
        title.setText("★ POLICIA BR — ABORDAGEM & APOIO");
        title.setTextColor(Color.parseColor("#93C5FD"));
        title.setTextSize(12);
        title.setTypeface(null, Typeface.BOLD);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        header.addView(title, tlp);

        TextView closeBtn = new TextView(act);
        closeBtn.setText("  ✕  ");
        closeBtn.setTextColor(Color.parseColor("#F87171"));
        closeBtn.setTextSize(15);
        closeBtn.setTypeface(null, Typeface.BOLD);
        closeBtn.setOnClickListener(v -> {
            panel.setVisibility(View.GONE);
            pmToggle.setBackground(makeCircleBg(act, Color.parseColor("#DD1D4ED8"), Color.parseColor("#EE93C5FD")));
        });
        header.addView(closeBtn);
        panel.addView(header);

        // 2-column grid of full-name action buttons
        final String[][] actions = {
            {"Nova Ocorrencia COPOM",    "PageDown", "#1E40AF"},
            {"Dar Voz de Prisao",        "KeyY",     "#0369A1"},
            {"Prender / Algemar",        "KeyU",     "#0F766E"},
            {"Reforco PM (Viatura)",     "KeyK",     "#1D4ED8"},
            {"Apoio Tatico (ROTA/BAEP)", "KeyN",     "#4338CA"},
            {"Apoio Aereo (Aguia)",      "Numpad9",  "#6D28D9"},
        };

        for (int i = 0; i < actions.length; i += 2) {
            LinearLayout row = new LinearLayout(act);
            row.setOrientation(LinearLayout.HORIZONTAL);
            LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            rlp.bottomMargin = (i + 2 < actions.length) ? dp(act, 6) : 0;

            for (int c = 0; c < 2 && (i + c) < actions.length; c++) {
                final String label = actions[i + c][0];
                final String keyCode = actions[i + c][1];
                final int bgCol = Color.parseColor(actions[i + c][2]);

                Button b = new Button(act);
                b.setText(label);
                b.setTextColor(Color.WHITE);
                b.setTextSize(11);
                b.setTypeface(null, Typeface.BOLD);
                b.setAllCaps(false);
                b.setFocusable(false);
                b.setBackground(makeRoundBg(act, bgCol, Color.parseColor("#88FFFFFF"), 8));
                b.setPadding(dp(act, 10), dp(act, 9), dp(act, 10), dp(act, 9));
                b.setMinHeight(0);
                b.setMinimumHeight(0);
                b.setOnClickListener(v -> {
                    sendGameKey(act, keyCode, label);
                    panel.setVisibility(View.GONE);
                    pmToggle.setBackground(makeCircleBg(act, Color.parseColor("#DD1D4ED8"), Color.parseColor("#EE93C5FD")));
                    try {
                        Toast.makeText(act, "★ PM: " + label, Toast.LENGTH_SHORT).show();
                    } catch (Throwable ignored) {}
                });

                LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(dp(act, 184), LinearLayout.LayoutParams.WRAP_CONTENT);
                if (c == 0) blp.rightMargin = dp(act, 8);
                row.addView(b, blp);
            }
            panel.addView(row, rlp);
        }

        FrameLayout.LayoutParams panelLp = new FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT);
        panelLp.gravity = Gravity.TOP | Gravity.CENTER_HORIZONTAL;
        panelLp.topMargin = dp(act, 64);
        overlay.addView(panel, panelLp);

        pmToggle.setOnClickListener(v -> {
            boolean open = (panel.getVisibility() != View.VISIBLE);
            panel.setVisibility(open ? View.VISIBLE : View.GONE);
            pmToggle.setBackground(makeCircleBg(
                act,
                Color.parseColor(open ? "#FF2563EB" : "#DD1D4ED8"),
                Color.parseColor(open ? "#FFFFFFFF" : "#EE93C5FD")
            ));
            overlay.bringToFront();
            Log.i(TAG, "PM toggle clicked -> panel " + (open ? "OPEN" : "CLOSED"));
        });

        root.addView(overlay, new FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        overlay.bringToFront();
        Log.i(TAG, "PoliceOverlay attached into " + root.getClass().getSimpleName() + " (children=" + root.getChildCount() + ")");

        // Ensure it stays on top of all HUD views
        MAIN.postDelayed(overlay::bringToFront, 1000);
        MAIN.postDelayed(overlay::bringToFront, 3000);
    }
}
