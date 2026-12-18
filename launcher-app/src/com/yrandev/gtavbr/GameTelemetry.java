package com.yrandev.gtavbr;

import android.app.Activity;
import android.app.ActivityManager;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.BatteryManager;
import android.os.Build;
import android.os.Debug;
import android.os.Looper;
import android.os.PowerManager;
import android.os.Process;
import android.view.WindowManager;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStreamReader;
import java.io.RandomAccessFile;
import java.lang.reflect.Method;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * Lightweight background Telemetry & Freeze Watchdog for GTA V Mobile BR.
 * Logs FPS (nativePresents), RAM/PSS, Battery/Thermal status every 4s,
 * detects freezes (>= 8s with 0 new frames), and captures logcat + stack trace
 * + native engine muguet.log diagnostics (WASM traps, resource virtual pool, hang reports).
 */
public class GameTelemetry {

    private static volatile boolean running = false;

    public static void start(final Activity act) {
        if (act == null) return;
        File root = act.getExternalFilesDir(null);
        if (root == null) root = act.getFilesDir();
        final File logFile = new File(root, "telemetry_session.log");
        final File prevFile = new File(root, "telemetry_prev.log");
        try {
            if (logFile.exists() && logFile.length() > 0) {
                if (prevFile.exists()) prevFile.delete();
                logFile.renameTo(prevFile);
            }
        } catch (Throwable ignored) {}

        installCrashHandler(root, logFile);

        if (running) return;
        running = true;

        final Context appCtx = act.getApplicationContext();
        final File filesRoot = root;
        Thread t = new Thread(() -> runLoop(act, appCtx, filesRoot, logFile), "GTAVBR-Telemetry");
        t.setDaemon(true);
        t.setPriority(Thread.MIN_PRIORITY);
        t.start();
    }

    private static void installCrashHandler(final File filesRoot, final File logFile) {
        final Thread.UncaughtExceptionHandler prev = Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler((thread, ex) -> {
            try {
                append(logFile, "=== [CRASH JAVA DETECTADO] Thread=" + thread.getName() + " ===\n"
                    + android.util.Log.getStackTraceString(ex) + "\n"
                    + "--- Diagnostico muguet.log ---\n" + extractMuguetDiagnostics(filesRoot) + "\n"
                    + captureOwnLogcat(60));
            } catch (Throwable ignored) {}
            if (prev != null) prev.uncaughtException(thread, ex);
        });
    }

    private static String nowStr() {
        return new SimpleDateFormat("HH:mm:ss", Locale.US).format(new Date());
    }

    private static synchronized void append(File f, String text) {
        if (f == null) return;
        try (FileOutputStream fos = new FileOutputStream(f, true)) {
            fos.write((nowStr() + " | " + text + "\n").getBytes("UTF-8"));
        } catch (Throwable ignored) {}
    }

    private static long readNativePresents(Activity act) {
        try {
            Method m = act.getClass().getMethod("nativePresents");
            Object res = m.invoke(null);
            if (res instanceof Long) return (Long) res;
        } catch (Throwable ignored) {}
        return -1L;
    }

    private static String getThermalName(Context ctx) {
        if (Build.VERSION.SDK_INT >= 29) {
            try {
                PowerManager pm = (PowerManager) ctx.getSystemService(Context.POWER_SERVICE);
                if (pm != null) {
                    int s = pm.getCurrentThermalStatus();
                    switch (s) {
                        case 0: return "OK";
                        case 1: return "LEVE";
                        case 2: return "MODERADO";
                        case 3: return "ALTO(THROTTLE)";
                        case 4: return "CRITICO";
                        case 5: return "EMERGENCIA";
                        default: return "T" + s;
                    }
                }
            } catch (Throwable ignored) {}
        }
        return "N/A";
    }

