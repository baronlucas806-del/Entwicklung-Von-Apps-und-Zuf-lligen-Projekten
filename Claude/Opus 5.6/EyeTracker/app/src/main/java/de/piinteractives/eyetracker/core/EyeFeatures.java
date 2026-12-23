package de.piinteractives.eyetracker.core;

/** Alles, was aus einem Bild fuer die Blickberechnung gebraucht wird. */
public final class EyeFeatures {
    public static final int N_SMALL = 12, N_FULL = 34, PW = 12, PH = 6, N_APP = 2 * PW * PH;

    public long timeMs;
    /** [0..N_SMALL) Kernmerkmale, dahinter Einzelaugen und Krümmungsterme. */
    public final double[] geo = new double[N_FULL];
    /** Helligkeitsmuster beider Augen. */
    public final double[] app = new double[N_APP];
    /** Augenoeffnung relativ zur Augenbreite. */
    public double open;
    public double distanceCm;
    /** Rein geometrischer Schaetzwert in cm, Ursprung = Kamera, x rechts auf dem Bildschirm, y nach unten. */
    public double physX, physY;
    /** Helligkeit am Auge (0..255) und Unterschied rechts/links (log2), beschreibt das Licht. */
    public double light = 100, shade;
    /** Wie deutlich der Irisrand war, und wie weit beide Augen auseinander zeigen (cm). Nicht gespeichert. */
    public double quality, splitX, splitY;
    /** Fuer die Vorschau: Irismitte und Radius je Auge in Bildpixeln {x,y,r}. */
    public final double[] irisR = new double[3], irisL = new double[3];
}
