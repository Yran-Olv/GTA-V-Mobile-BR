package com.yrandev.gtavbr;

import android.app.Activity;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioManager;
import android.media.AudioTrack;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;

import java.io.InputStream;
import java.util.Random;

/**
 * Classic Rockstar-inspired animated intro ("Yran_Dev Apresenta" -> "GTA 5 MOBILE")
 * combining GTA San Andreas / Bully comic panel wipes, golden emblem stamp,
 * GTA V police strobe edges, 35mm film grain, and synchronized synthesized audio.
 */
public class RockstarIntroOverlay {

    private static final long TOTAL_DURATION_MS = 5350L;
    private static final long FADE_OUT_START_MS = 4800L;
    private static final long SKIP_ALLOWED_MS = 1100L;

    private final Activity activity;
    private final Runnable onFinished;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private IntroCanvasView introView;
    private volatile boolean finished = false;
    private volatile AudioTrack audioTrack;
    private Thread audioThread;

    public RockstarIntroOverlay(Activity activity, Runnable onFinished) {
        this.activity = activity;
        this.onFinished = onFinished;
    }

    public void showIn(FrameLayout rootContainer) {
        if (rootContainer == null) {
            finishNow();
            return;
        }
        introView = new IntroCanvasView(activity);
        introView.setKeepScreenOn(true);
        if (Build.VERSION.SDK_INT >= 21) {
            introView.setElevation(48f);
        }
        rootContainer.addView(introView, new FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        introView.bringToFront();
        startAudioSynth();
        introView.startAnim();
    }

    public void release() {
        finished = true;
        stopAudio();
        if (introView != null) {
            introView.stopAnim();
        }
    }

    private void finishNow() {
        if (finished) return;
        finished = true;
        stopAudio();
        mainHandler.post(() -> {
            if (introView != null) {
                introView.stopAnim();
                if (introView.getParent() instanceof ViewGroup) {
                    ((ViewGroup) introView.getParent()).removeView(introView);
                }
                introView = null;
            }
            if (onFinished != null) {
                onFinished.run();
            }
        });
    }

    private void stopAudio() {
        final AudioTrack track = audioTrack;
        audioTrack = null;
        if (track != null) {
            try {
                if (track.getPlayState() == AudioTrack.PLAYSTATE_PLAYING) {
                    track.stop();
                }
            } catch (Throwable ignored) {}
            try {
                track.release();
            } catch (Throwable ignored) {}
        }
    }

    /**
     * Generates a synchronized 5.1s 44.1kHz PCM soundtrack inspired by classic Rockstar intros:
     * - 0.00s: warm cinematic sub drone + subtle film crackle + distant police chirp
     * - 0.65s: heavy golden emblem stamp impact (sub drop + metallic ring)
     * - 1.20s: film-gate clack on "APRESENTA"
     * - 2.55s: 3 rapid comic-panel wipe snaps (San Andreas / Bully vibe)
     * - 2.85s: GTA 5 MOBILE reveal hit + West Coast G-Funk / brass synth hook + 808 groove
     */
    private void startAudioSynth() {
        audioThread = new Thread(() -> {
            try {
                final int sr = 44100;
                final double durSec = 5.15;
                final int n = (int) (sr * durSec);
                final short[] pcm = new short[n];
                final Random rng = new Random(1337L);

                // Pre-generate subtle filtered noise state
                double lpNoise = 0.0;
                double synthPhase = 0.0;
                double brassPhase1 = 0.0;
                double brassPhase2 = 0.0;
                double bassPhase = 0.0;
                double sirenPhase = 0.0;

                // West-Coast G-Funk / Rockstar inspired 5-note riff (startSec, durSec, freqHz, glideToHz)
                final double[][] leadNotes = {
                    {2.92, 0.24, 293.66, 293.66}, // D4
                    {3.18, 0.20, 349.23, 349.23}, // F4
                    {3.40, 0.22, 392.00, 392.00}, // G4
                    {3.64, 0.24, 440.00, 440.00}, // A4
                    {3.90, 0.85, 523.25, 587.33}, // C5 -> D5 classic G-Funk glide!
                };

                // Bass groove notes (startSec, durSec, freqHz)
                final double[][] bassNotes = {
                    {2.85, 0.42, 73.42},  // D2
                    {3.32, 0.25, 73.42},  // D2
                    {3.62, 0.26, 65.41},  // C2
                    {3.90, 0.90, 55.00},  // A1
                };

                // Panel wipe snap timestamps
                final double[] wipeTimes = {2.55, 2.65, 2.75};

                for (int i = 0; i < n; i++) {
                    if (finished) return;
                    double t = i / (double) sr;
                    double s = 0.0;

                    double white = rng.nextDouble() * 2.0 - 1.0;
                    lpNoise = lpNoise * 0.88 + white * 0.12;

                    // 1. Subtle 35mm vinyl/projector crackle throughout intro (0.0s - 2.8s)
                    if (t < 2.85) {
                        if (rng.nextInt(1400) == 0) {
                            s += (rng.nextDouble() * 0.16 - 0.08);
                        }
                        s += lpNoise * 0.015;
                    }

                    // 2. Cinematic sub drone (0.0s - 2.55s)
                    if (t < 2.60) {
                        double env = Math.min(1.0, t / 0.35) * Math.min(1.0, Math.max(0.0, (2.60 - t) / 0.25));
                        double drone = Math.sin(2.0 * Math.PI * 55.0 * t) * 0.22
                                     + Math.sin(2.0 * Math.PI * 110.0 * t) * 0.08
                                     + Math.sin(2.0 * Math.PI * 82.41 * t) * 0.05;
                        s += drone * env;
                    }

                    // 3. Distant GTA V police siren sweep (0.08s - 0.72s)
                    if (t >= 0.08 && t < 0.72) {
                        double lt = t - 0.08;
                        double env = Math.sin(Math.PI * (lt / 0.64));
                        double fSiren = 640.0 + 260.0 * Math.sin(2.0 * Math.PI * 2.4 * lt);
                        sirenPhase += 2.0 * Math.PI * fSiren / sr;
                        s += Math.sin(sirenPhase) * 0.10 * env;
                    }

                    // 4. Emblem Stamp Impact at 0.65s (Y* YRAN_DEV slam!)
                    if (t >= 0.65 && t < 1.35) {
                        double lt = t - 0.65;
                        double subEnv = Math.exp(-lt * 6.5);
                        double subFreq = 42.0 + 130.0 * Math.exp(-lt * 22.0);
                        s += Math.sin(2.0 * Math.PI * subFreq * lt) * 0.55 * subEnv;
                        // Metallic crest hit
                        double hitEnv = Math.exp(-lt * 18.0);
                        double metal = Math.sin(2.0 * Math.PI * 587.0 * lt) * 0.16
                                     + Math.sin(2.0 * Math.PI * 1174.0 * lt) * 0.10
                                     + Math.sin(2.0 * Math.PI * 1864.0 * lt) * 0.06
                                     + white * 0.28 * Math.exp(-lt * 45.0);
                        s += metal * hitEnv;
                    }

                    // 5. Crisp film-gate clack for "APRESENTA" at 1.22s
                    if (t >= 1.22 && t < 1.32) {
                        double lt = t - 1.22;
                        double env = Math.exp(-lt * 65.0);
                        s += (Math.sin(2.0 * Math.PI * 950.0 * lt) * 0.18 + white * 0.25) * env;
                    }

                    // 6. 3 Comic-Panel Wipe Snaps (2.55s, 2.65s, 2.75s)
                    for (int w = 0; w < wipeTimes.length; w++) {
                        double wt = t - wipeTimes[w];
                        if (wt >= 0.0 && wt < 0.09) {
                            double env = Math.exp(-wt * 42.0);
                            double fSwipe = (340.0 + w * 180.0) + wt * 6500.0;
                            s += (Math.sin(2.0 * Math.PI * fSwipe * wt) * 0.22 + white * 0.30) * env;
                        }
                    }

                    // 7. GTA 5 MOBILE Title Reveal Kick + Crash at 2.85s
                    if (t >= 2.85 && t < 3.65) {
                        double lt = t - 2.85;
                        double kickEnv = Math.exp(-lt * 7.5);
                        double kickFreq = 38.0 + 165.0 * Math.exp(-lt * 28.0);
                        s += Math.sin(2.0 * Math.PI * kickFreq * lt) * 0.62 * kickEnv;
                        // Warm snare/cymbal shimmer
                        double shimEnv = Math.exp(-lt * 5.2);
                        s += (white - lpNoise) * 0.14 * shimEnv;
                    }

                    // Tight crisp snare/clap on beat at 3.38s and 3.90s
                    double[] snareTimes = {3.38, 3.90};
                    for (double st : snareTimes) {
                        double lt = t - st;
                        if (lt >= 0.0 && lt < 0.14) {
                            double env = Math.exp(-lt * 28.0);
                            s += (white * 0.26 + Math.sin(2.0 * Math.PI * 195.0 * lt) * 0.18) * env;
                        }
                    }

                    // 8. West Coast G-Funk / Brass Synth Lead Riff (2.92s - 4.85s)
                    for (double[] note : leadNotes) {
                        double nt = t - note[0];
                        if (nt >= 0.0 && nt < note[1] + 0.18) {
                            double dur = note[1];
                            double attack = Math.min(1.0, nt / 0.018);
                            double release = (nt > dur) ? Math.exp(-(nt - dur) * 14.0) : 1.0;
                            double glideFrac = Math.min(1.0, nt / 0.12);
                            double freq = note[2] + (note[3] - note[2]) * glideFrac;
                            // Subtle vibrato on final held note
                            if (dur > 0.5 && nt > 0.16) {
                                freq *= (1.0 + 0.008 * Math.sin(2.0 * Math.PI * 5.8 * nt));
                            }
                            synthPhase += 2.0 * Math.PI * freq / sr;
                            // Rich G-Funk sine + soft square/saw harmonics
                            double tone = Math.sin(synthPhase) * 0.55
                                        + Math.sin(synthPhase * 2.0) * 0.22
                                        + Math.sin(synthPhase * 3.0) * 0.10
                                        + Math.sin(synthPhase * 4.0) * 0.05;
                            s += tone * 0.28 * attack * release;
                        }
                    }

                    // 9. Warm Brass Pad Chord (D minor 7) under title reveal (2.88s - 4.90s)
                    if (t >= 2.88 && t < 4.95) {
                        double lt = t - 2.88;
                        double env = Math.min(1.0, lt / 0.16) * Math.min(1.0, Math.max(0.0, (4.95 - t) / 0.55));
                        brassPhase1 += 2.0 * Math.PI * 146.83 / sr; // D3
                        brassPhase2 += 2.0 * Math.PI * 220.00 / sr; // A3
                        double pad = Math.sin(brassPhase1) * 0.12
                                   + Math.sin(brassPhase1 * 2.0) * 0.05
                                   + Math.sin(brassPhase2) * 0.10
                                   + Math.sin(2.0 * Math.PI * 174.61 * t) * 0.08; // F3
                        s += pad * env;
                    }

                    // 10. Deep 808 Bassline
                    for (double[] bn : bassNotes) {
                        double bt = t - bn[0];
                        if (bt >= 0.0 && bt < bn[1]) {
                            double env = Math.min(1.0, bt / 0.01) * Math.exp(-bt * 2.6);
                            bassPhase += 2.0 * Math.PI * bn[2] / sr;
                            s += (Math.sin(bassPhase) * 0.36 + Math.sin(bassPhase * 2.0) * 0.09) * env;
                        }
                    }

                    // Master soft-clip + clean fade-out at end
                    double endFade = (t > 4.65) ? Math.max(0.0, (durSec - t) / (durSec - 4.65)) : 1.0;
                    double out = Math.tanh(s * 0.95) * 0.82 * endFade;
                    pcm[i] = (short) Math.max(-32767, Math.min(32767, (int) (out * 32767.0)));
                }

                if (finished) return;

                int bufBytes = pcm.length * 2;
                AudioTrack track;
                if (Build.VERSION.SDK_INT >= 21) {
                    track = new AudioTrack(
                        new AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_GAME)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build(),
                        new AudioFormat.Builder()
                            .setSampleRate(sr)
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .build(),
                        bufBytes,
                        AudioTrack.MODE_STATIC,
                        AudioManager.AUDIO_SESSION_ID_GENERATE
                    );
                } else {
                    track = new AudioTrack(
                        AudioManager.STREAM_MUSIC,
                        sr,
                        AudioFormat.CHANNEL_OUT_MONO,
                        AudioFormat.ENCODING_PCM_16BIT,
                        bufBytes,
                        AudioTrack.MODE_STATIC
                    );
                }

                if (finished) {
                    track.release();
                    return;
                }
                audioTrack = track;
                track.write(pcm, 0, pcm.length);
                track.play();
            } catch (Throwable ignored) {
                // Fail silently if audio device unavailable
            }
        }, "GTAVBR-IntroAudio");
        audioThread.setDaemon(true);
        audioThread.start();
    }

