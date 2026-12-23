package de.piinteractives.eyetracker.core;

import java.util.ArrayList;
import java.util.List;

/** "Fingerabdruck" einer Umgebung: Licht am Auge, Schatten von der Seite, Kopfhaltung, Lage, Abstand. */
public final class Place {
    public static final int N = 8;
    private Place() { }

    public static double[] of(EyeFeatures f) {
        double[] p = new double[N];
        p[0] = Math.log(Math.max(4, f.light) / 100) / Math.log(2) / 0.8;
        p[1] = f.shade / 0.35;
        for (int i = 0; i < 6; i++) p[2 + i] = f.geo[6 + i] / 0.7; // Kopfdrehung x3, Lage x2, Abstand
        return p;
    }
    public static double distance(double[] a, double[] b) { double s = 0; for (int i = 0; i < N; i++) s += (a[i] - b[i]) * (a[i] - b[i]); return Math.sqrt(s); }

    public static double[] mean(List<GazeModel.Sample> l) {
        double[] m = new double[N]; for (GazeModel.Sample s : l) { double[] p = of(s.f); for (int i = 0; i < N; i++) m[i] += p[i] / l.size(); } return m;
    }

    /** Merkt sich, welche Korrektur in welcher Umgebung gepasst hat, und schlaegt fuer aehnliche eine vor. */
    public static final class Memory {
        private final List<double[]> at = new ArrayList<>(), off = new ArrayList<>();
        public void add(double[] place, double[] offset) { at.add(place); off.add(offset); }

        public double[] suggest(double[] place) {
            double w = 0.5, x = 0, y = 0;
            for (int i = 0; i < at.size(); i++) {
                double d = distance(place, at.get(i)), k = 2 * Math.exp(-d * d / (2 * 0.9 * 0.9)); w += k; x += k * off.get(i)[0]; y += k * off.get(i)[1];
            }
            return new double[]{x / w, y / w};
        }

        public String save() {
            StringBuilder b = new StringBuilder();
            for (int i = 0; i < at.size(); i++) { for (double v : at.get(i)) b.append(v).append(';'); b.append(off.get(i)[0]).append(';').append(off.get(i)[1]).append(';'); }
            return b.toString();
        }
        public static Memory load(String s) {
            Memory m = new Memory(); if (s == null || s.isEmpty()) return m;
            try {
                String[] t = s.split(";");
                for (int i = 0; i + N + 1 < t.length; i += N + 2) {
                    double[] p = new double[N]; for (int j = 0; j < N; j++) p[j] = Double.parseDouble(t[i + j]);
                    m.add(p, new double[]{Double.parseDouble(t[i + N]), Double.parseDouble(t[i + N + 1])});
                }
            } catch (RuntimeException e) { return new Memory(); }
            return m;
        }
    }

    /** Beobachtet live, ob sich die Umgebung deutlich geaendert hat (Licht an/aus, Raum gewechselt, Handy anders gehalten). */
    public static final class Watch {
        private double[] now, anchor; private long since, last, started;
        /** Geglaettete aktuelle Umgebung, null solange unbekannt. */
        public double[] current() { return now; }

        /** @return true genau einmal, wenn die neue Umgebung 2 Sekunden Bestand hatte. */
        public boolean add(EyeFeatures f, long t) {
            double[] p = of(f);
            if (now == null) { now = p; started = last = t; return false; }
            double a = 1 - Math.exp(-Math.min(500, t - last) / 700.0); last = t;
            for (int i = 0; i < N; i++) now[i] += a * (p[i] - now[i]);
            if (anchor == null) { if (t - started > 2000) anchor = now.clone(); return false; }
            if (distance(now, anchor) < 1.3) { since = 0; double b = a * 0.02; for (int i = 0; i < N; i++) anchor[i] += b * (now[i] - anchor[i]); return false; }
            if (since == 0) since = t;
            if (t - since < 2000) return false;
            anchor = now.clone(); since = 0; return true;
        }
    }
}
