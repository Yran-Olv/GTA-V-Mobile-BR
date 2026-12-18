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

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStreamReader;
import java.lang.reflect.Method;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * Lightweight background Telemetry & Freeze Watchdog for GTA V Mobile BR.
 * Logs FPS (nativePresents), RAM/PSS, Battery/Thermal status every 5s,
 * detects freezes (>= 8s with 0 new frames), and captures logcat + stack trace automatically.
 */
public class GameTelemetry {

    private static volatile boolean running = false;
    private static volatile File activeLogFile = null;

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
        activeLogFile = logFile;

        installCrashHandler(logFile);

        if (running) return;
        running = true;

        final Context appCtx = act.getApplicationContext();
        final File filesRoot = root;
        Thread t = new Thread(() -> runLoop(act, appCtx, filesRoot, logFile), "GTAVBR-Telemetry");
        t.setDaemon(true);
        t.setPriority(Thread.MIN_PRIORITY);
        t.start();
    }

    private static void installCrashHandler(final File logFile) {
        final Thread.UncaughtExceptionHandler prev = Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler((thread, ex) -> {
            try {
                append(logFile, "=== [CRASH JAVA DETECTADO] Thread=" + thread.getName() + " ===\n"
                    + android.util.Log.getStackTraceString(ex) + "\n"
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
            append(logFile, "=== NOVA SESSAO GTA V MOBILE BR (v1.0.41-br) ===");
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

                // Freeze Watchdog: once engine has rendered frames (>30), check for >= 8s stall while focused
                boolean focused = false;
                try { focused = act.hasWindowFocus(); } catch (Throwable ignored) {}

                if (curPresents > 30 && curPresents == lastPresents && focused) {
                    stallCount++;
                    if (stallCount >= 2 && !freezeDumped) { // >= 8 seconds frozen!
                        freezeDumped = true;
                        append(logFile, "!!! [FREEZE DETECTADO: 0 frames em " + (stallCount * 4)
                            + "s | PSS=" + pssMb + "MB | RAMLivre=" + availMb + "MB | Term=" + therm + "] !!!");
                        append(logFile, dumpMainThreadStack());
                        append(logFile, "--- Ultimos logs do motor (logcat) ---\n" + captureOwnLogcat(80));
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
