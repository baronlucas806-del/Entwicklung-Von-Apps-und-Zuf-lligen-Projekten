package de.piinteractives.eyetracker;

import android.app.Activity;
import android.content.pm.ActivityInfo;
import android.os.Bundle;
import android.os.SystemClock;
import android.util.Log;
import android.view.Gravity;
import android.view.View;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Random;

import de.piinteractives.eyetracker.core.GazeModel;
import de.piinteractives.eyetracker.core.LongTrainer;
import de.piinteractives.eyetracker.core.ScenePath;

/**
 * Kalibrierung in Teilen: springender Punkt, Bilder, bewegte Szenen, verschiedene Haltungen, zum Schluss ein Test
 * an neuen Stellen. Zwischen den Teilen ist Pause, Zurueck unterbricht ohne Datenverlust.
 */
public final class CalibrationActivity extends Activity implements GazeHub.Listener {
    static final int INTRO = 0, RUN = 1, WORKING = 2, RESULT = 3, RECENTER = 4, CARD = 5;
    private static final int SHORT = 0, LONG = 1, VERY_LONG = 2;
    private static final int MAX_SAMPLES = 4500;
    private static final double[][] CAL = {{.5, .5}, {.1, .07}, {.9, .07}, {.9, .5}, {.1, .5}, {.1, .93}, {.9, .93}, {.5, .93}, {.5, .07},
            {.3, .28}, {.7, .28}, {.7, .72}, {.3, .72}};
    private static final double[][] TEST = {{.5, .2}, {.25, .6}, {.75, .6}, {.5, .8}};

    private static final class Part {
        final int kind; final String title, text; final double[][] at; final boolean test; final long sceneMs; final int scene;
        int done; ScenePath path; double clock;
        Part(int kind, String title, String text, double[][] at, boolean test) { this.kind = kind; this.title = title; this.text = text; this.at = at; this.test = test; sceneMs = 0; scene = 0; }
        Part(int scene, String title, String text, long ms, long seed) { kind = StageView.SCENE; this.title = title; this.text = text; this.scene = scene; at = null; test = false; sceneMs = ms; path = new ScenePath(seed, ms); }
        boolean finished() { return kind == StageView.SCENE ? clock >= sceneMs : done >= at.length; }
    }

    private FrameLayout root; private LinearLayout intro, card, result; private ScrollView introScroll;
    private TextView hint, state, cardStep, cardTitle, cardText, cardGo, cardEnd, resultTitle, resultText;
    private final List<TextView> starts = new ArrayList<>();
    private PreviewView preview; private StageView stage; private GazeView live;
    private int phase; private boolean ownsEngine; private Screen screen;
    /** Nur fuer den automatischen Test: verkuerzt die Teile. */
    private double scale = 1;

