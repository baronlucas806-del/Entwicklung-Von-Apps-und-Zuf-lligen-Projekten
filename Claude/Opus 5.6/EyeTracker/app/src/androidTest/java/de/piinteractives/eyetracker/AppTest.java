package de.piinteractives.eyetracker;

import static org.junit.Assert.*;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.os.SystemClock;
import android.util.Log;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import androidx.test.uiautomator.By;
import androidx.test.uiautomator.UiDevice;
import androidx.test.uiautomator.UiObject2;
import androidx.test.uiautomator.Until;

import org.junit.Test;
import org.junit.runner.RunWith;

import java.io.File;
import java.io.InputStream;

import de.piinteractives.eyetracker.core.EyeFeatures;
import de.piinteractives.eyetracker.core.FaceFrame;
import de.piinteractives.eyetracker.core.FeatureExtractor;
import de.piinteractives.eyetracker.core.Sim;

@RunWith(AndroidJUnit4.class)
public class AppTest {
    private final Instrumentation in = InstrumentationRegistry.getInstrumentation();
    private final Context app = in.getTargetContext();
    private final UiDevice dev = UiDevice.getInstance(in);
    private static final String TAG = "BPTEST";

    private void shot(String n) { dev.takeScreenshot(new File(app.getExternalFilesDir(null), n + ".png")); }

    /** Echtes Netz auf echtem Foto (Eileen Collins, NASA, gemeinfrei). */
    @Test public void a_realFace() throws Exception {
        Bitmap src; try (InputStream i = in.getContext().getAssets().open("face.png")) { src = BitmapFactory.decodeStream(i); }
        try (FaceTracker t = new FaceTracker(app)) {
            double lastX = 0;
            for (float s : new float[]{3f, 5f}) {
                Bitmap b = Bitmap.createBitmap(1080, 1440, Bitmap.Config.ARGB_8888); Matrix m = new Matrix();
                m.setScale(s, s); m.postTranslate(540 - 225 * s, 600 - 110 * s);
                new Canvas(b).drawBitmap(src, m, new Paint(Paint.FILTER_BITMAP_FLAG));
                FaceFrame f = null; long t0 = 0;
                for (int k = 0; k < 8; k++) { t0 = SystemClock.uptimeMillis(); f = t.detect(b, 1000 + t0, 0); }
                assertNotNull("Gesicht nicht gefunden", f);
                long ms = SystemClock.uptimeMillis() - t0; EyeFeatures e = FeatureExtractor.extract(f);
                double[] nr = FeatureExtractor.netIris(f, true), nl = FeatureExtractor.netIris(f, false);
                Log.i(TAG, String.format("scale %.1f: %d ms, Abstand %.1f, offen %.2f, phys %.1f/%.1f, netz R %.1f,%.1f r%.1f -> %.1f,%.1f r%.1f | L %.1f,%.1f r%.1f -> %.1f,%.1f r%.1f rot %.2f %.2f %.2f / %.2f",
                        s, ms, e.distanceCm, e.open, e.physX, e.physY, nr[0], nr[1], nr[2], e.irisR[0], e.irisR[1], e.irisR[2], nl[0], nl[1], nl[2], e.irisL[0], e.irisL[1], e.irisL[2],
                        f.rot[0][2], f.rot[1][2], f.rot[2][2], f.rot[0][0]));
                assertTrue("Kopfachse zeigt nicht zur Kamera", f.rot[2][2] > 0.6 && f.rot[0][0] > 0.6);
                assertTrue(Math.hypot(nr[0] - e.irisR[0], nr[1] - e.irisR[1]) < nr[2] * 0.5);
                assertTrue(e.open > 0.1 && e.distanceCm > 5 && e.distanceCm < 200);
                Canvas c = new Canvas(b); Paint p = new Paint(Paint.ANTI_ALIAS_FLAG); p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(1.5f);
                p.setColor(0xFF00FF66); for (double[] q : new double[][]{e.irisR, e.irisL}) c.drawCircle((float) q[0], (float) q[1], (float) q[2], p);
                try (java.io.OutputStream o = new java.io.FileOutputStream(new File(app.getExternalFilesDir(null), "iris_" + s + ".png"))) {
                    Bitmap.createBitmap(b, 240, 400, 600, 400).compress(Bitmap.CompressFormat.PNG, 100, o); }
            }
        }
    }

