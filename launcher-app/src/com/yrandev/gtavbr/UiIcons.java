package com.yrandev.gtavbr;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import android.widget.TextView;

/**
 * Crisp, anti-aliased Material/Lucide-style vector icons drawn natively via Android Canvas.
 * Replaces all emoji and Unicode symbols across the launcher and in-game Police BR overlay.
 */
public class UiIcons {

    public static final int PLAY     = 1;
    public static final int DOWNLOAD = 2;
    public static final int UPDATE   = 3;
    public static final int WAIT     = 4;
    public static final int RETRY    = 5;
    public static final int CHECK    = 6;
    public static final int CLOSE    = 7;
    public static final int PENDING  = 8;
    public static final int BOLT     = 9;
    public static final int DISPLAY  = 10;
    public static final int SLIDERS  = 11;
    public static final int STORAGE  = 12;
    public static final int SHIELD   = 13;
    public static final int LINK     = 14;
    public static final int AUTO     = 15;
    public static final int LOGS     = 16;
    public static final int GEAR     = 17;
    public static final int EXIT     = 18;
    public static final int FOLDER   = 19;

    public static Drawable make(Context ctx, int iconType, int sizeDp, int color) {
        float d = ctx.getResources().getDisplayMetrics().density;
        int px = Math.max(12, Math.round(sizeDp * d));
        VectorIconDrawable dr = new VectorIconDrawable(iconType, px, color);
        dr.setBounds(0, 0, px, px);
        return dr;
    }

    public static void setLeft(TextView tv, int iconType, int sizeDp, int color) {
        if (tv == null) return;
        if (iconType <= 0) {
            tv.setCompoundDrawables(null, null, null, null);
            return;
        }
        Drawable dr = make(tv.getContext(), iconType, sizeDp, color);
        float d = tv.getContext().getResources().getDisplayMetrics().density;
        tv.setCompoundDrawables(dr, null, null, null);
        tv.setCompoundDrawablePadding(Math.round(6 * d));
    }

    public static void setRight(TextView tv, int iconType, int sizeDp, int color) {
        if (tv == null) return;
        Drawable dr = make(tv.getContext(), iconType, sizeDp, color);
        float d = tv.getContext().getResources().getDisplayMetrics().density;
        tv.setCompoundDrawables(null, null, dr, null);
        tv.setCompoundDrawablePadding(Math.round(5 * d));
    }

    private static class VectorIconDrawable extends Drawable {
        private final int type;
        private final int sizePx;
        private final Paint strokePaint;
        private final Paint fillPaint;

        VectorIconDrawable(int type, int sizePx, int color) {
            this.type = type;
            this.sizePx = sizePx;

            strokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
            strokePaint.setColor(color);
            strokePaint.setStyle(Paint.Style.STROKE);
            strokePaint.setStrokeCap(Paint.Cap.ROUND);
            strokePaint.setStrokeJoin(Paint.Join.ROUND);

            fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
            fillPaint.setColor(color);
            fillPaint.setStyle(Paint.Style.FILL);
        }

        @Override public int getIntrinsicWidth() { return sizePx; }
        @Override public int getIntrinsicHeight() { return sizePx; }

