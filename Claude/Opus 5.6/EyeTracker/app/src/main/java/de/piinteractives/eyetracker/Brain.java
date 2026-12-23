package de.piinteractives.eyetracker;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.os.Process;
import android.os.SystemClock;
import android.util.Log;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

import de.piinteractives.eyetracker.core.GazeModel;
import de.piinteractives.eyetracker.core.LocalOffset;
import de.piinteractives.eyetracker.core.SampleStore;

/** Gedaechtnis der App: sammelt alle Kalibrierungen und lernt daraus im Hintergrund. Rueckmeldungen kommen im Hauptthread. */
final class Brain {
    private static final int MAX_SAMPLES = 4000; private static final int[] SLOTS = {0, 1, 3};
    private static Brain instance;
    static synchronized Brain get(Context c) { if (instance == null) instance = new Brain(c.getApplicationContext()); return instance; }

    interface Done<T> { void run(T result); }
    static final class Info { int full, places, targets; final List<SampleStore.Session> sessions = new ArrayList<>(); }

    private final Context ctx; private final Prefs prefs; private final Handler main = new Handler(Looper.getMainLooper());
    private final ExecutorService work = Executors.newSingleThreadExecutor(r -> new Thread(() -> { Process.setThreadPriority(Process.THREAD_PRIORITY_BACKGROUND); r.run(); }, "lernen"));
    private final SampleStore[] stores = new SampleStore[4]; // nur im Thread "lernen"
    private volatile boolean training;

    private Brain(Context c) { ctx = c; prefs = new Prefs(c); }
    boolean training() { return training; }

    private File file(int slot) { return new File(ctx.getFilesDir(), "lerndaten_" + slot + ".bin"); }
    private SampleStore store(int slot) { if (stores[slot] == null) stores[slot] = SampleStore.load(file(slot)); return stores[slot]; }
    private void save(int slot) { try { store(slot).save(file(slot)); } catch (IOException e) { Log.e("Blickpunkt", "Lerndaten speichern", e); } }

    /** Lernt aus allem neu und merkt sich Modell und Ortsgedaechtnis. */
    private GazeModel learn(int slot) {
        training = true; long t0 = SystemClock.uptimeMillis();
        try {
            SampleStore st = store(slot); GazeModel m = st.train(MAX_SAMPLES);
            prefs.memory(slot, st.memory(m)); prefs.dirty(slot, false);
            Log.i("Blickpunkt", "Gelernt aus " + st.sessions.size() + " Kalibrierungen: " + m.describe() + " Kreuzprobe " + m.errorCm + " Rechenzeit " + (SystemClock.uptimeMillis() - t0) + " ms");
            return m;
        } finally { training = false; }
    }
    private void changed() { main.post(() -> { if (GazeHub.service != null) GazeHub.service.reloadModel(); }); }

    /** Neue Kalibrierung dazustapeln. Ergebnis: {Fehler in cm, Anzahl Kalibrierungen} oder null. */
    void addCalibration(int rotation, List<GazeModel.Sample> samples, List<GazeModel.Sample> test, Done<double[]> done) {
        int slot = Prefs.slot(rotation);
        work.execute(() -> {
            double[] r = null;
            try {
                SampleStore st = store(slot); SampleStore.Session s = new SampleStore.Session(); s.kind = SampleStore.FULL; s.time = s.lastTime = System.currentTimeMillis(); s.samples = samples;
                st.add(s);
                GazeModel m;
                try { m = learn(slot); } catch (RuntimeException e) { st.sessions.remove(s); throw e; }
                double[] off = m.offset(s.samples); m.offX = off[0]; m.offY = off[1];
                double err = test.isEmpty() ? m.errorCm : m.testError(test); m.offX = m.offY = 0; m.errorCm = s.errorCm = err;
                SampleStore.append(s, test); save(slot);
                LocalOffset l = new LocalOffset(); l.add(s.time, off[0], off[1], 8);
                prefs.local(slot, l); prefs.model(slot, m); changed();
                Log.i("Blickpunkt", "Kalibriert: Fehler " + err);
                r = new double[]{err, st.sessions.size()};
            } catch (RuntimeException e) { Log.e("Blickpunkt", "Kalibrierung", e); }
            double[] res = r; main.post(() -> done.run(res));
        });
    }

