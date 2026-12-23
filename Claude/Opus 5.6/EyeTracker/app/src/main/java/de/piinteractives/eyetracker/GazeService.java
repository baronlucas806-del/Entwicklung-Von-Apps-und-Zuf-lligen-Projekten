package de.piinteractives.eyetracker;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.hardware.camera2.CameraCharacteristics;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Log;
import android.util.Size;
import android.util.SizeF;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.OptIn;
import androidx.camera.camera2.interop.Camera2CameraInfo;
import androidx.camera.camera2.interop.ExperimentalCamera2Interop;
import androidx.camera.core.Camera;
import androidx.camera.core.CameraSelector;
import androidx.camera.core.ImageAnalysis;
import androidx.camera.core.ImageProxy;
import androidx.camera.core.resolutionselector.AspectRatioStrategy;
import androidx.camera.core.resolutionselector.ResolutionSelector;
import androidx.camera.core.resolutionselector.ResolutionStrategy;
import androidx.camera.lifecycle.ProcessCameraProvider;
import androidx.core.app.ServiceCompat;
import androidx.core.content.ContextCompat;
import androidx.lifecycle.LifecycleService;

import com.google.common.util.concurrent.ListenableFuture;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import de.piinteractives.eyetracker.core.EyeFeatures;
import de.piinteractives.eyetracker.core.FaceFrame;
import de.piinteractives.eyetracker.core.FeatureExtractor;
import de.piinteractives.eyetracker.core.GazeModel;
import de.piinteractives.eyetracker.core.GazeSmoother;

/** Laeuft weiter, waehrend andere Apps offen sind: Kamera -> Augen -> Blickpunkt -> Punkte auf dem Bildschirm. */
public final class GazeService extends LifecycleService {
    static final String SHOW = "show", ENGINE = "engine", RECORD = "record", STOP = "stop";
    private static final String TAG = "Blickpunkt", CHANNEL = "tracking";

    private final Handler main = new Handler(Looper.getMainLooper());
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private FaceTracker tracker;                 // nur im worker
    private ProcessCameraProvider provider; private ImageAnalysis analysis;
    private volatile double focalPerWidth;       // Brennweite / Sensorbreite (lange Seite)
    private volatile GazeModel model; private volatile Screen screen;
    private final GazeSmoother smoother = new GazeSmoother();
    private double openAvg; private boolean destroyed;
    private Overlay overlay; private ScreenRecorder recorder;
    private boolean overlayWanted;

    static void start(Context c, String action) {
        ContextCompat.startForegroundService(c, new Intent(c, GazeService.class).setAction(action));
    }

    @Override public void onCreate() {
        super.onCreate();
        GazeHub.service = this; GazeHub.cameraError = null;
        screen = new Screen(this); reloadModel();
        getSystemService(NotificationManager.class).createNotificationChannel(
                new NotificationChannel(CHANNEL, "Blick-Verfolgung", NotificationManager.IMPORTANCE_LOW));
    }

    @Override public int onStartCommand(Intent i, int flags, int id) {
        super.onStartCommand(i, flags, id);
        String a = i == null || i.getAction() == null ? ENGINE : i.getAction();
        if (a.equals(STOP)) { shutdown(); return START_NOT_STICKY; }
        int type = ServiceInfo.FOREGROUND_SERVICE_TYPE_CAMERA;
        if (a.equals(RECORD) || recorder != null) type |= ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION;
        try {
            ServiceCompat.startForeground(this, 1, notification(), type);
        } catch (RuntimeException e) {
            Log.e(TAG, "Vordergrunddienst", e); toast("Der Dienst durfte nicht starten. Bitte öffne die App und versuch es noch mal.");
            stopSelf(); return START_NOT_STICKY;
        }
        startCamera();
        if (a.equals(SHOW)) showOverlay(true);
        if (a.equals(RECORD)) {
            showOverlay(true);
            Intent data = i.getParcelableExtra("data");
            if (data != null) beginRecording(i.getIntExtra("code", Activity.RESULT_CANCELED), data);
        }
        return START_NOT_STICKY;
    }

