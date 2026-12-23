package de.piinteractives.eyetracker;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Outline;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.View;
import android.view.ViewOutlineProvider;

/** Spiegelbild der Frontkamera mit eingezeichneten Pupillenkreisen. */
final class PreviewView extends View {
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG); private GazeHub.Frame f;
    PreviewView(Context c) {
        super(c); setBackgroundColor(0xFF1B2129); setClipToOutline(true);
        setOutlineProvider(new ViewOutlineProvider() { @Override public void getOutline(View v, Outline o) { o.setRoundRect(0, 0, v.getWidth(), v.getHeight(), Ui.dp(c, 22)); } });
    }
    void set(GazeHub.Frame n) { if (n.preview != null) { f = n; invalidate(); } }

    @Override protected void onDraw(Canvas c) {
        if (f == null) return;
        float k = Math.max(getWidth() / (float) f.preview.getWidth(), getHeight() / (float) f.preview.getHeight());
        float w = f.preview.getWidth() * k, h = f.preview.getHeight() * k, ox = (getWidth() - w) / 2, oy = (getHeight() - h) / 2;
        c.drawBitmap(f.preview, null, new RectF(ox, oy, ox + w, oy + h), p);
        if (f.features == null) return;
        p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(Ui.dp(getContext(), 2)); p.setColor(0xFFFF5A3C);
        for (double[] e : new double[][]{f.features.irisR, f.features.irisL})
            c.drawCircle(ox + w - (float) e[0] * f.previewScale * k, oy + (float) e[1] * f.previewScale * k, (float) e[2] * f.previewScale * k + 1, p);
    }
}