    /** Bestaetigte Lernpunkte an eine Runde haengen; learnNow rechnet das Modell gleich neu. */
    void addDots(int rotation, SampleStore.Session session, List<GazeModel.Sample> more, boolean learnNow) {
        int slot = Prefs.slot(rotation);
        work.execute(() -> {
            try {
                SampleStore st = store(slot); if (!st.sessions.contains(session)) st.add(session);
                SampleStore.append(session, more); session.lastTime = System.currentTimeMillis(); prefs.dirty(slot, true); save(slot);
                if (learnNow) relearn(slot, session);
            } catch (RuntimeException e) { Log.e("Blickpunkt", "Nebenbei lernen", e); }
        });
    }
    /** Falls beim letzten Mal Lernpunkte liegen geblieben sind. */
    void catchUp(int rotation) { int slot = Prefs.slot(rotation); if (prefs.dirty(slot)) work.execute(() -> { try { relearn(slot, null); } catch (RuntimeException e) { Log.e("Blickpunkt", "Nachlernen", e); } }); }

    private void relearn(int slot, SampleStore.Session here) {
        GazeModel old = prefs.model(slot), m = learn(slot); m.errorCm = old != null ? old.errorCm : m.errorCm;
        if (here != null && here.targets() >= 3) { // Korrektur fuer hier passend zum neuen Modell
            List<Integer> ids = new ArrayList<>(); for (GazeModel.Sample s : here.samples) if (!ids.contains(s.target)) ids.add(s.target);
            LocalOffset l = new LocalOffset(); long now = System.currentTimeMillis();
            for (int id : ids.subList(Math.max(0, ids.size() - 12), ids.size())) {
                List<GazeModel.Sample> one = new ArrayList<>(); for (GazeModel.Sample s : here.samples) if (s.target == id) one.add(s);
                double[] o = m.offset(one); l.add(now, o[0], o[1], 1);
            }
            prefs.local(slot, l);
        }
        prefs.model(slot, m); changed();
    }

    void info(int rotation, Done<Info> done) {
        int slot = Prefs.slot(rotation);
        work.execute(() -> {
            Info i = new Info();
            for (SampleStore.Session s : store(slot).sessions) { i.sessions.add(s); int t = s.targets(); i.targets += t; if (s.kind == SampleStore.FULL) i.full++; else i.places++; }
            main.post(() -> done.run(i));
        });
    }

    /** session null = alles vergessen. */
    void forget(int rotation, SampleStore.Session session, Runnable done) {
        int slot = Prefs.slot(rotation);
        work.execute(() -> {
            SampleStore st = store(slot); if (session == null) st.sessions.clear(); else st.sessions.remove(session);
            save(slot); prefs.local(slot, new LocalOffset());
            try { GazeModel m = learn(slot); prefs.model(slot, m); } catch (RuntimeException e) { prefs.model(slot, null); }
            changed(); main.post(done);
        });
    }

    void backup(OutputStream to, Done<Boolean> done) {
        work.execute(() -> {
            boolean ok = false;
            try (ZipOutputStream z = new ZipOutputStream(to)) { for (int s : SLOTS) { z.putNextEntry(new ZipEntry("lerndaten_" + s + ".bin")); store(s).write(z); z.closeEntry(); } ok = true; }
            catch (IOException e) { Log.e("Blickpunkt", "Sichern", e); }
            boolean r = ok; main.post(() -> done.run(r));
        });
    }

    /** Haengt gesicherte Kalibrierungen an die vorhandenen an. Ergebnis: Anzahl neuer, -1 bei Fehler. */
    void restore(InputStream from, Done<Integer> done) {
        work.execute(() -> {
            int n = 0;
            try (ZipInputStream z = new ZipInputStream(from)) {
                boolean any = false; List<Object[]> read = new ArrayList<>();
                for (ZipEntry e; (e = z.getNextEntry()) != null; ) for (int s : SLOTS) if (e.getName().equals("lerndaten_" + s + ".bin")) { read.add(new Object[]{s, SampleStore.read(z)}); any = true; }
                if (!any) throw new IOException("keine Lerndaten");
                for (Object[] o : read) {
                    int slot = (int) o[0], add = 0; SampleStore st = store(slot);
                    for (SampleStore.Session x : ((SampleStore) o[1]).sessions) { boolean dup = false; for (SampleStore.Session y : st.sessions) dup |= y.time == x.time; if (!dup) { st.add(x); add++; } }
                    if (add == 0) continue;
                    n += add; save(slot);
                    try { GazeModel m = learn(slot); prefs.model(slot, m); } catch (RuntimeException e) { Log.w("Blickpunkt", "zu wenig Daten", e); }
                }
                changed();
            } catch (IOException | RuntimeException e) { Log.e("Blickpunkt", "Laden", e); n = -1; }
            int r = n; main.post(() -> done.run(r));
        });
    }
}
