package de.piinteractives.eyetracker.core;

/** Oeffentliche Huelle um die Simulation fuer den Test in der App. */
public final class Sim {
    private final Simulation s = new Simulation(3, .4, .8, 4);
    private final double[] head = {.5, -5, -31, .05, -.2, .02};
    public void light(double l) { s.light = l; }
    public EyeFeatures look(double x, double y, long t) { return FeatureExtractor.extract(s.frame(head, x, y, t)); }
}
