package com.yrandev.gtavbr;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.os.StatFs;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class MainActivity extends Activity {

    private static final String CURRENT_LAUNCHER_VERSION = "1.0.54-br";
    private static final int CURRENT_VERSION_CODE = 82;
    private static final String MANIFEST_URL =
        "https://raw.githubusercontent.com/Yran-Olv/GTA-V-Mobile-BR/main/manifest_mods.json";
    private static final String BASE_URL_PREFIX =
        "https://huggingface.co/datasets/yranolv/GTA-V-Mobile-BR/resolve/main/lite/gtav_lite.tar.part_";
    private static final int BASE_PARTS_COUNT = 7; // part_00 .. part_06 (~9.9 GB Lite Mods Edition)

    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final ExecutorService executor = Executors.newSingleThreadExecutor();

    private FrameLayout rootFrame;
    private FrameLayout contentContainer;
    private Button tabHome, tabMods, tabSettings, btnApkUpdate;
    private TextView statusText, progressLabel, gameStatusValue, modsStatusValue;
    private ProgressBar progressBar;
    private Button btnMainAction;
    private LinearLayout modsListLayout;

    // Rockstar-style intro & first-run auto-config
    private RockstarIntroOverlay introOverlay;
    private boolean introFinished = false;
    private boolean pendingUpdateDialog = false;

    // Keep screen & CPU awake during long downloads/extraction
    private PowerManager.WakeLock downloadWakeLock;

    // Detailed download/extraction state machine
    private int activeTab = 0; // 0=Home, 1=Mods, 2=Settings
    private int installStage = 0; // 0=idle, 1=storage, 2=download, 3=extract, 4=finalize, 5=done
    private boolean installHasError = false;
    private String installErrorMsg = "";
    private int failedPartIndex = -1;
    private final int[] partStatus = new int[BASE_PARTS_COUNT]; // 0=pending, 1=active, 2=done, 3=error
    private final int[] partPct = new int[BASE_PARTS_COUNT];
    private int overallInstallPct = 0;
    private String step1Detail = "Aguardando inicio...";
    private String step2Detail = "7 partes (~9.9 GB)";
    private String step3Detail = "Extracao automatica apos o download";
    private String step4Detail = "Save 100%, PT-BR e Config. Recomendada";
    private String step5Detail = "Liberacao do botao JOGAR";
    private String liveTransferDetail = "";

    // Detailed UI references (live-updated on Home tab)
    private TextView dlHeaderPctView, dlLiveSpeedView, dlErrorTextView;
    private ProgressBar dlDetailProgressBar;
    private View dlErrorBox;
    private final android.widget.ImageView[] dlStepIconViews = new android.widget.ImageView[5];
    private final TextView[] dlStepDescViews = new TextView[5];
    private final TextView[] dlPartChipViews = new TextView[BASE_PARTS_COUNT];

    // In-app APK updater state
    private String remoteApkVersion = "";
    private int remoteApkVersionCode = 0;
    private String remoteApkUrl = "";
    private String remoteApkChangelog = "";
    private boolean apkUpdateAvailable = false;
    private boolean isUpdatingApk = false;
    private File pendingApkInstallFile = null;
    private boolean pendingApkDownloadAfterPerm = false;
    private boolean updatePromptShownThisSession = false;
    private long lastManifestCheckMs = 0L;

    private static final int REQUEST_IMPORT_SAVE = 1001;
    private String installDir;
    private boolean isDownloading = false;
    private int activeSettingsPage = 0; // 0=Presets, 1=Graficos, 2=Desempenho/HUD, 3=Saves/Sistema
    private final List<ModItem> modItems = new ArrayList<>();
    private File logFile;

    private static class ModItem {
        String id, name, version, size, description, url, filename;
        ModItem(String id, String name, String version, String size, String description, String url, String filename) {
            this.id = id;
            this.name = name;
            this.version = version;
            this.size = size;
            this.description = description;
            this.url = url;
            this.filename = filename;
        }
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().setFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN, WindowManager.LayoutParams.FLAG_FULLSCREEN);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);

        File defaultDir = getExternalFilesDir(null);
        if (defaultDir == null) defaultDir = getFilesDir();
        logFile = new File(defaultDir, "launcher_debug.log");
        installDir = new File(defaultDir, "GTA_V_Mobile_BR").getAbsolutePath();
        new File(installDir, "mods").mkdirs();
        new File(installDir, "base").mkdirs();
        log("onCreate: v" + CURRENT_LAUNCHER_VERSION + " (code=" + CURRENT_VERSION_CODE + ") defaultDir=" + defaultDir.getAbsolutePath());
        if (new File(defaultDir, "game_data/data").exists()) {
            ensureSave100Installed(defaultDir, false);
        }

        loadDefaultMods();
        buildRootUI();
        showHomeTab();
        fetchManifestAsync(false);

        // Classic Rockstar-style animated intro on every launcher entry
        introOverlay = new RockstarIntroOverlay(this, this::onIntroFinished);
        introOverlay.showIn(rootFrame);
    }

    @Override
    protected void onResume() {
        super.onResume();
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        if (rootFrame != null) rootFrame.setKeepScreenOn(true);

        // If user just returned from "Allow unknown apps" permission screen, resume APK install/update
        if (Build.VERSION.SDK_INT >= 26 && getPackageManager().canRequestPackageInstalls()) {
            if (pendingApkInstallFile != null && pendingApkInstallFile.exists()) {
                File f = pendingApkInstallFile;
                pendingApkInstallFile = null;
                installDownloadedApk(f);
            } else if (pendingApkDownloadAfterPerm) {
                pendingApkDownloadAfterPerm = false;
                startApkUpdateDownload();
            }
        }
        // Auto-recheck manifest/APK updates when returning to the launcher (throttled to 30s)
        if (!isDownloading && !isUpdatingApk && (System.currentTimeMillis() - lastManifestCheckMs) > 30000L) {
            fetchManifestAsync(false);
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (introOverlay != null && !introFinished) {
            introOverlay.release();
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (introOverlay != null) {
            introOverlay.release();
            introOverlay = null;
        }
        releaseDownloadWakeLock();
    }

    private void onIntroFinished() {
        introFinished = true;
        introOverlay = null;
        android.content.SharedPreferences brPrefs = getSharedPreferences("gtav_br_prefs", MODE_PRIVATE);
        boolean firstRunDone = brPrefs.getBoolean("first_run_autoconfig_done", false);
        if (!firstRunDone) {
            brPrefs.edit().putBoolean("first_run_autoconfig_done", true).apply();
            applyRecommendedSettings(true);
        } else if (pendingUpdateDialog && apkUpdateAvailable && !updatePromptShownThisSession) {
            pendingUpdateDialog = false;
            showApkUpdateDialog(false);
        }
    }

    private void acquireDownloadWakeLock() {
        try {
            mainHandler.post(() -> {
                getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
                if (rootFrame != null) rootFrame.setKeepScreenOn(true);
            });
            if (downloadWakeLock == null) {
                PowerManager pm = (PowerManager) getSystemService(POWER_SERVICE);
                if (pm != null) {
                    downloadWakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "GTAVBR:DownloadWakeLock");
                    downloadWakeLock.setReferenceCounted(false);
                }
            }
            if (downloadWakeLock != null && !downloadWakeLock.isHeld()) {
                downloadWakeLock.acquire(180 * 60 * 1000L); // up to 3h safety cap
            }
        } catch (Throwable ignored) {}
    }

    private void releaseDownloadWakeLock() {
        try {
            if (downloadWakeLock != null && downloadWakeLock.isHeld()) {
                downloadWakeLock.release();
            }
        } catch (Throwable ignored) {}
    }

    private void loadDefaultMods() {
        modItems.clear();
        modItems.add(new ModItem(
            "legenda-ptbr",
            "Legenda & Menus PT-BR + HUD Ajustado",
            "v1.1.0",
            "7.8 MB",
            "Ativa menus e legendas em portugues brasileiro e posiciona a legenda acima do FPS.",
            "https://huggingface.co/datasets/yranolv/GTA-V-Mobile-BR/resolve/main/mods/ativar_ptbr_gtav_android.zip",
            "ativar_ptbr_gtav_android.zip"
        ));
        modItems.add(new ModItem(
            "policia-br-viaturas",
            "Policia BR: 20 Viaturas Brasileiras (Otimizado)",
            "v1.1.0",
            "308.9 MB",
            "DLC otimizado (-246 MB) com 20 viaturas (PMESP, ROTA, BAEP, ROCAM, PRF, Aguia, SAMU, Bombeiros).",
            "https://huggingface.co/datasets/yranolv/GTA-V-Mobile-BR/resolve/main/mods/Mod_Policia_BR_GTAV_Android.zip",
            "Mod_Policia_BR_GTAV_Android.zip"
        ));
        modItems.add(new ModItem(
            "policia-br-script",
            "Policia BR: Modo Patrulha (Mini-LSPDFR)",
            "v1.3.2",
            "0.3 MB",
            "Script nativo com botoes rapidos no painel (PM, VOZ, ALG, REF, TAT, AGU), 6 fardas BR reais e COPOM.",
            "https://huggingface.co/datasets/yranolv/GTA-V-Mobile-BR/resolve/main/mods/script_wasm_policia.rpf",
            "script_wasm_policia.rpf"
        ));
        modItems.add(new ModItem(
            "policia-br-fardas",
            "Policia BR: Fardas Brasileiras (EUP)",
            "v1.0.0",
            "150.1 MB",
            "Pacote de fardas brasileiras (PMESP, ROTA, BAEP, PRF, Policia Federal).",
            "https://huggingface.co/datasets/yranolv/GTA-V-Mobile-BR/resolve/main/mods/eup_android_dlc.zip",
            "eup_android_dlc.zip"
        ));
    }

    private GradientDrawable makeCardBg(int color, int strokeColor, int radiusDp) {
        GradientDrawable gd = new GradientDrawable();
        gd.setColor(color);
        gd.setCornerRadius(dp(radiusDp));
        if (strokeColor != 0) gd.setStroke(dp(1), strokeColor);
        return gd;
    }

    private GradientDrawable makeGradientBg(int c1, int c2, int radiusDp) {
        GradientDrawable gd = new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[]{c1, c2});
        gd.setCornerRadius(dp(radiusDp));
        return gd;
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }

    private void buildRootUI() {
        rootFrame = new FrameLayout(this);
        rootFrame.setKeepScreenOn(true);
        rootFrame.setBackgroundColor(Color.parseColor("#0A0D12"));

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.parseColor("#0A0D12"));
        root.setPadding(dp(20), dp(14), dp(20), dp(14));
        root.setKeepScreenOn(true);

        // Top Bar (Tabs + Update APK + Brand)
        LinearLayout topBar = new LinearLayout(this);
        topBar.setOrientation(LinearLayout.HORIZONTAL);
        topBar.setGravity(Gravity.CENTER_VERTICAL);
        topBar.setPadding(0, 0, 0, dp(12));

        tabHome = createTabButton("MODO HISTORIA", true);
        tabMods = createTabButton("MODS & PACKS", false);
        tabSettings = createTabButton("CONFIGURACOES", false);

        tabHome.setOnClickListener(v -> showHomeTab());
        tabMods.setOnClickListener(v -> showModsTab());
        tabSettings.setOnClickListener(v -> showSettingsTab());

        topBar.addView(tabHome);
        topBar.addView(spacer(dp(8)));
        topBar.addView(tabMods);
        topBar.addView(spacer(dp(8)));
        topBar.addView(tabSettings);

        View flexSpacer = new View(this);
        LinearLayout.LayoutParams spLp = new LinearLayout.LayoutParams(0, 1, 1f);
        topBar.addView(flexSpacer, spLp);

        btnApkUpdate = createActionButton("ATUALIZAR APK", "#10B981", "#0A0D12");
        UiIcons.setLeft(btnApkUpdate, UiIcons.UPDATE, 15, Color.parseColor("#0A0D12"));
        btnApkUpdate.setVisibility(View.GONE);
        btnApkUpdate.setPadding(dp(12), dp(6), dp(12), dp(6));
        btnApkUpdate.setOnClickListener(v -> showApkUpdateDialog(true));
        topBar.addView(btnApkUpdate);
        topBar.addView(spacer(dp(8)));

        TextView badge = new TextView(this);
        badge.setText("Yran_Dev • v" + CURRENT_LAUNCHER_VERSION);
        badge.setTextColor(Color.parseColor("#F59E0B"));
        badge.setTextSize(12);
        badge.setTypeface(null, Typeface.BOLD);
        badge.setGravity(Gravity.CENTER_VERTICAL);
        UiIcons.setRight(badge, UiIcons.LINK, 13, Color.parseColor("#F59E0B"));
        badge.setBackground(makeCardBg(Color.parseColor("#161B22"), Color.parseColor("#30363D"), 20));
        badge.setPadding(dp(14), dp(6), dp(12), dp(6));
        badge.setClickable(true);
        badge.setOnClickListener(v -> {
            try {
                startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/Yran-Olv/GTA-V-Mobile-BR")));
            } catch (Exception e) {
                Toast.makeText(this, "GitHub: github.com/Yran-Olv/GTA-V-Mobile-BR", Toast.LENGTH_LONG).show();
            }
        });
        topBar.addView(badge);

        root.addView(topBar);

        // Main Content Container
        contentContainer = new FrameLayout(this);
        LinearLayout.LayoutParams ccLp = new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f);
        root.addView(contentContainer, ccLp);

        // Bottom Progress + Action Bar
        LinearLayout bottomWrap = new LinearLayout(this);
        bottomWrap.setOrientation(LinearLayout.VERTICAL);
        bottomWrap.setPadding(0, dp(10), 0, 0);

        progressLabel = new TextView(this);
        progressLabel.setText("");
        progressLabel.setTextColor(Color.parseColor("#9CA3AF"));
        progressLabel.setTextSize(11);
        progressLabel.setVisibility(View.GONE);
        bottomWrap.addView(progressLabel);

        progressBar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        progressBar.setMax(100);
        progressBar.setVisibility(View.GONE);
        bottomWrap.addView(progressBar);

        LinearLayout actionBar = new LinearLayout(this);
        actionBar.setOrientation(LinearLayout.HORIZONTAL);
        actionBar.setGravity(Gravity.CENTER_VERTICAL);
        actionBar.setPadding(0, dp(6), 0, 0);

        statusText = new TextView(this);
        statusText.setText("Edicao Lite Mods pronta • PT-BR + Save 100% • v" + CURRENT_LAUNCHER_VERSION);
        statusText.setTextColor(Color.parseColor("#9CA3AF"));
        statusText.setTextSize(12);
        LinearLayout.LayoutParams stLp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        actionBar.addView(statusText, stLp);

        Button btnLogs = createActionButton("LOGS", "#1F2937", "#F59E0B");
        UiIcons.setLeft(btnLogs, UiIcons.LOGS, 14, Color.parseColor("#F59E0B"));
        btnLogs.setOnClickListener(v -> showLogsDialog());
        actionBar.addView(btnLogs);
        actionBar.addView(spacer(dp(8)));

        Button btnCfg = createActionButton("CONFIGURACOES", "#1F2937", "#E5E7EB");
        UiIcons.setLeft(btnCfg, UiIcons.GEAR, 14, Color.parseColor("#E5E7EB"));
        btnCfg.setOnClickListener(v -> showSettingsTab());
        actionBar.addView(btnCfg);
        actionBar.addView(spacer(dp(8)));

        Button btnExit = createActionButton("SAIR", "#1F2937", "#E5E7EB");
        UiIcons.setLeft(btnExit, UiIcons.EXIT, 14, Color.parseColor("#E5E7EB"));
        btnExit.setOnClickListener(v -> finish());
        actionBar.addView(btnExit);
        actionBar.addView(spacer(dp(8)));

        btnMainAction = createActionButton("BAIXAR JOGO", "#F59E0B", "#111827");
        UiIcons.setLeft(btnMainAction, UiIcons.DOWNLOAD, 16, Color.parseColor("#111827"));
        btnMainAction.setOnClickListener(v -> startBaseDownload());
        actionBar.addView(btnMainAction);

        bottomWrap.addView(actionBar);
        root.addView(bottomWrap);

        rootFrame.addView(root, new FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        setContentView(rootFrame);
    }

    private View spacer(int widthPx) {
        View v = new View(this);
        v.setLayoutParams(new LinearLayout.LayoutParams(widthPx, 1));
        return v;
    }

    private Button createTabButton(String title, boolean active) {
        Button b = new Button(this);
        b.setText(title);
        b.setTextSize(12);
        b.setTypeface(null, Typeface.BOLD);
        b.setPadding(dp(16), dp(8), dp(16), dp(8));
        b.setAllCaps(true);
        styleTab(b, active);
        return b;
    }

    private void styleTab(Button b, boolean active) {
        if (active) {
            b.setBackground(makeCardBg(Color.WHITE, 0, 6));
            b.setTextColor(Color.parseColor("#0A0D12"));
        } else {
            b.setBackground(makeCardBg(Color.parseColor("#161B22"), Color.parseColor("#262C36"), 6));
            b.setTextColor(Color.parseColor("#9CA3AF"));
        }
    }

    private Button createActionButton(String text, String bgHex, String fgHex) {
        Button b = new Button(this);
        b.setText(text);
        b.setTextSize(12);
        b.setTypeface(null, Typeface.BOLD);
        b.setTextColor(Color.parseColor(fgHex));
        b.setBackground(makeCardBg(Color.parseColor(bgHex), 0, 6));
        b.setPadding(dp(16), dp(10), dp(16), dp(10));
        return b;
    }

    private void showHomeTab() {
        activeTab = 0;
        styleTab(tabHome, true);
        styleTab(tabMods, false);
        styleTab(tabSettings, false);
        contentContainer.removeAllViews();

        // If game base download/extraction is active or errored, show the detailed step-by-step loading view!
        if ((isDownloading && installStage > 0) || installHasError) {
            buildDetailedInstallView();
            refreshStatusCards();
            return;
        }

        LinearLayout homeOuter = new LinearLayout(this);
        homeOuter.setOrientation(LinearLayout.VERTICAL);

        // Prominent APK Update Banner right at the top of the Home screen whenever a newer APK exists!
        if (apkUpdateAvailable && !remoteApkVersion.isEmpty()) {
            LinearLayout updBanner = new LinearLayout(this);
            updBanner.setOrientation(LinearLayout.HORIZONTAL);
            updBanner.setGravity(Gravity.CENTER_VERTICAL);
            updBanner.setBackground(makeCardBg(Color.parseColor("#0B2A1E"), Color.parseColor("#10B981"), 10));
            updBanner.setPadding(dp(14), dp(9), dp(14), dp(9));
            updBanner.setClickable(true);
            updBanner.setOnClickListener(v -> showApkUpdateDialog(true));
            LinearLayout.LayoutParams ubLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            ubLp.bottomMargin = dp(10);

            android.widget.ImageView updIcon = new android.widget.ImageView(this);
            updIcon.setImageDrawable(UiIcons.make(this, UiIcons.UPDATE, 22, Color.parseColor("#34D399")));
            LinearLayout.LayoutParams uiLp = new LinearLayout.LayoutParams(dp(22), dp(22));
            uiLp.rightMargin = dp(10);
            updBanner.addView(updIcon, uiLp);

            LinearLayout updTxt = new LinearLayout(this);
            updTxt.setOrientation(LinearLayout.VERTICAL);
            TextView updTitle = new TextView(this);
            updTitle.setText("NOVA ATUALIZACAO DA LAUNCHER DISPONIVEL: v" + remoteApkVersion);
            updTitle.setTextColor(Color.parseColor("#34D399"));
            updTitle.setTextSize(12);
            updTitle.setTypeface(null, Typeface.BOLD);
            updTxt.addView(updTitle);

            TextView updSub = new TextView(this);
            updSub.setText(remoteApkChangelog != null && !remoteApkChangelog.isEmpty()
                ? remoteApkChangelog
                : ("Sua versao: v" + CURRENT_LAUNCHER_VERSION + " • Toque para atualizar automaticamente"));
            updSub.setTextColor(Color.parseColor("#D1FAE5"));
            updSub.setTextSize(11);
            updSub.setMaxLines(1);
            updSub.setEllipsize(android.text.TextUtils.TruncateAt.END);
            updTxt.addView(updSub);
            updBanner.addView(updTxt, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

            Button updNowBtn = createActionButton(isUpdatingApk ? "ATUALIZANDO..." : "ATUALIZAR AGORA", "#10B981", "#0A0D12");
            UiIcons.setLeft(updNowBtn, isUpdatingApk ? UiIcons.WAIT : UiIcons.UPDATE, 14, Color.parseColor("#0A0D12"));
            updNowBtn.setEnabled(!isUpdatingApk);
            updNowBtn.setPadding(dp(12), dp(7), dp(12), dp(7));
            updNowBtn.setOnClickListener(v -> startApkUpdateDownload());
            LinearLayout.LayoutParams unbLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            unbLp.leftMargin = dp(10);
            updBanner.addView(updNowBtn, unbLp);

            homeOuter.addView(updBanner, ubLp);
        }

        LinearLayout grid = new LinearLayout(this);
        grid.setOrientation(LinearLayout.HORIZONTAL);

        // Left Hero Card (with GTA V artwork + dark gradient overlay)
        FrameLayout heroWrap = new FrameLayout(this);
        heroWrap.setBackground(makeGradientBg(Color.parseColor("#132A2E"), Color.parseColor("#0F172A"), 10));
        LinearLayout.LayoutParams heroLp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1.6f);
        heroLp.rightMargin = dp(12);

        try (InputStream is = getAssets().open("hero_gtav.png")) {
            android.graphics.Bitmap bmp = android.graphics.BitmapFactory.decodeStream(is);
            if (bmp != null) {
                android.widget.ImageView iv = new android.widget.ImageView(this);
                iv.setImageBitmap(bmp);
                iv.setScaleType(android.widget.ImageView.ScaleType.FIT_CENTER);
                heroWrap.addView(iv, new FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
            }
        } catch (Exception ignored) {
        }

        View overlay = new View(this);
        overlay.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
            new int[]{Color.parseColor("#330A0D12"), Color.parseColor("#E60A0D12")}));
        heroWrap.addView(overlay, new FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));

        boolean compactHome = (apkUpdateAvailable && !remoteApkVersion.isEmpty());
        LinearLayout hero = new LinearLayout(this);
        hero.setOrientation(LinearLayout.VERTICAL);
        hero.setGravity(Gravity.BOTTOM);
        hero.setPadding(dp(18), dp(compactHome ? 12 : 20), dp(18), dp(compactHome ? 12 : 20));

        TextView tag = new TextView(this);
        tag.setText("EDICAO LITE MODS (~9.9 GB) • PT-BR • SAVE 100%");
        tag.setTextColor(Color.parseColor("#34D399"));
        tag.setTextSize(compactHome ? 10 : 11);
        tag.setTypeface(null, Typeface.BOLD);
        hero.addView(tag);

        TextView title = new TextView(this);
        title.setText("GRAND THEFT AUTO V");
        title.setTextColor(Color.WHITE);
        title.setTextSize(compactHome ? 21 : 25);
        title.setTypeface(null, Typeface.BOLD);
        title.setPadding(0, dp(2), 0, dp(4));
        hero.addView(title);

        TextView desc = new TextView(this);
        desc.setText("Versao Lite otimizada para mods (-2 GB sem missoes/cutscenes), iniciando direto no Save 100% com legendas PT-BR, viaturas BR e modo Policia.");
        desc.setTextColor(Color.parseColor("#D1D5DB"));
        desc.setTextSize(compactHome ? 11.5f : 12.5f);
        hero.addView(desc);

        heroWrap.addView(hero, new FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        grid.addView(heroWrap, heroLp);

        // Right Column (2 stacked cards)
        LinearLayout rightCol = new LinearLayout(this);
        rightCol.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams rcLp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f);

        // Card 1: Status do Jogo
        LinearLayout c1 = new LinearLayout(this);
        c1.setOrientation(LinearLayout.VERTICAL);
        c1.setGravity(Gravity.BOTTOM);
        c1.setPadding(dp(14), dp(compactHome ? 10 : 14), dp(14), dp(compactHome ? 10 : 14));
        LinearLayout.LayoutParams c1Lp = new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f);
        c1Lp.bottomMargin = dp(8);

        TextView c1Title = new TextView(this);
        c1Title.setText("STATUS DO JOGO");
        c1Title.setTextColor(Color.WHITE);
        c1Title.setTextSize(compactHome ? 13.5f : 15);
        c1Title.setTypeface(null, Typeface.BOLD);
        c1.addView(c1Title);

        gameStatusValue = new TextView(this);
        gameStatusValue.setTextColor(Color.parseColor("#D1D5DB"));
        gameStatusValue.setTextSize(compactHome ? 11 : 12);
        gameStatusValue.setPadding(0, dp(3), 0, 0);
        c1.addView(gameStatusValue);
        FrameLayout c1Wrap = wrapCardWithArt("card_status.png", c1);
        c1Wrap.setOnClickListener(v -> {
            if (isGameExtracted()) launchGame();
            else startBaseDownload();
        });
        rightCol.addView(c1Wrap, c1Lp);

        // Card 2: Mods Ativos
        LinearLayout c2 = new LinearLayout(this);
        c2.setOrientation(LinearLayout.VERTICAL);
        c2.setGravity(Gravity.BOTTOM);
        c2.setPadding(dp(14), dp(compactHome ? 10 : 14), dp(14), dp(compactHome ? 10 : 14));
        LinearLayout.LayoutParams c2Lp = new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f);

        TextView c2Title = new TextView(this);
        c2Title.setText("MODS & PACKS BR");
        c2Title.setTextColor(Color.WHITE);
        c2Title.setTextSize(compactHome ? 13.5f : 15);
        c2Title.setTypeface(null, Typeface.BOLD);
        c2.addView(c2Title);

        modsStatusValue = new TextView(this);
        modsStatusValue.setTextColor(Color.parseColor("#D1D5DB"));
        modsStatusValue.setTextSize(compactHome ? 11 : 12);
        modsStatusValue.setPadding(0, dp(3), 0, 0);
        c2.addView(modsStatusValue);

        FrameLayout c2Wrap = wrapCardWithArt("card_mods.png", c2);
        c2Wrap.setOnClickListener(v -> showModsTab());
        rightCol.addView(c2Wrap, c2Lp);

        grid.addView(rightCol, rcLp);
        homeOuter.addView(grid, new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));
        contentContainer.addView(homeOuter, new FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        refreshStatusCards();
    }

    private FrameLayout wrapCardWithArt(String assetName, LinearLayout inner) {
        FrameLayout wrap = new FrameLayout(this);
        wrap.setBackground(makeCardBg(Color.parseColor("#161B22"), Color.parseColor("#262C36"), 10));
        try (InputStream is = getAssets().open(assetName)) {
            android.graphics.Bitmap bmp = android.graphics.BitmapFactory.decodeStream(is);
            if (bmp != null) {
                android.widget.ImageView iv = new android.widget.ImageView(this);
                iv.setImageBitmap(bmp);
                iv.setScaleType(android.widget.ImageView.ScaleType.FIT_CENTER);
                wrap.addView(iv, new FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
            }
        } catch (Exception ignored) {}
        View overlay = new View(this);
        overlay.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
            new int[]{Color.parseColor("#440A0D12"), Color.parseColor("#EE0A0D12")}));
        wrap.addView(overlay, new FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        wrap.addView(inner, new FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        return wrap;
    }

    private void buildDetailedInstallView() {
        ScrollView scroll = new ScrollView(this);
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(makeCardBg(Color.parseColor("#11161F"), Color.parseColor("#262C36"), 10));
        card.setPadding(dp(18), dp(14), dp(18), dp(14));

        // Header Row: Title + Overall Percentage
        LinearLayout hdr = new LinearLayout(this);
        hdr.setOrientation(LinearLayout.HORIZONTAL);
        hdr.setGravity(Gravity.CENTER_VERTICAL);
        hdr.setPadding(0, 0, 0, dp(8));

        TextView title = new TextView(this);
        title.setText("INSTALACAO DO GTA V MOBILE BR • EDICAO LITE MODS (~9.9 GB)");
        title.setTextColor(Color.WHITE);
        title.setTextSize(14);
        title.setTypeface(null, Typeface.BOLD);
        hdr.addView(title, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        dlHeaderPctView = new TextView(this);
        dlHeaderPctView.setText(overallInstallPct + "%");
        dlHeaderPctView.setTextColor(Color.parseColor("#F59E0B"));
        dlHeaderPctView.setTextSize(15);
        dlHeaderPctView.setTypeface(null, Typeface.BOLD);
        dlHeaderPctView.setBackground(makeCardBg(Color.parseColor("#1C2330"), Color.parseColor("#374151"), 12));
        dlHeaderPctView.setPadding(dp(12), dp(4), dp(12), dp(4));
        hdr.addView(dlHeaderPctView);
        card.addView(hdr);

        // Detailed horizontal progress bar + live transfer speed / ETA
        dlDetailProgressBar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        dlDetailProgressBar.setMax(100);
        dlDetailProgressBar.setProgress(overallInstallPct);
        LinearLayout.LayoutParams pbLp = new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, dp(10));
        pbLp.bottomMargin = dp(4);
        card.addView(dlDetailProgressBar, pbLp);

        dlLiveSpeedView = new TextView(this);
        dlLiveSpeedView.setText(liveTransferDetail.isEmpty() ? "Mantenha o app aberto — a tela ficara ligada automaticamente." : liveTransferDetail);
        dlLiveSpeedView.setTextColor(Color.parseColor("#93C5FD"));
        dlLiveSpeedView.setTextSize(11);
        dlLiveSpeedView.setPadding(0, 0, 0, dp(8));
        card.addView(dlLiveSpeedView);

        // 5 Step Rows
        String[] stepTitles = {
            "1. Verificando espaco livre e preparando pastas",
            "2. Baixando jogo base (7 partes • ~9.9 GB)",
            "3. Extraindo arquivos do GTA V Lite Mods",
            "4. Aplicando Save 100%, PT-BR, Config. Recomendada e limpeza",
            "5. Finalizacao e liberacao para jogar"
        };
        for (int i = 0; i < 5; i++) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setBackground(makeCardBg(Color.parseColor("#0B0F17"), Color.parseColor("#1F2937"), 6));
            row.setPadding(dp(10), dp(6), dp(10), dp(6));
            LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            rlp.bottomMargin = dp(5);

            android.widget.ImageView icon = new android.widget.ImageView(this);
            icon.setImageDrawable(UiIcons.make(this, UiIcons.PENDING, 18, Color.parseColor("#6B7280")));
            dlStepIconViews[i] = icon;
            LinearLayout.LayoutParams iclp = new LinearLayout.LayoutParams(dp(20), dp(20));
            iclp.rightMargin = dp(10);
            row.addView(icon, iclp);

            LinearLayout txtCol = new LinearLayout(this);
            txtCol.setOrientation(LinearLayout.VERTICAL);

            TextView st = new TextView(this);
            st.setText(stepTitles[i]);
            st.setTextColor(Color.WHITE);
            st.setTextSize(12);
            st.setTypeface(null, Typeface.BOLD);
            txtCol.addView(st);

            TextView sd = new TextView(this);
            sd.setTextColor(Color.parseColor("#9CA3AF"));
            sd.setTextSize(11);
            dlStepDescViews[i] = sd;
            txtCol.addView(sd);

            row.addView(txtCol, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
            card.addView(row, rlp);

            // Right under Step 2, add the 7 compact part progress chips!
            if (i == 1) {
                LinearLayout chipsRow = new LinearLayout(this);
                chipsRow.setOrientation(LinearLayout.HORIZONTAL);
                chipsRow.setPadding(dp(4), 0, dp(4), dp(6));
                for (int p = 0; p < BASE_PARTS_COUNT; p++) {
                    TextView chip = new TextView(this);
                    chip.setGravity(Gravity.CENTER);
                    chip.setTextSize(10);
                    chip.setTypeface(null, Typeface.BOLD);
                    chip.setPadding(dp(4), dp(4), dp(4), dp(4));
                    dlPartChipViews[p] = chip;
                    LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
                    if (p < BASE_PARTS_COUNT - 1) clp.rightMargin = dp(4);
                    chipsRow.addView(chip, clp);
                }
                card.addView(chipsRow);
            }
        }

        // Error Box with prominent "TENTAR NOVAMENTE" button (visible only when installHasError == true)
        LinearLayout errBox = new LinearLayout(this);
        errBox.setOrientation(LinearLayout.HORIZONTAL);
        errBox.setGravity(Gravity.CENTER_VERTICAL);
        errBox.setBackground(makeCardBg(Color.parseColor("#2A0F14"), Color.parseColor("#EF4444"), 8));
        errBox.setPadding(dp(12), dp(10), dp(12), dp(10));
        LinearLayout.LayoutParams elp = new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        elp.topMargin = dp(4);

        dlErrorTextView = new TextView(this);
        dlErrorTextView.setTextColor(Color.parseColor("#FCA5A5"));
        dlErrorTextView.setTextSize(11.5f);
        dlErrorTextView.setTypeface(null, Typeface.BOLD);
        errBox.addView(dlErrorTextView, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        Button retryInside = createActionButton("TENTAR NOVAMENTE", "#EF4444", "#FFFFFF");
        UiIcons.setLeft(retryInside, UiIcons.RETRY, 15, Color.WHITE);
        retryInside.setOnClickListener(v -> startBaseDownload());
        LinearLayout.LayoutParams rblp = new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        rblp.leftMargin = dp(10);
        errBox.addView(retryInside, rblp);

        dlErrorBox = errBox;
        card.addView(errBox, elp);

        scroll.addView(card);
        contentContainer.addView(scroll);
        updateDetailedInstallUI();
    }

    private void updateDetailedInstallUI() {
        mainHandler.post(() -> {
            if (dlHeaderPctView != null) {
                dlHeaderPctView.setText(overallInstallPct + "%");
                dlHeaderPctView.setTextColor(Color.parseColor(
                    installHasError ? "#F87171" : (installStage >= 5 ? "#34D399" : "#F59E0B")));
            }
            if (dlDetailProgressBar != null) {
                dlDetailProgressBar.setIndeterminate(false);
                dlDetailProgressBar.setProgress(Math.max(0, Math.min(100, overallInstallPct)));
            }
            if (dlLiveSpeedView != null) {
                dlLiveSpeedView.setText(liveTransferDetail.isEmpty()
                    ? "Tela mantida ligada automaticamente durante todo o processo."
                    : liveTransferDetail);
            }
            String[] descs = { step1Detail, step2Detail, step3Detail, step4Detail, step5Detail };
            for (int i = 0; i < 5; i++) {
                int stepNum = i + 1;
                if (dlStepIconViews[i] != null) {
                    if (installHasError && installStage == stepNum) {
                        dlStepIconViews[i].setImageDrawable(UiIcons.make(this, UiIcons.CLOSE, 18, Color.parseColor("#F87171")));
                    } else if (installStage > stepNum || (installStage == 5 && stepNum == 5)) {
                        dlStepIconViews[i].setImageDrawable(UiIcons.make(this, UiIcons.CHECK, 18, Color.parseColor("#34D399")));
                    } else if (installStage == stepNum) {
                        dlStepIconViews[i].setImageDrawable(UiIcons.make(this, UiIcons.RETRY, 18, Color.parseColor("#FBBF24")));
                    } else {
                        dlStepIconViews[i].setImageDrawable(UiIcons.make(this, UiIcons.PENDING, 18, Color.parseColor("#6B7280")));
                    }
                }
                if (dlStepDescViews[i] != null) {
                    dlStepDescViews[i].setText(descs[i]);
                    dlStepDescViews[i].setTextColor(Color.parseColor(
                        (installHasError && installStage == stepNum) ? "#FCA5A5"
                        : (installStage == stepNum ? "#E5E7EB" : "#9CA3AF")));
                }
            }
            for (int p = 0; p < BASE_PARTS_COUNT; p++) {
                TextView chip = dlPartChipViews[p];
                if (chip == null) continue;
                int st = partStatus[p];
                if (st == 2) {
                    chip.setText("P" + (p + 1) + " OK");
                    chip.setTextColor(Color.parseColor("#D1FAE5"));
                    chip.setBackground(makeCardBg(Color.parseColor("#065F46"), Color.parseColor("#10B981"), 5));
                } else if (st == 1) {
                    chip.setText("P" + (p + 1) + " " + partPct[p] + "%");
                    chip.setTextColor(Color.parseColor("#111827"));
                    chip.setBackground(makeCardBg(Color.parseColor("#F59E0B"), Color.parseColor("#FDE68A"), 5));
                } else if (st == 3) {
                    chip.setText("P" + (p + 1) + " ERRO");
                    chip.setTextColor(Color.WHITE);
                    chip.setBackground(makeCardBg(Color.parseColor("#991B1B"), Color.parseColor("#F87171"), 5));
                } else {
                    chip.setText("P" + (p + 1));
                    chip.setTextColor(Color.parseColor("#9CA3AF"));
                    chip.setBackground(makeCardBg(Color.parseColor("#161B22"), Color.parseColor("#30363D"), 5));
                }
            }
            if (dlErrorBox != null) {
                dlErrorBox.setVisibility(installHasError ? View.VISIBLE : View.GONE);
            }
            if (dlErrorTextView != null && installHasError) {
                dlErrorTextView.setText("Erro: " + installErrorMsg);
            }
        });
    }

    private boolean isGameExtracted() {
        File filesRoot = getExternalFilesDir(null);
        if (filesRoot == null) filesRoot = getFilesDir();
        File gameData = new File(filesRoot, "game_data/data");
        return new File(gameData, "manifest.json").exists() && new File(gameData, "bootset.json").exists();
    }

    private boolean isPartCompleted(int idx) {
        String suffix = String.format(java.util.Locale.US, "%02d", idx);
        File f = new File(installDir, "base/gtav_lite.tar.part_" + suffix);
        File ok = new File(installDir, "base/gtav_lite.tar.part_" + suffix + ".ok");
        // Accept verified .ok marker OR legacy already-downloaded parts (> 50 MB for parts 0..5, > 1 MB for last part)
        if (!f.exists()) return false;
        if (ok.exists()) return f.length() > 1024 * 1024;
        long minLegacy = (idx < BASE_PARTS_COUNT - 1) ? (50L * 1024L * 1024L) : (1024L * 1024L);
        return f.length() >= minLegacy;
    }

    private boolean areAllBasePartsDownloaded() {
        for (int i = 0; i < BASE_PARTS_COUNT; i++) {
            if (!isPartCompleted(i)) return false;
        }
        return true;
    }

    private long getTotalBaseSizeMb() {
        long total = 0;
        for (int i = 0; i < BASE_PARTS_COUNT; i++) {
            String suffix = String.format(java.util.Locale.US, "%02d", i);
            File f = new File(installDir, "base/gtav_lite.tar.part_" + suffix);
            if (f.exists()) total += f.length();
        }
        return total / (1024 * 1024);
    }

    private List<File> getSaveTargetDirs(File filesRoot) {
        List<File> dirs = new ArrayList<>();
        File ext = getExternalFilesDir(null);
        File intl = getFilesDir();
        List<File> roots = new ArrayList<>();
        if (ext != null) {
            roots.add(new File(ext, "game_data"));
            roots.add(ext);
        }
        if (intl != null) {
            roots.add(new File(intl, "game_data"));
            roots.add(intl);
        }
        if (roots.isEmpty() && filesRoot != null) {
            roots.add(new File(filesRoot, "game_data"));
            roots.add(filesRoot);
        }
        String[] profileIds = {"0F74F4C4", "DFE3B7FD", "DEFAULT", "DFE4B567"};
        for (File r : roots) {
            File base = new File(r, "saves/userdata/Documents/Rockstar Games/GTA V");
            dirs.add(base);
            dirs.add(new File(base, "Default"));
            File profRoot = new File(base, "Profiles");
            for (String pid : profileIds) {
                dirs.add(new File(profRoot, pid));
            }
            File[] existing = profRoot.listFiles();
            if (existing != null) {
                for (File d : existing) {
                    if (d.isDirectory()) dirs.add(d);
                }
            }
        }
        return dirs;
    }

    private void ensureSave100Installed(File filesRoot, boolean force) {
        try {
            List<File> targets = getSaveTargetDirs(filesRoot);
            if (!force) {
                File ext = getExternalFilesDir(null);
                File intl = getFilesDir();
                File extProf = new File(ext != null ? ext : filesRoot, "saves/userdata/Documents/Rockstar Games/GTA V/Profiles");
                File intProf = new File(intl != null ? intl : filesRoot, "saves/userdata/Documents/Rockstar Games/GTA V/Profiles");
                File gdProf = new File(filesRoot, "game_data/saves/userdata/Documents/Rockstar Games/GTA V/Profiles");
                File c1 = new File(extProf, "0F74F4C4/SGTA50015");
                File c2 = new File(extProf, "DFE3B7FD/SGTA50015");
                File c3 = new File(intProf, "0F74F4C4/SGTA50015");
                File c4 = new File(intProf, "DFE3B7FD/SGTA50015");
                File c5 = new File(gdProf, "DFE3B7FD/SGTA50015");
                if (c1.exists() && c1.length() > 100000
                        && c2.exists() && c2.length() > 100000
                        && c3.exists() && c3.length() > 100000
                        && c4.exists() && c4.length() > 100000
                        && c5.exists() && c5.length() > 100000) {
                    return;
                }
            }
            byte[] saveBytes;
            try (InputStream is = getAssets().open("save100.bin");
                 ByteArrayOutputStream bos = new ByteArrayOutputStream()) {
                byte[] buf = new byte[32768];
                int n;
                while ((n = is.read(buf)) != -1) bos.write(buf, 0, n);
                saveBytes = bos.toByteArray();
            }
            if (saveBytes.length < 10000) return;
            String[] slotNames = {"SGTA50000", "SGTA50000.bak", "SGTA50001", "SGTA50015", "SGTA50015.bak"};
            int written = 0;
            for (File dir : targets) {
                dir.mkdirs();
                for (String slot : slotNames) {
                    File out = new File(dir, slot);
                    if (force || !out.exists() || out.length() < 10000) {
                        try (FileOutputStream fos = new FileOutputStream(out)) {
                            fos.write(saveBytes);
                        }
                        written++;
                    }
                }
            }
            log("ensureSave100Installed(force=" + force + "): gravados " + written + " slots (" + saveBytes.length + " bytes)");
        } catch (Exception e) {
            log("ensureSave100Installed ERRO: " + e.getMessage());
        }
    }

    private String findActiveSaveName(File filesRoot) {
        List<File> dirs = getSaveTargetDirs(filesRoot);
        String[] checkNames = {"SGTA50015", "SGTA50000", "SGTA50001"};
        for (File d : dirs) {
            for (String sn : checkNames) {
                File f = new File(d, sn);
                if (f.exists() && f.length() > 10000) {
                    return "Save 100% ativo (" + f.getName() + " • " + (f.length() / 1024) + " KB)";
                }
            }
        }
        return "Save 100% sera instalado ao iniciar";
    }

    private void refreshStatusCards() {
        File filesRoot = getExternalFilesDir(null);
        if (filesRoot == null) filesRoot = getFilesDir();
        boolean extracted = isGameExtracted();
        boolean baseOk = extracted || areAllBasePartsDownloaded();
        if (gameStatusValue != null) {
            String saveInfo = findActiveSaveName(filesRoot);
            if (extracted) {
                gameStatusValue.setText("GTA V Lite Mods pronto!\n" + saveInfo);
            } else if (baseOk) {
                gameStatusValue.setText("Edicao Lite baixada (" + getTotalBaseSizeMb() + " MB)\nToque em JOGAR para extrair e iniciar");
            } else {
                gameStatusValue.setText("Edicao Lite Mods nao baixada (~9.9 GB)\nPT-BR + Save 100% inclusos • Toque em BAIXAR JOGO");
            }
        }
        int installedMods = 0;
        int updatesAvail = 0;
        android.content.SharedPreferences prefs = getSharedPreferences("gtav_br_mods", MODE_PRIVATE);
        for (ModItem m : modItems) {
            if (new File(installDir, "mods/" + m.filename).exists()) installedMods++;
            String iv = prefs.getString(m.id, "");
            if (!iv.isEmpty() && !iv.equals(m.version)) updatesAvail++;
        }
        if (modsStatusValue != null) {
            modsStatusValue.setText(installedMods + " de " + modItems.size() + " mods baixados"
                + (updatesAvail > 0 ? "\n" + updatesAvail + " atualizacao(oes) disponivel(is)!" : "\nToque aqui para gerenciar"));
        }
        if (btnApkUpdate != null) {
            if (apkUpdateAvailable && !remoteApkVersion.isEmpty()) {
                btnApkUpdate.setText(isUpdatingApk ? "ATUALIZANDO..." : ("ATUALIZAR APK (v" + remoteApkVersion + ")"));
                UiIcons.setLeft(btnApkUpdate, isUpdatingApk ? UiIcons.WAIT : UiIcons.UPDATE, 15, Color.parseColor("#0A0D12"));
                btnApkUpdate.setEnabled(!isUpdatingApk);
                btnApkUpdate.setVisibility(View.VISIBLE);
            } else {
                btnApkUpdate.setVisibility(View.GONE);
            }
        }
        if (btnMainAction != null) {
            if (isDownloading) {
                btnMainAction.setText("AGUARDE...");
                btnMainAction.setEnabled(false);
                btnMainAction.setBackground(makeCardBg(Color.parseColor("#374151"), Color.parseColor("#F59E0B"), 6));
                btnMainAction.setTextColor(Color.parseColor("#FBBF24"));
                UiIcons.setLeft(btnMainAction, UiIcons.WAIT, 16, Color.parseColor("#FBBF24"));
            } else if (installHasError) {
                btnMainAction.setText("TENTAR NOVAMENTE");
                btnMainAction.setEnabled(true);
                btnMainAction.setBackground(makeCardBg(Color.parseColor("#DC2626"), 0, 6));
                btnMainAction.setTextColor(Color.WHITE);
                UiIcons.setLeft(btnMainAction, UiIcons.RETRY, 16, Color.WHITE);
                btnMainAction.setOnClickListener(v -> startBaseDownload());
            } else if (extracted) {
                btnMainAction.setText("JOGAR");
                btnMainAction.setEnabled(true);
                btnMainAction.setBackground(makeCardBg(Color.parseColor("#10B981"), 0, 6));
                btnMainAction.setTextColor(Color.parseColor("#0A0D12"));
                UiIcons.setLeft(btnMainAction, UiIcons.PLAY, 16, Color.parseColor("#0A0D12"));
                btnMainAction.setOnClickListener(v -> launchGame());
            } else if (baseOk) {
                btnMainAction.setText("EXTRAIR E JOGAR");
                btnMainAction.setEnabled(true);
                btnMainAction.setBackground(makeCardBg(Color.parseColor("#10B981"), 0, 6));
                btnMainAction.setTextColor(Color.parseColor("#0A0D12"));
                UiIcons.setLeft(btnMainAction, UiIcons.PLAY, 16, Color.parseColor("#0A0D12"));
                btnMainAction.setOnClickListener(v -> startBaseDownload());
            } else {
                btnMainAction.setText("BAIXAR JOGO");
                btnMainAction.setEnabled(true);
                btnMainAction.setBackground(makeCardBg(Color.parseColor("#F59E0B"), 0, 6));
                btnMainAction.setTextColor(Color.parseColor("#111827"));
                UiIcons.setLeft(btnMainAction, UiIcons.DOWNLOAD, 16, Color.parseColor("#111827"));
                btnMainAction.setOnClickListener(v -> startBaseDownload());
            }
        }
    }

    private void log(String msg) {
        android.util.Log.d("GTAV_BR", msg);
        if (logFile == null) return;
        try (FileOutputStream fos = new FileOutputStream(logFile, true)) {
            String line = new java.text.SimpleDateFormat("HH:mm:ss", java.util.Locale.US).format(new java.util.Date())
                + " | " + msg + "\n";
            fos.write(line.getBytes("UTF-8"));
        } catch (Exception ignored) {
        }
    }

    private String readTailFile(File f, int maxChars) {
        if (f == null || !f.exists() || f.length() == 0) return "(vazio)";
        try {
            long len = f.length();
            long skip = Math.max(0, len - maxChars);
            byte[] buf = new byte[(int) (len - skip)];
            try (java.io.FileInputStream fis = new java.io.FileInputStream(f)) {
                if (skip > 0) fis.skip(skip);
                fis.read(buf);
            }
            return new String(buf, "UTF-8");
        } catch (Exception e) {
            return "Erro ao ler " + f.getName() + ": " + e.getMessage();
        }
    }

    private void showLogsDialog() {
        File root = getExternalFilesDir(null);
        if (root == null) root = getFilesDir();
        final File telFile = new File(root, "telemetry_session.log");
        final File prevTelFile = new File(root, "telemetry_prev.log");

        StringBuilder sb = new StringBuilder();
        sb.append("=== MOTOR NATIVO (muguet.log: WASM / CRASHES) ===\n");
        sb.append(GameTelemetry.extractMuguetDiagnostics(root)).append("\n");
        sb.append("=== TELEMETRIA & TRAVAMENTOS (ULTIMA SESSAO) ===\n");
        sb.append(readTailFile(telFile, 5000)).append("\n\n");
        if (prevTelFile.exists() && prevTelFile.length() > 0) {
            sb.append("=== SESSAO ANTERIOR ===\n");
            sb.append(readTailFile(prevTelFile, 2000)).append("\n\n");
        }
        sb.append("=== LOG DA LAUNCHER ===\n");
        sb.append(readTailFile(logFile, 2500));

        final String fullReport = sb.toString();
        new android.app.AlertDialog.Builder(this)
            .setTitle("Telemetria & Diagnostico (v" + CURRENT_LAUNCHER_VERSION + ")")
            .setMessage(fullReport)
            .setPositiveButton("FECHAR", null)
            .setNeutralButton("COPIAR TUDO", (d, w) -> {
                try {
                    android.content.ClipboardManager cm = (android.content.ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
                    if (cm != null) {
                        cm.setPrimaryClip(android.content.ClipData.newPlainText("GTAV_BR_Telemetry", fullReport));
                        Toast.makeText(this, "Logs e telemetria copiados! Pode colar para analise.", Toast.LENGTH_LONG).show();
                    }
                } catch (Exception ignored) {}
            })
            .setNegativeButton("LIMPAR", (d, w) -> {
                if (telFile.exists()) telFile.delete();
                if (prevTelFile.exists()) prevTelFile.delete();
                if (logFile != null && logFile.exists()) logFile.delete();
                Toast.makeText(this, "Logs limpos!", Toast.LENGTH_SHORT).show();
            })
            .show();
    }

    private void launchGame() {
        File filesRoot = getExternalFilesDir(null);
        if (filesRoot == null) filesRoot = getFilesDir();
        if (!isGameExtracted()) {
            startBaseDownload();
            return;
        }
        startGameActivity();
    }

    private int detectRecommendedHeapGb() {
        try {
            android.app.ActivityManager am = (android.app.ActivityManager) getSystemService(ACTIVITY_SERVICE);
            android.app.ActivityManager.MemoryInfo mi = new android.app.ActivityManager.MemoryInfo();
            if (am != null) {
                am.getMemoryInfo(mi);
                double ramGb = mi.totalMem / (1024.0 * 1024.0 * 1024.0);
                if (ramGb >= 10.5) return 6; // WASM32 tem limite linear de 4 GB; 6 GB e o teto seguro
                if (ramGb >= 7.2) return 5;
                if (ramGb >= 5.2) return 4;
                return 3;
            }
        } catch (Throwable ignored) {}
        return 6;
    }

    private void ensureConfigJson(File filesRoot) {
        try {
            File extCfg = new File(filesRoot, "config.json");
            File intCfg = new File(getFilesDir(), "config.json");
            JSONObject cfg = new JSONObject();
            File existing = extCfg.exists() ? extCfg : (intCfg.exists() ? intCfg : null);
            if (existing != null && existing.length() > 20) {
                try {
                    byte[] old = new byte[(int) existing.length()];
                    try (java.io.FileInputStream fis = new java.io.FileInputStream(existing)) {
                        fis.read(old);
                    }
                    cfg = new JSONObject(new String(old, "UTF-8"));
                } catch (Exception ignored) {}
            }
            cfg.put("game_folder_path", new File(filesRoot, "game_data").getAbsolutePath());
            if (!cfg.has("scale")) cfg.put("scale", 0.8);
            if (!cfg.has("drs_enabled")) cfg.put("drs_enabled", true);
            if (!cfg.has("start_mode")) cfg.put("start_mode", 1);
            int curHeap = cfg.optInt("android_heap_gb", 0);
            if (curHeap < 2) cfg.put("android_heap_gb", detectRecommendedHeapGb());
            if (!cfg.has("fps_limit")) cfg.put("fps_limit", 60);
            if (!cfg.has("fullscreen")) cfg.put("fullscreen", true);
            if (!cfg.has("mute")) cfg.put("mute", false);
            if (!cfg.has("multiplayer")) cfg.put("multiplayer", false);
            if (!cfg.has("online")) cfg.put("online", false);
            if (!cfg.has("player_name")) cfg.put("player_name", "Michael");
            if (!cfg.has("touch_sensitivity")) cfg.put("touch_sensitivity", 1);
            if (!cfg.has("phone_graphics")) cfg.put("phone_graphics", true);
            if (!cfg.has("phone_lod")) cfg.put("phone_lod", true);
            if (!cfg.has("taau_enabled")) cfg.put("taau_enabled", true);
            if (!cfg.has("cas_sharpness")) cfg.put("cas_sharpness", 0.6);
            if (!cfg.has("bc_half")) cfg.put("bc_half", false);
            JSONArray args = cfg.optJSONArray("extra_args");
            if (args == null) {
                args = new JSONArray();
                args.put("-FrameQueueLimit=2");
                args.put("-fastscriptcore");
                args.put("-nodefrag");
                args.put("-nodisplaycalibration");
                args.put("-disableDebugPadButtons");
                args.put("-disallowdebugpad");
                args.put("-noSocialClub");
                args.put("-Script_all=warning");
                args.put("-replay_all=warning");
                args.put("-nonetwork");
            }
            String[] requiredArgs = {"-noheadblend", "-disableHeadBlendCompress"};
            for (String req : requiredArgs) {
                boolean hasReq = false;
                for (int i = 0; i < args.length(); i++) {
                    if (req.equalsIgnoreCase(args.optString(i))) { hasReq = true; break; }
                }
                if (!hasReq) args.put(req);
            }
            cfg.put("extra_args", args);

            // One-time anti-crash migration (v1.0.44-br): fix configs from v1.0.40-v1.0.43 that had
            // phone_lod=false + TextureQuality=2 + LodScale=1.0, which overflowed WASM32's hard 768 MB
            // resource virtual pool and caused [w2c-trap] Out-of-bounds freeze in Physics>Timeslice 1.
            android.content.SharedPreferences brGfx = getSharedPreferences("gtav_br_gfx", MODE_PRIVATE);
            if (!brGfx.getBoolean("migrated_wasm768_v1044", false)) {
                boolean wasUnsafe = !cfg.optBoolean("phone_lod", true) || cfg.optInt("android_heap_gb", 6) > 6;
                if (wasUnsafe) {
                    cfg.put("phone_lod", true);
                    if (cfg.optInt("android_heap_gb", 6) > 6) cfg.put("android_heap_gb", 6);
                    int p = brGfx.getInt("preset", 3);
                    int texQ = Math.min(brGfx.getInt("texQ", 1), 1);
                    int shdQ = brGfx.getInt("shdQ", 2);
                    int refQ = brGfx.getInt("refQ", p >= 3 ? 2 : 1);
                    int envQ = Math.min(brGfx.getInt("envQ", 1), 1);
                    int aniso = brGfx.getInt("aniso", p >= 3 ? 16 : 8);
                    boolean ssao = brGfx.getBoolean("ssao", true);
                    double lodS = (p >= 3) ? 0.40 : (p == 2 ? 0.25 : 0.15);
                    double shdD = (p >= 3) ? 0.85 : 0.75;
                    writeGtaSettingsXml(filesRoot, texQ, shdQ, refQ, envQ, aniso, ssao, lodS, shdD);
                    getSharedPreferences("gta5_launcher_prefs", MODE_PRIVATE).edit()
                        .putBoolean("graphics_phone_lod", true)
                        .putInt("graphics_heap_gb", Math.min(cfg.optInt("android_heap_gb", 6), 6))
                        .apply();
                    brGfx.edit().putInt("texQ", texQ).putInt("envQ", envQ).apply();
                    log("ensureConfigJson: migracao anti-crash WASM 768 MB aplicada (phone_lod=true, texQ=1, lodScale=" + lodS + ")");
                }
                brGfx.edit().putBoolean("migrated_wasm768_v1044", true).apply();
            }

            byte[] data = cfg.toString(2).getBytes("UTF-8");
            try (FileOutputStream fos = new FileOutputStream(extCfg)) { fos.write(data); }
            try (FileOutputStream fos = new FileOutputStream(intCfg)) { fos.write(data); }
            log("ensureConfigJson: salvo (heap=" + cfg.optInt("android_heap_gb") + "GB) em " + intCfg.getAbsolutePath());
        } catch (Exception e) {
            log("ensureConfigJson ERRO: " + e.getMessage());
        }
    }

    private void startGameActivity() {
        try {
            File filesRoot = getExternalFilesDir(null);
            if (filesRoot == null) filesRoot = getFilesDir();
            ensureConfigJson(filesRoot);
            ensureSave100Installed(filesRoot, false);
            patchSubtitleFrontendXml(filesRoot);
            ensureDlcListAndManifest(filesRoot);
            log("startGameActivity: carregando dev.muguet.GameActivity...");
            Class<?> gameAct = Class.forName("dev.muguet.GameActivity");
            Intent launch = new Intent(this, gameAct);
            log("startGameActivity: chamando startActivity...");
            startActivity(launch);
            log("startGameActivity: startActivity OK!");
        } catch (Throwable t) {
            log("startGameActivity ERRO: " + android.util.Log.getStackTraceString(t));
            Toast.makeText(this, "Erro ao iniciar motor: " + t.getMessage(), Toast.LENGTH_LONG).show();
            statusText.setText("Erro ao iniciar motor: " + t.getMessage());
        }
    }

    private void extractAllBaseParts(File destRoot) throws Exception {
        java.util.Vector<InputStream> streams = new java.util.Vector<>();
        long totalTarBytes = 0L;
        for (int i = 0; i < BASE_PARTS_COUNT; i++) {
            String suffix = String.format(java.util.Locale.US, "%02d", i);
            File part = new File(installDir, "base/gtav_lite.tar.part_" + suffix);
            if (!part.exists()) {
                throw new Exception("Parte " + (i + 1) + " ausente para extracao");
            }
            totalTarBytes += part.length();
            streams.add(new BufferedInputStream(new java.io.FileInputStream(part)));
        }
        final long grandTotal = Math.max(1L, totalTarBytes);
        long processedBytes = 0L;
        long lastUi = 0L;

        java.io.SequenceInputStream sis = new java.io.SequenceInputStream(streams.elements());
        byte[] hdr = new byte[512];
        byte[] buf = new byte[65536];
        int count = 0;
        try {
            while (readFully(sis, hdr, 512) == 512) {
                processedBytes += 512;
                boolean allZero = true;
                for (int i = 0; i < 512; i++) {
                    if (hdr[i] != 0) { allZero = false; break; }
                }
                if (allZero) break;

                String name = parseTarString(hdr, 0, 100);
                String prefix = parseTarString(hdr, 345, 155);
                if (!prefix.isEmpty()) name = prefix + "/" + name;
                long size = parseTarOctal(hdr, 124, 12);
                byte type = hdr[156];

                File outFile = new File(destRoot, name);
                if (type == '5') {
                    outFile.mkdirs();
                } else if (type == '0' || type == 0) {
                    if (outFile.getParentFile() != null) outFile.getParentFile().mkdirs();
                    try (FileOutputStream fos = new FileOutputStream(outFile)) {
                        long rem = size;
                        while (rem > 0) {
                            int toRead = (int) Math.min(buf.length, rem);
                            int r = sis.read(buf, 0, toRead);
                            if (r <= 0) break;
                            fos.write(buf, 0, r);
                            rem -= r;
                            processedBytes += r;
                            long now = System.currentTimeMillis();
                            if (now - lastUi > 250) {
                                lastUi = now;
                                final int extPct = (int) Math.min(100L, (processedBytes * 100L) / grandTotal);
                                final int c = count;
                                final long mbDone = processedBytes / (1024L * 1024L);
                                final long mbTot = grandTotal / (1024L * 1024L);
                                final String shortName = new File(name).getName();
                                overallInstallPct = 70 + (int) (extPct * 0.25);
                                step3Detail = "Extraindo (" + extPct + "% • " + mbDone + "/" + mbTot + " MB • " + c + " arquivos)";
                                liveTransferDetail = "Extraindo: " + shortName;
                                updateDetailedInstallUI();
                                mainHandler.post(() -> {
                                    progressBar.setIndeterminate(false);
                                    progressBar.setProgress(overallInstallPct);
                                    progressLabel.setText("Etapa 3/5 • Extraindo GTA V Lite: " + extPct + "% (" + shortName + ")");
                                });
                            }
                        }
                    }
                    long pad = (512 - (size % 512)) % 512;
                    while (pad > 0) {
                        long s = sis.skip(pad);
                        if (s <= 0) break;
                        pad -= s;
                        processedBytes += s;
                    }
                    count++;
                } else {
                    long rem = size + ((512 - (size % 512)) % 512);
                    while (rem > 0) {
                        long s = sis.skip(rem);
                        if (s <= 0) break;
                        rem -= s;
                        processedBytes += s;
                    }
                }
            }
            step3Detail = "Extracao concluida (" + count + " arquivos extraidos com sucesso)";
            updateDetailedInstallUI();
        } finally {
            sis.close();
        }
    }

    private int readFully(InputStream in, byte[] b, int len) throws Exception {
        int off = 0;
        while (off < len) {
            int r = in.read(b, off, len - off);
            if (r < 0) return off;
            off += r;
        }
        return off;
    }

    private String parseTarString(byte[] hdr, int off, int len) {
        int end = off;
        while (end < off + len && hdr[end] != 0) end++;
        return new String(hdr, off, end - off);
    }

    private long parseTarOctal(byte[] hdr, int off, int len) {
        long val = 0;
        for (int i = off; i < off + len; i++) {
            byte c = hdr[i];
            if (c == 0 || c == ' ') continue;
            if (c >= '0' && c <= '7') val = (val << 3) | (c - '0');
        }
        return val;
    }

    private void showModsTab() {
        activeTab = 1;
        styleTab(tabHome, false);
        styleTab(tabMods, true);
        styleTab(tabSettings, false);
        contentContainer.removeAllViews();

        ScrollView scroll = new ScrollView(this);
        modsListLayout = new LinearLayout(this);
        modsListLayout.setOrientation(LinearLayout.VERTICAL);

        for (ModItem m : modItems) {
            LinearLayout card = new LinearLayout(this);
            card.setOrientation(LinearLayout.HORIZONTAL);
            card.setGravity(Gravity.CENTER_VERTICAL);
            card.setBackground(makeCardBg(Color.parseColor("#161B22"), Color.parseColor("#262C36"), 8));
            card.setPadding(dp(16), dp(12), dp(16), dp(12));
            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            clp.bottomMargin = dp(8);

            LinearLayout info = new LinearLayout(this);
            info.setOrientation(LinearLayout.VERTICAL);
            LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);

            TextView name = new TextView(this);
            name.setText(m.name + "  (" + m.version + " • " + m.size + ")");
            name.setTextColor(Color.WHITE);
            name.setTextSize(14);
            name.setTypeface(null, Typeface.BOLD);
            info.addView(name);

            TextView desc = new TextView(this);
            desc.setText(m.description);
            desc.setTextColor(Color.parseColor("#9CA3AF"));
            desc.setTextSize(12);
            info.addView(desc);

            card.addView(info, ilp);

            File target = new File(installDir, "mods/" + m.filename);
            boolean exists = target.exists() && target.length() > 0;
            String installedVer = getSharedPreferences("gtav_br_mods", MODE_PRIVATE).getString(m.id, "");
            boolean isInstalled = exists && !installedVer.isEmpty();
            boolean hasUpdate = isInstalled && !installedVer.equals(m.version);
            Button dlBtn = createActionButton(
                hasUpdate ? "ATUALIZAR" : (isInstalled ? "INSTALADO" : (exists ? "INSTALAR" : "BAIXAR")),
                hasUpdate ? "#F59E0B" : (isInstalled ? "#065F46" : (exists ? "#D97706" : "#2563EB")),
                hasUpdate ? "#111827" : "#FFFFFF"
            );
            UiIcons.setLeft(dlBtn,
                hasUpdate ? UiIcons.UPDATE : (isInstalled ? UiIcons.CHECK : UiIcons.DOWNLOAD),
                14, Color.parseColor(hasUpdate ? "#111827" : "#FFFFFF"));
            dlBtn.setOnClickListener(v -> downloadMod(m, dlBtn));
            card.addView(dlBtn);

            modsListLayout.addView(card, clp);
        }

        scroll.addView(modsListLayout);
        contentContainer.addView(scroll);
    }

    private JSONObject loadEngineConfig(File filesRoot) {
        JSONObject cfg = new JSONObject();
        try {
            File extCfg = new File(filesRoot, "config.json");
            File intCfg = new File(getFilesDir(), "config.json");
            File existing = extCfg.exists() ? extCfg : (intCfg.exists() ? intCfg : null);
            if (existing != null && existing.length() > 10) {
                byte[] b = new byte[(int) existing.length()];
                try (java.io.FileInputStream fis = new java.io.FileInputStream(existing)) { fis.read(b); }
                cfg = new JSONObject(new String(b, "UTF-8"));
            }
        } catch (Exception ignored) {}
        return cfg;
    }

    private void saveEngineConfig(File filesRoot, JSONObject cfg) throws Exception {
        cfg.put("game_folder_path", new File(filesRoot, "game_data").getAbsolutePath());
        byte[] bytes = cfg.toString(2).getBytes("UTF-8");
        try (FileOutputStream fos = new FileOutputStream(new File(filesRoot, "config.json"))) { fos.write(bytes); }
        try (FileOutputStream fos = new FileOutputStream(new File(getFilesDir(), "config.json"))) { fos.write(bytes); }
    }

    private void writeGtaSettingsXml(File filesRoot, int texQ, int shdQ, int refQ, int envQ, int aniso, boolean ssao, double lodScale, double shadowDist) {
        try {
            File xmlFile = new File(filesRoot, "game_data/data/x64/data/settings.xml");
            if (!xmlFile.exists()) return;
            byte[] b = new byte[(int) xmlFile.length()];
            try (java.io.FileInputStream fis = new java.io.FileInputStream(xmlFile)) { fis.read(b); }
            String xml = new String(b, "UTF-8");
            String soft = (envQ >= 2) ? "High" : (envQ == 1 ? "Medium" : "Low");
            xml = xml.replaceAll("<TextureQuality value=\"[^\"]+\" />", "<TextureQuality value=\"" + texQ + "\" />")
                     .replaceAll("<ShaderQuality value=\"[^\"]+\" />", "<ShaderQuality value=\"" + shdQ + "\" />")
                     .replaceAll("<ReflectionQuality value=\"[^\"]+\" />", "<ReflectionQuality value=\"" + refQ + "\" />")
                     .replaceAll("<Reflection_Resolution value=\"[^\"]+\" />", "<Reflection_Resolution value=\"" + refQ + "\" />")
                     .replaceAll("<WaterQuality value=\"[^\"]+\" />", "<WaterQuality value=\"" + envQ + "\" />")
                     .replaceAll("<GrassQuality value=\"[^\"]+\" />", "<GrassQuality value=\"" + Math.min(envQ, 1) + "\" />")
                     .replaceAll("<ParticleQuality value=\"[^\"]+\" />", "<ParticleQuality value=\"" + envQ + "\" />")
                     .replaceAll("<LightingQuality value=\"[^\"]+\" />", "<LightingQuality value=\"" + envQ + "\" />")
                     .replaceAll("<AnisotropicFiltering value=\"[^\"]+\" />", "<AnisotropicFiltering value=\"" + aniso + "\" />")
                     .replaceAll("<SSAO value=\"[^\"]+\" />", "<SSAO value=\"" + (ssao ? "true" : "false") + "\" />")
                     .replaceAll("<LodScale value=\"[^\"]+\" />", String.format(java.util.Locale.US, "<LodScale value=\"%.6f\" />", lodScale))
                     .replaceAll("<Shadow_Distance value=\"[^\"]+\" />", String.format(java.util.Locale.US, "<Shadow_Distance value=\"%.6f\" />", shadowDist))
                     .replaceAll("<Shadow_SoftShadows>[^<]+</Shadow_SoftShadows>", "<Shadow_SoftShadows>" + soft + "</Shadow_SoftShadows>")
                     .replaceAll("<Shadow_LongShadows value=\"[^\"]+\" />", "<Shadow_LongShadows value=\"false\" />")
                     .replaceAll("<Shadow_Headlights value=\"[^\"]+\" />", "<Shadow_Headlights value=\"" + (envQ >= 1 ? "true" : "false") + "\" />")
                     .replaceAll("<HdStreamingInFlight value=\"[^\"]+\" />", "<HdStreamingInFlight value=\"false\" />");
            byte[] outBytes = xml.getBytes("UTF-8");
            try (FileOutputStream fos = new FileOutputStream(xmlFile)) {
                fos.write(outBytes);
            }
            updateManifestEntry(filesRoot, "x64/data/settings.xml", xmlFile.length());
            // Keep saves copy in sync if present so the engine never loads stale ULTRA settings
            File[] saveXmls = {
                new File(filesRoot, "game_data/saves/userdata/Documents/Rockstar Games/GTA V/settings.xml"),
                new File(filesRoot, "saves/userdata/Documents/Rockstar Games/GTA V/settings.xml")
            };
            for (File sx : saveXmls) {
                if (sx.exists()) {
                    try (FileOutputStream fos = new FileOutputStream(sx)) { fos.write(outBytes); }
                }
            }
            log("writeGtaSettingsXml: tex=" + texQ + " shd=" + shdQ + " ref=" + refQ + " env=" + envQ + " aniso=" + aniso + " ssao=" + ssao + " lod=" + lodScale);
        } catch (Exception e) {
            log("writeGtaSettingsXml ERRO: " + e.getMessage());
        }
    }

    private void applyGraphicsPreset(int preset) {
        applyGraphicsPreset(preset, false);
    }

    private void applyGraphicsPreset(int preset, boolean silent) {
        try {
            File filesRoot = getExternalFilesDir(null);
            if (filesRoot == null) filesRoot = getFilesDir();
            ensureConfigJson(filesRoot);
            JSONObject cfg = loadEngineConfig(filesRoot);
            android.content.SharedPreferences engPrefs = getSharedPreferences("gta5_launcher_prefs", MODE_PRIVATE);
            android.content.SharedPreferences brPrefs = getSharedPreferences("gtav_br_gfx", MODE_PRIVATE);

            String name;
            double scale; boolean drs, phoneGfx, phoneLod, bcHalf, taau, ssao;
            double cas, lodScale, shadowDist;
            int fps, texQ, shdQ, refQ, envQ, aniso;

            // Keep phone_lod=true (engine native default) and texQ<=1 in presets so WASM32 resource virtual
            // never hits its hard 768 MB cap when Police BR vehicles + EUP mods are active, while keeping
            // full PC lighting (phone_graphics=false), 95-100% scale, TAAU, CAS 85%, SSAO and Aniso 16x!
            if (preset == 0) { // BAIXO (MAX FPS)
                name = "BAIXO (Max FPS)";
                scale = 0.65; drs = true; phoneGfx = true; phoneLod = true; bcHalf = true; taau = false; cas = 0.4;
                fps = 30; texQ = 0; shdQ = 0; refQ = 0; envQ = 0; aniso = 0; ssao = false; lodScale = 0.0; shadowDist = 0.4;
            } else if (preset == 1) { // MEDIO
                name = "MEDIO (Equilibrado)";
                scale = 0.80; drs = true; phoneGfx = true; phoneLod = true; bcHalf = false; taau = true; cas = 0.6;
                fps = 60; texQ = 1; shdQ = 1; refQ = 1; envQ = 0; aniso = 4; ssao = false; lodScale = 0.15; shadowDist = 0.55;
            } else if (preset == 2) { // ALTO (QUALIDADE PC ESTAVEL)
                name = "ALTO (Qualidade PC Estavel)";
                scale = 0.95; drs = false; phoneGfx = false; phoneLod = true; bcHalf = false; taau = true; cas = 0.75;
                fps = 60; texQ = 1; shdQ = 2; refQ = 1; envQ = 1; aniso = 8; ssao = true; lodScale = 0.25; shadowDist = 0.75;
            } else { // ULTRA (PC NITIDO ANTI-CRASH)
                name = "ULTRA (PC Nitido Estavel)";
                scale = 1.00; drs = false; phoneGfx = false; phoneLod = true; bcHalf = false; taau = true; cas = 0.85;
                fps = 60; texQ = 1; shdQ = 2; refQ = 2; envQ = 1; aniso = 16; ssao = true; lodScale = 0.40; shadowDist = 0.85;
            }

            cfg.put("scale", scale);
            cfg.put("drs_enabled", drs);
            cfg.put("phone_graphics", phoneGfx);
            cfg.put("phone_lod", phoneLod);
            cfg.put("bc_half", bcHalf);
            cfg.put("taau_enabled", taau);
            cfg.put("cas_sharpness", cas);
            cfg.put("fps_limit", fps);
            saveEngineConfig(filesRoot, cfg);

            writeGtaSettingsXml(filesRoot, texQ, shdQ, refQ, envQ, aniso, ssao, lodScale, shadowDist);

            engPrefs.edit()
                .putInt("graphics_fps_limit", fps)
                .putBoolean("gta5_drs_enabled", drs)
                .putBoolean("graphics_phone_graphics", phoneGfx)
                .putBoolean("graphics_phone_lod", phoneLod)
                .putBoolean("manual_bc_half", bcHalf)
                .apply();
            brPrefs.edit()
                .putInt("preset", preset)
                .putInt("texQ", texQ).putInt("shdQ", shdQ).putInt("refQ", refQ)
                .putInt("envQ", envQ).putInt("aniso", aniso).putBoolean("ssao", ssao)
                .apply();

            if (!silent) {
                Toast.makeText(this, "Preset aplicado: " + name + "!", Toast.LENGTH_LONG).show();
                showSettingsTab();
            }
        } catch (Exception e) {
            Toast.makeText(this, "Erro ao aplicar preset: " + e.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    private TextView makeSectionHeader(String text) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextColor(Color.parseColor("#60A5FA"));
        tv.setTextSize(13);
        tv.setTypeface(null, Typeface.BOLD);
        tv.setPadding(0, dp(6), 0, dp(8));
        return tv;
    }

    private void addRowButtons(LinearLayout parent, Button... btns) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setPadding(0, 0, 0, dp(8));
        for (int i = 0; i < btns.length; i++) {
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
            if (i < btns.length - 1) lp.rightMargin = dp(8);
            row.addView(btns[i], lp);
        }
        parent.addView(row);
    }

    private void showSettingsTab() {
        activeTab = 2;
        styleTab(tabHome, false);
        styleTab(tabMods, false);
        styleTab(tabSettings, true);
        contentContainer.removeAllViews();

        final File filesRoot = getExternalFilesDir(null) != null ? getExternalFilesDir(null) : getFilesDir();
        ensureConfigJson(filesRoot);
        final JSONObject cfg = loadEngineConfig(filesRoot);
        final android.content.SharedPreferences engPrefs = getSharedPreferences("gta5_launcher_prefs", MODE_PRIVATE);
        final android.content.SharedPreferences brPrefs = getSharedPreferences("gtav_br_gfx", MODE_PRIVATE);

        LinearLayout outer = new LinearLayout(this);
        outer.setOrientation(LinearLayout.VERTICAL);

        // Sub-tab navigation bar (4 clean pages!)
        LinearLayout subTabs = new LinearLayout(this);
        subTabs.setOrientation(LinearLayout.HORIZONTAL);
        subTabs.setPadding(0, 0, 0, dp(10));
        String[] subTitles = {"PRESETS", "GRAFICOS", "DESEMPENHO & HUD", "SAVES & SISTEMA"};
        int[] subIcons = {UiIcons.BOLT, UiIcons.DISPLAY, UiIcons.SLIDERS, UiIcons.STORAGE};
        for (int i = 0; i < subTitles.length; i++) {
            final int pageIdx = i;
            boolean active = (activeSettingsPage == i);
            int txtColor = Color.parseColor(active ? "#FFFFFF" : "#9CA3AF");
            Button sb = createActionButton(
                subTitles[i],
                active ? "#2563EB" : "#161B22",
                active ? "#FFFFFF" : "#9CA3AF"
            );
            UiIcons.setLeft(sb, subIcons[i], 15, txtColor);
            sb.setOnClickListener(v -> {
                activeSettingsPage = pageIdx;
                showSettingsTab();
            });
            LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
            if (i < subTitles.length - 1) slp.rightMargin = dp(8);
            subTabs.addView(sb, slp);
        }
        outer.addView(subTabs);

        ScrollView scroll = new ScrollView(this);
        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setBackground(makeCardBg(Color.parseColor("#161B22"), Color.parseColor("#262C36"), 10));
        panel.setPadding(dp(18), dp(14), dp(18), dp(16));

        if (activeSettingsPage == 0) {
            // === PAGE 0: PRESETS & AUTO ===
            android.app.ActivityManager am = (android.app.ActivityManager) getSystemService(ACTIVITY_SERVICE);
            android.app.ActivityManager.MemoryInfo mi = new android.app.ActivityManager.MemoryInfo();
            if (am != null) am.getMemoryInfo(mi);
            double ramGb = mi.totalMem / (1024.0 * 1024.0 * 1024.0);
            String chip = (Build.VERSION.SDK_INT >= 31) ? Build.SOC_MODEL : Build.HARDWARE;

            TextView devCard = new TextView(this);
            devCard.setText(String.format(java.util.Locale.US,
                "Aparelho: %s %s  •  Chip: %s  •  RAM: %.1f GB\nStatus atual: Resolucao %d%% • Modo %s • DRS %s • WASM %d GB • %d FPS",
                Build.MANUFACTURER, Build.MODEL, chip, ramGb,
                Math.round(cfg.optDouble("scale", 0.8) * 100),
                cfg.optBoolean("phone_graphics", true) ? "Mobile (Leve)" : "PC (Bonito)",
                cfg.optBoolean("drs_enabled", true) ? "Ligado" : "Desligado",
                cfg.optInt("android_heap_gb", 6),
                cfg.optInt("fps_limit", 60)));
            devCard.setTextColor(Color.parseColor("#E5E7EB"));
            devCard.setTextSize(12);
            devCard.setBackground(makeCardBg(Color.parseColor("#0D1117"), Color.parseColor("#30363D"), 8));
            devCard.setPadding(dp(14), dp(10), dp(14), dp(10));
            LinearLayout.LayoutParams dclp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            dclp.bottomMargin = dp(10);
            panel.addView(devCard, dclp);

            Button autoBtn = createActionButton("CONFIGURACAO RECOMENDADA AUTOMATICA (DETECTA SEU CELULAR)", "#10B981", "#0A0D12");
            UiIcons.setLeft(autoBtn, UiIcons.AUTO, 16, Color.parseColor("#0A0D12"));
            autoBtn.setOnClickListener(v -> applyRecommendedSettings(false));
            LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            alp.bottomMargin = dp(12);
            panel.addView(autoBtn, alp);

            panel.addView(makeSectionHeader("ESCOLHA RAPIDA DE QUALIDADE GRAFICA (1 CLIQUE)"));
            int curPreset = brPrefs.getInt("preset", -1);
            Button p0 = createActionButton("BAIXO\n(65% • Max FPS)", curPreset == 0 ? "#2563EB" : "#1F2937", "#FFFFFF");
            p0.setOnClickListener(v -> applyGraphicsPreset(0));
            Button p1 = createActionButton("MEDIO\n(80% • Equilibrado)", curPreset == 1 ? "#2563EB" : "#1F2937", "#FFFFFF");
            p1.setOnClickListener(v -> applyGraphicsPreset(1));
            Button p2 = createActionButton("ALTO\n(95% • Grafico PC)", curPreset == 2 ? "#2563EB" : "#1F2937", "#FFFFFF");
            p2.setOnClickListener(v -> applyGraphicsPreset(2));
            Button p3 = createActionButton("ULTRA\n(100% • PC Maximo)", curPreset == 3 ? "#7C3AED" : "#1F2937", "#FFFFFF");
            p3.setOnClickListener(v -> applyGraphicsPreset(3));
            addRowButtons(panel, p0, p1, p2, p3);

            TextView tip = new TextView(this);
            tip.setText("Anti-Crash WASM ativo: ALTO e ULTRA mantem graficos de PC nitidos (100% resolucao, Shaders Muito Alto, Reflexos, SSAO, TAAU, CAS 85% e Anisotropico 16x) com LOD Seguro para nunca estourar o limite interno de 768 MB do motor com mods de policia!");
            tip.setTextColor(Color.parseColor("#9CA3AF"));
            tip.setTextSize(12);
            tip.setPadding(0, dp(4), 0, 0);
            panel.addView(tip);

        } else if (activeSettingsPage == 1) {
            // === PAGE 1: GRAFICOS AVANCADOS ===
            final double[] scaleVal = { cfg.optDouble("scale", 0.9) };
            final boolean[] phoneGfxVal = { cfg.optBoolean("phone_graphics", false) };
            final boolean[] phoneLodVal = { cfg.optBoolean("phone_lod", false) };
            final boolean[] bcHalfVal = { cfg.optBoolean("bc_half", false) };
            final boolean[] drsVal = { cfg.optBoolean("drs_enabled", false) };
            final boolean[] taauVal = { cfg.optBoolean("taau_enabled", true) };
            final double[] casVal = { cfg.optDouble("cas_sharpness", 0.7) };

            final int[] texQ = { brPrefs.getInt("texQ", 2) };
            final int[] shdQ = { brPrefs.getInt("shdQ", 2) };
            final int[] refQ = { brPrefs.getInt("refQ", 1) };
            final int[] envQ = { brPrefs.getInt("envQ", 1) };
            final int[] aniso = { brPrefs.getInt("aniso", 8) };
            final boolean[] ssaoVal = { brPrefs.getBoolean("ssao", true) };
            final String[] qLbl = {"NORMAL", "ALTO", "MUITO ALTO"};

            panel.addView(makeSectionHeader("MOTOR GRAFICO & RESOLUCAO (config.json)"));

            final Button scaleBtn = createActionButton("RESOLUCAO: " + Math.round(scaleVal[0] * 100) + "%", "#1F2937", "#FFFFFF");
            scaleBtn.setOnClickListener(v -> {
                int pct = (int) Math.round(scaleVal[0] * 100);
                pct = (pct < 65) ? 75 : (pct < 80 ? 85 : (pct < 90 ? 95 : (pct < 100 ? 100 : (pct < 110 ? 115 : 60))));
                scaleVal[0] = pct / 100.0;
                scaleBtn.setText("RESOLUCAO: " + pct + "%");
            });

            final Button pcGfxBtn = createActionButton("MODO PC (BONITO): " + (!phoneGfxVal[0] ? "LIGADO" : "DESLIGADO"), !phoneGfxVal[0] ? "#065F46" : "#374151", "#FFFFFF");
            pcGfxBtn.setOnClickListener(v -> {
                phoneGfxVal[0] = !phoneGfxVal[0];
                pcGfxBtn.setText("MODO PC (BONITO): " + (!phoneGfxVal[0] ? "LIGADO" : "DESLIGADO"));
                pcGfxBtn.setBackground(makeCardBg(Color.parseColor(!phoneGfxVal[0] ? "#065F46" : "#374151"), 0, 6));
            });

            final Button lodBtn = createActionButton("LOD STREAMING: " + (phoneLodVal[0] ? "SEGURO (MODS)" : "PC MAX (PESADO)"), phoneLodVal[0] ? "#065F46" : "#991B1B", "#FFFFFF");
            lodBtn.setOnClickListener(v -> {
                phoneLodVal[0] = !phoneLodVal[0];
                lodBtn.setText("LOD STREAMING: " + (phoneLodVal[0] ? "SEGURO (MODS)" : "PC MAX (PESADO)"));
                lodBtn.setBackground(makeCardBg(Color.parseColor(phoneLodVal[0] ? "#065F46" : "#991B1B"), 0, 6));
            });
            addRowButtons(panel, scaleBtn, pcGfxBtn, lodBtn);

            final Button drsBtn = createActionButton("DRS DINAMICO: " + (drsVal[0] ? "LIGADO" : "FIXO (NITIDO)"), !drsVal[0] ? "#065F46" : "#374151", "#FFFFFF");
            drsBtn.setOnClickListener(v -> {
                drsVal[0] = !drsVal[0];
                drsBtn.setText("DRS DINAMICO: " + (drsVal[0] ? "LIGADO" : "FIXO (NITIDO)"));
                drsBtn.setBackground(makeCardBg(Color.parseColor(!drsVal[0] ? "#065F46" : "#374151"), 0, 6));
            });

            final Button taauBtn = createActionButton("ANTI-ALIASING TAAU: " + (taauVal[0] ? "LIGADO" : "DESLIGADO"), taauVal[0] ? "#065F46" : "#374151", "#FFFFFF");
            taauBtn.setOnClickListener(v -> {
                taauVal[0] = !taauVal[0];
                taauBtn.setText("ANTI-ALIASING TAAU: " + (taauVal[0] ? "LIGADO" : "DESLIGADO"));
                taauBtn.setBackground(makeCardBg(Color.parseColor(taauVal[0] ? "#065F46" : "#374151"), 0, 6));
            });

            final Button casBtn = createActionButton("NITIDEZ CAS: " + Math.round(casVal[0] * 100) + "%", "#1F2937", "#FFFFFF");
            casBtn.setOnClickListener(v -> {
                int p = (int) Math.round(casVal[0] * 100);
                p = (p < 30) ? 40 : (p < 60 ? 65 : (p < 80 ? 85 : (p < 95 ? 100 : 0)));
                casVal[0] = p / 100.0;
                casBtn.setText("NITIDEZ CAS: " + p + "%");
            });

            final Button bcBtn = createActionButton("TEXTURAS HD: " + (!bcHalfVal[0] ? "ORIGINAL" : "REDUZIDA"), !bcHalfVal[0] ? "#065F46" : "#374151", "#FFFFFF");
            bcBtn.setOnClickListener(v -> {
                bcHalfVal[0] = !bcHalfVal[0];
                bcBtn.setText("TEXTURAS HD: " + (!bcHalfVal[0] ? "ORIGINAL" : "REDUZIDA"));
                bcBtn.setBackground(makeCardBg(Color.parseColor(!bcHalfVal[0] ? "#065F46" : "#374151"), 0, 6));
            });
            addRowButtons(panel, drsBtn, taauBtn, casBtn, bcBtn);

            panel.addView(makeSectionHeader("QUALIDADE VISUAL DO GTA V (settings.xml)"));

            final Button texBtn = createActionButton("TEXTURAS: " + qLbl[texQ[0]], "#1F2937", "#FFFFFF");
            texBtn.setOnClickListener(v -> { texQ[0] = (texQ[0] + 1) % 3; texBtn.setText("TEXTURAS: " + qLbl[texQ[0]]); });

            final Button shdBtn = createActionButton("SHADERS: " + qLbl[shdQ[0]], "#1F2937", "#FFFFFF");
            shdBtn.setOnClickListener(v -> { shdQ[0] = (shdQ[0] + 1) % 3; shdBtn.setText("SHADERS: " + qLbl[shdQ[0]]); });

            final Button refBtn = createActionButton("REFLEXOS: " + qLbl[refQ[0]], "#1F2937", "#FFFFFF");
            refBtn.setOnClickListener(v -> { refQ[0] = (refQ[0] + 1) % 3; refBtn.setText("REFLEXOS: " + qLbl[refQ[0]]); });
            addRowButtons(panel, texBtn, shdBtn, refBtn);

            final Button envBtn = createActionButton("SOMBRAS / AGUA / GRAMA: " + qLbl[envQ[0]], "#1F2937", "#FFFFFF");
            envBtn.setOnClickListener(v -> { envQ[0] = (envQ[0] + 1) % 3; envBtn.setText("SOMBRAS / AGUA / GRAMA: " + qLbl[envQ[0]]); });

            final Button anisoBtn = createActionButton("ANISOTROPICO: " + (aniso[0] == 0 ? "OFF" : aniso[0] + "X"), "#1F2937", "#FFFFFF");
            anisoBtn.setOnClickListener(v -> {
                aniso[0] = (aniso[0] == 0) ? 4 : (aniso[0] == 4 ? 8 : (aniso[0] == 8 ? 16 : 0));
                anisoBtn.setText("ANISOTROPICO: " + (aniso[0] == 0 ? "OFF" : aniso[0] + "X"));
            });

            final Button ssaoBtn = createActionButton("SOMBRA SSAO: " + (ssaoVal[0] ? "LIGADO" : "DESLIGADO"), ssaoVal[0] ? "#065F46" : "#374151", "#FFFFFF");
            ssaoBtn.setOnClickListener(v -> {
                ssaoVal[0] = !ssaoVal[0];
                ssaoBtn.setText("SOMBRA SSAO: " + (ssaoVal[0] ? "LIGADO" : "DESLIGADO"));
                ssaoBtn.setBackground(makeCardBg(Color.parseColor(ssaoVal[0] ? "#065F46" : "#374151"), 0, 6));
            });
            addRowButtons(panel, envBtn, anisoBtn, ssaoBtn);

            Button saveGfxBtn = createActionButton("APLICAR & SALVAR GRAFICOS", "#10B981", "#0A0D12");
            saveGfxBtn.setOnClickListener(v -> {
                try {
                    cfg.put("scale", scaleVal[0]);
                    cfg.put("phone_graphics", phoneGfxVal[0]);
                    cfg.put("phone_lod", phoneLodVal[0]);
                    cfg.put("bc_half", bcHalfVal[0]);
                    cfg.put("drs_enabled", drsVal[0]);
                    cfg.put("taau_enabled", taauVal[0]);
                    cfg.put("cas_sharpness", casVal[0]);
                    saveEngineConfig(filesRoot, cfg);
                    double lodS = !phoneLodVal[0] ? (envQ[0] >= 2 ? 0.75 : 0.5) : (envQ[0] >= 1 ? 0.35 : 0.15);
                    double shdD = (envQ[0] >= 2) ? 0.9 : (envQ[0] == 1 ? 0.75 : 0.5);
                    writeGtaSettingsXml(filesRoot, texQ[0], shdQ[0], refQ[0], envQ[0], aniso[0], ssaoVal[0], lodS, shdD);
                    engPrefs.edit()
                        .putBoolean("gta5_drs_enabled", drsVal[0])
                        .putBoolean("graphics_phone_graphics", phoneGfxVal[0])
                        .putBoolean("graphics_phone_lod", phoneLodVal[0])
                        .putBoolean("manual_bc_half", bcHalfVal[0])
                        .apply();
                    brPrefs.edit()
                        .putInt("preset", -1)
                        .putInt("texQ", texQ[0]).putInt("shdQ", shdQ[0]).putInt("refQ", refQ[0])
                        .putInt("envQ", envQ[0]).putInt("aniso", aniso[0]).putBoolean("ssao", ssaoVal[0])
                        .apply();
                    Toast.makeText(this, "Graficos salvos em config.json e settings.xml!", Toast.LENGTH_LONG).show();
                } catch (Exception e) {
                    Toast.makeText(this, "Erro ao salvar graficos: " + e.getMessage(), Toast.LENGTH_LONG).show();
                }
            });
            panel.addView(saveGfxBtn);

        } else if (activeSettingsPage == 2) {
            // === PAGE 2: DESEMPENHO, MONITORAMENTO & CONTROLES ===
            final int[] fpsVal = { cfg.optInt("fps_limit", 60) };
            final int[] heapVal = { cfg.optInt("android_heap_gb", 6) };
            final boolean[] frameGenVal = { cfg.optBoolean("frame_generation", false) };
            final boolean[] turboVal = { engPrefs.getBoolean("snapdragon_gpu_turbo", true) };
            final boolean[] showFpsVal = { engPrefs.getBoolean("show_fps", true) };
            final boolean[] ramGraphVal = { engPrefs.getBoolean("ram_graph_enabled", false) };
            final boolean[] muteVal = { cfg.optBoolean("mute", false) };
            final int[] hudOpVal = { engPrefs.getInt("touch_hud_opacity", 95) };

            panel.addView(makeSectionHeader("FPS, MEMORIA RAM & HARDWARE"));

            final Button fpsBtn = createActionButton("META DE FPS: " + fpsVal[0] + " FPS", "#1F2937", "#FFFFFF");
            fpsBtn.setOnClickListener(v -> {
                fpsVal[0] = (fpsVal[0] == 30) ? 45 : (fpsVal[0] == 45 ? 60 : (fpsVal[0] == 60 ? 90 : (fpsVal[0] == 90 ? 120 : 30)));
                fpsBtn.setText("META DE FPS: " + fpsVal[0] + " FPS");
            });

            final Button heapBtn = createActionButton("MEMORIA WASM: " + heapVal[0] + " GB", "#1F2937", "#FFFFFF");
            heapBtn.setOnClickListener(v -> {
                heapVal[0] = (heapVal[0] >= 8) ? 3 : heapVal[0] + 1;
                heapBtn.setText("MEMORIA WASM: " + heapVal[0] + " GB");
            });

            final Button fgBtn = createActionButton("FRAME GEN: " + (frameGenVal[0] ? "LIGADO" : "DESLIGADO"), frameGenVal[0] ? "#065F46" : "#374151", "#FFFFFF");
            fgBtn.setOnClickListener(v -> {
                frameGenVal[0] = !frameGenVal[0];
                fgBtn.setText("FRAME GEN: " + (frameGenVal[0] ? "LIGADO" : "DESLIGADO"));
                fgBtn.setBackground(makeCardBg(Color.parseColor(frameGenVal[0] ? "#065F46" : "#374151"), 0, 6));
            });
            addRowButtons(panel, fpsBtn, heapBtn, fgBtn);

            panel.addView(makeSectionHeader("MONITORAMENTO, AUDIO & HUD"));

            final Button showFpsBtn = createActionButton("FPS & TEMP: " + (showFpsVal[0] ? "LIGADO" : "DESLIGADO"), showFpsVal[0] ? "#065F46" : "#374151", "#FFFFFF");
            showFpsBtn.setOnClickListener(v -> {
                showFpsVal[0] = !showFpsVal[0];
                showFpsBtn.setText("FPS & TEMP: " + (showFpsVal[0] ? "LIGADO" : "DESLIGADO"));
                showFpsBtn.setBackground(makeCardBg(Color.parseColor(showFpsVal[0] ? "#065F46" : "#374151"), 0, 6));
            });

            final Button ramBtn = createActionButton("GRAFICO RAM: " + (ramGraphVal[0] ? "LIGADO" : "DESLIGADO"), ramGraphVal[0] ? "#065F46" : "#374151", "#FFFFFF");
            ramBtn.setOnClickListener(v -> {
                ramGraphVal[0] = !ramGraphVal[0];
                ramBtn.setText("GRAFICO RAM: " + (ramGraphVal[0] ? "LIGADO" : "DESLIGADO"));
                ramBtn.setBackground(makeCardBg(Color.parseColor(ramGraphVal[0] ? "#065F46" : "#374151"), 0, 6));
            });

            final Button turboBtn = createActionButton("GPU TURBO: " + (turboVal[0] ? "LIGADO" : "DESLIGADO"), turboVal[0] ? "#065F46" : "#374151", "#FFFFFF");
            turboBtn.setOnClickListener(v -> {
                turboVal[0] = !turboVal[0];
                turboBtn.setText("GPU TURBO: " + (turboVal[0] ? "LIGADO" : "DESLIGADO"));
                turboBtn.setBackground(makeCardBg(Color.parseColor(turboVal[0] ? "#065F46" : "#374151"), 0, 6));
            });

            final Button muteBtn = createActionButton("SOM: " + (muteVal[0] ? "MUDO" : "ATIVO"), muteVal[0] ? "#7F1D1D" : "#065F46", "#FFFFFF");
            muteBtn.setOnClickListener(v -> {
                muteVal[0] = !muteVal[0];
                muteBtn.setText("SOM: " + (muteVal[0] ? "MUDO" : "ATIVO"));
                muteBtn.setBackground(makeCardBg(Color.parseColor(muteVal[0] ? "#7F1D1D" : "#065F46"), 0, 6));
            });
            addRowButtons(panel, showFpsBtn, ramBtn, turboBtn, muteBtn);

            final Button hudOpBtn = createActionButton("OPACIDADE HUD: " + hudOpVal[0] + "%", "#1F2937", "#FFFFFF");
            hudOpBtn.setOnClickListener(v -> {
                hudOpVal[0] = (hudOpVal[0] < 60) ? 75 : (hudOpVal[0] < 85 ? 90 : (hudOpVal[0] < 98 ? 100 : 50));
                hudOpBtn.setText("OPACIDADE HUD: " + hudOpVal[0] + "%");
            });

            Button hudBtn = createActionButton("EDITAR LAYOUT DOS BOTOES (HUD)", "#F59E0B", "#111827");
            hudBtn.setOnClickListener(v -> openEngineActivity("com.playgta5.launcher.controls.HudCustomizerActivity"));

            Button savePerfBtn = createActionButton("SALVAR DESEMPENHO & HUD", "#10B981", "#0A0D12");
            savePerfBtn.setOnClickListener(v -> {
                try {
                    cfg.put("fps_limit", fpsVal[0]);
                    cfg.put("android_heap_gb", heapVal[0]);
                    cfg.put("frame_generation", frameGenVal[0]);
                    cfg.put("mute", muteVal[0]);
                    saveEngineConfig(filesRoot, cfg);
                    engPrefs.edit()
                        .putInt("graphics_fps_limit", fpsVal[0])
                        .putInt("graphics_heap_gb", heapVal[0])
                        .putBoolean("graphics_frame_generation", frameGenVal[0])
                        .putBoolean("snapdragon_gpu_turbo", turboVal[0])
                        .putBoolean("show_fps", showFpsVal[0])
                        .putBoolean("ram_graph_enabled", ramGraphVal[0])
                        .putInt("touch_hud_opacity", hudOpVal[0])
                        .apply();
                    Toast.makeText(this, "Desempenho e opacidade do HUD salvos!", Toast.LENGTH_SHORT).show();
                } catch (Exception e) {
                    Toast.makeText(this, "Erro ao salvar: " + e.getMessage(), Toast.LENGTH_LONG).show();
                }
            });
            addRowButtons(panel, hudOpBtn, hudBtn, savePerfBtn);

        } else {
            // === PAGE 3: SAVES & SISTEMA ===
            panel.addView(makeSectionHeader("GERENCIAMENTO DE SAVES (100% LIBERADO)"));
            Button saveImportBtn = createActionButton("IMPORTAR SAVE (.SGTA5)", "#2563EB", "#FFFFFF");
            saveImportBtn.setOnClickListener(v -> importSaveFile());
            Button save100Btn = createActionButton("RESTAURAR SAVE 100% EMBUTIDO", "#7C3AED", "#FFFFFF");
            save100Btn.setOnClickListener(v -> {
                ensureSave100Installed(filesRoot, true);
                refreshStatusCards();
                Toast.makeText(this, "Save 100% restaurado em todos os perfis!", Toast.LENGTH_LONG).show();
            });
            addRowButtons(panel, saveImportBtn, save100Btn);

            panel.addView(makeSectionHeader("PASTA DE INSTALACAO & PERMISSOES"));
            EditText pathInput = new EditText(this);
            pathInput.setText(installDir);
            pathInput.setTextColor(Color.WHITE);
            pathInput.setTextSize(12);
            pathInput.setBackground(makeCardBg(Color.parseColor("#0D1117"), Color.parseColor("#30363D"), 6));
            pathInput.setPadding(dp(12), dp(8), dp(12), dp(8));
            LinearLayout.LayoutParams pilp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            pilp.bottomMargin = dp(8);
            panel.addView(pathInput, pilp);

            Button savePath = createActionButton("SALVAR PASTA", "#2563EB", "#FFFFFF");
            savePath.setOnClickListener(v -> {
                String p = pathInput.getText().toString().trim();
                if (!p.isEmpty()) {
                    installDir = p;
                    new File(installDir, "mods").mkdirs();
                    new File(installDir, "base").mkdirs();
                    Toast.makeText(this, "Pasta atualizada!", Toast.LENGTH_SHORT).show();
                }
            });
            Button permBtn = createActionButton("PERMISSAO ARQUIVOS", "#374151", "#FFFFFF");
            permBtn.setOnClickListener(v -> {
                if (Build.VERSION.SDK_INT >= 30 && !Environment.isExternalStorageManager()) {
                    startActivity(new Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                        Uri.parse("package:" + getPackageName())));
                } else {
                    Toast.makeText(this, "Permissao ja ativa!", Toast.LENGTH_SHORT).show();
                }
            });
            panel.addView(makeSectionHeader("ATUALIZACAO DO APLICATIVO (APK DA LAUNCHER)"));
            TextView apkStatusTv = new TextView(this);
            apkStatusTv.setText(apkUpdateAvailable
                ? ("Versao atual: v" + CURRENT_LAUNCHER_VERSION + "  •  NOVA VERSAO DISPONIVEL: v" + remoteApkVersion + "!")
                : ("Versao instalada: v" + CURRENT_LAUNCHER_VERSION + " (code " + CURRENT_VERSION_CODE + ")  •  Atualizado"));
            apkStatusTv.setTextColor(Color.parseColor(apkUpdateAvailable ? "#34D399" : "#D1D5DB"));
            apkStatusTv.setTextSize(12);
            apkStatusTv.setPadding(0, 0, 0, dp(6));
            panel.addView(apkStatusTv);

            Button checkApkBtn = createActionButton("VERIFICAR ATUALIZACAO APK", "#2563EB", "#FFFFFF");
            checkApkBtn.setOnClickListener(v -> fetchManifestAsync(true));
            Button installApkBtn = createActionButton(
                apkUpdateAvailable ? ("INSTALAR v" + remoteApkVersion) : "ATUALIZAR APK AGORA",
                apkUpdateAvailable ? "#10B981" : "#374151",
                apkUpdateAvailable ? "#0A0D12" : "#E5E7EB");
            UiIcons.setLeft(installApkBtn, UiIcons.UPDATE, 15,
                Color.parseColor(apkUpdateAvailable ? "#0A0D12" : "#E5E7EB"));
            installApkBtn.setOnClickListener(v -> {
                if (apkUpdateAvailable && !remoteApkUrl.isEmpty()) {
                    showApkUpdateDialog(true);
                } else {
                    fetchManifestAsync(true);
                }
            });
            addRowButtons(panel, checkApkBtn, installApkBtn);

            Button updateBtn = createActionButton("ATUALIZAR CATALOGO", "#059669", "#FFFFFF");
            updateBtn.setOnClickListener(v -> fetchManifestAsync(true));
            addRowButtons(panel, savePath, permBtn, updateBtn);

            TextView credits = new TextView(this);
            credits.setText("Creditos: Yran_Dev • Open Source (toque para abrir GitHub)\nhttps://github.com/Yran-Olv/GTA-V-Mobile-BR");
            credits.setTextColor(Color.parseColor("#60A5FA"));
            credits.setTextSize(12);
            credits.setPadding(0, dp(8), 0, 0);
            credits.setClickable(true);
            credits.setOnClickListener(v -> {
                try {
                    startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/Yran-Olv/GTA-V-Mobile-BR")));
                } catch (Exception ignored) {}
            });
            panel.addView(credits);
        }

        scroll.addView(panel);
        outer.addView(scroll, new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));
        contentContainer.addView(outer);
    }

    private boolean isNewerVersion(String remoteVer, int remoteCode) {
        if (remoteCode > 0) {
            return remoteCode > CURRENT_VERSION_CODE;
        }
        if (remoteVer == null || remoteVer.trim().isEmpty()) return false;
        String cleanRemote = remoteVer.replaceAll("[^0-9.]", "");
        String cleanLocal = CURRENT_LAUNCHER_VERSION.replaceAll("[^0-9.]", "");
        String[] rp = cleanRemote.split("\\.");
        String[] lp = cleanLocal.split("\\.");
        int len = Math.max(rp.length, lp.length);
        for (int i = 0; i < len; i++) {
            int r = 0, l = 0;
            try { if (i < rp.length && !rp[i].isEmpty()) r = Integer.parseInt(rp[i]); } catch (Exception ignored) {}
            try { if (i < lp.length && !lp[i].isEmpty()) l = Integer.parseInt(lp[i]); } catch (Exception ignored) {}
            if (r != l) return r > l;
        }
        return false;
    }

    private void fetchManifestAsync(final boolean manualCheck) {
        lastManifestCheckMs = System.currentTimeMillis();
        if (manualCheck) {
            Toast.makeText(this, "Verificando atualizacoes da Launcher e Mods...", Toast.LENGTH_SHORT).show();
        }
        executor.execute(() -> {
            try {
                String jsonStr = downloadText(MANIFEST_URL + "?t=" + System.currentTimeMillis());
                JSONObject root = new JSONObject(jsonStr);

                final String rVer = root.optString("launcher_version", "").trim();
                final int rCode = root.optInt("launcher_version_code", 0);
                String rUrl = root.optString("launcher_apk_url", "").trim();
                if (rUrl.isEmpty() && !rVer.isEmpty()) {
                    String numericVer = rVer.replace("-br", "");
                    rUrl = "https://huggingface.co/datasets/yranolv/GTA-V-Mobile-BR/resolve/main/apk/GTA_5_Launcher_v" + numericVer + ".apk";
                }
                final String finalApkUrl = rUrl;
                final String rChangelog = root.optString("launcher_changelog",
                    "Melhorias de desempenho, estabilidade e novos recursos na Launcher BR.");
                final boolean hasApkUpdate = !finalApkUrl.isEmpty() && isNewerVersion(rVer, rCode);

                JSONArray arr = root.optJSONArray("mods");
                final List<ModItem> parsed = new ArrayList<>();
                if (arr != null && arr.length() > 0) {
                    for (int i = 0; i < arr.length(); i++) {
                        JSONObject o = arr.getJSONObject(i);
                        String url = o.optString("download_url", "");
                        String fn = url.substring(url.lastIndexOf('/') + 1);
                        String sz = o.optString("size", "");
                        if (sz.isEmpty() && o.has("size_mb")) {
                            sz = o.optDouble("size_mb", 0) + " MB";
                        }
                        parsed.add(new ModItem(
                            o.optString("id", "mod_" + i),
                            o.optString("name", "Mod"),
                            o.optString("version", "1.0"),
                            sz,
                            o.optString("description", ""),
                            url,
                            fn
                        ));
                    }
                }
                mainHandler.post(() -> {
                    if (!parsed.isEmpty()) {
                        modItems.clear();
                        modItems.addAll(parsed);
                    }
                    boolean bannerChanged = (apkUpdateAvailable != hasApkUpdate)
                        || (hasApkUpdate && !rVer.equals(remoteApkVersion));
                    remoteApkVersion = rVer;
                    remoteApkVersionCode = rCode;
                    remoteApkUrl = finalApkUrl;
                    remoteApkChangelog = rChangelog;
                    apkUpdateAvailable = hasApkUpdate;

                    refreshStatusCards();
                    if (activeTab == 0 && !isDownloading && !installHasError && (bannerChanged || hasApkUpdate)) {
                        showHomeTab();
                    } else if (activeTab == 2 && activeSettingsPage == 3) {
                        showSettingsTab();
                    }

                    if (hasApkUpdate) {
                        statusText.setText("Nova versao da Launcher disponivel: v" + rVer + " • Toque em ATUALIZAR APK");
                        if (manualCheck) {
                            showApkUpdateDialog(true);
                        } else if (introFinished && !updatePromptShownThisSession) {
                            showApkUpdateDialog(false);
                        } else {
                            pendingUpdateDialog = true;
                        }
                    } else {
                        statusText.setText("Catalogo sincronizado (" + modItems.size() + " mods) • Launcher v" + CURRENT_LAUNCHER_VERSION + " atualizada");
                        if (manualCheck) {
                            Toast.makeText(this, "Voce ja esta na versao mais recente (v" + CURRENT_LAUNCHER_VERSION + ")!", Toast.LENGTH_LONG).show();
                        }
                    }
                });
            } catch (Exception e) {
                log("fetchManifestAsync ERRO: " + e.getMessage());
                if (manualCheck) {
                    mainHandler.post(() -> Toast.makeText(this,
                        "Nao foi possivel verificar atualizacoes: " + e.getMessage(), Toast.LENGTH_LONG).show());
                }
            }
        });
    }

    private void showApkUpdateDialog(boolean manualTrigger) {
        if (!apkUpdateAvailable || remoteApkUrl.isEmpty()) {
            if (manualTrigger) {
                Toast.makeText(this, "Launcher ja esta atualizada (v" + CURRENT_LAUNCHER_VERSION + ")!", Toast.LENGTH_SHORT).show();
            }
            return;
        }
        updatePromptShownThisSession = true;
        String msg = "Uma nova versao do GTA 5 Launcher BR esta disponivel!\n\n"
            + "• Versao instalada: v" + CURRENT_LAUNCHER_VERSION + "\n"
            + "• Nova versao: v" + remoteApkVersion + "\n\n"
            + "Novidades:\n" + remoteApkChangelog + "\n\n"
            + "Deseja baixar e instalar a atualizacao agora pela propria launcher?";
        new android.app.AlertDialog.Builder(this)
            .setTitle("Atualizacao da Launcher Disponivel")
            .setIcon(UiIcons.make(this, UiIcons.UPDATE, 22, Color.parseColor("#10B981")))
            .setMessage(msg)
            .setPositiveButton("ATUALIZAR AGORA", (d, w) -> startApkUpdateDownload())
            .setNegativeButton("DEPOIS", null)
            .show();
    }

    private void startApkUpdateDownload() {
        if (isUpdatingApk || isDownloading) {
            Toast.makeText(this, "Aguarde a operacao atual terminar.", Toast.LENGTH_SHORT).show();
            return;
        }
        if (remoteApkUrl.isEmpty()) {
            Toast.makeText(this, "URL de atualizacao indisponivel.", Toast.LENGTH_SHORT).show();
            return;
        }
        if (Build.VERSION.SDK_INT >= 26 && !getPackageManager().canRequestPackageInstalls()) {
            pendingApkDownloadAfterPerm = true;
            new android.app.AlertDialog.Builder(this)
                .setTitle("Permissao para Instalar Atualizacao")
                .setMessage("Ative 'Permitir desta fonte' para que a launcher possa instalar a nova versao do APK automaticamente.")
                .setPositiveButton("ABRIR PERMISSAO", (d, w) -> {
                    try {
                        Intent permIntent = new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                            Uri.parse("package:" + getPackageName()));
                        startActivity(permIntent);
                    } catch (Exception e) {
                        Toast.makeText(this, "Ative 'Fontes desconhecidas' nas configuracoes do Android.", Toast.LENGTH_LONG).show();
                    }
                })
                .setNegativeButton("CANCELAR", (d, w) -> pendingApkDownloadAfterPerm = false)
                .show();
            return;
        }

        isUpdatingApk = true;
        refreshStatusCards();
        progressBar.setVisibility(View.VISIBLE);
        progressBar.setIndeterminate(false);
        progressBar.setProgress(0);
        progressLabel.setVisibility(View.VISIBLE);
        progressLabel.setText("Baixando atualizacao APK v" + remoteApkVersion + "...");
        statusText.setText("Baixando nova versao da launcher (v" + remoteApkVersion + ")...");
        acquireDownloadWakeLock();

        executor.execute(() -> {
            try {
                File filesRoot = getExternalFilesDir(null);
                if (filesRoot == null) filesRoot = getFilesDir();
                File updatesDir = new File(filesRoot, "updates");
                updatesDir.mkdirs();
                File apkDest = new File(updatesDir, "GTA_5_Launcher_v" + remoteApkVersion + ".apk");

                downloadWithProgress(remoteApkUrl, apkDest, "Atualizacao APK v" + remoteApkVersion, -1);

                // Validate APK ZIP header ("PK") and reasonable size (> 500 KB)
                if (!apkDest.exists() || apkDest.length() < 512 * 1024) {
                    throw new Exception("Arquivo APK incompleto ou corrompido");
                }
                byte[] magic = new byte[2];
                try (java.io.FileInputStream fis = new java.io.FileInputStream(apkDest)) {
                    if (fis.read(magic) != 2 || magic[0] != 'P' || magic[1] != 'K') {
                        throw new Exception("Arquivo baixado nao e um APK valido");
                    }
                }

                mainHandler.post(() -> {
                    isUpdatingApk = false;
                    progressBar.setVisibility(View.GONE);
                    progressLabel.setVisibility(View.GONE);
                    statusText.setText("APK v" + remoteApkVersion + " baixado! Abrindo instalador...");
                    refreshStatusCards();
                    installDownloadedApk(apkDest);
                });
            } catch (Exception e) {
                log("startApkUpdateDownload ERRO: " + e.getMessage());
                mainHandler.post(() -> {
                    isUpdatingApk = false;
                    progressBar.setVisibility(View.GONE);
                    progressLabel.setVisibility(View.GONE);
                    statusText.setText("Erro ao baixar APK: " + e.getMessage());
                    refreshStatusCards();
                    new android.app.AlertDialog.Builder(this)
                        .setTitle("Erro na Atualizacao do APK")
                        .setMessage("Falha ao baixar v" + remoteApkVersion + ":\n" + e.getMessage())
                        .setPositiveButton("TENTAR NOVAMENTE", (d, w) -> startApkUpdateDownload())
                        .setNegativeButton("FECHAR", null)
                        .show();
                });
            } finally {
                releaseDownloadWakeLock();
            }
        });
    }

    private void installDownloadedApk(File apkFile) {
        try {
            if (Build.VERSION.SDK_INT >= 26 && !getPackageManager().canRequestPackageInstalls()) {
                pendingApkInstallFile = apkFile;
                Intent permIntent = new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    Uri.parse("package:" + getPackageName()));
                startActivity(permIntent);
                Toast.makeText(this, "Ative 'Permitir desta fonte' para concluir a instalacao.", Toast.LENGTH_LONG).show();
                return;
            }
            Uri apkUri;
            if (Build.VERSION.SDK_INT >= 24) {
                apkUri = ApkUpdateProvider.uriForApk(apkFile);
            } else {
                apkUri = Uri.fromFile(apkFile);
            }
            Intent install = new Intent(Intent.ACTION_VIEW);
            install.setDataAndType(apkUri, "application/vnd.android.package-archive");
            install.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(install);
            log("installDownloadedApk: instalador aberto via ApkUpdateProvider para " + apkFile.getAbsolutePath());
        } catch (Throwable t) {
            log("installDownloadedApk ERRO: " + android.util.Log.getStackTraceString(t));
            Toast.makeText(this, "Erro ao abrir instalador do APK: " + t.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    private long getFreeStorageBytes(File dir) {
        try {
            File target = dir;
            while (target != null && !target.exists()) target = target.getParentFile();
            if (target == null) target = Environment.getDataDirectory();
            StatFs sf = new StatFs(target.getAbsolutePath());
            return sf.getAvailableBytes();
        } catch (Throwable ignored) {
            return -1L;
        }
    }

    private void startBaseDownload() {
        if (isDownloading) {
            Toast.makeText(this, "Instalacao ja esta em andamento, aguarde...", Toast.LENGTH_SHORT).show();
            return;
        }
        isDownloading = true;
        installHasError = false;
        installErrorMsg = "";
        failedPartIndex = -1;
        installStage = 1;
        overallInstallPct = 2;
        step1Detail = "Verificando armazenamento livre e preparando pastas...";
        step2Detail = "Verificando partes ja baixadas...";
        step3Detail = "Aguardando termino do download";
        step4Detail = "Save 100%, PT-BR e Config. Recomendada";
        step5Detail = "Aguardando conclusao";
        liveTransferDetail = "Preparando instalacao (a tela ficara ligada automaticamente)...";

        for (int i = 0; i < BASE_PARTS_COUNT; i++) {
            boolean ok = isPartCompleted(i);
            partStatus[i] = ok ? 2 : 0;
            partPct[i] = ok ? 100 : 0;
        }

        progressBar.setVisibility(View.VISIBLE);
        progressBar.setIndeterminate(false);
        progressBar.setProgress(2);
        progressLabel.setVisibility(View.VISIBLE);
        progressLabel.setText("Etapa 1/5 • Verificando espaco e preparando pastas...");
        statusText.setText("Instalando GTA V Lite Mods • Aguarde...");
        refreshStatusCards();
        showHomeTab();
        acquireDownloadWakeLock();

        executor.execute(() -> {
            final File filesRoot = getExternalFilesDir(null) != null ? getExternalFilesDir(null) : getFilesDir();
            try {
                // === ETAPA 1: Verificando espaco livre e preparando pastas ===
                File baseDir = new File(installDir, "base");
                baseDir.mkdirs();
                new File(installDir, "mods").mkdirs();

                long freeBytes = getFreeStorageBytes(filesRoot);
                double freeGb = freeBytes > 0 ? (freeBytes / (1024.0 * 1024.0 * 1024.0)) : -1.0;
                boolean alreadyExtracted = isGameExtracted();
                boolean allDownloaded = areAllBasePartsDownloaded();
                double minNeededGb = alreadyExtracted ? 0.5 : (allDownloaded ? 10.5 : 19.5);
                if (freeGb > 0 && freeGb < minNeededGb) {
                    throw new Exception(String.format(java.util.Locale.US,
                        "Espaco insuficiente: %.1f GB livres (necessario ~%.0f GB livres para baixar e extrair). Libere espaco e toque em TENTAR NOVAMENTE.",
                        freeGb, minNeededGb));
                }
                step1Detail = (freeGb > 0)
                    ? String.format(java.util.Locale.US, "%.1f GB livres disponiveis • Pastas prontas", freeGb)
                    : "Pastas preparadas com sucesso";
                overallInstallPct = 5;
                updateDetailedInstallUI();

                // === ETAPA 2: Baixando as 7 partes do GTA V Lite Mods (~9.9 GB) ===
                if (!alreadyExtracted) {
                    installStage = 2;
                    int doneParts = 0;
                    for (int i = 0; i < BASE_PARTS_COUNT; i++) {
                        if (isPartCompleted(i)) {
                            partStatus[i] = 2;
                            partPct[i] = 100;
                            doneParts++;
                        }
                    }
                    overallInstallPct = 5 + (int) ((doneParts / (double) BASE_PARTS_COUNT) * 65.0);
                    step2Detail = doneParts + " de " + BASE_PARTS_COUNT + " partes prontas";
                    updateDetailedInstallUI();

                    for (int i = 0; i < BASE_PARTS_COUNT; i++) {
                        if (isPartCompleted(i)) {
                            partStatus[i] = 2;
                            partPct[i] = 100;
                            continue;
                        }
                        String suffix = String.format(java.util.Locale.US, "%02d", i);
                        File dest = new File(baseDir, "gtav_lite.tar.part_" + suffix);
                        File okMarker = new File(baseDir, "gtav_lite.tar.part_" + suffix + ".ok");
                        partStatus[i] = 1;
                        partPct[i] = 0;
                        step2Detail = "Conectando ao servidor — Parte " + (i + 1) + " de " + BASE_PARTS_COUNT + "...";
                        updateDetailedInstallUI();

                        Exception lastErr = null;
                        boolean partOk = false;
                        for (int attempt = 1; attempt <= 3; attempt++) {
                            try {
                                if (attempt > 1) {
                                    final int att = attempt;
                                    final int pNum = i + 1;
                                    step2Detail = "Reconectando Parte " + pNum + "/" + BASE_PARTS_COUNT + " (tentativa " + att + "/3)...";
                                    liveTransferDetail = "Oscilacao de rede detectada — retomando automaticamente...";
                                    updateDetailedInstallUI();
                                    Thread.sleep(2500L);
                                }
                                downloadWithProgress(
                                    BASE_URL_PREFIX + suffix,
                                    dest,
                                    "Parte " + (i + 1) + "/" + BASE_PARTS_COUNT,
                                    i
                                );
                                try (FileOutputStream fos = new FileOutputStream(okMarker)) {
                                    fos.write(("ok:" + dest.length()).getBytes("UTF-8"));
                                }
                                partOk = true;
                                break;
                            } catch (Exception ex) {
                                lastErr = ex;
                                log("Parte " + (i + 1) + " tentativa " + attempt + " falhou: " + ex.getMessage());
                            }
                        }
                        if (!partOk) {
                            failedPartIndex = i;
                            partStatus[i] = 3;
                            String reason = (lastErr != null && lastErr.getMessage() != null) ? lastErr.getMessage() : "Falha na conexao";
                            throw new Exception("Falha ao baixar Parte " + (i + 1) + "/" + BASE_PARTS_COUNT
                                + " (" + reason + "). As partes anteriores foram salvas — toque em TENTAR NOVAMENTE para continuar de onde parou.");
                        }
                        partStatus[i] = 2;
                        partPct[i] = 100;
                        overallInstallPct = 5 + (int) (((i + 1) / (double) BASE_PARTS_COUNT) * 65.0);
                        step2Detail = (i + 1) + " de " + BASE_PARTS_COUNT + " partes concluidas!";
                        updateDetailedInstallUI();
                    }
                    step2Detail = "Todas as 7 partes baixadas e verificadas (~" + getTotalBaseSizeMb() + " MB)";
                    updateDetailedInstallUI();

                    // === ETAPA 3: Extraindo GTA V Lite Mods ===
                    installStage = 3;
                    overallInstallPct = 70;
                    step3Detail = "Iniciando extracao dos arquivos do GTA V...";
                    liveTransferDetail = "Extraindo pacotes RPF — nao feche o app...";
                    updateDetailedInstallUI();
                    log("startBaseDownload: iniciando extracao...");
                    extractAllBaseParts(filesRoot);

                    // === ETAPA 4: Limpeza + Save 100% + PT-BR + Config Recomendada ===
                    installStage = 4;
                    overallInstallPct = 96;
                    step4Detail = "Removendo partes .tar temporarias e configurando jogo...";
                    liveTransferDetail = "Liberando ~10 GB de arquivos temporarios...";
                    updateDetailedInstallUI();

                    for (int i = 0; i < BASE_PARTS_COUNT; i++) {
                        String suffix = String.format(java.util.Locale.US, "%02d", i);
                        new File(baseDir, "gtav_lite.tar.part_" + suffix).delete();
                        new File(baseDir, "gtav_lite.tar.part_" + suffix + ".ok").delete();
                        new File(baseDir, "gtav_lite.tar.part_" + suffix + ".tmp").delete();
                    }
                } else {
                    step2Detail = "Arquivos base ja estavam instalados";
                    step3Detail = "Extracao ja concluida anteriormente";
                    installStage = 4;
                }

                ensureConfigJson(filesRoot);
                ensureSave100Installed(filesRoot, true);
                patchSubtitleFrontendXml(filesRoot);
                ensureDlcListAndManifest(filesRoot);

                // Re-apply device recommended settings.xml now that game_data/data/x64/data/settings.xml exists
                android.content.SharedPreferences brGfx = getSharedPreferences("gtav_br_gfx", MODE_PRIVATE);
                int savedPreset = brGfx.getInt("preset", -1);
                if (savedPreset >= 0) {
                    int texQ = brGfx.getInt("texQ", 1);
                    int shdQ = brGfx.getInt("shdQ", 1);
                    int refQ = brGfx.getInt("refQ", 1);
                    int envQ = brGfx.getInt("envQ", 0);
                    int aniso = brGfx.getInt("aniso", 4);
                    boolean ssao = brGfx.getBoolean("ssao", false);
                    double lodS = (savedPreset >= 3) ? 0.40 : (savedPreset == 2 ? 0.25 : (savedPreset == 1 ? 0.15 : 0.0));
                    double shdD = (savedPreset >= 3) ? 0.85 : (savedPreset == 2 ? 0.75 : (savedPreset == 1 ? 0.55 : 0.4));
                    writeGtaSettingsXml(filesRoot, texQ, shdQ, refQ, envQ, aniso, ssao, lodS, shdD);
                }

                step4Detail = "Save 100%, PT-BR e configuracoes do aparelho aplicados!";
                installStage = 5;
                overallInstallPct = 100;
                step5Detail = "GTA V Mobile BR instalado com sucesso! Toque em JOGAR.";
                liveTransferDetail = "Instalacao 100% concluida!";
                updateDetailedInstallUI();

                mainHandler.post(() -> {
                    isDownloading = false;
                    installHasError = false;
                    progressBar.setVisibility(View.GONE);
                    progressLabel.setVisibility(View.GONE);
                    statusText.setText("GTA V Lite Mods pronto para jogar!");
                    Toast.makeText(this, "GTA V instalado com sucesso! Toque em JOGAR.", Toast.LENGTH_LONG).show();
                    // Return to normal Home cards after short celebration moment
                    mainHandler.postDelayed(() -> {
                        if (!isDownloading && !installHasError) {
                            installStage = 0;
                            if (activeTab == 0) showHomeTab();
                            else refreshStatusCards();
                        }
                    }, 1800);
                    refreshStatusCards();
                });
            } catch (Exception e) {
                log("startBaseDownload ERRO (stage=" + installStage + "): " + android.util.Log.getStackTraceString(e));
                final String errText = (e.getMessage() != null && !e.getMessage().isEmpty())
                    ? e.getMessage() : "Erro desconhecido na instalacao";
                mainHandler.post(() -> {
                    isDownloading = false;
                    installHasError = true;
                    installErrorMsg = errText;
                    liveTransferDetail = "Instalacao pausada por erro. Toque em TENTAR NOVAMENTE.";
                    progressBar.setVisibility(View.GONE);
                    progressLabel.setVisibility(View.GONE);
                    statusText.setText("Erro na Etapa " + installStage + ": toque em TENTAR NOVAMENTE");
                    updateDetailedInstallUI();
                    refreshStatusCards();
                });
            } finally {
                releaseDownloadWakeLock();
            }
        });
    }

    private void downloadMod(ModItem m, Button btn) {
        if (isDownloading || isUpdatingApk) {
            Toast.makeText(this, "Aguarde o download atual terminar.", Toast.LENGTH_SHORT).show();
            return;
        }
        isDownloading = true;
        progressBar.setVisibility(View.VISIBLE);
        progressLabel.setVisibility(View.VISIBLE);
        btn.setEnabled(false);
        btn.setText("AGUARDE...");
        refreshStatusCards();
        acquireDownloadWakeLock();

        executor.execute(() -> {
            try {
                File modsDir = new File(installDir, "mods");
                modsDir.mkdirs();
                File modDest = new File(modsDir, m.filename);
                String prevVer = getSharedPreferences("gtav_br_mods", MODE_PRIVATE).getString(m.id, "");
                boolean needsDownload = !modDest.exists() || modDest.length() == 0
                    || (!prevVer.isEmpty() && !prevVer.equals(m.version));
                if (needsDownload) {
                    downloadWithProgress(m.url, modDest, m.name, -1);
                }
                mainHandler.post(() -> progressLabel.setText("Instalando " + m.name + "..."));
                installModFile(m, modDest);
                mainHandler.post(() -> {
                    isDownloading = false;
                    btn.setEnabled(true);
                    btn.setText("INSTALADO");
                    UiIcons.setLeft(btn, UiIcons.CHECK, 14, Color.WHITE);
                    btn.setBackground(makeCardBg(Color.parseColor("#065F46"), 0, 6));
                    progressBar.setVisibility(View.GONE);
                    progressLabel.setVisibility(View.GONE);
                    statusText.setText(m.name + " baixado e instalado!");
                    refreshStatusCards();
                });
            } catch (Exception e) {
                mainHandler.post(() -> {
                    isDownloading = false;
                    btn.setEnabled(true);
                    btn.setText("TENTAR NOVAMENTE");
                    btn.setBackground(makeCardBg(Color.parseColor("#DC2626"), 0, 6));
                    progressBar.setVisibility(View.GONE);
                    progressLabel.setVisibility(View.GONE);
                    statusText.setText("Erro ao baixar " + m.name + ": " + e.getMessage());
                    refreshStatusCards();
                });
            } finally {
                releaseDownloadWakeLock();
            }
        });
    }

    private HttpURLConnection openFollowingRedirects(String urlStr, long rangeStart) throws Exception {
        String current = urlStr;
        for (int i = 0; i < 8; i++) {
            HttpURLConnection conn = (HttpURLConnection) new URL(current).openConnection();
            conn.setInstanceFollowRedirects(false);
            conn.setConnectTimeout(20000);
            conn.setReadTimeout(45000);
            conn.setRequestProperty("User-Agent", "GTA-V-Mobile-BR-Launcher/" + CURRENT_LAUNCHER_VERSION);
            if (rangeStart > 0) {
                conn.setRequestProperty("Range", "bytes=" + rangeStart + "-");
            }
            int code = conn.getResponseCode();
            if (code == 301 || code == 302 || code == 303 || code == 307 || code == 308) {
                String loc = conn.getHeaderField("Location");
                conn.disconnect();
                if (loc == null) throw new Exception("Redirect sem Location");
                current = new URL(new URL(current), loc).toString();
                continue;
            }
            if (code == 416 && rangeStart > 0) {
                // Check if Content-Range says file is ALREADY 100% downloaded (bytes */TOTAL == rangeStart)
                String cr = conn.getHeaderField("Content-Range");
                if (cr != null && cr.contains("/")) {
                    try {
                        long fullLen = Long.parseLong(cr.substring(cr.lastIndexOf('/') + 1).trim());
                        if (fullLen > 0 && rangeStart == fullLen) {
                            return conn; // Caller sees 416 + matching length -> skips re-download!
                        }
                    } catch (Exception ignored) {}
                }
                conn.disconnect();
                return openFollowingRedirects(urlStr, 0);
            }
            if (code >= 400) {
                conn.disconnect();
                throw new Exception("HTTP " + code);
            }
            return conn;
        }
        throw new Exception("Muitos redirects");
    }

    private String downloadText(String urlStr) throws Exception {
        HttpURLConnection conn = openFollowingRedirects(urlStr, 0);
        try (InputStream in = new BufferedInputStream(conn.getInputStream());
             ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) != -1) out.write(buf, 0, n);
            return out.toString("UTF-8");
        } finally {
            conn.disconnect();
        }
    }

    private void downloadWithProgress(String urlStr, File dest, String label, final int partIndex) throws Exception {
        if (dest.getParentFile() != null) dest.getParentFile().mkdirs();
        File tmp = new File(dest.getAbsolutePath() + ".tmp");
        long existingLen = (tmp.exists() && tmp.length() > 0) ? tmp.length() : 0L;

        HttpURLConnection conn = openFollowingRedirects(urlStr, existingLen);
        int code = conn.getResponseCode();
        if (code == 416 && existingLen > 0) {
            // File in .tmp is ALREADY 100% complete! Just finalize without re-downloading.
            conn.disconnect();
            finalizeDownloadedTemp(tmp, dest);
            return;
        }
        boolean resumed = (code == 206 && existingLen > 0);
        long contentLen = conn.getContentLengthLong();
        long total = (contentLen > 0) ? (resumed ? existingLen + contentLen : contentLen) : -1L;
        long downloaded = resumed ? existingLen : 0L;
        long startDownloaded = downloaded;
        long startMs = System.currentTimeMillis();

        try (InputStream in = new BufferedInputStream(conn.getInputStream(), 65536);
             FileOutputStream out = new FileOutputStream(tmp, resumed)) {
            byte[] buf = new byte[65536];
            int n;
            long lastUi = 0;
            while ((n = in.read(buf)) != -1) {
                out.write(buf, 0, n);
                downloaded += n;
                long now = System.currentTimeMillis();
                if (now - lastUi > 180) {
                    lastUi = now;
                    final long dl = downloaded;
                    final int pct = total > 0 ? (int) Math.min(100L, (dl * 100L) / total) : 0;
                    double elapsedSec = Math.max(0.25, (now - startMs) / 1000.0);
                    double speedMbSec = ((dl - startDownloaded) / (1024.0 * 1024.0)) / elapsedSec;
                    String etaStr = "";
                    if (total > 0 && speedMbSec > 0.05) {
                        double remMb = Math.max(0.0, (total - dl) / (1024.0 * 1024.0));
                        long remSec = (long) (remMb / speedMbSec);
                        etaStr = remSec >= 60
                            ? String.format(java.util.Locale.US, " • ~%dm%02ds", remSec / 60, remSec % 60)
                            : String.format(java.util.Locale.US, " • ~%ds", remSec);
                    }
                    final String speedTxt = String.format(java.util.Locale.US, "%.1f MB/s%s", speedMbSec, etaStr);

                    if (partIndex >= 0 && partIndex < BASE_PARTS_COUNT) {
                        partPct[partIndex] = pct;
                        double partsProgress = (partIndex + (pct / 100.0)) / (double) BASE_PARTS_COUNT;
                        overallInstallPct = 5 + (int) (partsProgress * 65.0);
                        step2Detail = label + ": " + (dl / (1024 * 1024)) + " / "
                            + (total > 0 ? (total / (1024 * 1024)) : "?") + " MB (" + pct + "%)";
                        liveTransferDetail = "Velocidade: " + speedTxt
                            + (resumed ? " • Retomado" : "") + " • Tela mantida ligada";
                        updateDetailedInstallUI();
                    }

                    mainHandler.post(() -> {
                        progressBar.setIndeterminate(total <= 0);
                        if (partIndex >= 0) {
                            progressBar.setProgress(overallInstallPct);
                        } else if (total > 0) {
                            progressBar.setProgress(pct);
                        }
                        progressLabel.setText("Baixando " + label + ": " + (dl / (1024 * 1024)) + " MB"
                            + (total > 0 ? " / " + (total / (1024 * 1024)) + " MB (" + pct + "%)" : "")
                            + " • " + speedTxt);
                    });
                }
            }
            out.flush();
            try { out.getFD().sync(); } catch (Throwable ignored) {}
        } finally {
            conn.disconnect();
        }
        if (total > 0 && tmp.length() < total) {
            throw new Exception("Download interrompido antes do fim (" + (tmp.length() / (1024 * 1024))
                + "/" + (total / (1024 * 1024)) + " MB)");
        }
        finalizeDownloadedTemp(tmp, dest);
    }

    /**
     * Bulletproof rename/move for Android 11+ FUSE storage where File.renameTo()
     * occasionally fails on 1.5 GB files right after closing FileOutputStream.
     */
    private void finalizeDownloadedTemp(File tmp, File dest) throws Exception {
        if (!tmp.exists()) {
            if (dest.exists() && dest.length() > 0) return;
            throw new Exception("Arquivo temporario ausente: " + tmp.getName());
        }
        long expectedLen = tmp.length();
        // 1. Retry standard File.renameTo up to 3 times (handles brief FUSE/MediaScanner locks)
        for (int attempt = 0; attempt < 3; attempt++) {
            if (dest.exists()) dest.delete();
            if (tmp.renameTo(dest)) return;
            try { Thread.sleep(250L); } catch (InterruptedException ignored) {}
        }
        // 2. Try NIO Files.move(REPLACE_EXISTING) on Android 8+
        if (Build.VERSION.SDK_INT >= 26) {
            try {
                java.nio.file.Files.move(
                    tmp.toPath(),
                    dest.toPath(),
                    java.nio.file.StandardCopyOption.REPLACE_EXISTING
                );
                if (dest.exists() && dest.length() == expectedLen) return;
            } catch (Throwable t) {
                log("finalizeDownloadedTemp Files.move fallback: " + t.getMessage());
            }
        }
        // 3. Fallback: stream-copy tmp -> dest and delete tmp
        try {
            if (dest.exists()) dest.delete();
            try (java.io.FileInputStream fis = new java.io.FileInputStream(tmp);
                 FileOutputStream fos = new FileOutputStream(dest)) {
                byte[] buf = new byte[131072];
                int n;
                while ((n = fis.read(buf)) != -1) {
                    fos.write(buf, 0, n);
                }
                fos.flush();
            }
            if (dest.exists() && dest.length() == expectedLen) {
                tmp.delete();
                return;
            }
        } catch (Throwable t) {
            long freeMb = getFreeStorageBytes(dest.getParentFile()) / (1024 * 1024);
            throw new Exception("Erro ao salvar " + dest.getName() + " (" + t.getMessage()
                + " • livre: " + freeMb + " MB)");
        }
        long freeMb = getFreeStorageBytes(dest.getParentFile()) / (1024 * 1024);
        throw new Exception("Falha ao finalizar " + dest.getName() + " (espaco livre: " + freeMb + " MB)");
    }

    private void openEngineActivity(String className) {
        try {
            Class<?> cls = Class.forName(className);
            startActivity(new Intent(this, cls));
        } catch (Throwable t) {
            log("openEngineActivity ERRO (" + className + "): " + android.util.Log.getStackTraceString(t));
            Toast.makeText(this, "Erro ao abrir configuracao: " + t.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    private void installModFile(ModItem m, File downloaded) throws Exception {
        File filesRoot = getExternalFilesDir(null);
        if (filesRoot == null) filesRoot = getFilesDir();
        String lower = downloaded.getName().toLowerCase(java.util.Locale.US);
        if (lower.endsWith(".zip")) {
            try (java.util.zip.ZipInputStream zis = new java.util.zip.ZipInputStream(
                    new BufferedInputStream(new java.io.FileInputStream(downloaded)))) {
                java.util.zip.ZipEntry ze;
                byte[] buf = new byte[32768];
                while ((ze = zis.getNextEntry()) != null) {
                    String name = ze.getName();
                    if (name.startsWith("files/")) name = name.substring(6);
                    if (name.isEmpty()) continue;
                    File out = new File(filesRoot, name);
                    if (ze.isDirectory()) {
                        out.mkdirs();
                    } else {
                        if (out.getParentFile() != null) out.getParentFile().mkdirs();
                        try (FileOutputStream fos = new FileOutputStream(out)) {
                            int n;
                            while ((n = zis.read(buf)) != -1) fos.write(buf, 0, n);
                        }
                    }
                    zis.closeEntry();
                }
            }
        } else if (lower.equals("script_wasm_policia.rpf")) {
            File target = new File(filesRoot, "game_data/data/x64/levels/gta5/script/script_wasm.rpf");
            if (target.getParentFile() != null) target.getParentFile().mkdirs();
            try (InputStream in = new BufferedInputStream(new java.io.FileInputStream(downloaded));
                 FileOutputStream out = new FileOutputStream(target)) {
                byte[] buf = new byte[32768];
                int n;
                while ((n = in.read(buf)) != -1) out.write(buf, 0, n);
            }
            updateManifestEntry(filesRoot, "x64/levels/gta5/script/script_wasm.rpf", target.length());
        }
        if (m.id.equals("legenda-ptbr")) {
            patchSubtitleFrontendXml(filesRoot);
        }
        ensureDlcListAndManifest(filesRoot);
        getSharedPreferences("gtav_br_mods", MODE_PRIVATE).edit()
            .putString(m.id, m.version)
            .apply();
    }

    private void patchSubtitleFrontendXml(File filesRoot) {
        String[] paths = {"game_data/data/common/data/ui/frontend.xml", "game_data/common/data/ui/frontend.xml"};
        for (String rel : paths) {
            try {
                File f = new File(filesRoot, rel);
                if (!f.exists()) continue;
                byte[] b = new byte[(int) f.length()];
                try (java.io.FileInputStream fis = new java.io.FileInputStream(f)) {
                    fis.read(b);
                }
                String xml = new String(b, "ISO-8859-1");
                String patched = xml.replace("posX=\"0.0\"      posY=\".0051\"", "posX=\"0.0\"     posY=\"-0.085\"")
                                    .replace("sizeX=\"1.0\"     sizeY=\"0.167\"", "sizeX=\"1.40\"    sizeY=\"0.234\"");
                byte[] outBytes = patched.getBytes("ISO-8859-1");
                if (outBytes.length == b.length) {
                    try (FileOutputStream fos = new FileOutputStream(f)) {
                        fos.write(outBytes);
                    }
                    log("patchSubtitleFrontendXml: legenda ajustada (" + rel + ", " + outBytes.length + " bytes)");
                }
            } catch (Exception e) {
                log("patchSubtitleFrontendXml ERRO (" + rel + "): " + e.getMessage());
            }
        }
    }

    private void updateManifestEntry(File filesRoot, String relPath, long newSize) {
        try {
            File mf = new File(filesRoot, "game_data/data/manifest.json");
            if (!mf.exists()) return;
            byte[] b = new byte[(int) mf.length()];
            try (java.io.FileInputStream fis = new java.io.FileInputStream(mf)) {
                fis.read(b);
            }
            JSONObject root = new JSONObject(new String(b, "UTF-8"));
            JSONArray files = root.optJSONArray("files");
            boolean updated = false;
            if (files != null) {
                for (int i = 0; i < files.length(); i++) {
                    JSONArray entry = files.optJSONArray(i);
                    if (entry != null && entry.length() >= 2 && relPath.equals(entry.optString(0))) {
                        entry.put(1, newSize);
                        updated = true;
                        break;
                    }
                }
            }
            if (!updated && files != null) {
                JSONArray newEntry = new JSONArray();
                newEntry.put(relPath);
                newEntry.put(newSize);
                newEntry.put(System.currentTimeMillis() / 1000L);
                files.put(newEntry);
                updated = true;
            }
            if (updated) {
                try (FileOutputStream fos = new FileOutputStream(mf)) {
                    fos.write(root.toString().getBytes("UTF-8"));
                }
                log("updateManifestEntry: " + relPath + " -> " + newSize);
            }
        } catch (Exception e) {
            log("updateManifestEntry ERRO: " + e.getMessage());
        }
    }

    private void ensureDlcListAndManifest(File filesRoot) {
        try {
            File dataDir = new File(filesRoot, "game_data/data");
            File dlcXml = new File(dataDir, "common/data/dlcList.xml");
            if (!dlcXml.exists()) return;
            byte[] b = new byte[(int) dlcXml.length()];
            try (java.io.FileInputStream fis = new java.io.FileInputStream(dlcXml)) {
                fis.read(b);
            }
            String xml = new String(b, "UTF-8");
            boolean xmlChanged = false;
            String[] packs = {"modPolicia", "eup"};
            for (String pack : packs) {
                File packDir = new File(dataDir, "x64/dlcPacks/" + pack);
                File rpfFile = new File(packDir, "dlc.rpf");
                if (rpfFile.exists() && rpfFile.length() > 0) {
                    String tag = "<Item>platform:\\dlcPacks\\" + pack + "\\</Item>";
                    if (!xml.contains(tag)) {
                        xml = xml.replace("</Paths>", "\t\t" + tag + "\r\n\t</Paths>");
                        xmlChanged = true;
                    }
                    String[] packFiles = {"dlc.rpf", "setup2.xml", "content.xml"};
                    for (String pf : packFiles) {
                        File f = new File(packDir, pf);
                        if (f.exists()) {
                            updateManifestEntry(filesRoot, "x64/dlcPacks/" + pack + "/" + pf, f.length());
                        }
                    }
                }
            }
            if (xmlChanged) {
                try (FileOutputStream fos = new FileOutputStream(dlcXml)) {
                    fos.write(xml.getBytes("UTF-8"));
                }
                log("ensureDlcListAndManifest: dlcList.xml atualizado (modPolicia + eup)!");
            }
            updateManifestEntry(filesRoot, "common/data/dlcList.xml", dlcXml.length());
        } catch (Exception e) {
            log("ensureDlcListAndManifest ERRO: " + e.getMessage());
        }
    }

    private void applyRecommendedSettings(boolean isFirstRun) {
        try {
            android.app.ActivityManager am = (android.app.ActivityManager) getSystemService(ACTIVITY_SERVICE);
            android.app.ActivityManager.MemoryInfo mi = new android.app.ActivityManager.MemoryInfo();
            if (am != null) am.getMemoryInfo(mi);
            double ramGb = mi.totalMem / (1024.0 * 1024.0 * 1024.0);

            android.util.DisplayMetrics dm = new android.util.DisplayMetrics();
            getWindowManager().getDefaultDisplay().getRealMetrics(dm);
            double wIn = dm.widthPixels / (double) Math.max(1f, dm.xdpi);
            double hIn = dm.heightPixels / (double) Math.max(1f, dm.ydpi);
            double diagIn = Math.hypot(wIn, hIn);
            int swDp = getResources().getConfiguration().smallestScreenWidthDp;

            String deviceName = Build.MANUFACTURER + " " + Build.MODEL;
            String chip = Build.HARDWARE;
            if (Build.VERSION.SDK_INT >= 31) {
                chip = Build.SOC_MODEL + " (" + Build.HARDWARE + ")";
            }

            int recHeap, recFps, recPreset;
            double recScale;
            boolean recBcHalf, recPhoneGfx, recPhoneLod, recDrs;
            String tier, presetLabel;
            if (ramGb >= 14.5) {
                tier = "Ultra Flagship (16 GB+ RAM)";
                recHeap = 6; recFps = 60; recScale = 1.0; recBcHalf = false;
                recPhoneGfx = false; recPhoneLod = true; recDrs = false; recPreset = 3; presetLabel = "ULTRA (PC Nitido Estavel)";
            } else if (ramGb >= 10.5) {
                tier = "Flagship (12 GB RAM)";
                recHeap = 6; recFps = 60; recScale = 1.0; recBcHalf = false;
                recPhoneGfx = false; recPhoneLod = true; recDrs = false; recPreset = 3; presetLabel = "ULTRA (PC Nitido Estavel)";
            } else if (ramGb >= 7.2) {
                tier = "Alto Desempenho (8 GB RAM)";
                recHeap = 5; recFps = 60; recScale = 0.90; recBcHalf = false;
                recPhoneGfx = false; recPhoneLod = true; recDrs = true; recPreset = 2; presetLabel = "ALTO (Qualidade PC Estavel)";
            } else if (ramGb >= 5.2) {
                tier = "Intermediario (6 GB RAM)";
                recHeap = 4; recFps = 45; recScale = 0.75; recBcHalf = false;
                recPhoneGfx = true; recPhoneLod = true; recDrs = true; recPreset = 1; presetLabel = "MEDIO (Equilibrado)";
            } else {
                tier = "Entrada (4 GB RAM)";
                recHeap = 3; recFps = 30; recScale = 0.60; recBcHalf = true;
                recPhoneGfx = true; recPhoneLod = true; recDrs = true; recPreset = 0; presetLabel = "BAIXO (Max FPS)";
            }

            String hudPreset;
            float hudScale;
            if (swDp >= 600 || diagIn >= 7.5) {
                hudPreset = "TABLET_WIDE";
                hudScale = 1.05f;
            } else if (diagIn >= 6.5) {
                hudPreset = "DEFAULT";
                hudScale = 1.0f;
            } else {
                hudPreset = "DEFAULT";
                hudScale = 0.88f;
            }

            File filesRoot = getExternalFilesDir(null);
            if (filesRoot == null) filesRoot = getFilesDir();

            // Write preset silently without forcing Settings tab switch when running on first launch
            int prevTab = activeTab;
            applyGraphicsPreset(recPreset, true);
            JSONObject cfg = loadEngineConfig(filesRoot);
            cfg.put("android_heap_gb", recHeap);
            cfg.put("fps_limit", recFps);
            cfg.put("scale", recScale);
            cfg.put("drs_enabled", recDrs);
            cfg.put("phone_graphics", recPhoneGfx);
            cfg.put("phone_lod", recPhoneLod);
            cfg.put("bc_half", recBcHalf);
            saveEngineConfig(filesRoot, cfg);

            getSharedPreferences("gta5_launcher_prefs", MODE_PRIVATE).edit()
                .putString("gta5_hud_preset", hudPreset)
                .putFloat("touch_hud_global_scale", hudScale)
                .putInt("graphics_fps_limit", recFps)
                .putInt("graphics_heap_gb", recHeap)
                .putBoolean("gta5_drs_enabled", recDrs)
                .putBoolean("graphics_phone_graphics", recPhoneGfx)
                .putBoolean("graphics_phone_lod", recPhoneLod)
                .apply();

            if (isFirstRun || prevTab == 0) {
                showHomeTab();
            } else {
                showSettingsTab();
            }

            String summary = (isFirstRun
                    ? "Bem-vindo ao GTA V Mobile BR!\nDetectamos automaticamente seu celular e ja aplicamos a configuracao exata recomendada:\n\n"
                    : "")
                + "Aparelho: " + deviceName + "\n"
                + "Chipset: " + chip + "\n"
                + String.format(java.util.Locale.US, "RAM Total: %.1f GB (%s)\n", ramGb, tier)
                + String.format(java.util.Locale.US, "Tela: %.1f\" (%dx%d, sw%ddp)\n\n", diagIn, dm.widthPixels, dm.heightPixels, swDp)
                + "Configuracao Exata Aplicada:\n"
                + "• Preset: " + presetLabel + "\n"
                + "• Modo Grafico PC: " + (!recPhoneGfx ? "LIGADO (Qualidade PC)" : "Mobile (Otimizado)") + "\n"
                + "• Memoria WASM: " + recHeap + " GB | Meta: " + recFps + " FPS\n"
                + "• Resolucao: " + Math.round(recScale * 100) + "% (" + (recDrs ? "DRS Ligado" : "Fixa Nitida") + ")\n"
                + "• Texturas/Shaders/SSAO: salvos automaticamente\n"
                + "• Layout HUD: " + hudPreset + " (Escala " + Math.round(hudScale * 100) + "%)";

            android.app.AlertDialog.Builder dlg = new android.app.AlertDialog.Builder(this)
                .setTitle(isFirstRun ? "Configuracao Recomendada Aplicada" : "Configuracao Recomendada Aplicada")
                .setIcon(UiIcons.make(this, UiIcons.AUTO, 22, Color.parseColor("#10B981")))
                .setMessage(summary)
                .setPositiveButton(isFirstRun ? "PERFEITO, CONTINUAR" : "OK", (d, w) -> {
                    if (isFirstRun && pendingUpdateDialog && apkUpdateAvailable && !updatePromptShownThisSession) {
                        pendingUpdateDialog = false;
                        showApkUpdateDialog(false);
                    }
                });
            if (isFirstRun) {
                dlg.setNeutralButton("VER CONFIGURACOES", (d, w) -> {
                    activeSettingsPage = 0;
                    showSettingsTab();
                });
            }
            dlg.show();
            log("applyRecommendedSettings(firstRun=" + isFirstRun + "): " + deviceName + " ram=" + ramGb + "GB heap=" + recHeap + "GB hud=" + hudPreset);
        } catch (Exception e) {
            Toast.makeText(this, "Erro ao detectar aparelho: " + e.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    private void importSaveFile() {
        openEngineActivity("com.playgta5.launcher.saves.SaveImportActivity");
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQUEST_IMPORT_SAVE && resultCode == RESULT_OK && data != null && data.getData() != null) {
            Uri uri = data.getData();
            try {
                String fileName = "SGTA50000";
                try (android.database.Cursor c = getContentResolver().query(uri, null, null, null, null)) {
                    if (c != null && c.moveToFirst()) {
                        int idx = c.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME);
                        if (idx >= 0) fileName = c.getString(idx);
                    }
                }
                File extRoot = getExternalFilesDir(null);
                File intRoot = getFilesDir();
                File[] roots = (extRoot != null) ? new File[]{extRoot, intRoot} : new File[]{intRoot};
                for (File root : roots) {
                    File profilesRoot = new File(root, "saves/userdata/Documents/Rockstar Games/GTA V/Profiles");
                    File savesDir = new File(profilesRoot, "DFE3B7FD");
                    File[] existingProfiles = profilesRoot.listFiles();
                    if (existingProfiles != null) {
                        for (File p : existingProfiles) {
                            if (p.isDirectory()) { savesDir = p; break; }
                        }
                    }
                    savesDir.mkdirs();

                    if (fileName.toLowerCase(java.util.Locale.US).endsWith(".zip")) {
                        try (java.util.zip.ZipInputStream zis = new java.util.zip.ZipInputStream(
                                new BufferedInputStream(getContentResolver().openInputStream(uri)))) {
                            java.util.zip.ZipEntry ze;
                            byte[] buf = new byte[32768];
                            while ((ze = zis.getNextEntry()) != null) {
                                if (ze.isDirectory()) continue;
                                String name = new File(ze.getName()).getName();
                                File out = new File(savesDir, name);
                                try (FileOutputStream fos = new FileOutputStream(out)) {
                                    int n;
                                    while ((n = zis.read(buf)) != -1) fos.write(buf, 0, n);
                                }
                                zis.closeEntry();
                            }
                        }
                    } else {
                        File out = new File(savesDir, fileName);
                        try (InputStream in = getContentResolver().openInputStream(uri);
                             FileOutputStream fos = new FileOutputStream(out)) {
                            byte[] buf = new byte[32768];
                            int n;
                            while ((n = in.read(buf)) != -1) fos.write(buf, 0, n);
                        }
                        if (fileName.startsWith("SGTA5") && !fileName.equals("SGTA50000")) {
                            File autoSlot = new File(savesDir, "SGTA50000");
                            try (InputStream in = new BufferedInputStream(new java.io.FileInputStream(out));
                                 FileOutputStream fos = new FileOutputStream(autoSlot)) {
                                byte[] buf = new byte[32768];
                                int n;
                                while ((n = in.read(buf)) != -1) fos.write(buf, 0, n);
                            }
                        }
                    }
                }
                Toast.makeText(this, "Save importado com sucesso: " + fileName, Toast.LENGTH_LONG).show();
                statusText.setText("Save importado e verificado: " + fileName);
                refreshStatusCards();
            } catch (Exception e) {
                Toast.makeText(this, "Erro ao importar save: " + e.getMessage(), Toast.LENGTH_LONG).show();
            }
        }
    }
}
