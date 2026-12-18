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

    private static final String MANIFEST_URL =
        "https://raw.githubusercontent.com/Yran-Olv/GTA-V-Mobile-BR/main/manifest_mods.json";
    private static final String BASE_URL_PREFIX =
        "https://huggingface.co/datasets/yranolv/GTA-V-Mobile-BR/resolve/main/lite/gtav_lite.tar.part_";
    private static final int BASE_PARTS_COUNT = 7; // part_00 .. part_06 (~9.9 GB Lite Mods Edition)

    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final ExecutorService executor = Executors.newSingleThreadExecutor();

    private FrameLayout contentContainer;
    private Button tabHome, tabMods, tabSettings;
    private TextView statusText, progressLabel, gameStatusValue, modsStatusValue;
    private ProgressBar progressBar;
    private Button btnMainAction;
    private LinearLayout modsListLayout;

    private static final int REQUEST_IMPORT_SAVE = 1001;
    private String installDir;
    private boolean isDownloading = false;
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

        File defaultDir = getExternalFilesDir(null);
        if (defaultDir == null) defaultDir = getFilesDir();
        logFile = new File(defaultDir, "launcher_debug.log");
        installDir = new File(defaultDir, "GTA_V_Mobile_BR").getAbsolutePath();
        new File(installDir, "mods").mkdirs();
        new File(installDir, "base").mkdirs();
        log("onCreate: defaultDir=" + defaultDir.getAbsolutePath() + " installDir=" + installDir);
        if (new File(defaultDir, "game_data/data").exists()) {
            ensureSave100Installed(defaultDir, false);
        }

        loadDefaultMods();
        buildRootUI();
        showHomeTab();
        fetchManifestAsync();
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
            "v1.3.1",
            "0.3 MB",
            "Script nativo no Celular -> Cheats com 6 fardas BR reais (PMESP, ROTA, BAEP, PRF, PC, GARRA), viaturas seguras e COPOM.",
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
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.parseColor("#0A0D12"));
        root.setPadding(dp(20), dp(14), dp(20), dp(14));

        // Top Bar (Tabs + Brand)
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

        TextView badge = new TextView(this);
        badge.setText("Yran_Dev • v1.0.37-br  ↗");
        badge.setTextColor(Color.parseColor("#F59E0B"));
        badge.setTextSize(12);
        badge.setTypeface(null, Typeface.BOLD);
        badge.setBackground(makeCardBg(Color.parseColor("#161B22"), Color.parseColor("#30363D"), 20));
        badge.setPadding(dp(14), dp(6), dp(14), dp(6));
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
        statusText.setText("Edicao Lite Mods pronta • PT-BR + Save 100% • v1.0.37-br");
        statusText.setTextColor(Color.parseColor("#9CA3AF"));
        statusText.setTextSize(12);
        LinearLayout.LayoutParams stLp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        actionBar.addView(statusText, stLp);

        Button btnLogs = createActionButton("LOGS", "#1F2937", "#F59E0B");
        btnLogs.setOnClickListener(v -> showLogsDialog());
        actionBar.addView(btnLogs);
        actionBar.addView(spacer(dp(8)));

        Button btnCfg = createActionButton("CONFIGURACOES", "#1F2937", "#E5E7EB");
        btnCfg.setOnClickListener(v -> showSettingsTab());
        actionBar.addView(btnCfg);
        actionBar.addView(spacer(dp(8)));

        Button btnExit = createActionButton("SAIR", "#1F2937", "#E5E7EB");
        btnExit.setOnClickListener(v -> finish());
        actionBar.addView(btnExit);
        actionBar.addView(spacer(dp(8)));

        btnMainAction = createActionButton("▶  BAIXAR JOGO", "#F59E0B", "#111827");
        btnMainAction.setOnClickListener(v -> startBaseDownload());
        actionBar.addView(btnMainAction);

        bottomWrap.addView(actionBar);
        root.addView(bottomWrap);

        setContentView(root);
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
        styleTab(tabHome, true);
        styleTab(tabMods, false);
        styleTab(tabSettings, false);
        contentContainer.removeAllViews();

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

        LinearLayout hero = new LinearLayout(this);
        hero.setOrientation(LinearLayout.VERTICAL);
        hero.setGravity(Gravity.BOTTOM);
        hero.setPadding(dp(22), dp(22), dp(22), dp(22));

        TextView tag = new TextView(this);
        tag.setText("EDICAO LITE MODS (~9.9 GB) • PT-BR • SAVE 100%");
        tag.setTextColor(Color.parseColor("#34D399"));
        tag.setTextSize(11);
        tag.setTypeface(null, Typeface.BOLD);
        hero.addView(tag);

        TextView title = new TextView(this);
        title.setText("GRAND THEFT AUTO V");
        title.setTextColor(Color.WHITE);
        title.setTextSize(26);
        title.setTypeface(null, Typeface.BOLD);
        title.setPadding(0, dp(4), 0, dp(6));
        hero.addView(title);

        TextView desc = new TextView(this);
        desc.setText("Versao Lite otimizada para mods (-2 GB sem missoes/cutscenes), iniciando direto no Save 100% com legendas PT-BR, viaturas BR e modo Policia.");
        desc.setTextColor(Color.parseColor("#D1D5DB"));
        desc.setTextSize(13);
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
        c1.setPadding(dp(18), dp(16), dp(18), dp(16));
        LinearLayout.LayoutParams c1Lp = new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f);
        c1Lp.bottomMargin = dp(10);

        TextView c1Title = new TextView(this);
        c1Title.setText("STATUS DO JOGO");
        c1Title.setTextColor(Color.WHITE);
        c1Title.setTextSize(15);
        c1Title.setTypeface(null, Typeface.BOLD);
        c1.addView(c1Title);

        gameStatusValue = new TextView(this);
        gameStatusValue.setTextColor(Color.parseColor("#D1D5DB"));
        gameStatusValue.setTextSize(12);
        gameStatusValue.setPadding(0, dp(4), 0, 0);
        c1.addView(gameStatusValue);
        FrameLayout c1Wrap = wrapCardWithArt("card_status.png", c1);
        c1Wrap.setOnClickListener(v -> launchGame());
        rightCol.addView(c1Wrap, c1Lp);

        // Card 2: Mods Ativos
        LinearLayout c2 = new LinearLayout(this);
        c2.setOrientation(LinearLayout.VERTICAL);
        c2.setGravity(Gravity.BOTTOM);
        c2.setPadding(dp(18), dp(16), dp(18), dp(16));
        LinearLayout.LayoutParams c2Lp = new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f);

        TextView c2Title = new TextView(this);
        c2Title.setText("MODS & PACKS BR");
        c2Title.setTextColor(Color.WHITE);
        c2Title.setTextSize(15);
        c2Title.setTypeface(null, Typeface.BOLD);
        c2.addView(c2Title);

        modsStatusValue = new TextView(this);
        modsStatusValue.setTextColor(Color.parseColor("#D1D5DB"));
        modsStatusValue.setTextSize(12);
        modsStatusValue.setPadding(0, dp(4), 0, 0);
        c2.addView(modsStatusValue);

        FrameLayout c2Wrap = wrapCardWithArt("card_mods.png", c2);
        c2Wrap.setOnClickListener(v -> showModsTab());
        rightCol.addView(c2Wrap, c2Lp);

        grid.addView(rightCol, rcLp);
        contentContainer.addView(grid);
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

    private boolean areAllBasePartsDownloaded() {
        for (int i = 0; i < BASE_PARTS_COUNT; i++) {
            String suffix = String.format(java.util.Locale.US, "%02d", i);
            File f = new File(installDir, "base/gtav_lite.tar.part_" + suffix);
            if (!f.exists() || f.length() < 1024 * 1024) return false;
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
        String[] profileIds = {"0F74F4C4", "DEFAULT", "DFE4B567"};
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
                File primaryBase = new File(filesRoot, "game_data/saves/userdata/Documents/Rockstar Games/GTA V/Profiles");
                File p1 = new File(primaryBase, "0F74F4C4/SGTA50015");
                File p2 = new File(primaryBase, "DFE4B567/SGTA50015");
                File p3 = new File(primaryBase, "DEFAULT/SGTA50015");
                if (p1.exists() && p1.length() > 100000
                        && p2.exists() && p2.length() > 100000
                        && p3.exists() && p3.length() > 100000) {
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
            String[] slotNames = {"SGTA50000", "SGTA50000.bak", "SGTA50015", "SGTA50015.bak"};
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
        File gameData = new File(filesRoot, "game_data/data");
        boolean extracted = new File(gameData, "manifest.json").exists() && new File(gameData, "bootset.json").exists();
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
        if (btnMainAction != null && !isDownloading) {
            if (baseOk) {
                btnMainAction.setText("▶  JOGAR");
                btnMainAction.setBackground(makeCardBg(Color.parseColor("#10B981"), 0, 6));
                btnMainAction.setTextColor(Color.parseColor("#0A0D12"));
                btnMainAction.setOnClickListener(v -> launchGame());
            } else {
                btnMainAction.setText("▶  BAIXAR JOGO");
                btnMainAction.setBackground(makeCardBg(Color.parseColor("#F59E0B"), 0, 6));
                btnMainAction.setTextColor(Color.parseColor("#111827"));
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

    private void showLogsDialog() {
        StringBuilder sb = new StringBuilder();
        if (logFile != null && logFile.exists()) {
            try (java.io.BufferedReader br = new java.io.BufferedReader(new java.io.FileReader(logFile))) {
                String line;
                while ((line = br.readLine()) != null) sb.append(line).append("\n");
            } catch (Exception e) {
                sb.append("Erro ao ler log: ").append(e.getMessage());
            }
        } else {
            sb.append("Nenhum log gravado ainda.");
        }
        new android.app.AlertDialog.Builder(this)
            .setTitle("Logs da Launcher (v1.0.37-br)")
            .setMessage(sb.toString())
            .setPositiveButton("FECHAR", null)
            .show();
    }

    private void launchGame() {
        File filesRoot = getExternalFilesDir(null);
        if (filesRoot == null) filesRoot = getFilesDir();
        File gameData = new File(filesRoot, "game_data/data");
        String[] gdList = gameData.list();
        log("launchGame: filesRoot=" + filesRoot.getAbsolutePath()
            + " gameDataExists=" + gameData.exists()
            + " gdItems=" + (gdList == null ? -1 : gdList.length));
        if (!gameData.exists() || gdList == null || gdList.length == 0) {
            if (areAllBasePartsDownloaded()) {
                if (isDownloading) return;
                isDownloading = true;
                progressBar.setVisibility(View.VISIBLE);
                progressBar.setIndeterminate(true);
                progressLabel.setVisibility(View.VISIBLE);
                progressLabel.setText("Extraindo GTA V Lite Mods (~9.9 GB, aguarde)...");
                btnMainAction.setEnabled(false);
                final File destRoot = filesRoot;
                executor.execute(() -> {
                    try {
                        log("extractAllBaseParts: iniciando...");
                        extractAllBaseParts(destRoot);
                        log("extractAllBaseParts: concluido! Limpando partes .tar...");
                        for (int i = 0; i < BASE_PARTS_COUNT; i++) {
                            String suffix = String.format(java.util.Locale.US, "%02d", i);
                            new File(installDir, "base/gtav_lite.tar.part_" + suffix).delete();
                        }
                        mainHandler.post(() -> {
                            isDownloading = false;
                            btnMainAction.setEnabled(true);
                            progressBar.setVisibility(View.GONE);
                            progressLabel.setVisibility(View.GONE);
                            refreshStatusCards();
                            startGameActivity();
                        });
                    } catch (Exception e) {
                        log("extractAllBaseParts ERRO: " + android.util.Log.getStackTraceString(e));
                        mainHandler.post(() -> {
                            isDownloading = false;
                            btnMainAction.setEnabled(true);
                            progressBar.setVisibility(View.GONE);
                            progressLabel.setVisibility(View.GONE);
                            statusText.setText("Erro ao extrair jogo: " + e.getMessage());
                        });
                    }
                });
                return;
            }
        }
        startGameActivity();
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
            if (curHeap < 6) cfg.put("android_heap_gb", 6);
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
        for (int i = 0; i < BASE_PARTS_COUNT; i++) {
            String suffix = String.format(java.util.Locale.US, "%02d", i);
            File part = new File(installDir, "base/gtav_lite.tar.part_" + suffix);
            streams.add(new BufferedInputStream(new java.io.FileInputStream(part)));
        }
        java.io.SequenceInputStream sis = new java.io.SequenceInputStream(streams.elements());
        byte[] hdr = new byte[512];
        byte[] buf = new byte[32768];
        int count = 0;
        try {
            while (readFully(sis, hdr, 512) == 512) {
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
                        }
                    }
                    long pad = (512 - (size % 512)) % 512;
                    while (pad > 0) {
                        long s = sis.skip(pad);
                        if (s <= 0) break;
                        pad -= s;
                    }
                    count++;
                    if (count % 50 == 0) {
                        final int c = count;
                        mainHandler.post(() -> progressLabel.setText("Extraindo arquivos do jogo (" + c + " arquivos)..."));
                    }
                } else {
                    long rem = size + ((512 - (size % 512)) % 512);
                    while (rem > 0) {
                        long s = sis.skip(rem);
                        if (s <= 0) break;
                        rem -= s;
                    }
                }
            }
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
                hasUpdate ? "ATUALIZAR" : (isInstalled ? "INSTALADO ✓" : (exists ? "INSTALAR" : "BAIXAR")),
                hasUpdate ? "#F59E0B" : (isInstalled ? "#065F46" : (exists ? "#D97706" : "#2563EB")),
                hasUpdate ? "#111827" : "#FFFFFF"
            );
            dlBtn.setOnClickListener(v -> downloadMod(m, dlBtn));
            card.addView(dlBtn);

            modsListLayout.addView(card, clp);
        }

        scroll.addView(modsListLayout);
        contentContainer.addView(scroll);
    }

    private void showSettingsTab() {
        styleTab(tabHome, false);
        styleTab(tabMods, false);
        styleTab(tabSettings, true);
        contentContainer.removeAllViews();

        ScrollView scroll = new ScrollView(this);
        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setBackground(makeCardBg(Color.parseColor("#161B22"), Color.parseColor("#262C36"), 10));
        panel.setPadding(dp(20), dp(18), dp(20), dp(18));

        TextView lbl = new TextView(this);
        lbl.setText("Pasta de Instalacao (Jogo & Mods)");
        lbl.setTextColor(Color.WHITE);
        lbl.setTextSize(14);
        lbl.setTypeface(null, Typeface.BOLD);
        panel.addView(lbl);

        EditText pathInput = new EditText(this);
        pathInput.setText(installDir);
        pathInput.setTextColor(Color.WHITE);
        pathInput.setTextSize(12);
        pathInput.setBackground(makeCardBg(Color.parseColor("#0D1117"), Color.parseColor("#30363D"), 6));
        pathInput.setPadding(dp(12), dp(10), dp(12), dp(10));
        panel.addView(pathInput);

        LinearLayout btnRow = new LinearLayout(this);
        btnRow.setOrientation(LinearLayout.HORIZONTAL);
        btnRow.setPadding(0, dp(10), 0, dp(14));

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
        btnRow.addView(savePath);
        btnRow.addView(spacer(dp(8)));

        Button permBtn = createActionButton("PERMISSAO ARQUIVOS (ANDROID 11+)", "#374151", "#FFFFFF");
        permBtn.setOnClickListener(v -> {
            if (Build.VERSION.SDK_INT >= 30 && !Environment.isExternalStorageManager()) {
                Intent i = new Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                    Uri.parse("package:" + getPackageName()));
                startActivity(i);
            } else {
                Toast.makeText(this, "Permissao ja ativa!", Toast.LENGTH_SHORT).show();
            }
        });
        btnRow.addView(permBtn);
        btnRow.addView(spacer(dp(8)));

        Button updateBtn = createActionButton("VERIFICAR ATUALIZACOES", "#059669", "#FFFFFF");
        updateBtn.setOnClickListener(v -> fetchManifestAsync());
        btnRow.addView(updateBtn);

        panel.addView(btnRow);

        TextView engLbl = new TextView(this);
        engLbl.setText("Controles, Graficos & Monitoramento (Motor do Jogo)");
        engLbl.setTextColor(Color.WHITE);
        engLbl.setTextSize(14);
        engLbl.setTypeface(null, Typeface.BOLD);
        engLbl.setPadding(0, dp(6), 0, dp(8));
        panel.addView(engLbl);

        LinearLayout engRow = new LinearLayout(this);
        engRow.setOrientation(LinearLayout.HORIZONTAL);
        engRow.setPadding(0, 0, 0, dp(14));

        Button hudBtn = createActionButton("EDITAR LAYOUT DOS BOTOES (HUD)", "#F59E0B", "#111827");
        hudBtn.setOnClickListener(v -> openEngineActivity("com.playgta5.launcher.controls.HudCustomizerActivity"));
        engRow.addView(hudBtn);
        engRow.addView(spacer(dp(8)));

        Button saveImportBtn = createActionButton("IMPORTAR SAVE", "#2563EB", "#FFFFFF");
        saveImportBtn.setOnClickListener(v -> importSaveFile());
        engRow.addView(saveImportBtn);
        engRow.addView(spacer(dp(8)));

        Button save100Btn = createActionButton("RESTAURAR SAVE 100%", "#7C3AED", "#FFFFFF");
        save100Btn.setOnClickListener(v -> {
            File fr = getExternalFilesDir(null);
            if (fr == null) fr = getFilesDir();
            ensureSave100Installed(fr, true);
            refreshStatusCards();
            Toast.makeText(this, "Save 100% restaurado em todos os perfis! Inicie o jogo.", Toast.LENGTH_LONG).show();
        });
        engRow.addView(save100Btn);
        engRow.addView(spacer(dp(8)));

        Button autoBtn = createActionButton("★ CONFIG. RECOMENDADA (AUTO)", "#10B981", "#0A0D12");
        autoBtn.setOnClickListener(v -> applyRecommendedSettings());
        engRow.addView(autoBtn);
        panel.addView(engRow);

        // 100% Native PT-BR Engine Config (config.json)
        final File cfgFile = new File(getExternalFilesDir(null) != null ? getExternalFilesDir(null) : getFilesDir(), "config.json");
        JSONObject tmpCfg = new JSONObject();
        try {
            if (cfgFile.exists()) {
                byte[] b = new byte[(int) cfgFile.length()];
                try (java.io.FileInputStream fis = new java.io.FileInputStream(cfgFile)) {
                    fis.read(b);
                }
                tmpCfg = new JSONObject(new String(b, "UTF-8"));
            }
        } catch (Exception ignored) {}
        final JSONObject cfg = tmpCfg;

        final android.content.SharedPreferences engPrefs = getSharedPreferences("gta5_launcher_prefs", MODE_PRIVATE);
        final int[] fpsVal = { cfg.optInt("fps_limit", 60) };
        final int[] heapVal = { cfg.optInt("android_heap_gb", 6) };
        final double[] scaleVal = { cfg.optDouble("scale", 0.8) };
        final boolean[] drsVal = { cfg.optBoolean("drs_enabled", true) };
        final boolean[] bcHalfVal = { cfg.optBoolean("bc_half", false) };
        final boolean[] muteVal = { cfg.optBoolean("mute", false) };
        final boolean[] showFpsVal = { engPrefs.getBoolean("show_fps", true) };

        final Button fpsBtn = createActionButton("META DE FPS: " + fpsVal[0] + " FPS", "#1F2937", "#FFFFFF");
        fpsBtn.setOnClickListener(v -> {
            fpsVal[0] = (fpsVal[0] == 30) ? 60 : (fpsVal[0] == 60 ? 120 : 30);
            fpsBtn.setText("META DE FPS: " + fpsVal[0] + " FPS");
        });

        final Button heapBtn = createActionButton("MEMORIA WASM: " + heapVal[0] + " GB", "#1F2937", "#FFFFFF");
        heapBtn.setOnClickListener(v -> {
            heapVal[0] = (heapVal[0] >= 8) ? 3 : heapVal[0] + 1;
            heapBtn.setText("MEMORIA WASM: " + heapVal[0] + " GB");
        });

        final Button scaleBtn = createActionButton("RESOLUCAO: " + Math.round(scaleVal[0] * 100) + "%", "#1F2937", "#FFFFFF");
        scaleBtn.setOnClickListener(v -> {
            int pct = (int) Math.round(scaleVal[0] * 100);
            pct = (pct <= 50) ? 70 : (pct <= 70 ? 80 : (pct <= 80 ? 100 : 50));
            scaleVal[0] = pct / 100.0;
            scaleBtn.setText("RESOLUCAO: " + pct + "%");
        });

        LinearLayout row1 = new LinearLayout(this);
        row1.setOrientation(LinearLayout.HORIZONTAL);
        row1.setPadding(0, 0, 0, dp(8));
        row1.addView(fpsBtn);
        row1.addView(spacer(dp(8)));
        row1.addView(heapBtn);
        row1.addView(spacer(dp(8)));
        row1.addView(scaleBtn);
        panel.addView(row1);

        final Button drsBtn = createActionButton("DRS DINAMICO: " + (drsVal[0] ? "LIGADO" : "DESLIGADO"), drsVal[0] ? "#065F46" : "#374151", "#FFFFFF");
        drsBtn.setOnClickListener(v -> {
            drsVal[0] = !drsVal[0];
            drsBtn.setText("DRS DINAMICO: " + (drsVal[0] ? "LIGADO" : "DESLIGADO"));
            drsBtn.setBackground(makeCardBg(Color.parseColor(drsVal[0] ? "#065F46" : "#374151"), 0, 6));
        });

        final Button bcBtn = createActionButton("REDUZIR TEXTURAS: " + (bcHalfVal[0] ? "LIGADO" : "DESLIGADO"), bcHalfVal[0] ? "#065F46" : "#374151", "#FFFFFF");
        bcBtn.setOnClickListener(v -> {
            bcHalfVal[0] = !bcHalfVal[0];
            bcBtn.setText("REDUZIR TEXTURAS: " + (bcHalfVal[0] ? "LIGADO" : "DESLIGADO"));
            bcBtn.setBackground(makeCardBg(Color.parseColor(bcHalfVal[0] ? "#065F46" : "#374151"), 0, 6));
        });

        final Button muteBtn = createActionButton("SOM DO JOGO: " + (muteVal[0] ? "MUDO" : "ATIVO"), muteVal[0] ? "#7F1D1D" : "#065F46", "#FFFFFF");
        muteBtn.setOnClickListener(v -> {
            muteVal[0] = !muteVal[0];
            muteBtn.setText("SOM DO JOGO: " + (muteVal[0] ? "MUDO" : "ATIVO"));
            muteBtn.setBackground(makeCardBg(Color.parseColor(muteVal[0] ? "#7F1D1D" : "#065F46"), 0, 6));
        });

        final Button showFpsBtn = createActionButton("MOSTRAR FPS: " + (showFpsVal[0] ? "LIGADO" : "DESLIGADO"), showFpsVal[0] ? "#065F46" : "#374151", "#FFFFFF");
        showFpsBtn.setOnClickListener(v -> {
            showFpsVal[0] = !showFpsVal[0];
            showFpsBtn.setText("MOSTRAR FPS: " + (showFpsVal[0] ? "LIGADO" : "DESLIGADO"));
            showFpsBtn.setBackground(makeCardBg(Color.parseColor(showFpsVal[0] ? "#065F46" : "#374151"), 0, 6));
        });

        LinearLayout row2 = new LinearLayout(this);
        row2.setOrientation(LinearLayout.HORIZONTAL);
        row2.setPadding(0, 0, 0, dp(10));
        row2.addView(drsBtn);
        row2.addView(spacer(dp(8)));
        row2.addView(bcBtn);
        row2.addView(spacer(dp(8)));
        row2.addView(muteBtn);
        row2.addView(spacer(dp(8)));
        row2.addView(showFpsBtn);
        panel.addView(row2);

        Button saveCfgBtn = createActionButton("SALVAR CONFIGURACOES DO JOGO", "#10B981", "#0A0D12");
        saveCfgBtn.setOnClickListener(v -> {
            try {
                cfg.put("fps_limit", fpsVal[0]);
                cfg.put("android_heap_gb", heapVal[0]);
                cfg.put("scale", scaleVal[0]);
                cfg.put("drs_enabled", drsVal[0]);
                cfg.put("bc_half", bcHalfVal[0]);
                cfg.put("mute", muteVal[0]);
                engPrefs.edit()
                    .putBoolean("show_fps", showFpsVal[0])
                    .putInt("graphics_fps_limit", fpsVal[0])
                    .putInt("graphics_heap_gb", heapVal[0])
                    .putBoolean("gta5_drs_enabled", drsVal[0])
                    .apply();
                byte[] cfgBytes = cfg.toString(2).getBytes("UTF-8");
                try (FileOutputStream fos = new FileOutputStream(cfgFile)) {
                    fos.write(cfgBytes);
                }
                File intCfgFile = new File(getFilesDir(), "config.json");
                try (FileOutputStream fos = new FileOutputStream(intCfgFile)) {
                    fos.write(cfgBytes);
                }
                Toast.makeText(this, "Configuracoes salvas em config.json!", Toast.LENGTH_SHORT).show();
            } catch (Exception e) {
                Toast.makeText(this, "Erro ao salvar: " + e.getMessage(), Toast.LENGTH_LONG).show();
            }
        });
        panel.addView(saveCfgBtn);

        TextView credits = new TextView(this);
        credits.setText("Creditos: Yran_Dev | Projeto Open Source (github.com/Yran-Olv/GTA-V-Mobile-BR)\nHospedagem gratuita: Hugging Face (yranolv/GTA-V-Mobile-BR)");
        credits.setTextColor(Color.parseColor("#9CA3AF"));
        credits.setTextSize(12);
        panel.addView(credits);

        scroll.addView(panel);
        contentContainer.addView(scroll);
    }

    private void fetchManifestAsync() {
        executor.execute(() -> {
            try {
                String jsonStr = downloadText(MANIFEST_URL);
                JSONObject root = new JSONObject(jsonStr);
                JSONArray arr = root.optJSONArray("mods");
                if (arr != null && arr.length() > 0) {
                    List<ModItem> parsed = new ArrayList<>();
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
                    mainHandler.post(() -> {
                        modItems.clear();
                        modItems.addAll(parsed);
                        refreshStatusCards();
                        statusText.setText("Catalogo sincronizado com GitHub (" + modItems.size() + " mods)");
                    });
                }
            } catch (Exception ignored) {
            }
        });
    }

    private void startBaseDownload() {
        if (isDownloading) {
            Toast.makeText(this, "Download ja em andamento...", Toast.LENGTH_SHORT).show();
            return;
        }
        isDownloading = true;
        progressBar.setVisibility(View.VISIBLE);
        progressLabel.setVisibility(View.VISIBLE);
        btnMainAction.setEnabled(false);

        executor.execute(() -> {
            try {
                File baseDir = new File(installDir, "base");
                baseDir.mkdirs();
                for (int i = 0; i < BASE_PARTS_COUNT; i++) {
                    String suffix = String.format(java.util.Locale.US, "%02d", i);
                    File dest = new File(baseDir, "gtav_lite.tar.part_" + suffix);
                    if (dest.exists() && dest.length() > 1024 * 1024) continue;
                    downloadWithProgress(BASE_URL_PREFIX + suffix, dest, "GTA V Lite (" + (i + 1) + "/" + BASE_PARTS_COUNT + ")");
                }
                mainHandler.post(() -> {
                    isDownloading = false;
                    btnMainAction.setEnabled(true);
                    progressBar.setVisibility(View.GONE);
                    progressLabel.setVisibility(View.GONE);
                    statusText.setText("Jogo base baixado com sucesso!");
                    refreshStatusCards();
                });
            } catch (Exception e) {
                mainHandler.post(() -> {
                    isDownloading = false;
                    btnMainAction.setEnabled(true);
                    statusText.setText("Erro ao baixar jogo base: " + e.getMessage());
                });
            }
        });
    }

    private void downloadMod(ModItem m, Button btn) {
        if (isDownloading) {
            Toast.makeText(this, "Aguarde o download atual terminar.", Toast.LENGTH_SHORT).show();
            return;
        }
        isDownloading = true;
        progressBar.setVisibility(View.VISIBLE);
        progressLabel.setVisibility(View.VISIBLE);
        btn.setEnabled(false);

        executor.execute(() -> {
            try {
                File modsDir = new File(installDir, "mods");
                modsDir.mkdirs();
                File modDest = new File(modsDir, m.filename);
                String prevVer = getSharedPreferences("gtav_br_mods", MODE_PRIVATE).getString(m.id, "");
                boolean needsDownload = !modDest.exists() || modDest.length() == 0
                    || (!prevVer.isEmpty() && !prevVer.equals(m.version));
                if (needsDownload) {
                    downloadWithProgress(m.url, modDest, m.name);
                }
                mainHandler.post(() -> progressLabel.setText("Instalando " + m.name + "..."));
                installModFile(m, modDest);
                mainHandler.post(() -> {
                    isDownloading = false;
                    btn.setEnabled(true);
                    btn.setText("INSTALADO ✓");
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
                    statusText.setText("Erro ao baixar " + m.name + ": " + e.getMessage());
                });
            }
        });
    }

    private HttpURLConnection openFollowingRedirects(String urlStr) throws Exception {
        String current = urlStr;
        for (int i = 0; i < 8; i++) {
            HttpURLConnection conn = (HttpURLConnection) new URL(current).openConnection();
            conn.setInstanceFollowRedirects(false);
            conn.setConnectTimeout(15000);
            conn.setReadTimeout(30000);
            conn.setRequestProperty("User-Agent", "GTA-V-Mobile-BR-Launcher/1.0");
            int code = conn.getResponseCode();
            if (code == 301 || code == 302 || code == 303 || code == 307 || code == 308) {
                String loc = conn.getHeaderField("Location");
                conn.disconnect();
                if (loc == null) throw new Exception("Redirect sem Location");
                current = new URL(new URL(current), loc).toString();
                continue;
            }
            if (code >= 400) {
                throw new Exception("HTTP " + code);
            }
            return conn;
        }
        throw new Exception("Muitos redirects");
    }

    private String downloadText(String urlStr) throws Exception {
        HttpURLConnection conn = openFollowingRedirects(urlStr);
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

    private void downloadWithProgress(String urlStr, File dest, String label) throws Exception {
        if (dest.getParentFile() != null) dest.getParentFile().mkdirs();
        HttpURLConnection conn = openFollowingRedirects(urlStr);
        long total = conn.getContentLengthLong();
        File tmp = new File(dest.getAbsolutePath() + ".tmp");
        try (InputStream in = new BufferedInputStream(conn.getInputStream());
             FileOutputStream out = new FileOutputStream(tmp)) {
            byte[] buf = new byte[32768];
            long downloaded = 0;
            int n;
            long lastUi = 0;
            while ((n = in.read(buf)) != -1) {
                out.write(buf, 0, n);
                downloaded += n;
                long now = System.currentTimeMillis();
                if (now - lastUi > 150) {
                    lastUi = now;
                    final long dl = downloaded;
                    final int pct = total > 0 ? (int) ((dl * 100L) / total) : 0;
                    mainHandler.post(() -> {
                        progressBar.setIndeterminate(total <= 0);
                        if (total > 0) progressBar.setProgress(pct);
                        progressLabel.setText("Baixando " + label + ": " + (dl / (1024 * 1024)) + " MB"
                            + (total > 0 ? " / " + (total / (1024 * 1024)) + " MB (" + pct + "%)" : ""));
                    });
                }
            }
        } finally {
            conn.disconnect();
        }
        if (dest.exists()) dest.delete();
        if (!tmp.renameTo(dest)) {
            throw new Exception("Falha ao salvar arquivo em " + dest.getAbsolutePath());
        }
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

    private void applyRecommendedSettings() {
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

            int recHeap;
            int recFps;
            double recScale;
            boolean recBcHalf;
            String tier;
            if (ramGb >= 14.5) {
                tier = "Ultra Flagship (16 GB+ RAM)";
                recHeap = 8; recFps = 60; recScale = 1.0; recBcHalf = false;
            } else if (ramGb >= 10.5) {
                tier = "Flagship (12 GB RAM)";
                recHeap = 6; recFps = 60; recScale = 0.9; recBcHalf = false;
            } else if (ramGb >= 7.2) {
                tier = "Alto Desempenho (8 GB RAM)";
                recHeap = 5; recFps = 60; recScale = 0.8; recBcHalf = false;
            } else if (ramGb >= 5.2) {
                tier = "Intermediario (6 GB RAM)";
                recHeap = 4; recFps = 30; recScale = 0.7; recBcHalf = true;
            } else {
                tier = "Entrada (4 GB RAM)";
                recHeap = 3; recFps = 30; recScale = 0.55; recBcHalf = true;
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
            ensureConfigJson(filesRoot);

            File extCfg = new File(filesRoot, "config.json");
            File intCfg = new File(getFilesDir(), "config.json");
            byte[] old = new byte[(int) extCfg.length()];
            try (java.io.FileInputStream fis = new java.io.FileInputStream(extCfg)) { fis.read(old); }
            JSONObject cfg = new JSONObject(new String(old, "UTF-8"));
            cfg.put("android_heap_gb", recHeap);
            cfg.put("fps_limit", recFps);
            cfg.put("scale", recScale);
            cfg.put("drs_enabled", true);
            cfg.put("bc_half", recBcHalf);
            byte[] outBytes = cfg.toString(2).getBytes("UTF-8");
            try (FileOutputStream fos = new FileOutputStream(extCfg)) { fos.write(outBytes); }
            try (FileOutputStream fos = new FileOutputStream(intCfg)) { fos.write(outBytes); }

            getSharedPreferences("gta5_launcher_prefs", MODE_PRIVATE).edit()
                .putString("gta5_hud_preset", hudPreset)
                .putFloat("touch_hud_global_scale", hudScale)
                .putInt("graphics_fps_limit", recFps)
                .putInt("graphics_heap_gb", recHeap)
                .putBoolean("gta5_drs_enabled", true)
                .apply();

            showSettingsTab();

            String summary = "Aparelho: " + deviceName + "\n"
                + "Chipset: " + chip + "\n"
                + String.format(java.util.Locale.US, "RAM Total: %.1f GB (%s)\n", ramGb, tier)
                + String.format(java.util.Locale.US, "Tela: %.1f\" (%dx%d, sw%ddp)\n\n", diagIn, dm.widthPixels, dm.heightPixels, swDp)
                + "Ajustes aplicados automaticamente:\n"
                + "• Memoria WASM: " + recHeap + " GB\n"
                + "• Meta de FPS: " + recFps + " FPS\n"
                + "• Resolucao Interna: " + Math.round(recScale * 100) + "% (DRS Ligado)\n"
                + "• Reduzir Texturas: " + (recBcHalf ? "Ligado" : "Desligado") + "\n"
                + "• Layout HUD: " + hudPreset + " (Escala " + Math.round(hudScale * 100) + "%)";

            new android.app.AlertDialog.Builder(this)
                .setTitle("Configuracao Recomendada Aplicada!")
                .setMessage(summary)
                .setPositiveButton("OK", null)
                .show();
            log("applyRecommendedSettings: " + deviceName + " ram=" + ramGb + "GB heap=" + recHeap + "GB hud=" + hudPreset);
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
