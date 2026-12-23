package de.piinteractives.eyetracker.core;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Persoenliche Kalibrierung: Ridge-Regression von Augenmerkmalen auf cm am Bildschirm (Ursprung oben links).
 * Wie viele Merkmale und wie viel Daempfung gut sind, entscheidet eine Kreuzprobe: Jeder Kalibrierpunkt wird einmal
 * weggelassen und aus den uebrigen vorhergesagt.
 */
public final class GazeModel {
    public static final class Sample {
        public final EyeFeatures f; public final double x, y; public final int target;
        public Sample(EyeFeatures f, double x, double y, int target) { this.f = f; this.x = x; this.y = y; this.target = target; }
    }

    private static final double[] LAMBDAS = {0.003, 0.01, 0.03, 0.1, 0.3, 1, 3};
    // {Anzahl Geometrie-Merkmale, Gewicht des Augenbilds, Anzahl Wellen-Merkmale}
    private static final double[][] SETS = {{EyeFeatures.N_SMALL, 0, 0}, {EyeFeatures.N_FULL, 0, 0},
            {EyeFeatures.N_SMALL, 0.12, 0}, {EyeFeatures.N_FULL, 0.12, 0}, {EyeFeatures.N_FULL, 0.3, 0}};
    // Erst mit vielen Kalibrierpunkten sinnvoll: gekruemmte Zusammenhaenge
    private static final double[][] BIG_SETS = {{EyeFeatures.N_FULL, 0, 200}, {EyeFeatures.N_FULL, 0.12, 200}, {EyeFeatures.N_FULL, 0.3, 200}};
    private static final int MAX_WAVES = 200;
    private static final double[][] WAVE = new double[MAX_WAVES][EyeFeatures.N_SMALL + 1];

    static {
        java.util.Random r = new java.util.Random(4711); // fest: gehoert zum Modell
        for (double[] w : WAVE) {
            for (int i = 0; i < EyeFeatures.N_SMALL; i++) w[i] = r.nextGaussian() / 2.2;
            w[EyeFeatures.N_SMALL] = r.nextDouble() * 2 * Math.PI;
        }
    }

    private int nGeo, nWave; private double appW, lambda;
    private double[] mean, wx, wy;
    private double bx, by;
    /** Nachjustierung in cm. */
    public double offX, offY;
    /** Mittlerer Fehler aus der Kreuzprobe bzw. aus dem Test nach der Kalibrierung, in cm. */
    public double errorCm;

    private GazeModel() { }

    private static int size(double[] set) { return (int) set[0] + (set[1] > 0 ? EyeFeatures.N_APP : 0) + (int) set[2]; }

    private static double[] vec(EyeFeatures f, int nGeo, double appW, int nWave) {
        int na = appW > 0 ? EyeFeatures.N_APP : 0;
        double[] v = new double[nGeo + na + nWave];
        System.arraycopy(f.geo, 0, v, 0, nGeo);
        for (int i = 0; i < na; i++) v[nGeo + i] = f.app[i] * appW;
        double k = nWave > 0 ? 1.2 * Math.sqrt(2.0 / nWave) : 0;
        for (int w = 0; w < nWave; w++) {
            double t = WAVE[w][EyeFeatures.N_SMALL];
            for (int i = 0; i < EyeFeatures.N_SMALL; i++) t += WAVE[w][i] * f.geo[i];
            v[nGeo + na + w] = k * Math.cos(t);
        }
        return v;
    }

    public double[] predict(EyeFeatures f) {
        double[] v = vec(f, nGeo, appW, nWave);
        double x = bx + offX, y = by + offY;
        for (int i = 0; i < v.length; i++) { double d = v[i] - mean[i]; x += wx[i] * d; y += wy[i] * d; }
        return new double[]{x, y};
    }