    private class IntroCanvasView extends View {
        private long startTimeMs = 0L;
        private boolean running = false;
        private Bitmap heroBmp;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint strokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path panelPath = new Path();
        private final Path starPath = new Path();
        private final RectF tmpRect = new RectF();
        private final Rect srcRect = new Rect();
        private final Rect dstRect = new Rect();
        private final Random grainRng = new Random();
        private final Typeface boldSans = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD);
        private final Typeface blackCondensed = Typeface.create("sans-serif-condensed", Typeface.BOLD);
        private final Typeface heavySerif = Typeface.create(Typeface.SERIF, Typeface.BOLD);

        private final Runnable frameTick = new Runnable() {
            @Override
            public void run() {
                if (!running) return;
                long elapsed = SystemClock.uptimeMillis() - startTimeMs;
                if (elapsed >= TOTAL_DURATION_MS) {
                    finishNow();
                    return;
                }
                invalidate();
                postOnAnimation(this);
            }
        };

        IntroCanvasView(Context ctx) {
            super(ctx);
            setClickable(true);
            setFocusable(true);
            try (InputStream is = ctx.getAssets().open("hero_gtav.png")) {
                heroBmp = BitmapFactory.decodeStream(is);
            } catch (Throwable ignored) {}
        }

        void startAnim() {
            startTimeMs = SystemClock.uptimeMillis();
            running = true;
            postOnAnimation(frameTick);
        }

