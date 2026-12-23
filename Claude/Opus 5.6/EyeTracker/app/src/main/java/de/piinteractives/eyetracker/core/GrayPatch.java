package de.piinteractives.eyetracker.core;

/** Kleiner Graustufen-Ausschnitt des Kamerabilds in voller Aufloesung. Koordinaten sind Bildkoordinaten. */
public final class GrayPatch {
    public final int x0, y0, w, h;
    public final float[] v;

    public GrayPatch(int x0, int y0, int w, int h, float[] v) {
        this.x0 = x0; this.y0 = y0; this.w = w; this.h = h; this.v = v;
    }

    /** Bilineare Abtastung; ausserhalb wird der Randwert genommen. Pixelmitte liegt bei +0.5. */
    public float at(double x, double y) {
        double fx = Math.max(0, Math.min(w - 1.001, x - x0 - 0.5));
        double fy = Math.max(0, Math.min(h - 1.001, y - y0 - 0.5));
        int ix = (int) fx, iy = (int) fy;
        float ax = (float) (fx - ix), ay = (float) (fy - iy);
        int i = iy * w + ix;
        float a = v[i] + (v[i + 1] - v[i]) * ax;
        float b = v[i + w] + (v[i + w + 1] - v[i + w]) * ax;
        return a + (b - a) * ay;
    }
}