    /** Summen, aus denen sich jede Teilmenge schnell loesen laesst. */
    private static final class Stats {
        final int p; double n, sx, sy; final double[] m, cx, cy; final double[][] A;
        Stats(int p) { this.p = p; m = new double[p]; cx = new double[p]; cy = new double[p]; A = new double[p][]; for (int i = 0; i < p; i++) A[i] = new double[i + 1]; }
        void add(double[] v, double x, double y) {
            n++; sx += x; sy += y;
            for (int i = 0; i < p; i++) {
                double vi = v[i]; m[i] += vi; cx[i] += vi * x; cy[i] += vi * y;
                double[] a = A[i]; for (int j = 0; j <= i; j++) a[j] += vi * v[j];
            }
        }
        void add(Stats o, double k) {
            n += k * o.n; sx += k * o.sx; sy += k * o.sy;
            for (int i = 0; i < p; i++) {
                m[i] += k * o.m[i]; cx[i] += k * o.cx[i]; cy[i] += k * o.cy[i];
                double[] a = A[i], b = o.A[i]; for (int j = 0; j <= i; j++) a[j] += k * b[j];
            }
        }
    }

    private static GazeModel solve(Stats s, double[] set, double lambda) {
        GazeModel g = new GazeModel(); int p = s.p;
        g.nGeo = (int) set[0]; g.appW = set[1]; g.nWave = (int) set[2]; g.lambda = lambda;
        g.bx = s.sx / s.n; g.by = s.sy / s.n; g.mean = new double[p];
        double[][] A = new double[p][]; double[] cx = new double[p], cy = new double[p];
        for (int i = 0; i < p; i++) g.mean[i] = s.m[i] / s.n;
        for (int i = 0; i < p; i++) {
            A[i] = new double[i + 1];
            for (int j = 0; j <= i; j++) A[i][j] = s.A[i][j] / s.n - g.mean[i] * g.mean[j];
            A[i][i] += lambda * 0.1;
            cx[i] = s.cx[i] / s.n - g.mean[i] * g.bx; cy[i] = s.cy[i] / s.n - g.mean[i] * g.by;
        }
        cholesky(A);
        g.wx = back(A, cx); g.wy = back(A, cy);
        return g;
    }

    private static GazeModel solve(List<Sample> s, double[] set, double lambda) {
        Stats t = new Stats(size(set));
        for (Sample a : s) t.add(vec(a.f, (int) set[0], set[1], (int) set[2]), a.x, a.y);
        return solve(t, set, lambda);
    }

    private static void cholesky(double[][] A) {
        int n = A.length;
        for (int j = 0; j < n; j++) {
            double d = A[j][j];
            for (int k = 0; k < j; k++) d -= A[j][k] * A[j][k];
            d = Math.sqrt(Math.max(d, 1e-12)); A[j][j] = d;
            for (int i = j + 1; i < n; i++) {
                double t = A[i][j]; double[] ai = A[i], aj = A[j];
                for (int k = 0; k < j; k++) t -= ai[k] * aj[k];
                ai[j] = t / d;
            }
        }
    }

    private static double[] back(double[][] L, double[] b) {
        int n = b.length; double[] y = b.clone();
        for (int i = 0; i < n; i++) { for (int k = 0; k < i; k++) y[i] -= L[i][k] * y[k]; y[i] /= L[i][i]; }
        for (int i = n - 1; i >= 0; i--) { for (int k = i + 1; k < n; k++) y[i] -= L[k][i] * y[k]; y[i] /= L[i][i]; }
        return y;
    }

    /** Mittlere Abweichung je Zielpunkt: {Ziel-Nummer -> Fehler in cm}. */
    private java.util.Map<Integer, double[]> residuals(List<Sample> s) {
        java.util.Map<Integer, double[]> r = new java.util.LinkedHashMap<>();
        for (Sample a : s) {
            double[] q = predict(a.f), t = r.computeIfAbsent(a.target, k -> new double[3]);
            t[0] += q[0] - a.x; t[1] += q[1] - a.y; t[2]++;
        }
        return r;
    }

