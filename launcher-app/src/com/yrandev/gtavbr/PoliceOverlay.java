package com.yrandev.gtavbr;

import android.app.Activity;
import android.content.Context;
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
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.lang.reflect.Field;
import java.util.HashSet;

/**
 * Full Police BR (LSPDFR) Floating Command Center attached directly into GameActivity.overlay.
 * - Pixel-aligned circular vector-Shield PM button matching TouchControls top row on foot & in car.
 * - Complete 6-category Submenu UI covering ALL 60 Police BR actions:
 *   Ocorrencias COPOM, Abordagem & Prisao, Reforcos & Parceiros, 20 Viaturas BR, Fardas EUP & Vestiario, Viatura & Servico.
 * - Sends commands 1..59 via 100%-conflict-free 2-pulse Base-8 protocol on PageDown + PageUp.
 */
public class PoliceOverlay {

    private static final String TAG = "GTAVBR-PM";
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static volatile boolean sendingPulse = false;

    private static final int PAGE_MAIN     = 0;
    private static final int PAGE_CALLOUTS = 1;
    private static final int PAGE_STOP     = 2;
    private static final int PAGE_BACKUP   = 3;
    private static final int PAGE_VEHICLES = 4;
    private static final int PAGE_OUTFITS  = 5;
    private static final int PAGE_UTILITY  = 6;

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
            if (obj instanceof ViewGroup) return (ViewGroup) obj;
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

    private static float readFloatField(Object obj, String name, float def) {
        try {
            Field f = obj.getClass().getDeclaredField(name);
            f.setAccessible(true);
            return f.getFloat(obj);
        } catch (Throwable ignored) { return def; }
    }

    private static boolean readInCar(Activity act) {
        try {
            Field f = act.getClass().getDeclaredField("inCar");
            f.setAccessible(true);
            return f.getBoolean(act);
        } catch (Throwable ignored) { return false; }
    }

    private static Object readControls(Activity act) {
        try {
            Field f = act.getClass().getDeclaredField("controls");
            f.setAccessible(true);
            return f.get(act);
        } catch (Throwable ignored) { return null; }
    }

    private static void syncButtonToTopBar(Activity act, ViewGroup root, LinearLayout pmToggle, int[] lastGeom) {
        try {
            Object ctrl = readControls(act);
            boolean inCar = readInCar(act);
            float hudScale = 1.0f;
            try {
                hudScale = act.getSharedPreferences("gta5_launcher_prefs", Context.MODE_PRIVATE)
                    .getFloat("touch_hud_global_scale", 1.0f);
            } catch (Throwable ignored) {}
            if (hudScale < 0.6f || hudScale > 1.6f) hudScale = 1.0f;

            float z = 0f, e0 = 0f, k0 = 0f, l0 = 0f;
            if (ctrl != null) {
                z = readFloatField(ctrl, "z", 0f);
                e0 = readFloatField(ctrl, "e0", 0f);
                k0 = readFloatField(ctrl, "k0", 0f);
                l0 = readFloatField(ctrl, "l0", 0f);
            }

            int diamPx, leftPx, topPx;
            if (z > 0.5f && k0 > 100f) {
                float centerX = (e0 + k0) * 0.5f;
                float offsetUnits = inCar ? 207.0f : 115.0f;
                float cxPx = (centerX + offsetUnits) * z;
                float cyPx = (l0 + 26.0f) * z;
                diamPx = Math.max(dp(act, 36), Math.round(40.0f * hudScale * z));
                leftPx = Math.round(cxPx - diamPx * 0.5f);
                topPx = Math.round(cyPx - diamPx * 0.5f);
            } else {
                int rw = root.getWidth() > 0 ? root.getWidth() : act.getResources().getDisplayMetrics().widthPixels;
                float d = act.getResources().getDisplayMetrics().density;
                diamPx = Math.round(44f * hudScale * d);
                float offsetPx = (inCar ? 207.0f : 115.0f) * d;
                leftPx = Math.round(rw * 0.5f + offsetPx - diamPx * 0.5f);
                topPx = Math.round(6f * d);
            }

            int maxW = root.getWidth() > 0 ? root.getWidth() : act.getResources().getDisplayMetrics().widthPixels;
            if (leftPx + diamPx > maxW - dp(act, 6)) leftPx = maxW - diamPx - dp(act, 6);
            if (topPx < dp(act, 2)) topPx = dp(act, 2);

            if (lastGeom[0] != leftPx || lastGeom[1] != topPx || lastGeom[2] != diamPx) {
                lastGeom[0] = leftPx;
                lastGeom[1] = topPx;
                lastGeom[2] = diamPx;
                FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(diamPx, diamPx);
                lp.gravity = Gravity.TOP | Gravity.START;
                lp.leftMargin = leftPx;
                lp.topMargin = topPx;
                pmToggle.setTranslationX(0f);
                pmToggle.setLayoutParams(lp);
            }
        } catch (Throwable ignored) {}
    }