        void stopAnim() {
            running = false;
            removeCallbacks(frameTick);
            if (heroBmp != null && !heroBmp.isRecycled()) {
                heroBmp.recycle();
                heroBmp = null;
            }
        }

        @Override
        public boolean onTouchEvent(MotionEvent event) {
            if (event.getAction() == MotionEvent.ACTION_DOWN) {
                long elapsed = SystemClock.uptimeMillis() - startTimeMs;
                if (elapsed >= SKIP_ALLOWED_MS) {
                    finishNow();
                }
            }
            return true;
        }

        private float clamp01(float v) {
            return v < 0f ? 0f : (v > 1f ? 1f : v);
        }

        private float easeOutBack(float t) {
            float c1 = 1.70158f;
            float c3 = c1 + 1f;
            float p = t - 1f;
            return 1f + c3 * p * p * p + c1 * p * p;
        }

        private float easeOutCubic(float t) {
            float p = 1f - t;
            return 1f - p * p * p;
        }

        private void buildStarPath(Path out, float cx, float cy, float outerR, float innerR) {
            out.reset();
            for (int i = 0; i < 10; i++) {
                double ang = -Math.PI / 2.0 + i * (Math.PI / 5.0);
                float r = (i % 2 == 0) ? outerR : innerR;
                float x = cx + (float) (Math.cos(ang) * r);
                float y = cy + (float) (Math.sin(ang) * r);
                if (i == 0) out.moveTo(x, y);
                else out.lineTo(x, y);
            }
            out.close();
        }