    /** Mittlerer Abstand zwischen Zielpunkt und dem Mittel der Vorhersagen je Zielpunkt. */
    public double testError(List<Sample> s) {
        double sum = 0; java.util.Map<Integer, double[]> r = residuals(s);
        for (double[] t : r.values()) sum += Math.hypot(t[0], t[1]) / t[2];
        return r.isEmpty() ? Double.NaN : sum / r.size();
    }

    /** Wirft pro Zielpunkt die Bilder raus, in denen das Auge noch unterwegs war oder gezuckt hat. */
    static List<Sample> clean(List<Sample> in, GazeModel m) {
        java.util.Map<Integer, List<Sample>> groups = new java.util.LinkedHashMap<>();
        for (Sample a : in) groups.computeIfAbsent(a.target, k -> new ArrayList<>()).add(a);
        List<Sample> out = new ArrayList<>();
        for (List<Sample> g : groups.values()) {
            int n = g.size(); double[] x = new double[n], y = new double[n], d = new double[n];
            for (int i = 0; i < n; i++) { double[] q = m.predict(g.get(i).f); x[i] = q[0] - g.get(i).x; y[i] = q[1] - g.get(i).y; }
            double cx = median(x), cy = median(y);
            for (int i = 0; i < n; i++) d[i] = Math.hypot(x[i] - cx, y[i] - cy);
            double lim = Math.max(0.35, 2.6 * median(d));
            for (int i = 0; i < n; i++) if (d[i] <= lim) out.add(g.get(i));
        }
        return out;
    }

    /** Bei langen Kalibrierungen schaut man mal weg: solche Ziele fliegen ganz raus (hoechstens ein Fuenftel). */
    static List<Sample> dropDistracted(List<Sample> in, GazeModel m) {
        java.util.Map<Integer, double[]> r = m.residuals(in);
        if (r.size() < 30) return in;
        double[] e = new double[r.size()]; int i = 0;
        for (double[] t : r.values()) e[i++] = Math.hypot(t[0], t[1]) / t[2];
        double[] sorted = e.clone(); java.util.Arrays.sort(sorted);
        double lim = Math.max(Math.max(1.5, 3 * median(e)), sorted[(int) (sorted.length * 0.8)]);
        List<Sample> out = new ArrayList<>();
        for (Sample a : in) { double[] t = r.get(a.target); if (Math.hypot(t[0], t[1]) / t[2] <= lim) out.add(a); }
        return out;
    }

    static double median(double[] a) {
        double[] b = a.clone(); java.util.Arrays.sort(b); int n = b.length;
        return n == 0 ? 0 : n % 2 == 1 ? b[n / 2] : (b[n / 2 - 1] + b[n / 2]) / 2;
    }

    public static GazeModel train(List<Sample> samples) {
        List<Integer> targets = new ArrayList<>(new java.util.LinkedHashSet<>(ids(samples)));
        if (targets.size() < 5) throw new IllegalArgumentException("zu wenige Kalibrierpunkte");
        double[] simple = {EyeFeatures.N_SMALL, 0, 0};
        samples = clean(samples, solve(samples, simple, 0.1));
        samples = dropDistracted(samples, solve(samples, new double[]{EyeFeatures.N_FULL, 0, 0}, 0.1));
        targets = new ArrayList<>(new java.util.LinkedHashSet<>(ids(samples)));
        // Wenige Punkte: jeden einzeln weglassen. Viele: 10 zusammenhaengende Zeitabschnitte.
        int folds = targets.size() <= 20 ? targets.size() : 10;
        java.util.Map<Integer, Integer> fold = new java.util.HashMap<>();
        for (int i = 0; i < targets.size(); i++) fold.put(targets.get(i), i * folds * 3 / targets.size() % folds);
        List<List<Sample>> parts = new ArrayList<>(); for (int i = 0; i < folds; i++) parts.add(new ArrayList<>());
        for (Sample a : samples) parts.get(fold.get(a.target)).add(a);
        List<double[]> sets = new ArrayList<>(java.util.Arrays.asList(SETS));
        if (targets.size() >= 60) sets.addAll(java.util.Arrays.asList(BIG_SETS));

        GazeModel best = null; double bestE = 1e9; int bestP = 0;
        for (double[] set : sets) {
            int p = size(set); Stats all = new Stats(p); List<Stats> st = new ArrayList<>();
            for (List<Sample> part : parts) {
                Stats t = new Stats(p);
                for (Sample a : part) t.add(vec(a.f, (int) set[0], set[1], (int) set[2]), a.x, a.y);
                st.add(t); all.add(t, 1);
            }
            double[] e = new double[LAMBDAS.length];
            for (int k = 0; k < folds; k++) {
                if (parts.get(k).isEmpty()) continue;
                Stats rest = new Stats(p); rest.add(all, 1); rest.add(st.get(k), -1);
                double w = new java.util.HashSet<>(ids(parts.get(k))).size() / (double) targets.size();
                for (int l = 0; l < e.length; l++) e[l] += w * solve(rest, set, LAMBDAS[l]).testError(parts.get(k));
            }
            for (int l = 0; l < e.length; l++)
                if (e[l] < bestE * (p > bestP && best != null ? 0.97 : 1)) { bestE = e[l]; bestP = p; best = solve(all, set, LAMBDAS[l]); best.errorCm = bestE; }
        }
        return best;
    }