    private Notification notification() {
        PendingIntent open = PendingIntent.getActivity(this, 0, new Intent(this, MainActivity.class), PendingIntent.FLAG_IMMUTABLE);
        PendingIntent stop = PendingIntent.getService(this, 1, new Intent(this, GazeService.class).setAction(STOP), PendingIntent.FLAG_IMMUTABLE);
        return new Notification.Builder(this, CHANNEL).setSmallIcon(R.drawable.ic_eye).setContentTitle("Blickpunkt läuft")
                .setContentText("Die Frontkamera verfolgt deinen Blick. Es wird nichts hochgeladen.")
                .setContentIntent(open).setOngoing(true)
                .addAction(new Notification.Action.Builder(null, "Beenden", stop).build()).build();
    }

    // ---- Kamera ----

    private void startCamera() {
        if (provider != null || analysis != null) return;
        analysis = new ImageAnalysis.Builder()
                .setResolutionSelector(new ResolutionSelector.Builder()
                        .setAspectRatioStrategy(AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY)
                        .setResolutionStrategy(new ResolutionStrategy(new Size(1920, 1440),
                                ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER)).build())
                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_RGBA_8888)
                .setOutputImageRotationEnabled(true).setTargetRotation(screen.rotation).build();
        analysis.setAnalyzer(worker, this::analyze);
        ListenableFuture<ProcessCameraProvider> f = ProcessCameraProvider.getInstance(this);
        f.addListener(() -> {
            if (destroyed) return;
            try {
                provider = f.get();
                Camera cam = provider.bindToLifecycle(this, CameraSelector.DEFAULT_FRONT_CAMERA, analysis);
                readFocal(cam);
            } catch (Exception e) {
                Log.e(TAG, "Kamera", e); GazeHub.cameraError = "Die Frontkamera ließ sich nicht öffnen.";
                GazeHub.publish(new GazeHub.Frame());
            }
        }, ContextCompat.getMainExecutor(this));
    }

    @OptIn(markerClass = ExperimentalCamera2Interop.class)
    private void readFocal(Camera cam) {
        try {
            Camera2CameraInfo info = Camera2CameraInfo.from(cam.getCameraInfo());
            float[] f = info.getCameraCharacteristic(CameraCharacteristics.LENS_INFO_AVAILABLE_FOCAL_LENGTHS);
            SizeF s = info.getCameraCharacteristic(CameraCharacteristics.SENSOR_INFO_PHYSICAL_SIZE);
            if (f != null && f.length > 0 && s != null && s.getWidth() > 0) {
                double v = f[0] / Math.max(s.getWidth(), s.getHeight());
                if (v > 0.35 && v < 1.6) focalPerWidth = v;
            }
        } catch (RuntimeException e) { Log.w(TAG, "Brennweite unbekannt", e); }
    }

    private void analyze(@NonNull ImageProxy img) {
        Bitmap bmp = null; long t = SystemClock.uptimeMillis();
        try {
            if (GazeHub.ignoreCamera || destroyed) return;
            bmp = img.toBitmap();
        } catch (RuntimeException e) { Log.e(TAG, "Bild", e); } finally { img.close(); }
        if (bmp == null) return;
        try {
            if (tracker == null) tracker = new FaceTracker(this);
            FaceFrame f = tracker.detect(bmp, t, focalPerWidth * Math.max(bmp.getWidth(), bmp.getHeight()));
            GazeHub.Frame out = process(f == null ? null : FeatureExtractor.extract(f), t);
            if (GazeHub.wantPreview) {
                float s = 420f / Math.max(bmp.getWidth(), bmp.getHeight());
                out.preview = preview(bmp, s); out.previewScale = s;
            }
            GazeHub.publish(out);
        } catch (Throwable e) {
            Log.e(TAG, "Auswertung", e); GazeHub.cameraError = "Die Augen-Erkennung ist abgestürzt: " + e.getMessage();
            GazeHub.publish(new GazeHub.Frame());
        } finally { bmp.recycle(); }
    }

    private static Bitmap preview(Bitmap b, float s) {
        Bitmap o = Bitmap.createBitmap(Math.round(b.getWidth() * s), Math.round(b.getHeight() * s), Bitmap.Config.ARGB_8888);
        Matrix m = new Matrix(); m.setScale(-s, s); m.postTranslate(o.getWidth(), 0);
        new Canvas(o).drawBitmap(b, m, new Paint(Paint.FILTER_BITMAP_FLAG));
        return o;
    }

    /** Merkmale -> geglaetteter Blickpunkt. */
    GazeHub.Frame process(EyeFeatures e, long t) {
        GazeHub.Frame out = new GazeHub.Frame(); out.t = t; out.features = e;
        if (e == null) return out;
        if (openAvg == 0) openAvg = e.open;
        out.blink = e.open < 0.55 * openAvg || e.open < 0.09;
        openAvg += (out.blink ? 0.004 : 0.03) * (e.open - openAvg);
        GazeModel m = model; Screen s = screen;
        if (m != null && !out.blink) {
            double[] cm = m.predict(e);
            double w = s.w / s.pxPerCmX, h = s.h / s.pxPerCmY;
            double[] q = smoother.add(Math.max(-1, Math.min(w + 1, cm[0])), Math.max(-1, Math.min(h + 1, cm[1])), t);
            out.x = Math.max(0, Math.min(s.w, q[0] * s.pxPerCmX));
            out.y = Math.max(0, Math.min(s.h, q[1] * s.pxPerCmY));
        }
        return out;
    }

    void reloadModel() { model = new Prefs(this).model(screen.rotation); }
    boolean calibrated() { return model != null; }

    @Override public void onConfigurationChanged(@NonNull Configuration c) {
        super.onConfigurationChanged(c);
        Screen n = new Screen(this);
        if (n.rotation == screen.rotation && n.w == screen.w && n.h == screen.h) return;
        screen = n; reloadModel(); worker.execute(smoother::reset);
        if (analysis != null) analysis.setTargetRotation(n.rotation);
        if (overlay != null) overlay.resize();
    }

    // ---- Anzeige ----

    void showOverlay(boolean on) {
        overlayWanted = on || overlayWanted;
        if (!on) overlayWanted = false;
        if (on && overlay == null) overlay = new Overlay(this);
        if (!on && overlay != null) { overlay.remove(); overlay = null; }
    }
    /** Waehrend der Kalibrierung stoeren die Punkte. */
    void pauseOverlay(boolean pause) {
        if (pause && overlay != null) { overlay.remove(); overlay = null; }
        if (!pause && overlayWanted && overlay == null) overlay = new Overlay(this);
    }
    boolean overlayRunning() { return overlayWanted; }
    void settingsChanged() { if (overlay != null) overlay.settingsChanged(); }

    // ---- Aufnahme ----

    boolean recording() { return recorder != null; }
    long recordingSince() { return recorder == null ? 0 : recorder.startedAt; }

    private void beginRecording(int code, Intent data) {
        if (recorder != null) return;
        try {
            recorder = new ScreenRecorder(this, code, data, () -> main.post(this::stopRecording));
            toast("Aufnahme läuft");
        } catch (Exception e) {
            Log.e(TAG, "Aufnahme", e); recorder = null; toast("Die Aufnahme konnte nicht starten.");
        }
        if (overlay != null) overlay.recordingChanged();
    }

    void stopRecording() {
        if (recorder == null) return;
        ScreenRecorder r = recorder; recorder = null;
        boolean ok = r.stop();
        toast(ok ? "Gespeichert in der Galerie: Movies/Blickpunkt" : "Die Aufnahme war zu kurz und wurde verworfen.");
        if (overlay != null) overlay.recordingChanged();
    }

    private void toast(String s) { Toast.makeText(this, s, Toast.LENGTH_LONG).show(); }

    @SuppressLint("MissingSuperCall") void shutdown() {
        stopRecording(); showOverlay(false);
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE); stopSelf();
    }

    @Override public void onDestroy() {
        destroyed = true; stopRecording(); showOverlay(false);
        if (provider != null) provider.unbindAll();
        if (analysis != null) analysis.clearAnalyzer();
        worker.execute(() -> { if (tracker != null) tracker.close(); tracker = null; });
        worker.shutdown();
        if (GazeHub.service == this) GazeHub.service = null;
        super.onDestroy();
    }
}