    /**
     * Sends ANY command ID 0..63 to policia_br.ysc via 2-pulse Base-8 protocol
     * on PageDown + PageUp (100% conflict-free with Aim/Attack/Brake/Gas).
     */
    @SuppressWarnings("unchecked")
    private static void sendPmCommand(final Activity act, final int cmdId, final String label) {
        if (cmdId < 0 || cmdId > 63) return;
        if (sendingPulse) {
            try { Toast.makeText(act, "Aguarde o comando anterior...", Toast.LENGTH_SHORT).show(); } catch (Throwable ignored) {}
            return;
        }
        try {
            Field f = act.getClass().getDeclaredField("keyboardKeys");
            f.setAccessible(true);
            final HashSet<String> keys = (HashSet<String>) f.get(act);
            if (keys == null) return;

            final int hi = cmdId / 8;
            final int lo = cmdId % 8;
            final int hiMs = (hi + 1) * 85;
            final int gapMs = 140;
            final int loMs = (lo + 1) * 85;

            sendingPulse = true;
            Log.i(TAG, "sendPmCommand id=" + cmdId + " (hi=" + hi + "[" + hiMs + "ms], lo=" + lo + "[" + loMs + "ms]): " + label);

            // Pulse 1 (HI)
            keys.add("PageDown");
            keys.add("PageUp");
            MAIN.postDelayed(() -> {
                try {
                    keys.remove("PageDown");
                    keys.remove("PageUp");
                } catch (Throwable ignored) {}

                // Gap -> Pulse 2 (LO)
                MAIN.postDelayed(() -> {
                    try {
                        keys.add("PageDown");
                        keys.add("PageUp");
                    } catch (Throwable ignored) {}
                    MAIN.postDelayed(() -> {
                        try {
                            keys.remove("PageDown");
                            keys.remove("PageUp");
                        } catch (Throwable ignored) {}
                        MAIN.postDelayed(() -> sendingPulse = false, 110);
                    }, loMs);
                }, gapMs);
            }, hiMs);
        } catch (Throwable t) {
            sendingPulse = false;
            Log.e(TAG, "sendPmCommand error: " + t.getMessage());
        }
    }

