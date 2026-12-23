package de.piinteractives.eyetracker;

import android.graphics.Bitmap;
import android.os.Handler;
import android.os.Looper;

import java.util.concurrent.CopyOnWriteArrayList;

import de.piinteractives.eyetracker.core.EyeFeatures;

/** Verteiler zwischen Kamera-Dienst und Oberflaeche (alles im selben Prozess). */
public final class GazeHub {
    public static final class Frame {
        public long t;
        public boolean blink;
        /** Bild verwackelt oder widerspruechlich. */
        public boolean poor;
        /** Umgebung hat sich gerade geaendert. */
        public boolean newPlace;
        /** Vorhersage in cm: ungeglaettet ohne und mit Anpassung an den Ort. */
        public double rawX = Double.NaN, rawY = Double.NaN, cmX = Double.NaN, cmY = Double.NaN;
        /** Helligkeit des ganzen Bilds (0..255), -1 unbekannt. */
        public double sceneLight = -1;
        /** null = kein Gesicht im Bild. */
        public EyeFeatures features;
        /** Blickpunkt in Bildschirmpixeln, NaN ohne Kalibrierung, Gesicht oder beim Blinzeln. */
        public double x = Double.NaN, y = Double.NaN;
        /** Verkleinertes, gespiegeltes Kamerabild, nur wenn angefordert. */
        public Bitmap preview;
        public float previewScale;
        public boolean hasGaze() { return !Double.isNaN(x); }
    }

    public interface Listener { void onFrame(Frame f); }

    private static final CopyOnWriteArrayList<Listener> LISTENERS = new CopyOnWriteArrayList<>();
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    public static volatile boolean wantPreview;
    /** Im automatischen Test kommen die Bilder aus einer Simulation statt aus der Kamera. */
    public static volatile boolean ignoreCamera;
    public static volatile GazeService service;
    public static volatile String cameraError;

    private GazeHub() { }
    public static void add(Listener l) { if (!LISTENERS.contains(l)) LISTENERS.add(l); }
    public static void remove(Listener l) { LISTENERS.remove(l); }
    public static void publish(Frame f) { MAIN.post(() -> { for (Listener l : LISTENERS) l.onFrame(f); }); }
}
