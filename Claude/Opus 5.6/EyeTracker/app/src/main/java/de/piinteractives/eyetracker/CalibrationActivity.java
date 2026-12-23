package de.piinteractives.eyetracker;

import android.app.Activity;
import android.content.pm.ActivityInfo;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import de.piinteractives.eyetracker.core.GazeModel;

/** Einleitung mit Kamerabild, 13 Kalibrierpunkte, 4 Testpunkte, Ergebnis mit gemessener Genauigkeit. */
public final class CalibrationActivity extends Activity implements GazeHub.Listener {
    static final double[][] CAL = {{.5, .5}, {.1, .07}, {.9, .07}, {.9, .5}, {.1, .5}, {.1, .93}, {.9, .93}, {.5, .93}, {.5, .07},
            {.3, .28}, {.7, .28}, {.7, .72}, {.3, .72}};
    static final double[][] TEST = {{.5, .2}, {.25, .6}, {.75, .6}, {.5, .8}};
    private static final int INTRO = 0, POINTS = 1, WORKING = 2, RESULT = 3, QUICK = 4;

    private FrameLayout root; private LinearLayout intro, result; private TextView hint, state, resultTitle, resultText;
    private View startButton; private PreviewView preview; private DotView dots; private GazeView live;
    private int phase; private boolean ownsEngine;
    private Screen screen;
    private final List<GazeModel.Sample> train = new ArrayList<>(), test = new ArrayList<>();
    // aktueller Punkt
    private int index; private long shownAt; private int got; private long lastGood;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_LOCKED);
        root = new FrameLayout(this); root.setBackgroundColor(getColor(R.color.bg));
        live = new GazeView(this); live.setVisibility(View.GONE); dots = new DotView(this); dots.setVisibility(View.GONE);
        root.addView(dots); root.addView(live);
        intro = Ui.column(this); preview = new PreviewView(this);
        LinearLayout.LayoutParams pp = new LinearLayout.LayoutParams(Ui.dp(this, 210), Ui.dp(this, 280)); pp.gravity = Gravity.CENTER; pp.bottomMargin = Ui.dp(this, 20);
        intro.addView(preview, pp);
        intro.addView(Ui.text(this, "Kalibrieren", 26, true, Ui.INK));
        intro.addView(Ui.text(this, "Halte das Handy so wie immer, ungefähr 30 cm vor dem Gesicht. Gleich wandern 17 Punkte über den Bildschirm. "
                + "Schau jedem genau in die Mitte, bis er verschwindet, und halte den Kopf dabei ruhig. Das dauert rund 40 Sekunden.", 16, false, Ui.MUTED));
        state = Ui.text(this, "Suche dein Gesicht …", 16, true, Ui.WARN); intro.addView(state);
        startButton = Ui.button(this, "Los geht’s", true, this::beginPoints); startButton.setEnabled(false); startButton.setAlpha(.4f);
        intro.addView(startButton); intro.addView(Ui.button(this, "Abbrechen", false, this::finish));
        root.addView(intro, center());
        result = Ui.column(this); result.setVisibility(View.GONE);
        resultTitle = Ui.text(this, "", 28, true, Ui.INK); resultText = Ui.text(this, "", 16, false, Ui.MUTED);
        result.addView(resultTitle); result.addView(resultText);
        result.addView(Ui.button(this, "Fertig", true, () -> { setResult(RESULT_OK); finish(); }));
        result.addView(Ui.button(this, "Noch mal kalibrieren", false, () -> show(INTRO)));
        root.addView(result, center());
        hint = Ui.text(this, "", 16, true, Ui.WARN); hint.setGravity(Gravity.CENTER); hint.setVisibility(View.GONE);
        FrameLayout.LayoutParams hp = new FrameLayout.LayoutParams(-1, -2, Gravity.CENTER); hp.topMargin = Ui.dp(this, 150);
        root.addView(hint, hp);
        setContentView(root);
        WindowInsetsController ic = android.os.Build.VERSION.SDK_INT >= 30 ? root.getWindowInsetsController() : null;
        if (ic != null) { ic.hide(WindowInsets.Type.systemBars()); ic.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE); }
        else root.setSystemUiVisibility(View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
        ownsEngine = GazeHub.service == null;
        show(getIntent().getBooleanExtra("quick", false) ? QUICK : INTRO);
    }

    private FrameLayout.LayoutParams center() { return new FrameLayout.LayoutParams(-1, -2, Gravity.CENTER); }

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
        if (!isFinishing()) finish(); // halbe Kalibrierungen sind wertlos
    }

    private void show(int p) {
        phase = p; GazeHub.wantPreview = p == INTRO;
        intro.setVisibility(p == INTRO ? View.VISIBLE : View.GONE);
        result.setVisibility(p == RESULT ? View.VISIBLE : View.GONE);
        dots.setVisibility(p == POINTS || p == QUICK ? View.VISIBLE : View.GONE);
        live.setVisibility(p == RESULT ? View.VISIBLE : View.GONE);
        hint.setVisibility(p == WORKING ? View.VISIBLE : View.GONE);
        if (p == WORKING) { hint.setTextColor(Ui.INK); hint.setText("Rechne …"); }
        if (p == RESULT) live.clear();
        if (p == QUICK) { train.clear(); index = 0; target(); }
    }

    private void beginPoints() { train.clear(); test.clear(); index = 0; screen = new Screen(this); show(POINTS); target(); }

    private double[] pos() { return phase == QUICK ? CAL[0] : index < CAL.length ? CAL[index] : TEST[index - CAL.length]; }

    private void target() {
        if (screen == null) screen = new Screen(this);
        shownAt = lastGood = android.os.SystemClock.uptimeMillis(); got = 0;
        dots.target(pos()[0], pos()[1]); hint.setVisibility(View.GONE);
    }

    /** Ziel in Bildschirm-cm, auch fuer den automatischen Test. */
    double[] targetCm() {
        if (phase != POINTS && phase != QUICK) return null;
        int[] l = new int[2]; dots.getLocationOnScreen(l);
        return new double[]{(l[0] + pos()[0] * dots.getWidth()) / screen.pxPerCmX, (l[1] + pos()[1] * dots.getHeight()) / screen.pxPerCmY};
    }
    int phase() { return phase; }

    @Override public void onFrame(GazeHub.Frame f) {
        if (phase == INTRO) { intro(f); return; }
        if (phase == RESULT) { live.onFrame(f); return; }
        if (phase != POINTS && phase != QUICK) return;
        long now = android.os.SystemClock.uptimeMillis(), age = now - shownAt;
        if (dots.getWidth() == 0) { shownAt = now; return; }
        if (f.features != null && !f.blink) {
            lastGood = now; hint.setVisibility(View.GONE);
            if (age > DotView.TRAVEL + 350) {
                double[] c = targetCm();
                (phase == POINTS && index >= CAL.length ? test : train).add(new GazeModel.Sample(f.features, c[0], c[1], index));
                got++;
            }
        } else if (now - lastGood > 1500) {
            hint.setTextColor(Ui.WARN); hint.setVisibility(View.VISIBLE);
            hint.setText(GazeHub.cameraError != null ? GazeHub.cameraError : "Ich sehe deine Augen nicht. Geh ein Stück ins Licht und schau gerade aufs Handy.");
        }
        int need = phase == QUICK ? 24 : 26;
        dots.progress(got / (float) need);
        if (got >= need || (got >= 12 && age > 2600)) {
            if (phase == QUICK) { finishQuick(); return; }
            index++;
            if (index < CAL.length + TEST.length) target(); else compute();
        }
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
        startButton.setEnabled(ok); startButton.setAlpha(ok ? 1 : .4f);
    }

    private void compute() {
        show(WORKING);
        List<GazeModel.Sample> a = new ArrayList<>(train), t = new ArrayList<>(test); int rot = screen.rotation;
        new Thread(() -> {
            GazeModel m = null; double err = 0;
            try {
                m = GazeModel.train(a); err = m.testError(t, -1);   // gemessen an Punkten, die das Modell nie gesehen hat
                List<GazeModel.Sample> all = new ArrayList<>(a); all.addAll(t);
                m = m.refit(all); m.errorCm = err;
                android.util.Log.i("Blickpunkt", "Kalibriert: " + m.describe() + " Fehler " + err);
            } catch (RuntimeException e) { android.util.Log.e("Blickpunkt", "Kalibrierung", e); m = null; }
            GazeModel done = m; double e = err;
            runOnUiThread(() -> { if (!isFinishing()) finished(done, e, rot); });
        }).start();
    }

    private void finished(GazeModel m, double err, int rot) {
        if (m == null || Double.isNaN(err)) { resultTitle.setText("Das hat nicht geklappt"); resultText.setText("Bitte kalibriere noch mal."); show(RESULT); return; }
        new Prefs(this).model(rot, m);
        if (GazeHub.service != null) GazeHub.service.reloadModel();
        resultTitle.setText(String.format(Locale.GERMANY, "Genau auf etwa %.1f cm", err));
        resultText.setText((err < 1.3 ? "Das ist für eine Handykamera sehr gut."
                : err < 2.3 ? "Das ist für eine Handykamera normal."
                : "Das ist eher ungenau. Mehr Licht von vorn, Brille ab und ein ruhiger Kopf helfen meistens.")
                + " Der Punkt zeigt jetzt schon live, wo du hinschaust. Probier es aus.");
        show(RESULT);
    }

    /** Ein Punkt in der Mitte: verschiebt die vorhandene Kalibrierung. */
    private void finishQuick() {
        Prefs p = new Prefs(this); GazeModel m = p.model(screen.rotation);
        if (m != null) {
            double dx = 0, dy = 0; int n = train.size();
            for (GazeModel.Sample s : train) { double[] q = m.predict(s.f); dx += (s.x - q[0]) / n; dy += (s.y - q[1]) / n; }
            m.offX += dx; m.offY += dy; p.model(screen.rotation, m);
            if (GazeHub.service != null) GazeHub.service.reloadModel();
        }
        finish();
    }

    @Override public void onBackPressed() { finish(); }
}