    private static String getBatteryInfo(Context ctx) {
        try {
            Intent bi = ctx.registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
            if (bi != null) {
                int temp = bi.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, -1);
                int lvl = bi.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
                return String.format(Locale.US, "%.1fC (%d%%)", temp / 10.0f, lvl);
            }
        } catch (Throwable ignored) {}
        return "?";
    }

    private static String readConfigSummary(File filesRoot) {
        try {
            File cfg = new File(filesRoot, "config.json");
            if (!cfg.exists()) return "config.json ausente";
            byte[] b = new byte[(int) Math.min(cfg.length(), 4096)];
            try (FileInputStream fis = new FileInputStream(cfg)) { fis.read(b); }
            return new String(b, "UTF-8").replace("\n", " ").replace("  ", "");
        } catch (Throwable e) {
            return "erro cfg: " + e.getMessage();
        }
    }

    /**
     * Reads the tail of native engine muguet.log and extracts WASM memory stats,
     * w2c-traps, hang/frame profiles, and recent meaningful engine lines.
     */
    public static String extractMuguetDiagnostics(File filesRoot) {
        if (filesRoot == null) return "(sem diretorio de logs)";
        File mug = new File(filesRoot, "muguet.log");
        if (!mug.exists() || mug.length() == 0) return "(muguet.log ainda vazio ou inexistente)";
        try (RandomAccessFile raf = new RandomAccessFile(mug, "r")) {
            long len = raf.length();
            long maxRead = 262144L; // last 256 KB
            long start = Math.max(0L, len - maxRead);
            raf.seek(start);
            byte[] buf = new byte[(int) (len - start)];
            raf.readFully(buf);
            String chunk = new String(buf, "UTF-8");
            String[] lines = chunk.split("\r?\n");

            List<String> traps = new ArrayList<>();
            List<String> mems = new ArrayList<>();
            List<String> profiles = new ArrayList<>();
            List<String> recent = new ArrayList<>();

            for (String raw : lines) {
                String line = raw.trim();
                if (line.isEmpty() || line.equals("[eng]") || line.equals("[eng:2]")) continue;
                if (line.contains("ClothInstanc") || line.contains("dht yielded")) continue;

                if (line.contains("w2c-trap") || line.contains("trapped:")
                        || line.contains("Out-of-bounds") || line.contains("hang report")
                        || line.contains("FATAL") || line.contains("OOM")) {
                    traps.add(line);
                } else if (line.contains("[wasm] mem:") || line.contains("resident memory:")
                        || line.contains("gpu memory:")) {
                    mems.add(line);
                } else if (line.contains("frame profile,") || line.contains("[wgpu] fps:")) {
                    profiles.add(line);
                }

                recent.add(line);
                if (recent.size() > 20) recent.remove(0);
            }

            StringBuilder sb = new StringBuilder();
            if (!traps.isEmpty()) {
                sb.append("[ALERTAS / TRAPS WASM]:\n");
                int from = Math.max(0, traps.size() - 8);
                for (int i = from; i < traps.size(); i++) sb.append("  ! ").append(traps.get(i)).append("\n");
            } else {
                sb.append("[ALERTAS / TRAPS WASM]: Nenhum trap detectado no final do log.\n");
            }
            if (!mems.isEmpty()) {
                sb.append("[MEMORIA WASM / GPU (ultimas amostras)]:\n");
                int from = Math.max(0, mems.size() - 5);
                for (int i = from; i < mems.size(); i++) sb.append("  ").append(mems.get(i)).append("\n");
            }
            if (!profiles.isEmpty()) {
                sb.append("[PERFIL DE FRAMES / THREADS]:\n");
                int from = Math.max(0, profiles.size() - 4);
                for (int i = from; i < profiles.size(); i++) sb.append("  ").append(profiles.get(i)).append("\n");
            }
            if (!recent.isEmpty()) {
                sb.append("[ULTIMAS LINHAS RELEVANTES DO MOTOR]:\n");
                for (String r : recent) sb.append("  ").append(r).append("\n");
            }
            return sb.toString();
        } catch (Throwable e) {
            return "(erro ao ler muguet.log: " + e.getMessage() + ")";
        }
    }

    private static String captureOwnLogcat(int lines) {
        StringBuilder sb = new StringBuilder();
        try {
            int pid = Process.myPid();
            java.lang.Process p = Runtime.getRuntime().exec(
                new String[]{"logcat", "-d", "-t", String.valueOf(lines), "--pid=" + pid});
            try (BufferedReader br = new BufferedReader(new InputStreamReader(p.getInputStream()))) {
                String line;
                while ((line = br.readLine()) != null) {
                    sb.append("  ").append(line).append("\n");
                }
            }
            p.destroy();
        } catch (Throwable e) {
            sb.append("  (logcat indisponivel: ").append(e.getMessage()).append(")\n");
        }
        return sb.toString();
    }

    private static String dumpMainThreadStack() {
        StringBuilder sb = new StringBuilder();
        try {
            Thread main = Looper.getMainLooper().getThread();
            sb.append("  MainThread state=").append(main.getState()).append("\n");
            StackTraceElement[] st = main.getStackTrace();
            for (int i = 0; i < Math.min(st.length, 15); i++) {
                sb.append("    at ").append(st[i].toString()).append("\n");
            }
        } catch (Throwable ignored) {}
        return sb.toString();
    }

    private static void runLoop(Activity act, Context ctx, File filesRoot, File logFile) {
        try {
            String chip = (Build.VERSION.SDK_INT >= 31) ? Build.SOC_MODEL : Build.HARDWARE;
            append(logFile, "=== NOVA SESSAO GTA V MOBILE BR (v1.0.53-br) ===");
            append(logFile, "Aparelho: " + Build.MANUFACTURER + " " + Build.MODEL
                + " | Chip: " + chip + " | Android " + Build.VERSION.RELEASE + " (API " + Build.VERSION.SDK_INT + ")");
            append(logFile, "Config: " + readConfigSummary(filesRoot));

            ActivityManager am = (ActivityManager) ctx.getSystemService(Context.ACTIVITY_SERVICE);
            ActivityManager.MemoryInfo mi = new ActivityManager.MemoryInfo();
            Debug.MemoryInfo dmi = new Debug.MemoryInfo();

            long lastPresents = -1;
            long lastTimeMs = System.currentTimeMillis();
            int stallCount = 0;
            boolean freezeDumped = false;

            while (!act.isFinishing() && !act.isDestroyed()) {
                try {
                    act.runOnUiThread(() -> {
                        try {
                            if (act.getWindow() != null) {
                                act.getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
                            }
                        } catch (Throwable ignored) {}
                    });
                } catch (Throwable ignored) {}
                Thread.sleep(4000);
                long nowMs = System.currentTimeMillis();
                long curPresents = readNativePresents(act);
                double dtSec = Math.max(0.5, (nowMs - lastTimeMs) / 1000.0);
                double fps = (lastPresents >= 0 && curPresents >= lastPresents)
                    ? (curPresents - lastPresents) / dtSec : -1.0;

                long availMb = -1;
                boolean lowMem = false;
                if (am != null) {
                    am.getMemoryInfo(mi);
                    availMb = mi.availMem / (1024 * 1024);
                    lowMem = mi.lowMemory;
                }
                Debug.getMemoryInfo(dmi);
                int pssMb = dmi.getTotalPss() / 1024;
                long natMb = Debug.getNativeHeapAllocatedSize() / (1024 * 1024);
                String bat = getBatteryInfo(ctx);
                String therm = getThermalName(ctx);

                append(logFile, String.format(Locale.US,
                    "FPS=%.1f (frames=%d) | PSS=%dMB NatHeap=%dMB RAMLivre=%dMB%s | Bat=%s Term=%s",
                    fps, curPresents, pssMb, natMb, availMb, lowMem ? "[LOWMEM!]" : "", bat, therm));

                boolean focused = false;
                try { focused = act.hasWindowFocus(); } catch (Throwable ignored) {}

                if (curPresents > 30 && curPresents == lastPresents && focused) {
                    stallCount++;
                    if (stallCount >= 2 && !freezeDumped) {
                        freezeDumped = true;
                        append(logFile, "!!! [FREEZE DETECTADO: 0 frames em " + (stallCount * 4)
                            + "s | PSS=" + pssMb + "MB | RAMLivre=" + availMb + "MB | Term=" + therm + "] !!!");
                        append(logFile, dumpMainThreadStack());
                        append(logFile, "--- Diagnostico do Motor (muguet.log) ---\n" + extractMuguetDiagnostics(filesRoot));
                        append(logFile, "--- Ultimos logs do processo (logcat) ---\n" + captureOwnLogcat(60));
                    }
                } else {
                    if (freezeDumped && curPresents > lastPresents) {
                        append(logFile, "[RECUPERADO] Jogo voltou a renderizar frames (frames=" + curPresents + ")");
                    }
                    stallCount = 0;
                    freezeDumped = false;
                }

                lastPresents = curPresents;
                lastTimeMs = nowMs;
            }
            append(logFile, "=== SESSAO ENCERRADA NORMALMENTE ===");
        } catch (Throwable e) {
            append(logFile, "Telemetry erro: " + e.getMessage());
        } finally {
            running = false;
        }
    }
}
