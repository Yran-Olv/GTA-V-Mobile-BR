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
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.lang.reflect.Field;
import java.util.HashSet;

/**
 * Floating native Android quick-access Police BR button (vector shield + PM) + 10-action panel
 * attached directly into dev.muguet.GameActivity.overlay (TYPE_APPLICATION_PANEL HUD window).
 * Communicates with policia_br.ysc via 100%-reliable timed pulses on "PageDown" (control 207).
 */
public class PoliceOverlay {

    private static final String TAG = "GTAVBR-PM";
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static volatile boolean sendingPulse = false;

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

    private static void waitForHudOverlayAndInstall(final Activity act, final int attempt) {
        if (act == null || act.isFinishing() || act.isDestroyed()) return;
        ViewGroup hudRoot = findHudOverlay(act);
        if (hudRoot != null) {
            installIntoContainer(act, hudRoot);
            return;
        }
        if (attempt < 60) {
            MAIN.postDelayed(() -> waitForHudOverlayAndInstall(act, attempt + 1), 250);
        } else {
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

    /**
     * Sends a timed hold pulse on "PageDown" (control 207 = INPUT_FRONTEND_LT),
     * decoded by __TICK_PM_PULSE() in policia_br.ysc with 100% reliability in Story Mode.
     */
    @SuppressWarnings("unchecked")
    private static void sendTimedPmPulse(final Activity act, final int holdMs, final String label) {
        if (sendingPulse) {
            try { Toast.makeText(act, "Aguarde o comando anterior...", Toast.LENGTH_SHORT).show(); } catch (Throwable ignored) {}
            return;
        }
        try {
            Field f = act.getClass().getDeclaredField("keyboardKeys");
            f.setAccessible(true);
            final HashSet<String> keys = (HashSet<String>) f.get(act);
            if (keys != null) {
                sendingPulse = true;
                keys.add("PageDown");
                Log.i(TAG, "sendTimedPmPulse START: PageDown " + holdMs + "ms (" + label + ")");
                MAIN.postDelayed(() -> {
                    try {
                        keys.remove("PageDown");
                        Log.i(TAG, "sendTimedPmPulse END: PageDown " + holdMs + "ms (" + label + ")");
                    } catch (Throwable ignored) {}
                    MAIN.postDelayed(() -> sendingPulse = false, 80);
                }, holdMs);
            }
        } catch (Throwable t) {
            sendingPulse = false;
            Log.e(TAG, "sendTimedPmPulse error: " + t.getMessage());
        }
    }

    private static void installIntoContainer(final Activity act, final ViewGroup root) {
        if (root == null) return;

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

        // 1. Dedicated Police BR circular button (positioned clear of car Headlights & Radio icons!)
        final LinearLayout pmToggle = new LinearLayout(act);
        pmToggle.setOrientation(LinearLayout.VERTICAL);
        pmToggle.setGravity(Gravity.CENTER);
        pmToggle.setClickable(true);
        pmToggle.setFocusable(false);
        pmToggle.setBackground(makeCircleBg(act, Color.parseColor("#DD1D4ED8"), Color.parseColor("#EE93C5FD")));

        ImageView shieldIcon = new ImageView(act);
        shieldIcon.setImageDrawable(UiIcons.make(act, UiIcons.SHIELD, 18, Color.WHITE));
        pmToggle.addView(shieldIcon, new LinearLayout.LayoutParams(dp(act, 18), dp(act, 18)));

        TextView pmLabel = new TextView(act);
        pmLabel.setText("PM");
        pmLabel.setTextColor(Color.WHITE);
        pmLabel.setTextSize(9);
        pmLabel.setTypeface(null, Typeface.BOLD);
        pmLabel.setIncludeFontPadding(false);
        pmToggle.addView(pmLabel);

        int btnSize = dp(act, 46);
        FrameLayout.LayoutParams toggleLp = new FrameLayout.LayoutParams(btnSize, btnSize);
        toggleLp.gravity = Gravity.TOP | Gravity.CENTER_HORIZONTAL;
        toggleLp.topMargin = dp(act, 10);
        // Shifted right of Headlights & Radio icons in vehicles (+198dp from center)
        pmToggle.setTranslationX(dp(act, 198));
        overlay.addView(pmToggle, toggleLp);

        // 2. Expandable Full-Name Police BR Panel (10 actions over reliable PageDown pulse protocol)
        final LinearLayout panel = new LinearLayout(act);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setBackground(makeRoundBg(act, Color.parseColor("#EE0B1220"), Color.parseColor("#CC3B82F6"), 12));
        panel.setPadding(dp(act, 12), dp(act, 9), dp(act, 12), dp(act, 10));
        panel.setVisibility(View.GONE);
        panel.setClickable(true);
        panel.setFocusable(false);

        // Header bar with vector Shield icon and vector Close icon
        LinearLayout header = new LinearLayout(act);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(dp(act, 4), 0, dp(act, 2), dp(act, 7));

        TextView title = new TextView(act);
        title.setText("POLICIA BR - ABORDAGEM & APOIO");
        title.setTextColor(Color.parseColor("#93C5FD"));
        title.setTextSize(12);
        title.setTypeface(null, Typeface.BOLD);
        title.setGravity(Gravity.CENTER_VERTICAL);
        UiIcons.setLeft(title, UiIcons.SHIELD, 15, Color.parseColor("#93C5FD"));
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        header.addView(title, tlp);

        ImageView closeBtn = new ImageView(act);
        closeBtn.setImageDrawable(UiIcons.make(act, UiIcons.CLOSE, 18, Color.parseColor("#F87171")));
        closeBtn.setPadding(dp(act, 6), dp(act, 4), dp(act, 4), dp(act, 4));
        closeBtn.setClickable(true);
        closeBtn.setOnClickListener(v -> {
            panel.setVisibility(View.GONE);
            pmToggle.setBackground(makeCircleBg(act, Color.parseColor("#DD1D4ED8"), Color.parseColor("#EE93C5FD")));
        });
        header.addView(closeBtn, new LinearLayout.LayoutParams(dp(act, 28), dp(act, 26)));
        panel.addView(header);

        // 2-column grid of all 10 Police BR actions mapped to exact PageDown hold ms (100..1000ms)
        final String[][] actions = {
            {"Nova Ocorrencia COPOM",    "100",  "#1E40AF"},
            {"Cancelar Ocorrencia",      "200",  "#7F1D1D"},
            {"Dar Voz de Prisao",        "300",  "#0369A1"},
            {"Revistar Suspeito",        "400",  "#B45309"},
            {"Prender / Algemar",        "500",  "#0F766E"},
            {"Parceiro PM (No Carro)",   "600",  "#047857"},
            {"Reforco PM (Viatura)",     "700",  "#1D4ED8"},
            {"Apoio Tatico (ROTA/BAEP)", "800",  "#4338CA"},
            {"Apoio Aereo (Aguia)",      "900",  "#6D28D9"},
            {"SAMU (Curar + Municao)",   "1000", "#15803D"},
        };

        for (int i = 0; i < actions.length; i += 2) {
            LinearLayout row = new LinearLayout(act);
            row.setOrientation(LinearLayout.HORIZONTAL);
            LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            rlp.bottomMargin = (i + 2 < actions.length) ? dp(act, 5) : 0;

            for (int c = 0; c < 2 && (i + c) < actions.length; c++) {
                final String label = actions[i + c][0];
                final int holdMs = Integer.parseInt(actions[i + c][1]);
                final int bgCol = Color.parseColor(actions[i + c][2]);

                Button b = new Button(act);
                b.setText(label);
                b.setTextColor(Color.WHITE);
                b.setTextSize(11);
                b.setTypeface(null, Typeface.BOLD);
                b.setAllCaps(false);
                b.setFocusable(false);
                b.setBackground(makeRoundBg(act, bgCol, Color.parseColor("#88FFFFFF"), 8));
                b.setPadding(dp(act, 10), dp(act, 8), dp(act, 10), dp(act, 8));
                b.setMinHeight(0);
                b.setMinimumHeight(0);
                b.setOnClickListener(v -> {
                    sendTimedPmPulse(act, holdMs, label);
                    panel.setVisibility(View.GONE);
                    pmToggle.setBackground(makeCircleBg(act, Color.parseColor("#DD1D4ED8"), Color.parseColor("#EE93C5FD")));
                    try {
                        Toast.makeText(act, "PM: " + label, Toast.LENGTH_SHORT).show();
                    } catch (Throwable ignored) {}
                });

                LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(dp(act, 186), LinearLayout.LayoutParams.WRAP_CONTENT);
                if (c == 0) blp.rightMargin = dp(act, 8);
                row.addView(b, blp);
            }
            panel.addView(row, rlp);
        }

        FrameLayout.LayoutParams panelLp = new FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT);
        panelLp.gravity = Gravity.TOP | Gravity.CENTER_HORIZONTAL;
        panelLp.topMargin = dp(act, 62);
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
        Log.i(TAG, "PoliceOverlay attached into " + root.getClass().getSimpleName());

        MAIN.postDelayed(overlay::bringToFront, 1000);
        MAIN.postDelayed(overlay::bringToFront, 3000);
    }
}
