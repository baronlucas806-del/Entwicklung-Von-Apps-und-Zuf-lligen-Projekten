package de.piinteractives.eyetracker;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.View;

import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.List;

import de.piinteractives.eyetracker.core.FixationTracker;

/** Zeichnet die Blickpunkte: einzelne Punkte, Fixationskreise mit Linien oder eine Waermekarte. */
final class GazeView extends View {
    private static final int DOT = 0xFFFF5A3C, FIX = 0xFF22B8A7;
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final ArrayDeque<float[]> trail = new ArrayDeque<>(); // x, y
    private final ArrayDeque<Long> times = new ArrayDeque<>();
    private final float d; private final Prefs prefs; private final int[] loc = new int[2];
    /** Aktueller Lernpunkt, nur fuer den automatischen Test. */
    static volatile double[] learnTargetPx;
    private boolean hidden; private int learn; private float lx, ly; private long learnAt;
    private int mode, keep; private double pxCm;
    private FixationTracker fix;
    private float cx = Float.NaN, cy; private long lastGaze, now;
    private Bitmap baked; private Canvas bakedCanvas;           // Punkte, die fuer immer bleiben
    private float[] heat; private int gw, gh; private float cell; private Bitmap heatBmp; private int[] heatPx; private int tick;

    GazeView(Context c) {
        super(c); d = getResources().getDisplayMetrics().density; prefs = new Prefs(c); settingsChanged();
    }

    void settingsChanged() { mode = prefs.mode(); keep = prefs.keep(); clear(); }

    void clear() {
        trail.clear(); times.clear(); baked = null; heat = null; cx = Float.NaN;
        pxCm = new Screen(getContext()).pxPerCmX;
        fix = new FixationTracker(1.0 * pxCm, 130);
        invalidate();
    }

    /** Blickpunkte ein- oder ausblenden; Lernpunkte bleiben sichtbar. */
    boolean toggle() { hidden = !hidden; invalidate(); return !hidden; }
    /** state: 0 weg, 1 Lernpunkt zeigen, 2 erkannt. x,y in Bildschirmpixeln. */
    void learnDot(float x, float y, int state) { if (state == 1) learnAt = android.os.SystemClock.uptimeMillis(); learn = state; lx = x; ly = y; learnTargetPx = state == 1 ? new double[]{x, y} : null; cx = Float.NaN; invalidate(); }
    void tick(long t) { now = t; }

    private void drawLearn(Canvas c) {
        if (learn == 0) return;
        getLocationOnScreen(loc); float x = lx - loc[0], y = ly - loc[1], a = Math.min(1, (android.os.SystemClock.uptimeMillis() - learnAt) / 220f);
        p.setStyle(Paint.Style.FILL); p.setColor(0xFFFFFFFF); float r = learn == 2 ? 15 * d : (17 + 16 * (1 - a)) * d; c.drawCircle(x, y, r + 2 * d, p);
        p.setColor(learn == 2 ? 0xFF2FA36F : 0xFF3F7BFF); c.drawCircle(x, y, r, p);
        p.setColor(0xFFFFFFFF); c.drawCircle(x, y, 4.5f * d, p); p.setColor(0xFF12161C); c.drawCircle(x, y, 2 * d, p);
        if (a < 1) postInvalidateOnAnimation();
    }

    void onFrame(GazeHub.Frame f) {
        now = f.t;
        if (f.hasGaze() && getWidth() > 0) {
            getLocationOnScreen(loc);
            float x = (float) f.x - loc[0], y = (float) f.y - loc[1];
            cx = x; cy = y; lastGaze = now;
            if (mode == Prefs.POINTS) addDot(x, y);
            else if (mode == Prefs.FIXATIONS) fix.add(x, y, now);
            else addHeat(x, y);
        }
        if (keep > 0) {
            while (!times.isEmpty() && now - times.peekFirst() > keep * 1000L) { times.pollFirst(); trail.pollFirst(); }
            fix.dropBefore(now - keep * 1000L);
            if (heat != null) { float k = (float) Math.exp(-0.033 / (keep * 0.6)); for (int i = 0; i < heat.length; i++) heat[i] *= k; }
        }
        invalidate();
    }

    private void addDot(float x, float y) {
        if (keep > 0) { trail.add(new float[]{x, y}); times.add(now); return; }
        if (baked == null) {
            baked = Bitmap.createBitmap(getWidth() / 2 + 1, getHeight() / 2 + 1, Bitmap.Config.ARGB_8888);
            bakedCanvas = new Canvas(baked); bakedCanvas.scale(0.5f, 0.5f);
        }
        dot(bakedCanvas, x, y, 4 * d, 150);
    }

    private void dot(Canvas c, float x, float y, float r, int alpha) {
        p.setStyle(Paint.Style.FILL);
        p.setColor(0xFFFFFFFF); p.setAlpha(alpha * 3 / 4); c.drawCircle(x, y, r + 1.2f * d, p);
        p.setColor(DOT); p.setAlpha(alpha); c.drawCircle(x, y, r, p);
    }

