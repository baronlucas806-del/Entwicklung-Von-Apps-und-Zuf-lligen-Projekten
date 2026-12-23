package de.piinteractives.eyetracker.core;

/**
 * Verfeinert die Irismitte auf Bruchteile eines Pixels.
 * Das neuronale Netz sieht nur ein verkleinertes Gesicht; hier wird im vollen Kamerabild nach dem Kreis gesucht,
 * an dem es von dunkler Iris zu hellem Augapfel springt. Benutzt werden nur die seitlichen Boegen, weil oben und
 * unten meist die Lider davor liegen.
 */
public final class IrisRefiner {
    private static final int RAYS = 14;           // pro Seite
    private static final double ARC = Math.toRadians(42);
    private static final double[] COS = new double[RAYS * 2], SIN = new double[RAYS * 2];
    private static final int G = 7;               // Suchgitter -G..G

    static {
        for (int i = 0; i < RAYS; i++) {
            double a = -ARC + 2 * ARC * i / (RAYS - 1);
            COS[i] = Math.cos(a); SIN[i] = Math.sin(a);
            COS[i + RAYS] = -Math.cos(a); SIN[i + RAYS] = Math.sin(a);
        }
    }

    public static final class Result {
        public double x, y, r, score;
    }

    private IrisRefiner() { }

    /** Lidspalte: Ellipsenboegen durch die Augenwinkel und die Lidmitten. Strahlen unter den Lidern zaehlen nicht. */
    public static final class Lids {
        final double mx, my, ax, ay, half, up, lo;
        /** @param half halbe Augenbreite, up/lo Lidabstand von der Augenwinkel-Linie, alles in Pixeln */
        public Lids(double mx, double my, double ax, double ay, double half, double up, double lo) {
            this.mx = mx; this.my = my; this.ax = ax; this.ay = ay; this.half = half; this.up = up; this.lo = lo;
        }
        boolean open(double x, double y) {
            double u = ((x - mx) * ax + (y - my) * ay) / half, v = -(x - mx) * ay + (y - my) * ax;
            if (Math.abs(u) >= 1) return false;
            double env = Math.sqrt(1 - u * u);
            return v > -up * env + half * 0.06 && v < lo * env - half * 0.04;
        }
    }

    private static double score(GrayPatch p, Lids lids, double cx, double cy, double r) {
        double d = Math.max(1.0, r * 0.1);
        double left = 0, right = 0; int nl = 0, nr = 0;
        for (int i = 0; i < RAYS * 2; i++) {
            double ox = cx + COS[i] * (r + d), oy = cy + SIN[i] * (r + d);
            if (lids != null && !lids.open(ox, oy)) continue;
            double in = p.at(cx + COS[i] * (r - d), cy + SIN[i] * (r - d));
            double g = Math.max(-10, Math.min(110, p.at(ox, oy) - in)); // Lichtreflexe duerfen nicht dominieren
            if (i < RAYS) { right += g; nr++; } else { left += g; nl++; }
        }
        // zu wenige sichtbare Strahlen druecken die Wertung
        right /= Math.max(nr, 5); left /= Math.max(nl, 5);
        // beide Seiten muessen passen: die schwaechere zaehlt mehr
        return Math.min(left, right) * 0.7 + Math.max(left, right) * 0.3;
    }

    /** @return verfeinerte Lage oder die Eingabe mit score 0, wenn kein klarer Irisrand gefunden wurde. */
    public static Result refine(GrayPatch p, Lids lids, double cx, double cy, double r) {
        Result best = new Result();
        best.x = cx; best.y = cy; best.r = r; best.score = 0;
        if (p == null || r < 4) return best;
        double bx = cx, by = cy, br = r;
        double range = 0.32 * r;
        for (int level = 0; level < 3; level++) {
            double step = range / G;
            double top = -1e9, tx = bx, ty = by, tr = br;
            double[] rs = level < 2 ? new double[]{br * 0.9, br, br * 1.1} : new double[]{br * 0.96, br, br * 1.04};
            for (double rr : rs) {
                for (int iy = -G; iy <= G; iy++) for (int ix = -G; ix <= G; ix++) {
                    double x = bx + ix * step, y = by + iy * step;
                    double dx = (x - cx) / r, dy = (y - cy) / r;
                    double s = score(p, lids, x, y, rr) - 9 * (dx * dx + 1.6 * dy * dy); // Vertrauen ins Netz
                    if (s > top) { top = s; tx = x; ty = y; tr = rr; }
                }
            }
            bx = tx; by = ty; br = tr;
            best.score = top;
            range *= 0.3;
        }
        if (best.score < 4) { best.score = 0; return best; }
        // Schwerpunkt um das Maximum: ruhiger als der reine Gipfel
        double sw = 0, sx = 0, sy = 0, step = r * 0.02;
        double top = score(p, lids, bx, by, br);
        for (int iy = -5; iy <= 5; iy++) for (int ix = -5; ix <= 5; ix++) {
            double x = bx + ix * step, y = by + iy * step;
            double w = Math.exp((score(p, lids, x, y, br) - top) / Math.max(0.6, top * 0.06));
            sw += w; sx += w * x; sy += w * y;
        }
        best.x = sx / sw; best.y = sy / sw; best.r = br;
        return best;
    }
}
