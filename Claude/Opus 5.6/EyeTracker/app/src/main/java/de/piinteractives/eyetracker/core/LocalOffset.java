package de.piinteractives.eyetracker.core;

import java.util.ArrayDeque;

/** Kleine laufende Korrektur fuer hier und jetzt. Alte Beobachtungen verblassen, ohne neue gilt das allgemeine Modell. */
public final class LocalOffset {
    private static final double HALF_MS = 45 * 60_000.0, PRIOR = 1;
    private final ArrayDeque<double[]> obs = new ArrayDeque<>(); // Zeit, dx, dy, Gewicht

    public void add(long wallMs, double dx, double dy, double weight) { obs.add(new double[]{wallMs, dx, dy, weight}); while (obs.size() > 24) obs.pollFirst(); }
    public void clear() { obs.clear(); }

    /** {dx, dy} in cm. prior: Vorschlag aus dem Ortsgedaechtnis, gilt bis eigene Beobachtungen da sind. */
    public double[] at(long wallMs, double[] prior) {
        double w = PRIOR, x = PRIOR * prior[0], y = PRIOR * prior[1]; int i = 0, n = obs.size();
        for (double[] o : obs) {
            double k = o[3] * Math.pow(0.5, Math.max(0, wallMs - o[0]) / HALF_MS) * Math.pow(0.93, n - 1 - i++);
            w += k; x += k * o[1]; y += k * o[2];
        }
        return new double[]{x / w, y / w};
    }
    /** Neue Umgebung: Altes zaehlt nur noch wenig. */
    public void fade(double k) { for (double[] o : obs) o[3] *= k; }
    /** Wie sicher die Korrektur ist (Summe der Gewichte). */
    public double weight(long wallMs) { double w = 0; for (double[] o : obs) w += o[3] * Math.pow(0.5, Math.max(0, wallMs - o[0]) / HALF_MS); return w; }

    public String save() { StringBuilder b = new StringBuilder(); for (double[] o : obs) for (double v : o) b.append(v).append(';'); return b.toString(); }
    public static LocalOffset load(String s) {
        LocalOffset l = new LocalOffset(); if (s == null || s.isEmpty()) return l;
        try { String[] t = s.split(";"); for (int i = 0; i + 3 < t.length; i += 4) l.obs.add(new double[]{Double.parseDouble(t[i]), Double.parseDouble(t[i + 1]), Double.parseDouble(t[i + 2]), Double.parseDouble(t[i + 3])}); }
        catch (RuntimeException e) { l.obs.clear(); }
        return l;
    }
}
