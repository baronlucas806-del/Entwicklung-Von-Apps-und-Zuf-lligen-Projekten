package de.piinteractives.eyetracker.core;

import java.util.ArrayList;
import java.util.List;

/** Fasst Blickpunkte, die beieinander liegen, zu Fixationen zusammen (Kreise, die beim Verweilen wachsen). */
public final class FixationTracker {
    public static final class Fixation {
        public double x, y; public long start, end; int n;
        public long duration() { return end - start; }
    }

    private final double radius; private final long minMs;
    private Fixation cur; private int outside;
    private final List<Fixation> done = new ArrayList<>();

    public FixationTracker(double radius, long minMs) { this.radius = radius; this.minMs = minMs; }

    public void add(double x, double y, long t) {
        if (cur != null && t - cur.end > 400) close();
        if (cur == null) { cur = new Fixation(); cur.x = x; cur.y = y; cur.start = cur.end = t; cur.n = 1; outside = 0; return; }
        if (Math.hypot(x - cur.x, y - cur.y) > radius) {
            if (++outside >= 3) { close(); add(x, y, t); }
            return;
        }
        outside = 0; cur.n++;
        double a = 1.0 / Math.min(cur.n, 40);
        cur.x += a * (x - cur.x); cur.y += a * (y - cur.y); cur.end = t;
    }

    private void close() { if (cur != null && cur.duration() >= minMs) done.add(cur); cur = null; outside = 0; }
    public void clear() { done.clear(); cur = null; }
    public void dropBefore(long t) { done.removeIf(f -> f.end < t); }
    public List<Fixation> finished() { return done; }
    /** Laufende Fixation, sobald sie lang genug ist, sonst null. */
    public Fixation current() { return cur != null && cur.duration() >= minMs ? cur : null; }
}
