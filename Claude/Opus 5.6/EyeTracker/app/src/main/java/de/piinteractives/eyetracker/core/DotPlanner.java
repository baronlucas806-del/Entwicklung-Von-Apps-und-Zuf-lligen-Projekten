package de.piinteractives.eyetracker.core;

import java.util.Random;

/** Waehlt die Stelle fuer den naechsten Lernpunkt: wenig Bekanntes und grosse Fehler zuerst, nie da, wo man gerade hinschaut. */
public final class DotPlanner {
    private static final int C = 3, R = 5;
    private final double[] seen = new double[C * R], err = new double[C * R]; private final Random rnd;
    public DotPlanner(Random r) { rnd = r; }

    public void result(double x, double y, double errorCm) { int c = cell(x, y); seen[c]++; err[c] += 0.4 * (errorCm - err[c]); }
    /** Die Umgebung ist neu: alles wieder unbekannt. */
    public void reset() { java.util.Arrays.fill(seen, 0); }
    private static int cell(double x, double y) { return Math.max(0, Math.min(R - 1, (int) (y * R))) * C + Math.max(0, Math.min(C - 1, (int) (x * C))); }

    /** Anteile 0..1. gazeX/Y: aktueller Blick (Anteile), wCm/hCm: Bildschirmgroesse. */
    public double[] next(double gazeX, double gazeY, double wCm, double hCm) {
        double[] best = {.5, .5}; double top = -1e9;
        for (int i = 0; i < 40; i++) {
            double x = .08 + .84 * rnd.nextDouble(), y = .07 + .82 * rnd.nextDouble(), d = Math.hypot((x - gazeX) * wCm, (y - gazeY) * hCm); int c = cell(x, y);
            double s = -seen[c] + err[c] * 0.8 + 0.6 * rnd.nextDouble() - (d < 3.2 ? 50 : d > 9 ? 0.5 : 0);
            if (s > top) { top = s; best = new double[]{x, y}; }
        }
        return best;
    }
}