    private static String[][] itemsForPage(int page) {
        switch (page) {
            case PAGE_CALLOUTS:
                return new String[][] {
                    {"Perseguicao: Carro Roubado",    "1", "#1E40AF"},
                    {"Fuga em Moto (ROCAM)",          "2", "#1D4ED8"},
                    {"Assalto / Suspeito Armado",     "3", "#B45309"},
                    {"Tiroteio / Gangue (3 Suspeitos)","4","#991B1B"},
                    {"Motorista Perigoso / Alta Vel.","5", "#0369A1"},
                    {"Ocorrencia Aleatoria COPOM",    "6", "#4338CA"},
                    {"Alternar Patrulha Automatica",  "7", "#374151"},
                    {"Cancelar Ocorrencia Atual",     "8", "#7F1D1D"},
                };
            case PAGE_STOP:
                return new String[][] {
                    {"Dar Voz de Prisao (Render)",    "9",  "#0369A1"},
                    {"Revistar Suspeito (Busca)",     "10", "#B45309"},
                    {"Prender / Algemar (Levar DP)",  "11", "#0F766E"},
                    {"Liberar Suspeito / Abordado",   "12", "#374151"},
                    {"Ir p/ Delegacia (Entregar)",    "13", "#1E40AF"},
                    {"Limpar Procurado (0 Estrelas)", "59", "#065F46"},
                };
            case PAGE_BACKUP:
                return new String[][] {
                    {"Parceiro PM (Entra no Carro)",  "14", "#047857"},
                    {"Reforco PM (Viatura + 2 PMs)",  "15", "#1D4ED8"},
                    {"Apoio Tatico (ROTA / BAEP)",    "16", "#4338CA"},
                    {"Apoio Aereo (Helic. Aguia)",    "17", "#6D28D9"},
                    {"Chamar SAMU (Curar + Municao)", "18", "#15803D"},
                    {"Dispensar Todos Reforcos",      "19", "#7F1D1D"},
                };
            case PAGE_VEHICLES:
                return new String[][] {
                    {"Trailblazer PMESP",             "20", "#1E3A8A"},
                    {"Trailblazer Forca Tatica",      "21", "#1E40AF"},
                    {"Trailblazer ROTA / BAEP",       "22", "#312E81"},
                    {"Viatura Descaracterizada",      "23", "#374151"},
                    {"Moto ROCAM (NC 750X)",          "24", "#0369A1"},
                    {"Helicoptero Aguia",             "25", "#6D28D9"},
                    {"Renault Duster PMESP",          "26", "#1D4ED8"},
                    {"Trailblazer PM 2",              "27", "#1E40AF"},
                    {"S10 Tatica PM",                 "28", "#312E81"},
                    {"L200 PRF Rodoviaria",           "29", "#B45309"},
                    {"Trailblazer PMPR",              "30", "#1E3A8A"},
                    {"Policia Federal / Civil 1",     "31", "#1F2937"},
                    {"Policia Federal / Civil 2",     "32", "#1F2937"},
                    {"Ford Ranger Ambiental",         "33", "#065F46"},
                    {"Hilux Salva-Vidas",             "34", "#991B1B"},
                    {"Ambulancia SAMU",               "35", "#B91C1C"},
                    {"Bombeiros BMSP",                "36", "#991B1B"},
                    {"Onibus PM",                     "37", "#374151"},
                    {"Duster / Van PM",               "38", "#374151"},
                    {"Guincho Policial",              "39", "#4B5563"},
                };
            case PAGE_OUTFITS:
                return new String[][] {
                    {"Farda BR: PMESP Patrulha",      "40", "#1E40AF"},
                    {"Farda BR: ROTA",                "41", "#312E81"},
                    {"Farda BR: BAEP / Forca Tatica", "42", "#1F2937"},
                    {"Farda BR: PRF Rodoviaria",      "43", "#B45309"},
                    {"Farda BR: Policia Civil SP",    "44", "#374151"},
                    {"Farda BR: GARRA Tatico",        "45", "#1F2937"},
                    {"Policial PM Classico",          "46", "#0369A1"},
                    {"Tatico SWAT / BOPE",            "47", "#4338CA"},
                    {"Policial Rodoviario",           "48", "#0F766E"},
                    {"Voltar Personagem (Michael)",   "49", "#4B5563"},
                };
            case PAGE_UTILITY:
                return new String[][] {
                    {"Entrar / Sair de Servico PM",   "50", "#1E40AF"},
                    {"Kit Policial (Armas+Taser)",    "51", "#0F766E"},
                    {"Consertar & Limpar Viatura",    "52", "#047857"},
                    {"Ligar / Desligar Giroflex",     "53", "#1D4ED8"},
                    {"Desvirar Viatura",              "54", "#0369A1"},
                    {"Ir p/ Delegacia Central (DP)",  "55", "#374151"},
                    {"Ir p/ DP Sandy Shores",         "56", "#374151"},
                    {"Ir p/ DP Paleto Bay",           "57", "#374151"},
                    {"Ir p/ Prisao Bolingbroke",      "58", "#4B5563"},
                    {"Limpar Procurado (0 Estrelas)", "59", "#065F46"},
                };
            default:
                return new String[0][0];
        }
    }