    private final List<Part> parts = new ArrayList<>(); private int part;
    private final List<GazeModel.Sample> train = new ArrayList<>(), test = new ArrayList<>(); private final List<LongTrainer.Moving> moving = new ArrayList<>();
    private int targetId, got; private long shownAt, lastGood, lastFrame; private boolean shortRun;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_LOCKED);
        scale = getIntent().getDoubleExtra("scale", 1);
        root = new FrameLayout(this); root.setBackgroundColor(getColor(R.color.bg));
        stage = new StageView(this); live = new GazeView(this); root.addView(stage); root.addView(live);

        intro = Ui.column(this); preview = new PreviewView(this);
        LinearLayout.LayoutParams pp = new LinearLayout.LayoutParams(Ui.dp(this, 168), Ui.dp(this, 224)); pp.gravity = Gravity.CENTER; pp.bottomMargin = Ui.dp(this, 16);
        intro.addView(preview, pp);
        intro.addView(Ui.text(this, "Kalibrieren", 26, true, Ui.INK));
        intro.addView(Ui.text(this, "Halte das Handy so wie immer, ungefähr 30 cm vor dem Gesicht. Schau immer genau auf den kleinen weißen Punkt in der Mitte, "
                + "egal ob er springt, auf einem Bild sitzt oder sich bewegt. Je länger du kalibrierst, desto genauer wird es, auch wenn du dich bewegst.", 16, false, Ui.MUTED));
        state = Ui.text(this, "Suche dein Gesicht …", 16, true, Ui.WARN); intro.addView(state);
        start("Gründlich, etwa 6 Minuten", true, LONG); start("Sehr gründlich, etwa 10 Minuten", false, VERY_LONG); start("Schnell, 40 Sekunden", false, SHORT);
        intro.addView(Ui.button(this, "Abbrechen", false, this::finish));
        introScroll = new ScrollView(this); introScroll.addView(intro); root.addView(introScroll, center());

        card = Ui.column(this); cardStep = Ui.text(this, "", 14, true, Ui.ACCENT); cardTitle = Ui.text(this, "", 26, true, Ui.INK); cardText = Ui.text(this, "", 16, false, Ui.MUTED);
        cardGo = Ui.button(this, "Weiter", true, this::runPart); cardEnd = Ui.button(this, "Hier aufhören und auswerten", false, this::compute);
        card.addView(cardStep); card.addView(cardTitle); card.addView(cardText); card.addView(cardGo); card.addView(cardEnd);
        card.addView(Ui.button(this, "Abbrechen", false, this::finish)); root.addView(card, center());

        result = Ui.column(this); resultTitle = Ui.text(this, "", 28, true, Ui.INK); resultText = Ui.text(this, "", 16, false, Ui.MUTED);
        result.addView(resultTitle); result.addView(resultText);
        result.addView(Ui.button(this, "Fertig", true, () -> { setResult(RESULT_OK); finish(); }));
        result.addView(Ui.button(this, "Noch mal kalibrieren", false, () -> show(INTRO))); root.addView(result, center());

        hint = Ui.text(this, "", 16, true, Ui.WARN); hint.setGravity(Gravity.CENTER); int q = Ui.dp(this, 24); hint.setPadding(q, q / 2, q, q / 2); hint.setBackgroundColor(0xE012161C);
        FrameLayout.LayoutParams hp = new FrameLayout.LayoutParams(-1, -2, Gravity.CENTER); hp.topMargin = Ui.dp(this, 150); root.addView(hint, hp);
        setContentView(root);
        WindowInsetsController ic = android.os.Build.VERSION.SDK_INT >= 30 ? root.getWindowInsetsController() : null;
        if (ic != null) { ic.hide(WindowInsets.Type.systemBars()); ic.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE); }
        else root.setSystemUiVisibility(View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
        ownsEngine = GazeHub.service == null;
        screen = new Screen(this);
        if (getIntent().getBooleanExtra("quick", false)) {
            parts.add(new Part(StageView.DOT, "", "", new double[][]{{.5, .5}}, false)); show(RECENTER); next();
        } else show(INTRO);
    }

    private FrameLayout.LayoutParams center() { return new FrameLayout.LayoutParams(-1, -2, Gravity.CENTER); }
    private void start(String s, boolean primary, int length) {
        TextView t = Ui.button(this, s, primary, () -> begin(length)); t.setEnabled(false); t.setAlpha(.4f); starts.add(t); intro.addView(t);
    }

    @Override protected void onStart() {
        super.onStart();
        GazeService.start(this, GazeService.ENGINE);
        GazeHub.add(this); GazeHub.wantPreview = phase == INTRO;
        if (GazeHub.service != null) GazeHub.service.pauseOverlay(true);
    }

    @Override protected void onStop() {
        super.onStop();
        GazeHub.remove(this); GazeHub.wantPreview = false;
        GazeService s = GazeHub.service;
        if (s != null) { s.pauseOverlay(false); if (ownsEngine && !s.overlayRunning()) s.shutdown(); }
        if (phase == RUN) pause(); else if (phase == RECENTER) finish();
    }

    // ---- Ablauf ----

    /** Gleichmaessig verteilte, aber zufaellig gereihte Stellen mit grossen Spruengen dazwischen. */
    private static double[][] spread(int n, Random r) {
        int cols = Math.max(2, (int) Math.round(Math.sqrt(n / 2.0))), rows = (n + cols - 1) / cols; List<double[]> l = new ArrayList<>();
        for (int i = 0; i < cols * rows; i++) l.add(new double[]{.06 + .88 * (i % cols + r.nextDouble()) / cols, .05 + .9 * (i / cols + r.nextDouble()) / rows});
        Collections.shuffle(l, r); double[][] o = new double[n][];
        for (int i = 0; i < n; i++) { // naechstes Ziel moeglichst weit weg vom letzten
            int pick = 0; double far = -1;
            for (int k = 0; k < Math.min(4, l.size()) && i > 0; k++) { double e = Math.hypot((l.get(k)[0] - o[i - 1][0]) * .46, l.get(k)[1] - o[i - 1][1]); if (e > far) { far = e; pick = k; } }
            o[i] = l.remove(pick);
        }
        return o;
    }

    private void begin(int length) {
        Random r = new Random(); parts.clear(); train.clear(); test.clear(); moving.clear(); part = 0; targetId = 0; shortRun = length == SHORT; screen = new Screen(this);
        if (shortRun) {
            parts.add(new Part(StageView.DOT, "Springender Punkt", "", CAL, false)); parts.add(new Part(StageView.DOT, "Test", "", TEST, true));
            runPart(); return;
        }
        double k = scale * (length == VERY_LONG ? 1.75 : 1); int jumps = (int) Math.round(68 * k), pics = (int) Math.round(48 * k), pose = Math.max(3, (int) Math.round(13 * k));
        String jt = "Der Punkt springt ruckartig von Stelle zu Stelle. Spring mit den Augen sofort hinterher.";
        parts.add(new Part(StageView.DOT, "Springender Punkt", jt, spread(jumps, r), false));
        parts.add(new Part(StageView.PICTURE, "Bilder", "Überall ploppen kleine Bilder auf. Schau jedem auf den weißen Punkt in der Mitte.", spread(pics, r), false));
        String[] sn = {"Im Weltraum", "Unter Wasser", "Über der Stadt", "Auf der Wiese"}, who = {"der Rakete", "dem Fisch", "dem Ufo", "dem Schmetterling"};
        int scenes = length == VERY_LONG ? 4 : 3, first = r.nextInt(4); long ms = (long) (30000 * scale * (length == VERY_LONG ? 1.3 : 1));
        for (int i = 0; i < 2; i++) scene((first + i) % 4, sn, who, ms, r);
        String[][] poses = {{"Kopf nach links", "Dreh den Kopf ein bisschen nach links und schau weiter aufs Handy."}, {"Kopf nach rechts", "Dreh den Kopf jetzt ein bisschen nach rechts."},
                {"Handy näher", "Halte das Handy ein Stück näher ans Gesicht, etwa 22 cm."}, {"Handy weiter weg", "Halte das Handy ein Stück weiter weg, etwa 40 cm."}, {"Handy tiefer", "Halte das Handy tiefer, so wie wenn du bequem auf dem Sofa sitzt."}};
        for (String[] p : poses) parts.add(new Part(StageView.DOT, p[0], p[1] + " Bleib so, bis der Teil vorbei ist.", spread(pose, r), false));
        for (int i = 2; i < scenes; i++) scene((first + i) % 4, sn, who, ms, r);
        parts.add(new Part(StageView.DOT, "Test", "Zum Schluss misst die App, wie genau sie dich jetzt kennt. Halte das Handy wieder ganz normal.", spread(12, r), true));
        nextCard(false);
    }
    private void scene(int id, String[] names, String[] who, long ms, Random r) {
        parts.add(new Part(id, names[id], "Ein kleiner Film. Folge " + who[id] + " mit den Augen, auch wenn es plötzlich schnell geht.", ms, r.nextLong()));
    }

    private void nextCard(boolean paused) {
        Part p = parts.get(part);
        cardStep.setText(String.format(Locale.GERMANY, "Teil %d von %d", part + 1, parts.size()));
        cardTitle.setText(paused ? "Pause" : p.title); cardText.setText(paused ? "Deine bisherigen Daten bleiben erhalten. Danach geht es weiter mit: " + p.title + ". " + p.text : p.text);
        cardGo.setText(part == 0 && !paused ? "Los geht’s" : "Weiter");
        cardEnd.setVisibility(train.size() >= 500 ? View.VISIBLE : View.GONE);
        show(CARD);
    }

    private void runPart() { lastGood = lastFrame = SystemClock.uptimeMillis(); show(RUN); Part p = parts.get(part); if (p.kind == StageView.SCENE) { stage.scene(p.scene); stepScene(p); } else next(); }
    private void pause() { if (shortRun) { show(INTRO); return; } nextCard(true); }

    private void show(int p) {
        phase = p; GazeHub.wantPreview = p == INTRO;
        introScroll.setVisibility(p == INTRO ? View.VISIBLE : View.GONE); card.setVisibility(p == CARD ? View.VISIBLE : View.GONE);
        result.setVisibility(p == RESULT ? View.VISIBLE : View.GONE); stage.setVisibility(p == RUN || p == RECENTER ? View.VISIBLE : View.GONE);
        live.setVisibility(p == RESULT ? View.VISIBLE : View.GONE); hint.setVisibility(p == WORKING ? View.VISIBLE : View.GONE);
        if (p == WORKING) { hint.setTextColor(Ui.INK); hint.setText("Die App lernt jetzt deine Augen.\nDas dauert ein paar Sekunden."); }
        if (p == RESULT) live.clear();
    }

    /** Naechstes festes Ziel im aktuellen Teil. */
    private void next() {
        Part p = parts.get(part); double[] a = p.at[p.done]; targetId++; got = 0; shownAt = SystemClock.uptimeMillis();
        if (p.kind == StageView.PICTURE) stage.picture(StageView.PICTURES[p.done % StageView.PICTURES.length], a[0], a[1]); else stage.dot(a[0], a[1]);
    }

    private double[] rect() {
        int[] l = new int[2]; stage.getLocationOnScreen(l);
        return new double[]{l[0] / screen.pxPerCmX, l[1] / screen.pxPerCmY, stage.getWidth() / screen.pxPerCmX, stage.getHeight() / screen.pxPerCmY};
    }
    /** Ziel in Bildschirm-cm, auch fuer den automatischen Test. */
    double[] targetCm() {
        if (phase != RUN && phase != RECENTER) return null;
        Part p = parts.get(part); double[] r = rect(), a = p.kind == StageView.SCENE ? p.path.at(p.clock) : p.at[Math.min(p.done, p.at.length - 1)];
        return new double[]{r[0] + a[0] * r[2], r[1] + a[1] * r[3]};
    }
    int phase() { return phase; }

    @Override public void onFrame(GazeHub.Frame f) {
        if (phase == INTRO) { intro(f); return; }
        if (phase == RESULT) { live.onFrame(f); return; }
        if (phase != RUN && phase != RECENTER) return;
        long now = SystemClock.uptimeMillis(), dt = Math.min(120, now - lastFrame); lastFrame = now;
        if (stage.getWidth() == 0) { shownAt = now; return; }
        boolean good = f.features != null && !f.blink; Part p = parts.get(part);
        if (good) { lastGood = now; hint.setVisibility(View.GONE); }
        else if (now - lastGood > 1500) {
            hint.setTextColor(Ui.WARN); hint.setVisibility(View.VISIBLE);
            hint.setText(GazeHub.cameraError != null ? GazeHub.cameraError : "Ich sehe deine Augen nicht. Geh ein Stück ins Licht und schau gerade aufs Handy.");
        }
        if (p.kind == StageView.SCENE) {
            if (now - lastGood > 700) return; // Film haelt an, bis die Augen wieder da sind
            p.clock += dt;
            if (good && p.path.settled(p.clock)) {
                double[] r = rect(); int id = 100000 + part * 1000 + (int) (p.clock / 900);
                moving.add(new LongTrainer.Moving(f.features, p.path, p.clock, r[0], r[1], r[2], r[3], id));
            }
            stepScene(p); if (p.finished()) partDone(); return;
        }
        // Auge braucht gut 200 ms fuer den Sprung, die Kamera noch mal rund 100
        long age = now - shownAt; int need = shortRun || phase == RECENTER ? 24 : p.test ? 18 : 14; long max = shortRun || phase == RECENTER ? 2300 : 1300;
        if (good && age > 420) { double[] c = targetCm(); (p.test ? test : train).add(new GazeModel.Sample(f.features, c[0], c[1], targetId)); got++; }
        stage.progress(got / (float) need);
        if (got >= need || (got >= 8 && age > max)) {
            p.done++;
            if (phase == RECENTER) recenter(); else if (p.finished()) partDone(); else next();
        }
    }
    private void stepScene(Part p) { double[] a = p.path.at(p.clock); stage.sceneAt(p.clock, a[0], a[1]); }

    private void partDone() {
        part++;
        if (part >= parts.size()) compute(); else if (shortRun) runPart(); else nextCard(false);
    }

    private void intro(GazeHub.Frame f) {
        preview.set(f);
        boolean ok = false; String s; double cm = f.features == null ? 0 : f.features.distanceCm;
        if (GazeHub.cameraError != null) s = GazeHub.cameraError;
        else if (f.features == null) s = "Suche dein Gesicht …";
        else if (cm < 17) s = String.format(Locale.GERMANY, "Etwas weiter weg (%.0f cm)", cm);
        else if (cm > 55) s = String.format(Locale.GERMANY, "Etwas näher ran (%.0f cm)", cm);
        else { ok = true; s = String.format(Locale.GERMANY, "Augen erkannt, Abstand etwa %.0f cm", cm); }
        state.setText(s); state.setTextColor(ok ? Ui.GOOD : Ui.WARN);
        for (View b : starts) { b.setEnabled(ok); b.setAlpha(ok ? 1 : .4f); }
    }

    private void compute() {
        show(WORKING);
        List<GazeModel.Sample> a = new ArrayList<>(train), t = new ArrayList<>(test); List<LongTrainer.Moving> mv = new ArrayList<>(moving); int rot = screen.rotation;
        new Thread(() -> {
            GazeModel m = null; double err = 0;
            try {
                long t0 = SystemClock.uptimeMillis(); LongTrainer lt = new LongTrainer(); List<GazeModel.Sample> all = lt.merge(a, mv, MAX_SAMPLES);
                m = GazeModel.train(all);
                err = t.isEmpty() ? m.errorCm : m.testError(t); // gemessen an Punkten, die das Modell nie gesehen hat
                all = new ArrayList<>(all); all.addAll(t); m = m.refit(all); m.errorCm = err;
                Log.i("Blickpunkt", "Kalibriert: " + m.describe() + " Bilder " + a.size() + "+" + mv.size() + " Verzoegerung " + lt.lagMs + " Fehler " + err + " Rechenzeit " + (SystemClock.uptimeMillis() - t0) + " ms");
            } catch (RuntimeException e) { Log.e("Blickpunkt", "Kalibrierung", e); m = null; }
            GazeModel done = m; double e = err;
            runOnUiThread(() -> { if (!isFinishing()) finished(done, e, rot); });
        }).start();
    }

    private void finished(GazeModel m, double err, int rot) {
        if (m == null || Double.isNaN(err)) { resultTitle.setText("Das hat nicht geklappt"); resultText.setText("Bitte kalibriere noch mal."); show(RESULT); return; }
        new Prefs(this).model(rot, m);
        if (GazeHub.service != null) GazeHub.service.reloadModel();
        resultTitle.setText(String.format(Locale.GERMANY, "Genau auf etwa %.2f cm", err));
        resultText.setText((err < 1.3 ? "Das ist für eine Handykamera sehr gut." : err < 2.3 ? "Das ist für eine Handykamera normal."
                : "Das ist eher ungenau. Mehr Licht von vorn, Brille ab und eine ruhige Hand helfen meistens.")
                + " Der Punkt zeigt jetzt schon live, wo du hinschaust. Probier es aus.");
        show(RESULT);
    }

    /** Ein Punkt in der Mitte: verschiebt die vorhandene Kalibrierung. */
    private void recenter() {
        Prefs p = new Prefs(this); GazeModel m = p.model(screen.rotation);
        if (m != null) {
            double dx = 0, dy = 0; int n = train.size();
            for (GazeModel.Sample s : train) { double[] q = m.predict(s.f); dx += (s.x - q[0]) / n; dy += (s.y - q[1]) / n; }
            m.offX += dx; m.offY += dy; p.model(screen.rotation, m);
            if (GazeHub.service != null) GazeHub.service.reloadModel();
        }
        finish();
    }

    @Override public void onBackPressed() { if (phase == RUN) pause(); else if (phase != WORKING) finish(); }
}
