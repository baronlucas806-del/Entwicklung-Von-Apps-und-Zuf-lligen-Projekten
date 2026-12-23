package de.piinteractives.eyetracker.core;

/** Erkennt Bilder, denen man nicht trauen sollte: verwackelt, Iris unklar oder beide Augen widersprechen sich ploetzlich. */
public final class FrameCheck {
    private final double[] sx = new double[31], sy = new double[31], q = new double[31]; private int n, bad;

    public boolean good(EyeFeatures f) {
        int k = Math.min(n, 31); boolean ok = true;
        if (k >= 15) {
            double mx = GazeModel.median(java.util.Arrays.copyOf(sx, k)), my = GazeModel.median(java.util.Arrays.copyOf(sy, k)), mq = GazeModel.median(java.util.Arrays.copyOf(q, k));
            ok = Math.hypot(f.splitX - mx, f.splitY - my) < 4 && f.quality > 0.3 * mq;
        }
        if (!ok && ++bad > 12) { n = 0; bad = 0; ok = true; } // dauerhaft anders: neu eingewoehnen
        if (ok) bad = 0;
        sx[n % 31] = f.splitX; sy[n % 31] = f.splitY; q[n % 31] = f.quality; n++;
        return ok;
    }
}