    private void addHeat(float x, float y) {
        if (heat == null) {
            cell = 9 * d; gw = (int) (getWidth() / cell) + 1; gh = (int) (getHeight() / cell) + 1;
            heat = new float[gw * gh]; heatPx = new int[gw * gh]; heatBmp = Bitmap.createBitmap(gw, gh, Bitmap.Config.ARGB_8888);
        }
        float s = (float) (0.55 * pxCm / cell); int r = Math.round(3 * s);
        int gx = (int) (x / cell), gy = (int) (y / cell);
        for (int j = Math.max(0, gy - r); j <= Math.min(gh - 1, gy + r); j++)
            for (int i = Math.max(0, gx - r); i <= Math.min(gw - 1, gx + r); i++) {
                float dx = i + 0.5f - x / cell, dy = j + 0.5f - y / cell;
                heat[j * gw + i] += (float) Math.exp(-(dx * dx + dy * dy) / (2 * s * s));
            }
    }

    private static int heatColor(float t) {
        if (t < 0.06f) return 0;
        int a = (int) (Math.min(1, (t - 0.06f) / 0.3f) * 190);
        float[][] k = {{0, 40, 90, 220}, {0.35f, 20, 190, 180}, {0.6f, 250, 220, 60}, {1, 235, 45, 30}};
        int i = 0; while (i < 2 && t > k[i + 1][0]) i++;
        float u = Math.min(1, Math.max(0, (t - k[i][0]) / (k[i + 1][0] - k[i][0])));
        int r = (int) (k[i][1] + u * (k[i + 1][1] - k[i][1])), g = (int) (k[i][2] + u * (k[i + 1][2] - k[i][2])), b = (int) (k[i][3] + u * (k[i + 1][3] - k[i][3]));
        return a << 24 | r << 16 | g << 8 | b;
    }

    @Override protected void onDraw(Canvas c) {
        if (!hidden) drawGaze(c);
        drawLearn(c);
    }

    private void drawGaze(Canvas c) {
        if (mode == Prefs.POINTS) {
            if (baked != null) c.drawBitmap(baked, null, new RectF(0, 0, baked.getWidth() * 2f, baked.getHeight() * 2f), null);
            java.util.Iterator<Long> it = times.iterator();
            for (float[] q : trail) {
                float age = (now - it.next()) / (keep * 1000f);
                dot(c, q[0], q[1], (2.5f + 2f * (1 - age)) * d, (int) (30 + 190 * (1 - age)));
            }
        } else if (mode == Prefs.FIXATIONS) drawFixations(c);
        else if (heat != null) {
            if (tick++ % 3 == 0) {
                float max = 25; for (float v : heat) max = Math.max(max, v); // erst nach knapp 1 s wird es rot
                for (int i = 0; i < heat.length; i++) heatPx[i] = heatColor(heat[i] / max);
                heatBmp.setPixels(heatPx, 0, gw, 0, 0, gw, gh);
            }
            p.setAlpha(255); c.drawBitmap(heatBmp, null, new RectF(0, 0, gw * cell, gh * cell), p);
        }
        if (!Float.isNaN(cx) && now - lastGaze < 600) {
            float r = 13 * d;
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(4.5f * d); p.setColor(0x80000000); c.drawCircle(cx, cy, r, p);
            p.setStrokeWidth(2.5f * d); p.setColor(0xFFFFFFFF); c.drawCircle(cx, cy, r, p);
            dot(c, cx, cy, 5 * d, 255);
        }
    }

    private void drawFixations(Canvas c) {
        List<FixationTracker.Fixation> l = new java.util.ArrayList<>(fix.finished());
        if (fix.current() != null) l.add(fix.current());
        if (l.size() > 60) l = l.subList(l.size() - 60, l.size());
        p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(2 * d); p.setColor(FIX); p.setAlpha(170);
        for (int i = 1; i < l.size(); i++) c.drawLine((float) l.get(i - 1).x, (float) l.get(i - 1).y, (float) l.get(i).x, (float) l.get(i).y, p);
        for (int i = 0; i < l.size(); i++) {
            FixationTracker.Fixation f = l.get(i);
            float r = (float) Math.min(38, 11 + 9 * Math.sqrt(f.duration() / 400.0)) * d;
            p.setStyle(Paint.Style.FILL); p.setColor(FIX); p.setAlpha(120); c.drawCircle((float) f.x, (float) f.y, r, p);
            p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(2 * d); p.setColor(0xFFFFFFFF); p.setAlpha(220); c.drawCircle((float) f.x, (float) f.y, r, p);
            p.setStyle(Paint.Style.FILL); p.setAlpha(255); p.setTextSize(12 * d); p.setTextAlign(Paint.Align.CENTER);
            c.drawText(String.valueOf(i + 1), (float) f.x, (float) f.y + 4.3f * d, p);
        }
    }
}