        @Override
        protected void onDraw(Canvas canvas) {
            int w = getWidth();
            int h = getHeight();
            if (w <= 0 || h <= 0) return;

            long elapsed = SystemClock.uptimeMillis() - startTimeMs;
            float t = elapsed / 1000f;
            float d = getResources().getDisplayMetrics().density;

            // Global fade out at end so it melts seamlessly into the launcher
            float masterAlpha = 1f;
            if (elapsed > FADE_OUT_START_MS) {
                masterAlpha = 1f - clamp01((elapsed - FADE_OUT_START_MS) / (float) (TOTAL_DURATION_MS - FADE_OUT_START_MS));
            }
            int mAlpha = (int) (255 * masterAlpha);
            if (mAlpha <= 0) return;

            int saveLayer = canvas.saveLayerAlpha(0, 0, w, h, mAlpha);

            // Base cinema black background
            canvas.drawColor(Color.parseColor("#05070B"));

            // Subtle red & blue GTA V police strobe edge glow
            float strobePhase = (float) Math.sin(t * 14.0);
            int redA = (int) ((strobePhase > 0 ? strobePhase : 0f) * (t < 2.8f ? 42f : 56f));
            int blueA = (int) ((strobePhase < 0 ? -strobePhase : 0f) * (t < 2.8f ? 48f : 64f));
            if (redA > 2) {
                paint.setShader(new RadialGradient(0, h * 0.5f, w * 0.45f,
                    Color.argb(redA, 239, 68, 68), Color.TRANSPARENT, Shader.TileMode.CLAMP));
                canvas.drawRect(0, 0, w, h, paint);
                paint.setShader(null);
            }
            if (blueA > 2) {
                paint.setShader(new RadialGradient(w, h * 0.5f, w * 0.45f,
                    Color.argb(blueA, 59, 130, 246), Color.TRANSPARENT, Shader.TileMode.CLAMP));
                canvas.drawRect(0, 0, w, h, paint);
                paint.setShader(null);
            }

            // =================================================================
            // ACT I (0.60s - 2.65s): Classic Rockstar-style Golden Badge Stamp
            // "Y★" -> "YRAN_DEV" / "APRESENTA"
            // =================================================================
            if (t >= 0.55f && t < 2.75f) {
                float stampT = clamp01((t - 0.62f) / 0.34f);
                float outFade = (t > 2.40f) ? (1f - clamp01((t - 2.40f) / 0.25f)) : 1f;
                float scale = (t < 0.62f) ? 1.8f : (1.55f - 0.55f * easeOutBack(stampT));
                float alphaF = clamp01((t - 0.58f) / 0.10f) * outFade;

                float cx = w * 0.5f;
                float cy = h * 0.40f;
                float badgeSize = Math.min(w, h) * 0.27f;

                canvas.save();
                canvas.translate(cx, cy);
                canvas.scale(scale, scale);

                // Warm amber outer glow
                paint.setShader(new RadialGradient(0, 0, badgeSize * 1.15f,
                    Color.argb((int) (95 * alphaF), 245, 158, 11), Color.TRANSPARENT, Shader.TileMode.CLAMP));
                canvas.drawCircle(0, 0, badgeSize * 1.15f, paint);
                paint.setShader(null);

                // Rounded golden Rockstar-inspired badge
                float half = badgeSize * 0.5f;
                tmpRect.set(-half, -half, half, half);
                paint.setStyle(Paint.Style.FILL);
                paint.setShader(new LinearGradient(-half, -half, half, half,
                    Color.parseColor("#FBBF24"), Color.parseColor("#D97706"), Shader.TileMode.CLAMP));
                paint.setAlpha((int) (255 * alphaF));
                canvas.drawRoundRect(tmpRect, badgeSize * 0.16f, badgeSize * 0.16f, paint);
                paint.setShader(null);

                // Thick black border + crisp white rim
                strokePaint.setStyle(Paint.Style.STROKE);
                strokePaint.setStrokeWidth(badgeSize * 0.065f);
                strokePaint.setColor(Color.BLACK);
                strokePaint.setAlpha((int) (255 * alphaF));
                canvas.drawRoundRect(tmpRect, badgeSize * 0.16f, badgeSize * 0.16f, strokePaint);

                tmpRect.inset(-badgeSize * 0.045f, -badgeSize * 0.045f);
                strokePaint.setStrokeWidth(badgeSize * 0.02f);
                strokePaint.setColor(Color.WHITE);
                strokePaint.setAlpha((int) (220 * alphaF));
                canvas.drawRoundRect(tmpRect, badgeSize * 0.18f, badgeSize * 0.18f, strokePaint);

                // Bold "Y" emblem inside badge
                textPaint.setTypeface(boldSans);
                textPaint.setTextAlign(Paint.Align.CENTER);
                textPaint.setTextSize(badgeSize * 0.64f);
                textPaint.setColor(Color.BLACK);
                textPaint.setAlpha((int) (255 * alphaF));
                canvas.drawText("Y", -badgeSize * 0.10f, badgeSize * 0.23f, textPaint);

                // Classic 5-point Star beside the Y (signature Rockstar homage!)
                buildStarPath(starPath, badgeSize * 0.25f, badgeSize * 0.16f, badgeSize * 0.19f, badgeSize * 0.08f);
                paint.setStyle(Paint.Style.FILL);
                paint.setColor(Color.WHITE);
                paint.setAlpha((int) (255 * alphaF));
                canvas.drawPath(starPath, paint);
                strokePaint.setStrokeWidth(badgeSize * 0.03f);
                strokePaint.setColor(Color.BLACK);
                strokePaint.setAlpha((int) (255 * alphaF));
                canvas.drawPath(starPath, strokePaint);

                // Animated diagonal shine sweep across badge (1.35s - 2.10s)
                if (t > 1.30f && t < 2.15f) {
                    float glint = clamp01((t - 1.30f) / 0.70f);
                    float gx = -half * 1.6f + glint * (badgeSize * 2.2f);
                    canvas.save();
                    tmpRect.set(-half, -half, half, half);
                    canvas.clipRect(tmpRect);
                    paint.setColor(Color.argb((int) (135 * alphaF), 255, 255, 255));
                    panelPath.reset();
                    panelPath.moveTo(gx, -half);
                    panelPath.lineTo(gx + badgeSize * 0.22f, -half);
                    panelPath.lineTo(gx - badgeSize * 0.06f, half);
                    panelPath.lineTo(gx - badgeSize * 0.28f, half);
                    panelPath.close();
                    canvas.drawPath(panelPath, paint);
                    canvas.restore();
                }

                canvas.restore();

                // Impact flash on badge slam (0.65s)
                if (t >= 0.64f && t < 0.84f) {
                    float fl = 1f - clamp01((t - 0.64f) / 0.20f);
                    canvas.drawColor(Color.argb((int) (120 * fl), 255, 240, 200));
                }

                // "YRAN_DEV" bold typography
                if (t >= 0.82f) {
                    float nameT = easeOutCubic(clamp01((t - 0.82f) / 0.35f));
                    int na = (int) (255 * nameT * outFade);
                    float yName = cy + badgeSize * 0.82f + (1f - nameT) * (12f * d);
                    textPaint.setTypeface(blackCondensed);
                    textPaint.setTextAlign(Paint.Align.CENTER);
                    textPaint.setTextSize(30f * d);
                    if (Build.VERSION.SDK_INT >= 21) textPaint.setLetterSpacing(0.22f);
                    textPaint.setColor(Color.WHITE);
                    textPaint.setAlpha(na);
                    canvas.drawText("YRAN_DEV", cx, yName, textPaint);
                }

                // "APRESENTA" with expanding gold cinematic bars
                if (t >= 1.20f) {
                    float apT = easeOutCubic(clamp01((t - 1.20f) / 0.38f));
                    int aa = (int) (255 * apT * outFade);
                    float yAp = cy + badgeSize * 0.82f + 28f * d;

                    textPaint.setTypeface(boldSans);
                    textPaint.setTextAlign(Paint.Align.CENTER);
                    textPaint.setTextSize(13f * d);
                    if (Build.VERSION.SDK_INT >= 21) textPaint.setLetterSpacing(0.45f);
                    textPaint.setColor(Color.parseColor("#F59E0B"));
                    textPaint.setAlpha(aa);
                    canvas.drawText("APRESENTA", cx, yAp, textPaint);

                    float barW = 54f * d * apT;
                    float gap = 74f * d;
                    paint.setStyle(Paint.Style.FILL);
                    paint.setColor(Color.parseColor("#F59E0B"));
                    paint.setAlpha((int) (200 * apT * outFade));
                    canvas.drawRect(cx - gap - barW, yAp - 5f * d, cx - gap, yAp - 3f * d, paint);
                    canvas.drawRect(cx + gap, yAp - 5f * d, cx + gap + barW, yAp - 3f * d, paint);
                }
            }

            // =================================================================
            // ACT II (2.52s - 2.92s): Classic San Andreas / Bully Slanted Comic Panel Wipes
            // =================================================================
            if (t >= 2.52f && t < 2.98f) {
                float wt = clamp01((t - 2.52f) / 0.42f);
                int[] stripeColors = {
                    Color.parseColor("#F59E0B"), // Rockstar Amber
                    Color.parseColor("#10B981"), // GTA V Emerald
                    Color.parseColor("#1D4ED8")  // Policia BR Blue
                };
                for (int i = 0; i < 3; i++) {
                    float st = clamp01((wt - i * 0.14f) / 0.55f);
                    if (st <= 0f || st >= 1f) continue;
                    float xLead = -w * 0.35f + st * (w * 1.75f);
                    float bw = w * 0.24f;
                    float slant = w * 0.12f;
                    panelPath.reset();
                    panelPath.moveTo(xLead, 0);
                    panelPath.lineTo(xLead + bw, 0);
                    panelPath.lineTo(xLead + bw - slant, h);
                    panelPath.lineTo(xLead - slant, h);
                    panelPath.close();
                    paint.setStyle(Paint.Style.FILL);
                    paint.setColor(stripeColors[i]);
                    paint.setAlpha(235);
                    canvas.drawPath(panelPath, paint);

                    strokePaint.setStyle(Paint.Style.STROKE);
                    strokePaint.setStrokeWidth(4f * d);
                    strokePaint.setColor(Color.BLACK);
                    strokePaint.setAlpha(255);
                    canvas.drawPath(panelPath, strokePaint);
                }
            }

            // =================================================================
            // ACT III (2.82s - 5.35s): "GTA 5 MOBILE" Comic-Framed Hero Title Reveal
            // =================================================================
            if (t >= 2.82f) {
                float rt = clamp01((t - 2.82f) / 0.45f);
                float ease = easeOutCubic(rt);

                // Framed slanted comic backdrop with hero_gtav.png (slow Ken Burns zoom)
                if (heroBmp != null && !heroBmp.isRecycled()) {
                    float zoom = 1.04f + 0.06f * clamp01((t - 2.82f) / 2.2f);
                    canvas.save();
                    // Classic Rockstar tilted comic-panel clip in center-back
                    panelPath.reset();
                    float padX = w * 0.06f;
                    float padY = h * 0.08f;
                    panelPath.moveTo(padX + w * 0.04f, padY);
                    panelPath.lineTo(w - padX, padY);
                    panelPath.lineTo(w - padX - w * 0.04f, h - padY);
                    panelPath.lineTo(padX, h - padY);
                    panelPath.close();
                    canvas.clipPath(panelPath);

                    canvas.scale(zoom, zoom, w * 0.5f, h * 0.5f);
                    srcRect.set(0, 0, heroBmp.getWidth(), heroBmp.getHeight());
                    dstRect.set(0, 0, w, h);
                    paint.setAlpha((int) (105 * ease));
                    canvas.drawBitmap(heroBmp, srcRect, dstRect, paint);
                    paint.setAlpha(255);
                    canvas.restore();

                    // Thick black & gold comic panel border around background art
                    strokePaint.setStyle(Paint.Style.STROKE);
                    strokePaint.setStrokeWidth(3f * d);
                    strokePaint.setColor(Color.argb((int) (130 * ease), 245, 158, 11));
                    canvas.drawPath(panelPath, strokePaint);
                }

                // Dark cinema vignette over hero so title pops crisply
                paint.setShader(new RadialGradient(w * 0.5f, h * 0.48f, w * 0.65f,
                    Color.argb((int) (135 * ease), 6, 9, 14),
                    Color.argb((int) (245 * ease), 4, 6, 10),
                    Shader.TileMode.CLAMP));
                canvas.drawRect(0, 0, w, h, paint);
                paint.setShader(null);

                // White/emerald reveal flash at 2.85s
                if (t < 3.08f) {
                    float fl = 1f - clamp01((t - 2.82f) / 0.26f);
                    canvas.drawColor(Color.argb((int) (130 * fl), 255, 255, 255));
                }

                float cx = w * 0.5f;
                float cy = h * 0.45f;
                float titleScale = 1.24f - 0.24f * easeOutBack(clamp01((t - 2.84f) / 0.42f));

                canvas.save();
                canvas.translate(cx, cy);
                canvas.scale(titleScale, titleScale);

                // Small header: "YRAN_DEV • EDIÇÃO BRASILEIRA"
                textPaint.setTypeface(boldSans);
                textPaint.setTextAlign(Paint.Align.CENTER);
                textPaint.setTextSize(11f * d);
                if (Build.VERSION.SDK_INT >= 21) textPaint.setLetterSpacing(0.32f);
                textPaint.setColor(Color.parseColor("#34D399"));
                textPaint.setAlpha((int) (255 * ease));
                canvas.drawText("GRAND THEFT AUTO", 0, -48f * d, textPaint);

                // Main iconic heavy outlined title: "GTA 5"
                String mainTitle = "GTA 5";
                textPaint.setTypeface(heavySerif);
                textPaint.setTextAlign(Paint.Align.CENTER);
                textPaint.setTextSize(62f * d);
                if (Build.VERSION.SDK_INT >= 21) textPaint.setLetterSpacing(0.06f);

                // Heavy black GTA-style outline
                strokePaint.setTypeface(heavySerif);
                strokePaint.setTextAlign(Paint.Align.CENTER);
                strokePaint.setTextSize(62f * d);
                if (Build.VERSION.SDK_INT >= 21) strokePaint.setLetterSpacing(0.06f);
                strokePaint.setStyle(Paint.Style.STROKE);
                strokePaint.setStrokeWidth(9f * d);
                strokePaint.setStrokeJoin(Paint.Join.ROUND);
                strokePaint.setColor(Color.BLACK);
                strokePaint.setAlpha((int) (255 * ease));
                canvas.drawText(mainTitle, 0, 8f * d, strokePaint);

                // Crisp white-to-silver gradient fill
                textPaint.setShader(new LinearGradient(0, -46f * d, 0, 12f * d,
                    Color.WHITE, Color.parseColor("#D1D5DB"), Shader.TileMode.CLAMP));
                textPaint.setAlpha((int) (255 * ease));
                canvas.drawText(mainTitle, 0, 8f * d, textPaint);
                textPaint.setShader(null);

                // Classic GTA V emerald-gold ribbon badge: "MOBILE"
                float ribW = 196f * d;
                float ribH = 30f * d;
                float ribY = 22f * d;
                panelPath.reset();
                panelPath.moveTo(-ribW * 0.5f + 10f * d, ribY);
                panelPath.lineTo(ribW * 0.5f, ribY);
                panelPath.lineTo(ribW * 0.5f - 10f * d, ribY + ribH);
                panelPath.lineTo(-ribW * 0.5f, ribY + ribH);
                panelPath.close();

                paint.setStyle(Paint.Style.FILL);
                paint.setShader(new LinearGradient(-ribW * 0.5f, ribY, ribW * 0.5f, ribY + ribH,
                    Color.parseColor("#059669"), Color.parseColor("#10B981"), Shader.TileMode.CLAMP));
                paint.setAlpha((int) (255 * ease));
                canvas.drawPath(panelPath, paint);
                paint.setShader(null);

                strokePaint.setStyle(Paint.Style.STROKE);
                strokePaint.setStrokeWidth(2.5f * d);
                strokePaint.setColor(Color.parseColor("#FBBF24"));
                strokePaint.setAlpha((int) (240 * ease));
                canvas.drawPath(panelPath, strokePaint);

                textPaint.setTypeface(blackCondensed);
                textPaint.setTextAlign(Paint.Align.CENTER);
                textPaint.setTextSize(18f * d);
                if (Build.VERSION.SDK_INT >= 21) textPaint.setLetterSpacing(0.32f);
                textPaint.setColor(Color.WHITE);
                textPaint.setAlpha((int) (255 * ease));
                canvas.drawText("MOBILE", 0, ribY + 21f * d, textPaint);

                // Sub-caption: "EDICAO BR • YRAN_DEV"
                textPaint.setTypeface(boldSans);
                textPaint.setTextSize(10.5f * d);
                if (Build.VERSION.SDK_INT >= 21) textPaint.setLetterSpacing(0.24f);
                textPaint.setColor(Color.parseColor("#FBBF24"));
                textPaint.setAlpha((int) (230 * ease));
                canvas.drawText("EDICAO LITE MODS • PT-BR • POLICIA BR", 0, ribY + ribH + 20f * d, textPaint);

                canvas.restore();
            }

            // =================================================================
            // Subtle 35mm Cinema Grain + Scanlines + Bottom Loading Bar
            // =================================================================
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(Color.argb(18, 255, 255, 255));
            for (int g = 0; g < 36; g++) {
                float gx = grainRng.nextFloat() * w;
                float gy = grainRng.nextFloat() * h;
                canvas.drawRect(gx, gy, gx + 2f * d, gy + 1.5f * d, paint);
            }

            // Bottom Rockstar-style minimal loading bar + status caption
            float prog = clamp01(elapsed / (float) FADE_OUT_START_MS);
            float barMargin = w * 0.14f;
            float barY = h - 28f * d;
            float barH = 3.5f * d;
            tmpRect.set(barMargin, barY, w - barMargin, barY + barH);
            paint.setColor(Color.parseColor("#262C36"));
            canvas.drawRoundRect(tmpRect, barH, barH, paint);

            tmpRect.set(barMargin, barY, barMargin + (w - 2f * barMargin) * prog, barY + barH);
            paint.setShader(new LinearGradient(barMargin, barY, w - barMargin, barY,
                Color.parseColor("#F59E0B"), Color.parseColor("#10B981"), Shader.TileMode.CLAMP));
            canvas.drawRoundRect(tmpRect, barH, barH, paint);
            paint.setShader(null);

            String loadStep;
            if (t < 1.3f) loadStep = "INICIALIZANDO LAUNCHER BR...";
            else if (t < 2.6f) loadStep = "YRAN_DEV APRESENTA...";
            else if (t < 3.8f) loadStep = "CARREGANDO LOS SANTOS MOBILE...";
            else loadStep = "PREPARANDO SISTEMA E MODS BR...";

            textPaint.setTypeface(boldSans);
            textPaint.setTextSize(10f * d);
            if (Build.VERSION.SDK_INT >= 21) textPaint.setLetterSpacing(0.16f);
            textPaint.setTextAlign(Paint.Align.LEFT);
            textPaint.setColor(Color.parseColor("#9CA3AF"));
            canvas.drawText(loadStep, barMargin, barY - 7f * d, textPaint);

            if (elapsed >= SKIP_ALLOWED_MS) {
                textPaint.setTextAlign(Paint.Align.RIGHT);
                textPaint.setColor(Color.parseColor("#6B7280"));
                canvas.drawText("TOQUE PARA PULAR ▸", w - barMargin, barY - 7f * d, textPaint);
            }

            canvas.restoreToCount(saveLayer);
        }
    }
}
