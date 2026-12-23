package de.piinteractives.eyetracker.core;

/** Rohdaten eines Kamerabilds: Gesichtspunkte in Pixeln und Kopflage. Bild nicht gespiegelt. */
public final class FaceFrame {
    public long timeMs;
    public int width, height;
    /** x,y abwechselnd, 478 Punkte. */
    public float[] pts;
    /** Drehung Kopf -> Kamera (x rechts im Bild, y hoch, z zur Kamera), Spalten = Kopfachsen. [Zeile][Spalte] */
    public double[][] rot;
    /** Abstand laut MediaPipe in cm, gerechnet mit dessen Standardkamera (63 Grad vertikal). */
    public double depthMp;
    /** Echte Brennweite in Pixeln, 0 = unbekannt. */
    public double focalPx;
    public GrayPatch patchR, patchL;

    public double x(int i) { return pts[2 * i]; }
    public double y(int i) { return pts[2 * i + 1]; }
    public double focalMp() { return height / 2.0 / Math.tan(Math.toRadians(31.5)); }
}
