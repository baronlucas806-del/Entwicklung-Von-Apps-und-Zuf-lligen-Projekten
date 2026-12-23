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
    // {Anzahl Geometrie-Merkmale, Gewicht des Augenbilds}
    private static final double[][] SETS = {{EyeFeatures.N_SMALL, 0}, {EyeFeatures.N_FULL, 0},
            {EyeFeatures.N_SMALL, 0.12}, {EyeFeatures.N_FULL, 0.12}, {EyeFeatures.N_FULL, 0.3}};

    private int nGeo; private double appW, lambda;
    private double[] mean, wx, wy;
    private double bx, by;
    /** Nachjustierung in cm. */
    public double offX, offY;
    /** Mittlerer Fehler aus der Kreuzprobe bzw. aus dem Test nach der Kalibrierung, in cm. */
    public double errorCm;

    private GazeModel() { }

    private static double[] vec(EyeFeatures f, int nGeo, double appW) {
        double[] v = new double[nGeo + (appW > 0 ? EyeFeatures.N_APP : 0)];
        System.arraycopy(f.geo, 0, v, 0, nGeo);
        if (appW > 0) for (int i = 0; i < EyeFeatures.N_APP; i++) v[nGeo + i] = f.app[i] * appW;
        return v;
    }

    public double[] predict(EyeFeatures f) {
        double[] v = vec(f, nGeo, appW);
        double x = bx + offX, y = by + offY;
        for (int i = 0; i < v.length; i++) { double d = v[i] - mean[i]; x += wx[i] * d; y += wy[i] * d; }
        return new double[]{x, y};
    }

    private static GazeModel solve(List<Sample> s, int nGeo, double appW, double lambda, int skip) {
        double[][] stats = null; GazeModel m = new GazeModel();
        m.nGeo = nGeo; m.appW = appW; m.lambda = lambda;
        int n = 0, p = nGeo + (appW > 0 ? EyeFeatures.N_APP : 0);
        double[] mu = new double[p]; double my = 0, mx = 0;
        List<double[]> xs = new ArrayList<>(); List<Sample> used = new ArrayList<>();
        for (Sample a : s) if (a.target != skip) {
            double[] v = vec(a.f, nGeo, appW); xs.add(v); used.add(a); n++;
            for (int i = 0; i < p; i++) mu[i] += v[i];
            mx += a.x; my += a.y;
        }
        for (int i = 0; i < p; i++) mu[i] /= n;
        mx /= n; my /= n;
        double[][] A = new double[p][p]; double[] cx = new double[p], cy = new double[p];
        for (int k = 0; k < n; k++) {
            double[] v = xs.get(k); double dx = used.get(k).x - mx, dy = used.get(k).y - my;
            for (int i = 0; i < p; i++) v[i] -= mu[i];
            for (int i = 0; i < p; i++) {
                double vi = v[i] / n; cx[i] += vi * dx; cy[i] += vi * dy;
                double[] Ai = A[i];
                for (int j = 0; j <= i; j++) Ai[j] += vi * v[j];
            }
        }
        for (int i = 0; i < p; i++) A[i][i] += lambda * 0.1;
        cholesky(A);
        m.mean = mu; m.bx = mx; m.by = my; m.wx = back(A, cx); m.wy = back(A, cy);
        return m;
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

    /** Mittlerer Abstand zwischen Zielpunkt und dem Mittel der Vorhersagen je Zielpunkt. */
    public double testError(List<Sample> s, int onlyTarget) {
        double sum = 0; int cnt = 0;
        List<Integer> seen = new ArrayList<>();
        for (Sample a : s) if (!seen.contains(a.target)) seen.add(a.target);
        for (int t : seen) {
            if (onlyTarget >= 0 && t != onlyTarget) continue;
            double x = 0, y = 0, gx = 0, gy = 0; int n = 0;
            for (Sample a : s) if (a.target == t) { double[] q = predict(a.f); x += q[0]; y += q[1]; gx = a.x; gy = a.y; n++; }
            sum += Math.hypot(x / n - gx, y / n - gy); cnt++;
        }
        return cnt == 0 ? Double.NaN : sum / cnt;
    }

    /** Wirft pro Zielpunkt die Bilder raus, in denen das Auge noch unterwegs war oder gezuckt hat. */
    static List<Sample> clean(List<Sample> in, GazeModel m) {
        List<Integer> seen = new ArrayList<>(); List<Sample> out = new ArrayList<>();
        for (Sample a : in) if (!seen.contains(a.target)) seen.add(a.target);
        for (int t : seen) {
            List<Sample> g = new ArrayList<>(); for (Sample a : in) if (a.target == t) g.add(a);
            double[] x = new double[g.size()], y = new double[g.size()], d = new double[g.size()];
            for (int i = 0; i < x.length; i++) { double[] q = m.predict(g.get(i).f); x[i] = q[0]; y[i] = q[1]; }
            double cx = median(x), cy = median(y);
            for (int i = 0; i < x.length; i++) d[i] = Math.hypot(x[i] - cx, y[i] - cy);
            double lim = Math.max(0.35, 2.6 * median(d));
            for (int i = 0; i < x.length; i++) if (d[i] <= lim) out.add(g.get(i));
        }
        return out;
    }

    static double median(double[] a) {
        double[] b = a.clone(); java.util.Arrays.sort(b); int n = b.length;
        return n == 0 ? 0 : n % 2 == 1 ? b[n / 2] : (b[n / 2 - 1] + b[n / 2]) / 2;
    }

    public static GazeModel train(List<Sample> samples) {
        List<Integer> targets = new ArrayList<>();
        for (Sample a : samples) if (!targets.contains(a.target)) targets.add(a.target);
        if (targets.size() < 5) throw new IllegalArgumentException("zu wenige Kalibrierpunkte");
        samples = clean(samples, solve(samples, EyeFeatures.N_SMALL, 0, 0.1, -1));
        GazeModel best = null; double bestE = 1e9;
        for (double[] set : SETS) for (double lam : LAMBDAS) {
            double e = 0;
            for (int t : targets) e += solve(samples, (int) set[0], set[1], lam, t).testError(samples, t) / targets.size();
            if (e < bestE * (best != null && set[0] + set[1] * 100 > best.nGeo + best.appW * 100 ? 0.96 : 1)) {
                bestE = e; best = solve(samples, (int) set[0], set[1], lam, -1); best.errorCm = e;
            }
        }
        return best;
    }

    /** Gleiche Einstellungen, aber mit zusaetzlichen Daten (den Testpunkten) neu gerechnet. */
    public GazeModel refit(List<Sample> all) {
        GazeModel m = solve(clean(all, this), nGeo, appW, lambda, -1);
        m.errorCm = errorCm;
        return m;
    }

    public String describe() { return String.format(Locale.US, "geo=%d app=%.2f lambda=%.3f", nGeo, appW, lambda); }

    public String save() {
        StringBuilder b = new StringBuilder("2;").append(nGeo).append(';').append(appW).append(';').append(lambda).append(';')
                .append(bx).append(';').append(by).append(';').append(offX).append(';').append(offY).append(';').append(errorCm);
        for (double[] a : new double[][]{mean, wx, wy}) for (double d : a) b.append(';').append(d);
        return b.toString();
    }

    public static GazeModel load(String s) {
        try {
            String[] t = s.split(";"); if (!t[0].equals("2")) return null;
            GazeModel m = new GazeModel(); int i = 1;
            m.nGeo = Integer.parseInt(t[i++]); m.appW = Double.parseDouble(t[i++]); m.lambda = Double.parseDouble(t[i++]);
            m.bx = Double.parseDouble(t[i++]); m.by = Double.parseDouble(t[i++]);
            m.offX = Double.parseDouble(t[i++]); m.offY = Double.parseDouble(t[i++]); m.errorCm = Double.parseDouble(t[i++]);
            int p = m.nGeo + (m.appW > 0 ? EyeFeatures.N_APP : 0);
            if (t.length != i + 3 * p) return null;
            m.mean = new double[p]; m.wx = new double[p]; m.wy = new double[p];
            for (double[] a : new double[][]{m.mean, m.wx, m.wy}) for (int k = 0; k < p; k++) a[k] = Double.parseDouble(t[i++]);
            return m;
        } catch (RuntimeException e) { return null; }
    }
}
