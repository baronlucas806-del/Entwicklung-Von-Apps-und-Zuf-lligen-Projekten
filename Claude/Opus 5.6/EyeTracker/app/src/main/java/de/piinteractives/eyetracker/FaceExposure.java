package de.piinteractives.eyetracker;

import android.util.Log;
import android.util.Range;

import androidx.camera.core.Camera;
import androidx.camera.core.ExposureState;
import androidx.camera.core.FocusMeteringAction;
import androidx.camera.core.ImageAnalysis;
import androidx.camera.core.MeteringPoint;
import androidx.camera.core.SurfaceOrientedMeteringPointFactory;

import java.util.concurrent.TimeUnit;

/** Belichtet auf die Augen statt auf den Hintergrund, z. B. mit einem Fenster hinter dem Kopf. Laeuft im Hauptthread. */
final class FaceExposure {
    private final Camera cam; private final ImageAnalysis use; private double lastU = -9, lastV; private long lastPoint, lastStep; private int rotation = -1;
    FaceExposure(Camera c, ImageAnalysis a) { cam = c; use = a; }

    /** u,v: Gesichtsmitte im aufrechten Bild (0..1). light: Helligkeit am Auge (0..255). */
    void update(double u, double v, double light, int displayRotation, long now) {
        try {
            if (now - lastPoint > 1500 && (Math.hypot(u - lastU, v - lastV) > 0.08 || rotation != displayRotation)) {
                lastPoint = now; lastU = u; lastV = v; rotation = displayRotation;
                double x, y; // zurueck in die Lage des Sensors
                switch (cam.getCameraInfo().getSensorRotationDegrees(displayRotation)) {
                    case 90: x = v; y = 1 - u; break;
                    case 180: x = 1 - u; y = 1 - v; break;
                    case 270: x = 1 - v; y = u; break;
                    default: x = u; y = v;
                }
                MeteringPoint p = new SurfaceOrientedMeteringPointFactory(1f, 1f, use).createPoint((float) clamp(x), (float) clamp(y), 0.25f);
                FocusMeteringAction a = new FocusMeteringAction.Builder(p, FocusMeteringAction.FLAG_AE).disableAutoCancel().build();
                if (cam.getCameraInfo().isFocusMeteringSupported(a)) cam.getCameraControl().startFocusAndMetering(a);
            }
            ExposureState st = cam.getCameraInfo().getExposureState();
            if (!st.isExposureCompensationSupported() || now - lastStep < 2500) return;
            double ev = st.getExposureCompensationStep().doubleValue(); if (ev <= 0) return;
            Range<Integer> r = st.getExposureCompensationRange(); int cur = st.getExposureCompensationIndex(), third = Math.max(1, (int) Math.round(0.34 / ev)), next = cur;
            if (light < 62) next = cur + third; else if (light > 178) next = cur - third;
            next = Math.max(Math.max(r.getLower(), (int) Math.ceil(-1 / ev)), Math.min(Math.min(r.getUpper(), (int) Math.floor(2 / ev)), next));
            if (next != cur) { lastStep = now; cam.getCameraControl().setExposureCompensationIndex(next); }
        } catch (RuntimeException e) { Log.w("Blickpunkt", "Belichtung", e); lastStep = lastPoint = now + TimeUnit.MINUTES.toMillis(5); }
    }
    private static double clamp(double v) { return Math.max(0.02, Math.min(0.98, v)); }
}
