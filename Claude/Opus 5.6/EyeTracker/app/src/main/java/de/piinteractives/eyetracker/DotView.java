package de.piinteractives.eyetracker;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.os.SystemClock;
import android.view.View;

/** Der wandernde Kalibrierpunkt. Schrumpft beim Sammeln, damit der Blick in die Mitte gezogen wird. */
final class DotView extends View {
    static final int TRAVEL = 450;
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG); private final float d;
    private double fx = .5, fy = .5, tx = .5, ty = .5; private long t0; private float prog;

    DotView(Context c) { super(c); d = getResources().getDisplayMetrics().density; }
    void target(double x, double y) { fx = tx; fy = ty; tx = x; ty = y; t0 = SystemClock.uptimeMillis(); prog = 0; invalidate(); }
    void progress(float v) { prog = Math.min(1, v); invalidate(); }

    @Override protected void onDraw(Canvas c) {
        float u = Math.min(1, (SystemClock.uptimeMillis() - t0) / (float) TRAVEL); u = u * u * (3 - 2 * u);
        float x = (float) ((fx + (tx - fx) * u) * getWidth()), y = (float) ((fy + (ty - fy) * u) * getHeight());
        float r = (22 - 13 * prog) * d;
        p.setColor(0xFFFF5A3C); c.drawCircle(x, y, r, p);
        p.setColor(0xFFFFFFFF); c.drawCircle(x, y, 4 * d, p);
        p.setColor(0xFF12161C); c.drawCircle(x, y, 1.6f * d, p);
        if (u < 1) postInvalidateOnAnimation();
    }
}
