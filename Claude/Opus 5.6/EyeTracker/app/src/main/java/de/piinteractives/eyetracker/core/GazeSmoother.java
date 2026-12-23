package de.piinteractives.eyetracker.core;

/** Ruhig beim Fixieren, schnell bei Blickspruengen: Median ueber 3-5 Bilder plus One-Euro-Filter. */
public final class GazeSmoother {
    private final double[] hx = new double[5], hy = new double[5];
    private int n; private long last;
    private double x, y, dx, dy;
    private final double minCut, beta;

    public GazeSmoother(double minCut, double beta) { this.minCut = minCut; this.beta = beta; }
    public GazeSmoother() { this(0.9, 0.35); }

    public void reset() { n = 0; dx = dy = 0; }

    private static double alpha(double cut, double dt) { double t = 1 / (2 * Math.PI * cut); return 1 / (1 + t / dt); }

    public double[] add(double px, double py, long tMs) {
        if (n > 0 && tMs - last > 500) reset();
        hx[n % 5] = px; hy[n % 5] = py; n++;
        int k = Math.min(n, 5);
        double mx = GazeModel.median(java.util.Arrays.copyOf(hx, k)), my = GazeModel.median(java.util.Arrays.copyOf(hy, k));
        if (n == 1) { x = mx; y = my; last = tMs; return new double[]{x, y}; }
        double dt = Math.max(0.005, (tMs - last) / 1000.0); last = tMs;
        double a = alpha(1.0, dt);
        dx += a * ((mx - x) / dt - dx); dy += a * ((my - y) / dt - dy);
        double c = alpha(minCut + beta * Math.hypot(dx, dy), dt);
        x += c * (mx - x); y += c * (my - y);
        return new double[]{x, y};
    }
}
