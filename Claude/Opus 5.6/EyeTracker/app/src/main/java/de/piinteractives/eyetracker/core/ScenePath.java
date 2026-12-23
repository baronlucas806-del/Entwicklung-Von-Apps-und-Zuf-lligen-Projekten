package de.piinteractives.eyetracker.core;

import java.util.Random;

/** Weg der Figur durch eine bewegte Szene: gleitet, bleibt kurz stehen, huscht ruckartig weiter. Anteile 0..1. */
public final class ScenePath {
    private final long[] t; private final double[] x, y; private final boolean[] dart;
    public final long duration;

    public ScenePath(long seed, long durationMs) {
        Random r = new Random(seed); int n = 4 + (int) (durationMs / 700);
        t = new long[n]; x = new double[n]; y = new double[n]; dart = new boolean[n];
        x[0] = 0.5; y[0] = 0.5;
        for (int i = 1; i < n; i++) {
            int kind = r.nextInt(10);
            if (kind < 3 && i > 1) { x[i] = x[i - 1]; y[i] = y[i - 1]; t[i] = t[i - 1] + 500 + r.nextInt(500); continue; }
            double d;
            do { x[i] = 0.08 + 0.84 * r.nextDouble(); y[i] = 0.06 + 0.88 * r.nextDouble(); d = Math.hypot((x[i] - x[i - 1]) * 0.46, y[i] - y[i - 1]); } while (d < 0.2);
            dart[i] = kind >= 8;
            t[i] = t[i - 1] + (dart[i] ? 160 : 900 + (long) (d * 2600));
        }
        duration = durationMs;
    }

    /** {x, y} zur Szenenzeit. */
    public double[] at(double ms) {
        int i = 1; while (i < t.length - 1 && t[i] < ms) i++;
        double u = Math.max(0, Math.min(1, (ms - t[i - 1]) / Math.max(1.0, t[i] - t[i - 1]))); u = u * u * (3 - 2 * u);
        return new double[]{x[i - 1] + u * (x[i] - x[i - 1]), y[i - 1] + u * (y[i] - y[i - 1])};
    }

    /** Kurz nach einem Sprung ist das Auge noch nicht angekommen. */
    public boolean settled(double ms) {
        for (int i = 1; i < t.length && t[i - 1] <= ms; i++) if (dart[i] && ms >= t[i - 1] && ms < t[i] + 480) return false;
        return ms > 700;
    }
}
