package de.piinteractives.eyetracker.core;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;

/** Alle Kalibrierungen einer Bildschirmlage. Gespeichert werden nur Merkmale der Augen, keine Fotos. */
public final class SampleStore {
    public static final int FULL = 0, BACKGROUND = 1;
    private static final int MAGIC = 0x424c4b31, MAX_SESSIONS = 24, MAX_SAMPLES = 1500;

    public static final class Session {
        public int kind; public long time, lastTime; public double errorCm = Double.NaN;
        public List<GazeModel.Sample> samples = new ArrayList<>();
        public int targets() { HashSet<Integer> h = new HashSet<>(); for (GazeModel.Sample s : samples) h.add(s.target); return h.size(); }
    }

    public final List<Session> sessions = new ArrayList<>();

    public void add(Session s) {
        s.samples = new ArrayList<>(GazeModel.thin(s.samples, MAX_SAMPLES)); sessions.add(s);
        while (sessions.size() > MAX_SESSIONS) { // zuerst die aelteste Nebenbei-Runde vergessen
            int k = 0; for (int i = 0; i < sessions.size() - 1; i++) if (sessions.get(i).kind == BACKGROUND) { k = i; break; }
            sessions.remove(k);
        }
    }

    /** Haengt Bilder an eine laufende Runde an; die aeltesten fallen hinten raus. */
    public static void append(Session s, List<GazeModel.Sample> more) {
        s.samples.addAll(more); if (s.samples.size() > MAX_SAMPLES) s.samples = new ArrayList<>(s.samples.subList(s.samples.size() - MAX_SAMPLES, s.samples.size()));
    }

    public GazeModel train(int max) {
        List<List<GazeModel.Sample>> l = new ArrayList<>(); for (Session s : sessions) l.add(s.samples);
        return GazeModel.trainAll(l, max);
    }

    /** Welche Korrektur passte in welcher Umgebung? */
    public Place.Memory memory(GazeModel m) {
        Place.Memory r = new Place.Memory(); double ox = m.offX, oy = m.offY; m.offX = m.offY = 0;
        for (Session s : sessions) if (s.targets() >= 4) r.add(Place.mean(s.samples), m.offset(s.samples));
        m.offX = ox; m.offY = oy; return r;
    }

    public void write(OutputStream os) throws IOException {
        DataOutputStream o = new DataOutputStream(new BufferedOutputStream(os, 1 << 16));
        o.writeInt(MAGIC); o.writeInt(EyeFeatures.N_FULL); o.writeInt(EyeFeatures.N_APP); o.writeInt(sessions.size());
        for (Session s : sessions) {
            o.writeInt(s.kind); o.writeLong(s.time); o.writeLong(s.lastTime); o.writeDouble(s.errorCm); o.writeInt(s.samples.size());
            for (GazeModel.Sample a : s.samples) {
                o.writeInt(a.target); o.writeFloat((float) a.x); o.writeFloat((float) a.y); o.writeFloat((float) a.f.light); o.writeFloat((float) a.f.shade);
                for (double v : a.f.geo) o.writeFloat((float) v);
                for (double v : a.f.app) o.writeFloat((float) v);
            }
        }
        o.flush();
    }

    /** @throws IOException bei fremden oder kaputten Dateien */
    public static SampleStore read(InputStream is) throws IOException {
        DataInputStream in = new DataInputStream(new BufferedInputStream(is, 1 << 16)); SampleStore st = new SampleStore();
        if (in.readInt() != MAGIC || in.readInt() != EyeFeatures.N_FULL || in.readInt() != EyeFeatures.N_APP) throw new IOException("falsches Format");
        int n = in.readInt(); if (n < 0 || n > MAX_SESSIONS) throw new IOException("kaputt");
        for (int k = 0; k < n; k++) {
            Session s = new Session(); s.kind = in.readInt(); s.time = in.readLong(); s.lastTime = in.readLong(); s.errorCm = in.readDouble();
            int m = in.readInt(); if (m < 0 || m > MAX_SAMPLES) throw new IOException("kaputt");
            for (int i = 0; i < m; i++) {
                EyeFeatures f = new EyeFeatures(); int t = in.readInt(); float x = in.readFloat(), y = in.readFloat(); f.light = finite(in.readFloat()); f.shade = finite(in.readFloat());
                for (int j = 0; j < f.geo.length; j++) f.geo[j] = finite(in.readFloat());
                for (int j = 0; j < f.app.length; j++) f.app[j] = finite(in.readFloat());
                s.samples.add(new GazeModel.Sample(f, finite(x), finite(y), t));
            }
            st.sessions.add(s);
        }
        return st;
    }
    private static float finite(float v) throws IOException { if (Float.isNaN(v) || Float.isInfinite(v)) throw new IOException("kaputt"); return v; }

    public void save(File f) throws IOException {
        File t = new File(f.getPath() + ".neu");
        try (FileOutputStream o = new FileOutputStream(t)) { write(o); o.getFD().sync(); }
        if (!t.renameTo(f)) throw new IOException("Speichern fehlgeschlagen");
    }
    /** Leer, wenn es noch nichts gibt oder die Datei unlesbar ist. */
    public static SampleStore load(File f) {
        if (!f.exists()) return new SampleStore();
        try (FileInputStream i = new FileInputStream(f)) { return read(i); } catch (IOException e) { return new SampleStore(); }
    }
}
