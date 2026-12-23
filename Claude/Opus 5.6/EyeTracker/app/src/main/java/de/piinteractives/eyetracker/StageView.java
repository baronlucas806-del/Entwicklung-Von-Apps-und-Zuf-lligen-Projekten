package de.piinteractives.eyetracker;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Shader;
import android.os.SystemClock;
import android.view.View;

import java.util.Random;

/** Buehne der Kalibrierung: springender Punkt, aufploppende Bilder oder eine bewegte Szene mit Figur. */
final class StageView extends View {
    static final int DOT = 0, PICTURE = 1, SCENE = 2;
    static final String[] PICTURES = {"🐶", "🍕", "🚀", "🦊", "⚽", "🎁", "🐸", "🌻", "🍓", "🎈", "🐙", "🚗", "🦁", "🍩", "⭐", "🐧", "🍉", "🎸", "🐢", "🏀", "🦉", "🍦", "🐝", "🎃"};
    static final String[] FIGURES = {"🚀", "🐠", "🛸", "🦋"};

    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG); private final Path path = new Path(); private final float d;
    private int kind, scene, bgScene = -1, bgH; private String picture = ""; private double x = .5, y = .5; private float prog; private long shownAt; private double sceneMs;
    private Shader bg;

    StageView(Context c) { super(c); d = getResources().getDisplayMetrics().density; }

    /** Springt ohne Uebergang an die neue Stelle. */
    void dot(double nx, double ny) { kind = DOT; place(nx, ny); }
    void picture(String s, double nx, double ny) { kind = PICTURE; picture = s; place(nx, ny); }
    void scene(int id) { kind = SCENE; scene = id % FIGURES.length; sceneMs = 0; invalidate(); }
    private void place(double nx, double ny) { x = nx; y = ny; prog = 0; shownAt = SystemClock.uptimeMillis(); invalidate(); }
    void progress(float v) { prog = Math.min(1, v); invalidate(); }
    void sceneAt(double ms, double nx, double ny) { sceneMs = ms; x = nx; y = ny; invalidate(); }

    @Override protected void onDraw(Canvas c) {
        float cx = (float) (x * getWidth()), cy = (float) (y * getHeight());
        if (kind == SCENE) { background(c); emoji(c, FIGURES[scene], cx, cy, 62 * d, 0); center(c, cx, cy); return; }
        float age = Math.min(1, (SystemClock.uptimeMillis() - shownAt) / 180f);
        if (kind == PICTURE) {
            emoji(c, picture, cx, cy, (78 - 24 * prog) * d * (1.35f - .35f * age), 0);
        } else {
            p.setShader(null); p.setStyle(Paint.Style.FILL);
            p.setColor(0xFFFF5A3C); c.drawCircle(cx, cy, (24 - 15 * prog) * d * (1.6f - .6f * age), p);
        }
        center(c, cx, cy);
        if (age < 1) postInvalidateOnAnimation();
    }

    /** Kleiner Punkt genau in der Mitte, dort soll der Blick hin. */
    private void center(Canvas c, float cx, float cy) {
        p.setShader(null); p.setStyle(Paint.Style.FILL);
        p.setColor(0xFFFFFFFF); c.drawCircle(cx, cy, 4.5f * d, p); p.setColor(0xFF12161C); c.drawCircle(cx, cy, 2 * d, p);
    }

    private void emoji(Canvas c, String s, float cx, float cy, float size, float rot) {
        p.setShader(null); p.setStyle(Paint.Style.FILL); p.setColor(0xFFFFFFFF); p.setTextAlign(Paint.Align.CENTER); p.setTextSize(size * .85f);
        Paint.FontMetrics m = p.getFontMetrics(); c.drawText(s, cx, cy - (m.ascent + m.descent) / 2, p);
    }

    private void background(Canvas c) {
        int w = getWidth(), h = getHeight(); float t = (float) sceneMs / 1000;
        int[][] col = {{0xFF0B0F24, 0xFF2A1B4A}, {0xFF1C7FA6, 0xFF06283F}, {0xFF141432, 0xFF4A2B55}, {0xFF6FB7DE, 0xFFCDE8EF}};
        if (bg == null || bgScene != scene || bgH != h) { bg = new LinearGradient(0, 0, 0, h, col[scene][0], col[scene][1], Shader.TileMode.CLAMP); bgScene = scene; bgH = h; }
        p.setStyle(Paint.Style.FILL); p.setAlpha(255); p.setShader(bg); c.drawRect(0, 0, w, h, p); p.setShader(null);
        Random r = new Random(scene + 9);
        if (scene == 0) { // Weltraum: Sterne ziehen in drei Ebenen vorbei
            for (int i = 0; i < 90; i++) {
                float v = 6 + 14 * (i % 3), px = r.nextFloat() * w, py = (r.nextFloat() * h + t * v * d) % h;
                p.setColor(0xFFFFFFFF); p.setAlpha(60 + 45 * (i % 3)); c.drawCircle(px, py, (.7f + .5f * (i % 3)) * d, p);
            }
            p.setColor(0xFF7A5B8F); c.drawCircle(w * .82f, h * .2f + t * d, 46 * d, p); p.setColor(0xFF654A7A); c.drawCircle(w * .82f + 12 * d, h * .2f + t * d + 10 * d, 11 * d, p);
        } else if (scene == 1) { // Unterwasser
            for (int i = 0; i < 9; i++) {
                float bx = w * (i + .5f) / 9, bh = (60 + 70 * r.nextFloat()) * d; path.reset(); path.moveTo(bx, h);
                path.quadTo(bx + (float) Math.sin(t + i) * 16 * d, h - bh / 2, bx + (float) Math.sin(t * .8 + i) * 22 * d, h - bh);
                p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(9 * d); p.setStrokeCap(Paint.Cap.ROUND); p.setColor(0xFF0F5A4C); c.drawPath(path, p);
            }
            p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(1.2f * d); p.setColor(0xFFD7F2FA); p.setAlpha(90);
            for (int i = 0; i < 22; i++) {
                float py = h - (r.nextFloat() * h + t * (18 + 20 * r.nextFloat()) * d) % h, px = r.nextFloat() * w + (float) Math.sin(t + i) * 5 * d;
                c.drawCircle(px, py, (2 + 4 * r.nextFloat()) * d, p);
            }
        } else if (scene == 2) { // Stadt bei Nacht, zwei Ebenen
            for (int l = 0; l < 2; l++) {
                float bw = (l == 0 ? 46 : 64) * d, off = t * (l == 0 ? 7 : 16) * d; int first = (int) (off / bw);
                for (int i = first; i * bw - off < w; i++) {
                    Random b = new Random(i * 31L + l * 7); float bh = h * (l == 0 ? .28f + .22f * b.nextFloat() : .12f + .2f * b.nextFloat()), x0 = i * bw - off;
                    p.setColor(l == 0 ? 0xFF25244A : 0xFF0D0D20); c.drawRect(x0, h - bh, x0 + bw - 3 * d, h, p);
                    p.setColor(l == 0 ? 0xFF6B5A6E : 0xFFB9924F);
                    for (float wy = h - bh + 9 * d; wy < h - 8 * d; wy += 15 * d) for (float wx = x0 + 8 * d; wx < x0 + bw - 12 * d; wx += 12 * d)
                        if (b.nextInt(3) == 0) c.drawRect(wx, wy, wx + 5 * d, wy + 7 * d, p);
                }
            }
        } else { // Wiese mit Wolken
            p.setColor(0xFFFFFFFF);
            for (int i = 0; i < 5; i++) {
                float px = (r.nextFloat() * w * 1.4f + t * (5 + 4 * i) * d) % (w * 1.4f) - w * .2f, py = h * (.06f + .09f * i); p.setAlpha(200);
                c.drawCircle(px, py, 20 * d, p); c.drawCircle(px + 20 * d, py + 5 * d, 15 * d, p); c.drawCircle(px - 21 * d, py + 6 * d, 14 * d, p);
            }
            p.setColor(0xFF8CBF77); c.drawOval(-w * .5f, h * .62f, w * .9f, h * 1.3f, p); p.setColor(0xFF6FA85E); c.drawOval(w * .1f, h * .7f, w * 1.6f, h * 1.4f, p);
            int[] f = {0xFFF2C14E, 0xFFE8736C, 0xFFF4F1E8};
            for (int i = 0; i < 26; i++) { p.setColor(f[i % 3]); c.drawCircle(r.nextFloat() * w, h * (.82f + .17f * r.nextFloat()), 3.2f * d, p); }
        }
        p.setStyle(Paint.Style.FILL); p.setAlpha(255);
    }
}