    private static String titleForPage(int page) {
        switch (page) {
            case PAGE_CALLOUTS: return "OCORRENCIAS COPOM (ESCOLHA)";
            case PAGE_STOP:     return "ABORDAGEM & PRISAO";
            case PAGE_BACKUP:   return "REFORCOS & PARCEIROS PM";
            case PAGE_VEHICLES: return "VIATURAS BRASILEIRAS (20)";
            case PAGE_OUTFITS:  return "FARDAS BR (EUP) & VESTIARIO";
            case PAGE_UTILITY:  return "VIATURA, DELEGACIAS & SERVICO";
            default:            return "POLICIA BR - CENTRAL COPOM";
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

        // 1. Pixel-aligned circular PM toggle button
        final LinearLayout pmToggle = new LinearLayout(act);
        pmToggle.setOrientation(LinearLayout.VERTICAL);
        pmToggle.setGravity(Gravity.CENTER);
        pmToggle.setPadding(0, 0, 0, 0);
        pmToggle.setClickable(true);
        pmToggle.setFocusable(false);
        pmToggle.setBackground(makeCircleBg(act, Color.parseColor("#DD1D4ED8"), Color.parseColor("#EE93C5FD")));

        ImageView shieldIcon = new ImageView(act);
        shieldIcon.setImageDrawable(UiIcons.make(act, UiIcons.SHIELD, 17, Color.WHITE));
        shieldIcon.setScaleType(ImageView.ScaleType.FIT_CENTER);
        LinearLayout.LayoutParams iconLp = new LinearLayout.LayoutParams(dp(act, 17), dp(act, 17));
        iconLp.gravity = Gravity.CENTER_HORIZONTAL;
        pmToggle.addView(shieldIcon, iconLp);

        TextView pmLabel = new TextView(act);
        pmLabel.setText("PM");
        pmLabel.setTextColor(Color.WHITE);
        pmLabel.setTextSize(9.5f);
        pmLabel.setTypeface(null, Typeface.BOLD);
        pmLabel.setGravity(Gravity.CENTER);
        pmLabel.setIncludeFontPadding(false);
        LinearLayout.LayoutParams lblLp = new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lblLp.gravity = Gravity.CENTER_HORIZONTAL;
        lblLp.topMargin = dp(act, 1);
        pmToggle.addView(pmLabel, lblLp);

        int initSize = dp(act, 44);
        FrameLayout.LayoutParams toggleLp = new FrameLayout.LayoutParams(initSize, initSize);
        toggleLp.gravity = Gravity.TOP | Gravity.START;
        overlay.addView(pmToggle, toggleLp);

        // 2. Full Multi-Page Police BR Command Center Panel
        final LinearLayout panel = new LinearLayout(act);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setBackground(makeRoundBg(act, Color.parseColor("#F00B1220"), Color.parseColor("#CC3B82F6"), 12));
        panel.setPadding(dp(act, 12), dp(act, 9), dp(act, 12), dp(act, 10));
        panel.setVisibility(View.GONE);
        panel.setClickable(true);
        panel.setFocusable(false);

        // Header bar (Back button + Title + Close button)
        LinearLayout header = new LinearLayout(act);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(dp(act, 2), 0, dp(act, 2), dp(act, 8));

        final Button backBtn = new Button(act);
        backBtn.setText("VOLTAR");
        backBtn.setTextColor(Color.WHITE);
        backBtn.setTextSize(10);
        backBtn.setTypeface(null, Typeface.BOLD);
        backBtn.setAllCaps(false);
        backBtn.setFocusable(false);
        backBtn.setMinWidth(0);
        backBtn.setMinimumWidth(0);
        backBtn.setMinHeight(0);
        backBtn.setMinimumHeight(0);
        backBtn.setPadding(dp(act, 9), dp(act, 4), dp(act, 9), dp(act, 4));
        backBtn.setBackground(makeRoundBg(act, Color.parseColor("#1E3A8A"), Color.parseColor("#6693C5FD"), 6));
        backBtn.setVisibility(View.GONE);
        LinearLayout.LayoutParams bkLp = new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        bkLp.rightMargin = dp(act, 8);
        header.addView(backBtn, bkLp);

        final TextView titleTv = new TextView(act);
        titleTv.setText(titleForPage(PAGE_MAIN));
        titleTv.setTextColor(Color.parseColor("#93C5FD"));
        titleTv.setTextSize(12);
        titleTv.setTypeface(null, Typeface.BOLD);
        titleTv.setGravity(Gravity.CENTER_VERTICAL);
        UiIcons.setLeft(titleTv, UiIcons.SHIELD, 15, Color.parseColor("#93C5FD"));
        header.addView(titleTv, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        ImageView closeBtn = new ImageView(act);
        closeBtn.setImageDrawable(UiIcons.make(act, UiIcons.CLOSE, 18, Color.parseColor("#F87171")));
        closeBtn.setPadding(dp(act, 6), dp(act, 4), dp(act, 4), dp(act, 4));
        closeBtn.setClickable(true);
        header.addView(closeBtn, new LinearLayout.LayoutParams(dp(act, 28), dp(act, 26)));
        panel.addView(header);

        // Scrollable body container (handles 6-card main menu OR 20-vehicle list cleanly!)
        final ScrollView bodyScroll = new ScrollView(act);
        bodyScroll.setVerticalScrollBarEnabled(true);
        final LinearLayout bodyCol = new LinearLayout(act);
        bodyCol.setOrientation(LinearLayout.VERTICAL);
        bodyScroll.addView(bodyCol);
        panel.addView(bodyScroll, new LinearLayout.LayoutParams(
            dp(act, 392), LinearLayout.LayoutParams.WRAP_CONTENT));

        final int[] currentPage = { PAGE_MAIN };

        final Runnable closePanel = () -> {
            panel.setVisibility(View.GONE);
            currentPage[0] = PAGE_MAIN;
            pmToggle.setBackground(makeCircleBg(act, Color.parseColor("#DD1D4ED8"), Color.parseColor("#EE93C5FD")));
        };
        closeBtn.setOnClickListener(v -> closePanel.run());

        final Runnable[] renderPageRef = new Runnable[1];
        renderPageRef[0] = () -> {
            int pg = currentPage[0];
            titleTv.setText(titleForPage(pg));
            backBtn.setVisibility(pg == PAGE_MAIN ? View.GONE : View.VISIBLE);
            bodyCol.removeAllViews();
            bodyScroll.scrollTo(0, 0);

            // Cap scroll height neatly so it never covers steering/pedals
            int maxH = dp(act, pg == PAGE_MAIN ? 215 : 225);
            bodyScroll.setLayoutParams(new LinearLayout.LayoutParams(
                dp(act, 392), LinearLayout.LayoutParams.WRAP_CONTENT));
            bodyScroll.post(() -> {
                if (bodyScroll.getHeight() > maxH) {
                    bodyScroll.setLayoutParams(new LinearLayout.LayoutParams(dp(act, 392), maxH));
                }
            });

            if (pg == PAGE_MAIN) {
                // 6 rich category cards (2x3) covering 100% of the Police BR mod!
                final Object[][] cats = {
                    {"Ocorrencias COPOM",    "5 tipos + aleatoria + cancelar",  PAGE_CALLOUTS, "#1E40AF"},
                    {"Abordagem & Prisao",   "Voz, Revista, Algema, Liberar",   PAGE_STOP,     "#0F766E"},
                    {"Reforcos & Parceiros", "Parceiro no Carro, ROTA, Aguia",  PAGE_BACKUP,   "#4338CA"},
                    {"Viaturas BR (20)",     "PMESP, ROTA, ROCAM, PRF, SAMU",   PAGE_VEHICLES, "#1D4ED8"},
                    {"Fardas & Vestiario",   "6 Fardas EUP BR + Personagens",   PAGE_OUTFITS,  "#B45309"},
                    {"Viatura & Servico",    "Consertar, Giroflex, DPs, Kit",   PAGE_UTILITY,  "#374151"},
                };
                for (int i = 0; i < cats.length; i += 2) {
                    LinearLayout row = new LinearLayout(act);
                    row.setOrientation(LinearLayout.HORIZONTAL);
                    LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
                    rlp.bottomMargin = (i + 2 < cats.length) ? dp(act, 6) : 0;

                    for (int c = 0; c < 2 && (i + c) < cats.length; c++) {
                        final String cTitle = (String) cats[i + c][0];
                        final String cSub = (String) cats[i + c][1];
                        final int targetPg = (Integer) cats[i + c][2];
                        final int bgCol = Color.parseColor((String) cats[i + c][3]);

                        LinearLayout card = new LinearLayout(act);
                        card.setOrientation(LinearLayout.VERTICAL);
                        card.setGravity(Gravity.CENTER_VERTICAL);
                        card.setClickable(true);
                        card.setFocusable(false);
                        card.setBackground(makeRoundBg(act, bgCol, Color.parseColor("#88FFFFFF"), 8));
                        card.setPadding(dp(act, 10), dp(act, 8), dp(act, 10), dp(act, 8));

                        TextView ct = new TextView(act);
                        ct.setText(cTitle);
                        ct.setTextColor(Color.WHITE);
                        ct.setTextSize(11.5f);
                        ct.setTypeface(null, Typeface.BOLD);
                        card.addView(ct);

                        TextView cs = new TextView(act);
                        cs.setText(cSub);
                        cs.setTextColor(Color.parseColor("#DBEAFE"));
                        cs.setTextSize(9.5f);
                        cs.setPadding(0, dp(act, 2), 0, 0);
                        card.addView(cs);

                        card.setOnClickListener(v -> {
                            currentPage[0] = targetPg;
                            renderPageRef[0].run();
                        });

                        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
                        if (c == 0) clp.rightMargin = dp(act, 8);
                        row.addView(card, clp);
                    }
                    bodyCol.addView(row, rlp);
                }

                // Quick subtle tip at bottom of main menu
                TextView hint = new TextView(act);
                hint.setText("Dica: ative 'Entrar em Servico' 1x no Celular > Cheats > Policia BR para ligar o modulo.");
                hint.setTextColor(Color.parseColor("#9CA3AF"));
                hint.setTextSize(9.5f);
                hint.setGravity(Gravity.CENTER);
                hint.setPadding(0, dp(act, 7), 0, 0);
                bodyCol.addView(hint);
            } else {
                String[][] items = itemsForPage(pg);
                for (int i = 0; i < items.length; i += 2) {
                    LinearLayout row = new LinearLayout(act);
                    row.setOrientation(LinearLayout.HORIZONTAL);
                    LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
                    rlp.bottomMargin = (i + 2 < items.length) ? dp(act, 5) : 0;

                    for (int c = 0; c < 2 && (i + c) < items.length; c++) {
                        final String label = items[i + c][0];
                        final int cmdId = Integer.parseInt(items[i + c][1]);
                        final int bgCol = Color.parseColor(items[i + c][2]);

                        Button b = new Button(act);
                        b.setText(label);
                        b.setTextColor(Color.WHITE);
                        b.setTextSize(10.5f);
                        b.setTypeface(null, Typeface.BOLD);
                        b.setAllCaps(false);
                        b.setFocusable(false);
                        b.setBackground(makeRoundBg(act, bgCol, Color.parseColor("#88FFFFFF"), 8));
                        b.setPadding(dp(act, 8), dp(act, 8), dp(act, 8), dp(act, 8));
                        b.setMinHeight(0);
                        b.setMinimumHeight(0);
                        b.setOnClickListener(v -> {
                            sendPmCommand(act, cmdId, label);
                            closePanel.run();
                            try {
                                Toast.makeText(act, "PM: " + label, Toast.LENGTH_SHORT).show();
                            } catch (Throwable ignored) {}
                        });

                        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
                        if (c == 0) blp.rightMargin = dp(act, 8);
                        row.addView(b, blp);
                    }
                    bodyCol.addView(row, rlp);
                }
            }
        };

        backBtn.setOnClickListener(v -> {
            currentPage[0] = PAGE_MAIN;
            renderPageRef[0].run();
        });

        FrameLayout.LayoutParams panelLp = new FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT);
        panelLp.gravity = Gravity.TOP | Gravity.CENTER_HORIZONTAL;
        panelLp.topMargin = dp(act, 62);
        overlay.addView(panel, panelLp);

        pmToggle.setOnClickListener(v -> {
            boolean open = (panel.getVisibility() != View.VISIBLE);
            if (open) {
                currentPage[0] = PAGE_MAIN;
                renderPageRef[0].run();
                panel.setVisibility(View.VISIBLE);
                pmToggle.setBackground(makeCircleBg(act, Color.parseColor("#FF2563EB"), Color.parseColor("#FFFFFFFF")));
                overlay.bringToFront();
            } else {
                closePanel.run();
            }
        });

        root.addView(overlay, new FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        overlay.bringToFront();

        final int[] lastGeom = {-1, -1, -1};
        final Runnable syncLoop = new Runnable() {
            @Override
            public void run() {
                if (act.isFinishing() || act.isDestroyed()) return;
                syncButtonToTopBar(act, root, pmToggle, lastGeom);
                MAIN.postDelayed(this, 350);
            }
        };
        MAIN.post(syncLoop);
        MAIN.postDelayed(overlay::bringToFront, 1200);
    }
}
