package de.piinteractives.eyetracker.core;

import java.util.ArrayList;
import java.util.List;

/** Verbindet feste Ziele (Punkte, Bilder) mit bewegten (Szenen) zu einem Modell. */
public final class LongTrainer {
    /** Bild aus einer Szene; das genaue Ziel haengt von der noch unbekannten Verzoegerung ab. */
    public static final class Moving {
        final EyeFeatures f; final ScenePath path; final double ms, x0, y0, w, h; final int target;
        /** x0,y0,w,h: Lage der Szene auf dem Bildschirm in cm. */
        public Moving(EyeFeatures f, ScenePath path, double ms, double x0, double y0, double w, double h, int target) {
            this.f = f; this.path = path; this.ms = ms; this.x0 = x0; this.y0 = y0; this.w = w; this.h = h; this.target = target;
        }
        GazeModel.Sample at(double lag) { double[] q = path.at(ms - lag); return new GazeModel.Sample(f, x0 + q[0] * w, y0 + q[1] * h, target); }
    }

    /** Gefundene Verzoegerung von Auge und Kamera zusammen, in ms. */
    public double lagMs;

    private static List<GazeModel.Sample> at(List<Moving> m, double lag) { List<GazeModel.Sample> r = new ArrayList<>(); for (Moving a : m) r.add(a.at(lag)); return r; }

    /** Alle Bilder, gleichmaessig ausgeduennt, damit das Rechnen auf dem Handy kurz bleibt. */
    public List<GazeModel.Sample> merge(List<GazeModel.Sample> fixed, List<Moving> moving, int max) {
        List<GazeModel.Sample> all = new ArrayList<>(fixed);
        if (moving.size() > 100 && fixed.size() > 100) {
            GazeModel m = GazeModel.quick(fixed); double best = 1e9;
            for (double lag = 0; lag <= 320; lag += 20) {
                double e = m.typicalError(at(moving, lag));
                if (e < best) { best = e; lagMs = lag; }
            }
            all.addAll(at(moving, lagMs));
        }
        if (all.size() <= max) return all;
        List<GazeModel.Sample> r = new ArrayList<>();
        for (int i = 0; i < max; i++) r.add(all.get((int) ((long) i * all.size() / max)));
        return r;
    }
}