        @Override
        public void draw(Canvas c) {
            int w = getBounds().width();
            int h = getBounds().height();
            if (w <= 0 || h <= 0) { w = sizePx; h = sizePx; }
            float s = Math.min(w, h) / 24f;
            float ox = getBounds().left + (w - 24f * s) * 0.5f;
            float oy = getBounds().top + (h - 24f * s) * 0.5f;

            c.save();
            c.translate(ox, oy);
            c.scale(s, s);
            strokePaint.setStrokeWidth(2.2f);

            Path p = new Path();
            switch (type) {
                case PLAY:
                    p.moveTo(6f, 4.5f);
                    p.lineTo(19.5f, 12f);
                    p.lineTo(6f, 19.5f);
                    p.close();
                    c.drawPath(p, fillPaint);
                    break;

                case DOWNLOAD:
                    c.drawLine(12f, 3.5f, 12f, 15.5f, strokePaint);
                    p.moveTo(7.5f, 11.5f);
                    p.lineTo(12f, 16f);
                    p.lineTo(16.5f, 11.5f);
                    c.drawPath(p, strokePaint);
                    p.reset();
                    p.moveTo(4f, 17f);
                    p.lineTo(4f, 19.5f);
                    p.lineTo(20f, 19.5f);
                    p.lineTo(20f, 17f);
                    c.drawPath(p, strokePaint);
                    break;

                case UPDATE:
                    c.drawCircle(12f, 12f, 9.2f, strokePaint);
                    c.drawLine(12f, 16.5f, 12f, 8f, strokePaint);
                    p.moveTo(8.2f, 11.5f);
                    p.lineTo(12f, 7.6f);
                    p.lineTo(15.8f, 11.5f);
                    c.drawPath(p, strokePaint);
                    break;

                case WAIT:
                    c.drawCircle(12f, 12f, 9f, strokePaint);
                    c.drawLine(12f, 7f, 12f, 12.2f, strokePaint);
                    c.drawLine(12f, 12.2f, 15.8f, 14.2f, strokePaint);
                    break;

                case RETRY:
                    c.drawArc(new RectF(4.2f, 4.2f, 19.8f, 19.8f), -60f, 290f, false, strokePaint);
                    p.moveTo(15.5f, 3.5f);
                    p.lineTo(19.5f, 6.2f);
                    p.lineTo(15.8f, 9.2f);
                    c.drawPath(p, strokePaint);
                    break;

                case CHECK:
                    p.moveTo(4.5f, 12.5f);
                    p.lineTo(9.5f, 17.5f);
                    p.lineTo(19.5f, 6.5f);
                    c.drawPath(p, strokePaint);
                    break;

                case CLOSE:
                    c.drawLine(6f, 6f, 18f, 18f, strokePaint);
                    c.drawLine(18f, 6f, 6f, 18f, strokePaint);
                    break;

                case PENDING:
                    c.drawCircle(12f, 12f, 7.5f, strokePaint);
                    break;

                case BOLT:
                    p.moveTo(13.5f, 2.5f);
                    p.lineTo(5f, 13.5f);
                    p.lineTo(11.5f, 13.5f);
                    p.lineTo(10.5f, 21.5f);
                    p.lineTo(19f, 10.5f);
                    p.lineTo(12.5f, 10.5f);
                    p.close();
                    c.drawPath(p, fillPaint);
                    break;

                case DISPLAY:
                    c.drawRoundRect(new RectF(3f, 4f, 21f, 16f), 2f, 2f, strokePaint);
                    c.drawLine(12f, 16f, 12f, 20f, strokePaint);
                    c.drawLine(8f, 20f, 16f, 20f, strokePaint);
                    break;

                case SLIDERS:
                    c.drawLine(4f, 7f, 20f, 7f, strokePaint);
                    c.drawLine(4f, 12f, 20f, 12f, strokePaint);
                    c.drawLine(4f, 17f, 20f, 17f, strokePaint);
                    c.drawCircle(9f, 7f, 2.2f, fillPaint);
                    c.drawCircle(15.5f, 12f, 2.2f, fillPaint);
                    c.drawCircle(10.5f, 17f, 2.2f, fillPaint);
                    break;

                case STORAGE:
                    c.drawRoundRect(new RectF(4f, 3.5f, 20f, 20.5f), 2f, 2f, strokePaint);
                    c.drawRect(new RectF(8f, 3.5f, 15.5f, 9.5f), strokePaint);
                    c.drawRect(new RectF(7.5f, 14f, 16.5f, 20.5f), strokePaint);
                    break;

                case SHIELD:
                    p.moveTo(12f, 2.5f);
                    p.lineTo(20f, 5.8f);
                    p.lineTo(20f, 11.5f);
                    p.cubicTo(20f, 16.5f, 16.5f, 19.8f, 12f, 21.5f);
                    p.cubicTo(7.5f, 19.8f, 4f, 16.5f, 4f, 11.5f);
                    p.lineTo(4f, 5.8f);
                    p.close();
                    c.drawPath(p, strokePaint);
                    p.reset();
                    p.moveTo(12f, 7.2f);
                    p.lineTo(13.3f, 10.2f);
                    p.lineTo(16.5f, 10.5f);
                    p.lineTo(14f, 12.6f);
                    p.lineTo(14.8f, 15.8f);
                    p.lineTo(12f, 14.1f);
                    p.lineTo(9.2f, 15.8f);
                    p.lineTo(10f, 12.6f);
                    p.lineTo(7.5f, 10.5f);
                    p.lineTo(10.7f, 10.2f);
                    p.close();
                    c.drawPath(p, fillPaint);
                    break;

                case LINK:
                    p.moveTo(14f, 4.5f);
                    p.lineTo(19.5f, 4.5f);
                    p.lineTo(19.5f, 10f);
                    c.drawPath(p, strokePaint);
                    c.drawLine(19.2f, 4.8f, 10.5f, 13.5f, strokePaint);
                    p.reset();
                    p.moveTo(11f, 6.5f);
                    p.lineTo(5.5f, 6.5f);
                    p.lineTo(5.5f, 18.5f);
                    p.lineTo(17.5f, 18.5f);
                    p.lineTo(17.5f, 13f);
                    c.drawPath(p, strokePaint);
                    break;

                case AUTO:
                    // Clean tuning/calibrate compass icon
                    c.drawCircle(12f, 12f, 8.5f, strokePaint);
                    c.drawCircle(12f, 12f, 2.5f, fillPaint);
                    c.drawLine(12f, 2f, 12f, 5.2f, strokePaint);
                    c.drawLine(12f, 18.8f, 12f, 22f, strokePaint);
                    c.drawLine(2f, 12f, 5.2f, 12f, strokePaint);
                    c.drawLine(18.8f, 12f, 22f, 12f, strokePaint);
                    break;

                case LOGS:
                    c.drawRoundRect(new RectF(4.5f, 3.5f, 19.5f, 20.5f), 2f, 2f, strokePaint);
                    c.drawLine(8f, 8.5f, 16f, 8.5f, strokePaint);
                    c.drawLine(8f, 12.5f, 16f, 12.5f, strokePaint);
                    c.drawLine(8f, 16.5f, 13f, 16.5f, strokePaint);
                    break;

                case GEAR:
                    c.drawCircle(12f, 12f, 4f, strokePaint);
                    for (int a = 0; a < 8; a++) {
                        double rad = a * Math.PI / 4.0;
                        float x1 = (float) (12.0 + Math.cos(rad) * 6.2);
                        float y1 = (float) (12.0 + Math.sin(rad) * 6.2);
                        float x2 = (float) (12.0 + Math.cos(rad) * 9.3);
                        float y2 = (float) (12.0 + Math.sin(rad) * 9.3);
                        c.drawLine(x1, y1, x2, y2, strokePaint);
                    }
                    break;

                case EXIT:
                    p.moveTo(14f, 4.5f);
                    p.lineTo(6f, 4.5f);
                    p.lineTo(6f, 19.5f);
                    p.lineTo(14f, 19.5f);
                    c.drawPath(p, strokePaint);
                    c.drawLine(11f, 12f, 20f, 12f, strokePaint);
                    p.reset();
                    p.moveTo(16.5f, 8.5f);
                    p.lineTo(20f, 12f);
                    p.lineTo(16.5f, 15.5f);
                    c.drawPath(p, strokePaint);
                    break;

                case FOLDER:
                    p.moveTo(3.5f, 6.5f);
                    p.lineTo(9.5f, 6.5f);
                    p.lineTo(11.5f, 8.8f);
                    p.lineTo(20.5f, 8.8f);
                    p.lineTo(20.5f, 18.8f);
                    p.lineTo(3.5f, 18.8f);
                    p.close();
                    c.drawPath(p, strokePaint);
                    break;
            }
            c.restore();
        }

        @Override public void setAlpha(int alpha) { strokePaint.setAlpha(alpha); fillPaint.setAlpha(alpha); }
        @Override public void setColorFilter(ColorFilter cf) { strokePaint.setColorFilter(cf); fillPaint.setColorFilter(cf); }
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }
}