    private <T extends Activity> T launch(Class<T> c) {
        return c.cast(in.startActivitySync(new Intent(app, c).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)));
    }

    /** Ganze Kette: Startseite, Kalibrierung mit simulierten Augen, Punkte, Fixationen, Waermekarte, Aufnahme. */
    @Test public void b_flow() throws Exception {
        MainActivity main = launch(MainActivity.class); SystemClock.sleep(1500); shot("1_start");
        CalibrationActivity cal = (CalibrationActivity) in.startActivitySync(new Intent(app, CalibrationActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK).putExtra("scale", 0.3));
        for (int i = 0; i < 100 && GazeHub.service == null; i++) SystemClock.sleep(100);
        assertNotNull(GazeHub.service); SystemClock.sleep(5000); shot("2_kalibrieren_kamera");
        Log.i(TAG, "Kamerafehler: " + GazeHub.cameraError);
        GazeHub.ignoreCamera = true; GazeHub.cameraError = null; SystemClock.sleep(500);
        Sim sim = new Sim(); double[] look = {3, 6};
        for (int i = 0; i < 20; i++) { feed(sim, look); SystemClock.sleep(30); }
        shot("3_kalibrieren_bereit");
        dev.wait(Until.findObject(By.textContains("Gründlich, etwa")), 5000).click();
        long end = SystemClock.uptimeMillis() + 280000; int cards = 0; long shotAt = 0;
        while (cal.phase() != CalibrationActivity.RESULT && SystemClock.uptimeMillis() < end) {
            if (cal.phase() == CalibrationActivity.CARD) {
                if (cards == 0 || cards == 4) shot("4_karte" + cards);
                UiObject2 go = dev.wait(Until.findObject(By.text(cards == 0 ? "Los geht’s" : "Weiter")), 5000); assertNotNull(go);
                go.click(); cards++; SystemClock.sleep(400); shotAt = SystemClock.uptimeMillis() + 2500;
                if (cards == 2) { // unterbrechen und weitermachen
                    in.runOnMainSync(cal::onBackPressed); assertEquals(CalibrationActivity.CARD, cal.phase()); shot("4_pause");
                    dev.wait(Until.findObject(By.text("Weiter")), 5000).click(); SystemClock.sleep(400);
                }
            }
            double[][] c = new double[1][]; in.runOnMainSync(() -> c[0] = cal.targetCm());
            if (c[0] != null) look = c[0];
            feed(sim, look); SystemClock.sleep(20);
            if (shotAt > 0 && SystemClock.uptimeMillis() > shotAt && cards <= 4 && cal.phase() == CalibrationActivity.RUN) { shot("4_teil" + cards); shotAt = 0; }
        }
        assertTrue("zu wenige Teile: " + cards, cards >= 10);
        assertEquals("Kalibrierung nicht fertig", CalibrationActivity.RESULT, cal.phase());
        for (int i = 0; i < 30; i++) { feed(sim, new double[]{4, 9}); SystemClock.sleep(25); }
        shot("5_ergebnis");
        assertTrue(GazeHub.service.calibrated()); assertTrue(new Prefs(app).model(0).errorCm < 1.5);
        dev.findObject(By.text("Fertig")).click(); SystemClock.sleep(1500);

        new Prefs(app).learnEvery(0);
        for (int mode = 0; mode < 3; mode++) {
            new Prefs(app).mode(mode); int md = mode;
            if (GazeHub.service == null || !GazeHub.service.overlayRunning()) {
                in.runOnMainSync(() -> GazeService.start(app, GazeService.SHOW));
                for (int i = 0; i < 100 && (GazeHub.service == null || !GazeHub.service.overlayRunning()); i++) SystemClock.sleep(100);
            }
            in.runOnMainSync(() -> GazeHub.service.settingsChanged());
            if (mode == 1) dev.pressHome();
            wander(sim, 200, mode == 0); shot("6_modus" + mode);
        }
        // Lernpunkte: die Simulation schaut hin, ausser bei jedem vierten; danach geht das Licht aus
        new Prefs(app).learnEvery(1); new Prefs(app).mode(0); in.runOnMainSync(() -> GazeHub.service.settingsChanged());
        double[] eye = {3, 6}; int dots = 0; boolean was = false, pictured = false; long until = SystemClock.uptimeMillis() + 75000;
        while (SystemClock.uptimeMillis() < until && dots < 14) {
            double[] c = GazeView.learnTargetPx; if (c != null && !was) dots++; was = c != null;
            if (c != null && dots % 4 != 0) { Screen s = new Screen(app); eye = new double[]{c[0] / s.pxPerCmX, c[1] / s.pxPerCmY}; }
            if (dots == 8) sim.light(.35);
            feed(sim, eye); SystemClock.sleep(25);
            if (!pictured && dots == 3 && c != null) { shot("8_lernpunkt"); pictured = true; }
        }
        int[] got = new int[1]; for (int i = 0; i < 50; i++) feed(sim, eye); shot("8_neue_umgebung");
        java.util.concurrent.CountDownLatch l = new java.util.concurrent.CountDownLatch(1);
        new Prefs(app).learnEvery(0); in.runOnMainSync(() -> GazeHub.service.settingsChanged()); in.runOnMainSync(() -> GazeHub.service.pauseOverlay(true)); in.runOnMainSync(() -> GazeHub.service.pauseOverlay(false));
        Brain.get(app).info(0, i -> { for (de.piinteractives.eyetracker.core.SampleStore.Session s : i.sessions) if (s.kind == 1) got[0] += s.targets(); Log.i(TAG, "Runden: " + i.full + " + " + i.places); l.countDown(); });
        assertTrue(l.await(60, java.util.concurrent.TimeUnit.SECONDS)); Log.i(TAG, "Lernpunkte gezeigt " + dots + ", gewertet " + got[0]);
        assertTrue("Lernpunkte werden nicht gewertet: " + got[0] + " von " + dots, got[0] >= 5 && got[0] < dots);
        sim.light(1);
        // Sichern und Laden, danach aus allem neu lernen
        File bak = new File(app.getCacheDir(), "bak.bin"); Object[] r = new Object[2]; java.util.concurrent.CountDownLatch l2 = new java.util.concurrent.CountDownLatch(2);
        Brain.get(app).backup(new java.io.FileOutputStream(bak), ok -> { r[0] = ok; l2.countDown(); });
        Brain.get(app).forget(0, null, () -> { });
        while (new Prefs(app).model(0) != null) SystemClock.sleep(200);
        Brain.get(app).restore(new java.io.FileInputStream(bak), n -> { r[1] = n; l2.countDown(); });
        assertTrue(l2.await(150, java.util.concurrent.TimeUnit.SECONDS)); assertEquals(true, r[0]); assertTrue((int) r[1] >= 2);
        assertNotNull(new Prefs(app).model(0)); SystemClock.sleep(500); wander(sim, 200, true);

        // Aufnahme (die Erlaubnis kommt im Test per appops)
        new Prefs(app).mode(0); in.runOnMainSync(() -> GazeHub.service.settingsChanged());
        UiObject2 rec = dev.wait(Until.findObject(By.desc("Aufnahme starten oder stoppen")), 5000); assertNotNull(rec); rec.click();
        for (int i = 0; i < 100 && !GazeHub.service.recording(); i++) {
            UiObject2 ok = dev.findObject(By.res("android:id/button1")); if (ok != null) ok.click(); SystemClock.sleep(100); }
        assertTrue("Aufnahme lief nicht an", GazeHub.service.recording());
        wander(sim, 160, false); shot("7_aufnahme");
        in.runOnMainSync(() -> GazeHub.service.stopRecording()); SystemClock.sleep(1500);
        assertFalse(GazeHub.service.recording());
        in.runOnMainSync(() -> GazeHub.service.shutdown()); SystemClock.sleep(1500);
        assertNull(GazeHub.service);
    }

    /** Punkt muss dort landen, wo die Simulation hinschaut. */
    private void wander(Sim sim, int n, boolean check) {
        double[][] pts = {{1.2, 2.5}, {5, 3}, {3, 6}, {1.5, 8.5}, {5, 10}}; double err = 0; int c = 0;
        for (int i = 0; i < n; i++) {
            double[] g = pts[Math.min(4, i * 5 / n)]; GazeHub.Frame f = feed(sim, g);
            if (i % (n / 5) > n / 10 && f.hasGaze()) { Screen s = new Screen(app); err += Math.hypot(f.x / s.pxPerCmX - g[0], f.y / s.pxPerCmY - g[1]); c++; }
            SystemClock.sleep(25);
        }
        Log.i(TAG, "Abweichung in der Simulation: " + err / c + " cm");
        if (check) assertTrue("Punkt liegt daneben: " + err / c, err / c < 1.5);
    }
    private GazeHub.Frame feed(Sim sim, double[] g) {
        long t = SystemClock.uptimeMillis(); GazeHub.Frame f = GazeHub.service.process(sim.look(g[0], g[1], t), t); GazeHub.publish(f); return f;
    }
}
