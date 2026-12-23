package de.piinteractives.eyetracker;

import android.os.SystemClock;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import de.piinteractives.eyetracker.core.DotPlanner;
import de.piinteractives.eyetracker.core.GazeModel;
import de.piinteractives.eyetracker.core.LookCheck;
import de.piinteractives.eyetracker.core.SampleStore;

/** Zeigt im laufenden Betrieb Lernpunkte und wertet sie nur, wenn der Blick wirklich hingesprungen ist. Laeuft im Hauptthread. */
final class Learner {
    private static final int SHOW_MS = 2000, FROM_MS = 1150, OK_MS = 350, LEARN_AFTER = 20;
    private final GazeService svc; private final GazeView view; private final Random rnd = new Random(); private final DotPlanner planner = new DotPlanner(rnd);
    private final ArrayDeque<double[]> recent = new ArrayDeque<>(); // t, x, y in cm
    private List<double[]> before; private final List<double[]> after = new ArrayList<>(), afterRaw = new ArrayList<>(); private final List<GazeModel.Sample> samples = new ArrayList<>();
    private int every, burst, misses, fresh, target; private long nextAt, shownAt, okUntil, newPlaceUntil; private boolean showing; private double tx, ty, fx, fy;
    private SampleStore.Session session; int accepted;

    Learner(GazeService s, GazeView v) { svc = s; view = v; target = (int) (System.currentTimeMillis() / 1000 % 100_000_000) * 10; settingsChanged(); }

    void settingsChanged() { every = new Prefs(svc).learnEvery(); schedule(); }
    /** Nach Drehung oder Loeschen gehoeren neue Punkte in eine neue Runde. */
    void newSession() { flush(false); session = null; cancel(); planner.reset(); }
    boolean showing() { return showing; }
    boolean newPlace() { return SystemClock.uptimeMillis() < newPlaceUntil; }

    private void schedule() {
        double s = burst > 0 ? 3 : every * Math.min(4, 1 + misses / 4) * (0.7 + 0.6 * rnd.nextDouble()); // wer nicht mitmacht, wird seltener gestoert
        nextAt = SystemClock.uptimeMillis() + (long) (s * 1000);
    }

    /** Licht oder Haltung haben sich deutlich geaendert. */
    void placeChanged() {
        newPlaceUntil = SystemClock.uptimeMillis() + 15000; newSession();
        if (every > 0) { burst = 4; misses = 0; nextAt = Math.min(nextAt, SystemClock.uptimeMillis() + 1200); }
    }

    void cancel() { if (showing) { showing = false; view.learnDot(0, 0, 0); schedule(); } }

    void onFrame(GazeHub.Frame f, boolean allowed) {
        long now = SystemClock.uptimeMillis();
        if (okUntil > 0 && now > okUntil) { okUntil = 0; view.learnDot(0, 0, 0); }
        boolean good = f.features != null && !f.blink && !f.poor && !Double.isNaN(f.cmX);
        if (good) recent.add(new double[]{now, f.cmX, f.cmY});
        while (!recent.isEmpty() && now - recent.peekFirst()[0] > 450) recent.pollFirst();
        if (every == 0 || !allowed) { cancel(); if (now > nextAt) schedule(); return; }
        if (!showing) { if (now >= nextAt && recent.size() >= 4 && okUntil == 0) show(now); return; }
        if (now - shownAt >= FROM_MS && good) {
            after.add(new double[]{f.cmX, f.cmY}); afterRaw.add(new double[]{f.rawX, f.rawY}); samples.add(new GazeModel.Sample(f.features, tx, ty, target));
        }
        if (now - shownAt >= SHOW_MS) judge(now);
    }

    private void show(long now) {
        Screen s = svc.screen(); double w = s.w / s.pxPerCmX, h = s.h / s.pxPerCmY; before = new ArrayList<>(); double gx = 0, gy = 0;
        for (double[] r : recent) { before.add(new double[]{r[1], r[2]}); gx += r[1] / recent.size(); gy += r[2] / recent.size(); }
        double[] at = planner.next(gx / w, gy / h, w, h); fx = at[0]; fy = at[1]; tx = fx * w; ty = fy * h;
        after.clear(); afterRaw.clear(); samples.clear(); target++; showing = true; shownAt = now;
        view.learnDot((float) (fx * s.w), (float) (fy * s.h), 1);
    }

    private void judge(long now) {
        showing = false; Screen s = svc.screen(); if (burst > 0) burst--;
        boolean known = svc.local().weight(System.currentTimeMillis()) >= 3;
        if (LookCheck.looked(before, after, tx, ty, known)) {
            misses = 0; accepted++; fresh++;
            double[] raw = mid(afterRaw), seen = mid(after); svc.observe(tx - raw[0], ty - raw[1]);
            planner.result(fx, fy, Math.hypot(seen[0] - tx, seen[1] - ty));
            if (session == null) { session = new SampleStore.Session(); session.kind = SampleStore.BACKGROUND; session.time = System.currentTimeMillis(); }
            List<GazeModel.Sample> keep = new ArrayList<>(); int n = Math.min(10, samples.size()); for (int i = 0; i < n; i++) keep.add(samples.get(i * samples.size() / n));
            pending.addAll(keep); if (fresh % 5 == 0) flush(fresh >= LEARN_AFTER);
            view.learnDot((float) (fx * s.w), (float) (fy * s.h), 2); okUntil = now + OK_MS;
        } else { misses++; view.learnDot(0, 0, 0); }
        schedule();
    }

    private final List<GazeModel.Sample> pending = new ArrayList<>();
    private void flush(boolean learn) {
        if (session == null || pending.isEmpty()) return;
        Brain.get(svc).addDots(svc.screen().rotation, session, new ArrayList<>(pending), learn); pending.clear(); if (learn) fresh = 0;
    }
    void stop() { flush(false); cancel(); }

    private static double[] mid(List<double[]> l) {
        double[] x = new double[l.size()], y = new double[l.size()]; for (int i = 0; i < x.length; i++) { x[i] = l.get(i)[0]; y[i] = l.get(i)[1]; }
        java.util.Arrays.sort(x); java.util.Arrays.sort(y); return new double[]{x[x.length / 2], y[y.length / 2]};
    }
}