    /** Schnelles einfaches Modell, nur als Zwischenschritt. */
    static GazeModel quick(List<Sample> s) { return solve(clean(s, solve(s, new double[]{EyeFeatures.N_SMALL, 0, 0}, 0.1)), new double[]{EyeFeatures.N_FULL, 0, 0}, 0.1); }

    /** Median des Abstands je Bild. */
    double typicalError(List<Sample> s) {
        double[] e = new double[s.size()];
        for (int i = 0; i < e.length; i++) { double[] q = predict(s.get(i).f); e[i] = Math.hypot(q[0] - s.get(i).x, q[1] - s.get(i).y); }
        return median(e);
    }

    private static List<Integer> ids(List<Sample> s) { List<Integer> r = new ArrayList<>(); for (Sample a : s) r.add(a.target); return r; }

    /** Gleiche Einstellungen, aber mit zusaetzlichen Daten (den Testpunkten) neu gerechnet. */
    public GazeModel refit(List<Sample> all) {
        GazeModel m = solve(dropDistracted(clean(all, this), this), new double[]{nGeo, appW, nWave}, lambda);
        m.errorCm = errorCm;
        return m;
    }

    public String describe() { return String.format(Locale.US, "geo=%d app=%.2f wellen=%d lambda=%.3f", nGeo, appW, nWave, lambda); }

    public String save() {
        StringBuilder b = new StringBuilder("3;").append(nWave).append(';').append(nGeo).append(';').append(appW).append(';').append(lambda).append(';')
                .append(bx).append(';').append(by).append(';').append(offX).append(';').append(offY).append(';').append(errorCm);
        for (double[] a : new double[][]{mean, wx, wy}) for (double d : a) b.append(';').append(d);
        return b.toString();
    }

    public static GazeModel load(String s) {
        try {
            String[] t = s.split(";"); if (!t[0].equals("3")) return null;
            GazeModel m = new GazeModel(); int i = 1;
            m.nWave = Integer.parseInt(t[i++]); m.nGeo = Integer.parseInt(t[i++]); m.appW = Double.parseDouble(t[i++]); m.lambda = Double.parseDouble(t[i++]);
            m.bx = Double.parseDouble(t[i++]); m.by = Double.parseDouble(t[i++]);
            m.offX = Double.parseDouble(t[i++]); m.offY = Double.parseDouble(t[i++]); m.errorCm = Double.parseDouble(t[i++]);
            int p = size(new double[]{m.nGeo, m.appW, m.nWave});
            if (t.length != i + 3 * p) return null;
            m.mean = new double[p]; m.wx = new double[p]; m.wy = new double[p];
            for (double[] a : new double[][]{m.mean, m.wx, m.wy}) for (int k = 0; k < p; k++) a[k] = Double.parseDouble(t[i++]);
            return m;
        } catch (RuntimeException e) { return null; }
    }
}
