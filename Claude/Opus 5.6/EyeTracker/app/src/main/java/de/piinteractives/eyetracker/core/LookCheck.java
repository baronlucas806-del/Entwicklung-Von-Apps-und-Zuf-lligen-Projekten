package de.piinteractives.eyetracker.core;

import java.util.List;

/** Hat die Person den Lernpunkt wirklich angeschaut? Lieber einen echten Blick verwerfen als Falsches lernen. */
public final class LookCheck {
    private LookCheck() { }

    /**
     * @param before Vorhersagen {x,y} in cm kurz bevor der Punkt kam, @param after am Ende der Anzeigezeit
     * @param known  true, wenn es an diesem Ort schon bestaetigte Lernpunkte gibt (dann strenger)
     */
    public static boolean looked(List<double[]> before, List<double[]> after, double tx, double ty, boolean known) {
        if (before.size() < 4 || after.size() < 7) return false;
        double[] a = mid(before), b = mid(after);
        double[] d = new double[after.size()]; for (int i = 0; i < d.length; i++) d[i] = Math.hypot(after.get(i)[0] - b[0], after.get(i)[1] - b[1]);
        if (GazeModel.median(d) > 0.55) return false;                         // Blick war nicht ruhig
        double wx = tx - a[0], wy = ty - a[1], want = Math.hypot(wx, wy);
        double mx = b[0] - a[0], my = b[1] - a[1];
        if (want < 1.5 || Math.hypot(mx, my) < 1.2) return false;             // kein Sprung: sagt nichts aus
        double along = (mx * wx + my * wy) / want, side = Math.abs(mx * wy - my * wx) / want;
        double miss = Math.hypot(b[0] - tx, b[1] - ty), lim = known ? 2.2 : 3.5;
        return miss < lim && Math.abs(along - want) < lim && side < Math.max(1.6, want * 0.5) && along > want * 0.45;
    }

    static double[] mid(List<double[]> l) {
        double[] x = new double[l.size()], y = new double[l.size()];
        for (int i = 0; i < x.length; i++) { x[i] = l.get(i)[0]; y[i] = l.get(i)[1]; }
        return new double[]{GazeModel.median(x), GazeModel.median(y)};
    }
}
