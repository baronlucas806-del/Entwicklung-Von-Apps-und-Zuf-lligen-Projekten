package de.piinteractives.eyetracker.core;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/** Kuenstlicher Mensch vor kuenstlicher Kamera: rendert Augenbilder mit bekannter Blickrichtung. */
public final class Simulation {
    static final int W = 1080, H = 1440;
    static final double F = H / 2.0 / Math.tan(Math.toRadians(36)); // echte Kamera, anders als MediaPipes Annahme
    static final double SW = 6.5, SH = 14.1, CAMY = 0.4;
    final Random rnd; double ptNoise, netNoise, pixNoise, eyeR = 1.0, back = 0.85, kappa = 0.06, quirk = 0, cornX = 0, cornY = 0, light = 1, shade = 0;

    Simulation(long seed, double ptNoise, double netNoise, double pixNoise) {
        rnd = new Random(seed); this.ptNoise = ptNoise; this.netNoise = netNoise; this.pixNoise = pixNoise;
    }

    static double[][] rot(double yaw, double pitch, double roll) {
        double cy = Math.cos(yaw), sy = Math.sin(yaw), cp = Math.cos(pitch), sp = Math.sin(pitch), cr = Math.cos(roll), sr = Math.sin(roll);
        double[][] y = {{cy, 0, sy}, {0, 1, 0}, {-sy, 0, cy}}, p = {{1, 0, 0}, {0, cp, -sp}, {0, sp, cp}}, r = {{cr, -sr, 0}, {sr, cr, 0}, {0, 0, 1}};
        return mul(r, mul(y, p));
    }
    static double[][] mul(double[][] a, double[][] b) {
        double[][] c = new double[3][3];
        for (int i = 0; i < 3; i++) for (int j = 0; j < 3; j++) for (int k = 0; k < 3; k++) c[i][j] += a[i][k] * b[k][j];
        return c;
    }
    static double[] mv(double[][] a, double[] v) { double[] o = new double[3]; for (int i = 0; i < 3; i++) for (int k = 0; k < 3; k++) o[i] += a[i][k] * v[k]; return o; }

    double[] proj(double[] p) { return new double[]{W / 2.0 + F * p[0] / -p[2], H / 2.0 - F * p[1] / -p[2]}; }

    /** head = {x, y, z(negativ), yaw, pitch, roll}; Ziel in Bildschirm-cm. */
    FaceFrame frame(double[] head, double sx, double sy, long t) {
        FaceFrame f = new FaceFrame(); f.timeMs = t; f.width = W; f.height = H; f.focalPx = F; f.pts = new float[956];
        f.rot = rot(head[3], head[4], head[5]);
        double[] tr = {head[0], head[1], head[2]};
        // Bildschirmpunkt in Kamerakoordinaten: gespiegelt in x
        double[] tgt = {-(sx - SW / 2), -(sy - CAMY), 0};
        double depth = 0;
        for (int e = 0; e < 2; e++) {
            boolean right = e == 0; double side = right ? -1 : 1;
            int[] k = right ? FeatureExtractor.R : FeatureExtractor.L;
            double[] c = mv(f.rot, new double[]{side * 3.1, 3, -back}); for (int i = 0; i < 3; i++) c[i] += tr[i];
            double[] g = {tgt[0] - c[0], tgt[1] - c[1], tgt[2] - c[2]}; double m = Math.sqrt(g[0] * g[0] + g[1] * g[1] + g[2] * g[2]);
            for (int i = 0; i < 3; i++) g[i] /= m;
            g[0] += side * kappa; // Sehachse weicht von der optischen Achse ab
            m = Math.sqrt(g[0] * g[0] + g[1] * g[1] + g[2] * g[2]); for (int i = 0; i < 3; i++) g[i] /= m;
            double[] ic = proj(new double[]{c[0] + eyeR * g[0], c[1] + eyeR * g[1], c[2] + eyeR * g[2]});
            double pxcm = F / -(c[2] + eyeR); double ir = 0.585 * pxcm;
            double down = -g[1] - (-(mv(f.rot, new double[]{0, 0, 1})[1]));
            double up = 0.52 - 0.55 * down, lo = 0.38 + 0.12 * down;
            double[][] face = {{side * 4.55, 3, 0}, {side * 1.65, 3, 0}, {side * 3.1, 3 + up, .1}, {side * 2.8, 3 + up * .96, .1}, {side * 3.4, 3 + up * .96, .1},
                    {side * 3.1, 3 - lo, .1}, {side * 3.4, 3 - lo * .96, .1}, {side * 2.8, 3 - lo * .96, .1}};
            double[][] pp = new double[8][];
            for (int i = 0; i < 8; i++) {
                double[] q = mv(f.rot, face[i]); for (int j = 0; j < 3; j++) q[j] += tr[j];
                pp[i] = proj(q); double bx = i < 2 ? quirk * pxcm * (g[0] + 2.5 * g[0] * g[1]) : 0, by = i < 2 ? quirk * pxcm * (1.5 * g[1] * g[1] - g[1]) : 0;
                set(f, k[i], pp[i][0] + bx + cornX + n(ptNoise), pp[i][1] + by + cornY + n(ptNoise));
            }
            double nx = n(netNoise), ny = n(netNoise);
            set(f, k[8], ic[0] + nx, ic[1] + ny);
            for (int i = 0; i < 4; i++) set(f, k[9] + i, ic[0] + nx + ir * Math.cos(i * Math.PI / 2), ic[1] + ny + ir * Math.sin(i * Math.PI / 2));
            // Augenbild malen
            double mx = (pp[0][0] + pp[1][0]) / 2, my = (pp[0][1] + pp[1][1]) / 2, hw = Math.abs(pp[0][0] - pp[1][0]) / 2;
            int w = (int) (hw * 2.8), h = (int) (hw * 1.6), x0 = (int) (mx - w / 2.0), y0 = (int) (my - h / 2.0); float[] v = new float[w * h];
            for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) {
                double X = x0 + x + .5, Y = y0 + y + .5, u = (X - mx) / hw;
                double env = Math.abs(u) < 1 ? Math.sqrt(1 - u * u) : 0;
                double top = my - up * pxcm * env, bot = my + lo * pxcm * env, val;
                if (Y < top || Y > bot || env == 0) val = 150 - 25 * Math.exp(-Math.abs(Y - top) / 4);
                else {
                    double d = Math.hypot(X - ic[0], Y - ic[1]);
                    double a = 1 / (1 + Math.exp((d - ir) * 1.3)), b = 1 / (1 + Math.exp((d - ir * .4) * 1.3));
                    val = 205 * (1 - a) + a * (75 * (1 - b) + 25 * b);
                    if (Math.hypot(X - ic[0] - ir * .3, Y - ic[1] + ir * .3) < ir * .15) val = 250;
                }
                v[y * w + x] = (float) Math.max(0, Math.min(255, val * light * (1 + shade * (x / (double) w - .5)) + n(pixNoise)));
            }
            GrayPatch g2 = new GrayPatch(x0, y0, w, h, v); if (right) f.patchR = g2; else f.patchL = g2;
            depth += -tr[2] / 2;
        }
        f.depthMp = depth * f.focalMp() / F * (1 + n(0.006)); // MediaPipe rechnet mit anderer Brennweite
        double a = 0.006; double[][] j = rot(n(a), n(a), n(a)); f.rot = mul(j, f.rot);
        return f;
    }
    void set(FaceFrame f, int i, double x, double y) { f.pts[2 * i] = (float) x; f.pts[2 * i + 1] = (float) y; }
    double n(double s) { return rnd.nextGaussian() * s; }

    static final double[][] CAL = {{.5,.5},{.1,.06},{.9,.06},{.9,.5},{.1,.5},{.1,.94},{.9,.94},{.5,.94},{.5,.06},{.3,.28},{.7,.28},{.7,.72},{.3,.72}};
    static final double[][] VAL = {{.5,.2},{.25,.6},{.75,.6},{.5,.8}};

    List<GazeModel.Sample> run(double[][] pts, int first, double[] base, double wobble, int frames) {
        List<GazeModel.Sample> s = new ArrayList<>(); double[] h = base.clone();
        for (int t = 0; t < pts.length; t++) {
            for (int i = 0; i < 6; i++) h[i] = base[i] + n(wobble) * (i < 3 ? 1 : 0.05);
            for (int k = 0; k < frames; k++) {
                double x = pts[t][0] * SW, y = pts[t][1] * SH;
                s.add(new GazeModel.Sample(FeatureExtractor.extract(frame(h, x + n(.12), y + n(.12), k * 33)), x, y, first + t));
            }
        }
        return s;
    }

    public static void main(String[] a) {
        if (a.length > 0) { places(); return; }
        double worst = 0;
        // Iris-Verfeinerung
        Simulation q = new Simulation(5, 0, 1.2, 4); double en = 0, er = 0; int c = 0;
        for (int i = 0; i < 200; i++) {
            double x = q.rnd.nextDouble() * SW, y = q.rnd.nextDouble() * SH; double[] hd = {0, -5, -32, q.n(.1), q.n(.1), q.n(.05)};
            FaceFrame f = q.frame(hd, x, y, 0);
            double[] net = FeatureExtractor.netIris(f, true), r = FeatureExtractor.extract(f).irisR;
            
            double[] R = q.truthR(hd, x, y); en += Math.hypot(net[0] - R[0], net[1] - R[1]); er += Math.hypot(r[0] - R[0], r[1] - R[1]); c++;
        }
        System.out.printf("Iris: Netz %.2f px -> verfeinert %.2f px%n", en / c, er / c);
        for (double[] cfg : new double[][]{{.3, .6, 3}, {.6, 1.2, 5}, {1.0, 2.0, 8}}) {
            double same = 0, moved = 0, cv = 0; String d = "";
            for (int seed = 0; seed < 6; seed++) {
                Simulation s = new Simulation(seed, cfg[0], cfg[1], cfg[2]);
                double[] base = {s.n(1), -5 + s.n(1), -32 + s.n(3), s.n(.08), -.2 + s.n(.08), s.n(.05)};
                long t0 = System.nanoTime(); GazeModel m = GazeModel.train(s.run(CAL, 0, base, .3, 25)); long ms = (System.nanoTime() - t0) / 1000000;
                GazeModel m2 = GazeModel.load(m.save());
                List<GazeModel.Sample> v = s.run(VAL, 100, base, .3, 25);
                same += m2.testError(v) / 6; cv += m.errorCm / 6;
                double[] b2 = base.clone(); b2[0] += 2.5; b2[1] += 1.5; b2[2] -= 5; b2[3] += .12; b2[4] += .1;
                moved += m2.testError(s.run(VAL, 200, b2, .3, 25)) / 6; d = m.describe() + " " + ms + " ms";
            }
            System.out.printf("Rauschen %.1f px: Kreuzprobe %.2f cm, Test %.2f cm, Kopf bewegt %.2f cm  (%s)%n", cfg[0], cv, same, moved, d);
            worst = Math.max(worst, same);
        }
        longVsShort(); places();
        GazeSmoother sm = new GazeSmoother(); Random r = new Random(1); double rawJ = 0, smJ = 0; int lat = -1; double[] o = null;
        for (int i = 0; i < 120; i++) { double t = i < 60 ? 2 : 6, p = t + r.nextGaussian() * .5; o = sm.add(p, 5 + r.nextGaussian() * .5, i * 33L);
            if (i > 20 && i < 60) { rawJ += Math.abs(p - 2) / 39; smJ += Math.abs(o[0] - 2) / 39; } if (i >= 60 && lat < 0 && o[0] > 5) lat = (i - 60) * 33; }
        System.out.printf("Glaettung: Zittern %.2f -> %.2f cm, Sprung nach %d ms%n", rawJ, smJ, lat);
        FixationTracker ft = new FixationTracker(1, 120); for (int i = 0; i < 90; i++) ft.add(i < 30 ? 1 : i < 60 ? 4 : 1, i < 60 ? 2 : 9, i * 33L);
        System.out.println("Fixationen: " + ft.finished().size() + " fertig, laufend " + (ft.current() != null));
        if (worst > 2.5 || ft.finished().size() != 2 || ft.current() == null || er > en) throw new AssertionError("Simulation ausserhalb der Grenzen");
        System.out.println("OK");
    }
    /** 40-Sekunden-Kalibrierung gegen 6-Minuten-Kalibrierung, gleiche Person, gleicher Test. */
    static void longVsShort() {
        double[] sum = new double[4]; double lag = 0; long ms = 0; String d = ""; int N = 2;
        for (int seed = 0; seed < N; seed++) {
            Simulation s = new Simulation(100 + seed, 1.0, 2.0, 8); s.quirk = 0.25;
            double[] base = {s.n(1), -5 + s.n(1), -32 + s.n(3), s.n(.08), -.2 + s.n(.08), s.n(.05)};
            double[][] heads = {base, base.clone(), base.clone(), base.clone(), base.clone()};
            heads[1][3] += .2; heads[1][0] += 2; heads[2][3] -= .2; heads[2][0] -= 2; heads[3][2] += 6; heads[3][4] += .1; heads[4][2] -= 7; heads[4][1] -= 3;
            GazeModel quick = GazeModel.train(s.run(CAL, 0, base, .3, 25));
            List<GazeModel.Sample> fix = new ArrayList<>(); int id = 0;
            for (int part = 0; part < 5; part++) {
                int n = part == 0 ? 130 : 15; double[][] p = new double[n][];
                for (int i = 0; i < n; i++) p[i] = new double[]{.06 + .88 * s.rnd.nextDouble(), .05 + .9 * s.rnd.nextDouble()};
                List<GazeModel.Sample> q = s.run(p, id, heads[part], .4, 14); id += n;
                for (GazeModel.Sample a : q) fix.add(a.target % 13 == 5 ? new GazeModel.Sample(a.f, SW - a.x, SH - a.y, a.target) : a); // manchmal abgelenkt
            }
            List<LongTrainer.Moving> mov = new ArrayList<>();
            for (int sc = 0; sc < 3; sc++) {
                ScenePath path = new ScenePath(seed * 10 + sc, 30000);
                for (int t = 0; t < 30000; t += 40) { if (!path.settled(t)) continue;
                    double[] q = path.at(t - 140); mov.add(new LongTrainer.Moving(FeatureExtractor.extract(s.frame(base, q[0] * SW + s.n(.2), q[1] * SH + s.n(.2), t)), path, t, 0, 0, SW, SH, 1000 + sc * 100 + t / 900)); }
            }
            LongTrainer lt = new LongTrainer(); long t0 = System.nanoTime();
            GazeModel big = GazeModel.load(GazeModel.trainAll(java.util.Collections.singletonList(lt.merge(fix, mov, 4500)), 4000).save()); ms += (System.nanoTime() - t0) / 1000000 / N; lag += lt.lagMs / N; d = big.describe();
            double[] h2 = base.clone(); h2[0] += 2; h2[1] += 1.5; h2[2] -= 5; h2[3] += .12; h2[4] += .1;
            List<GazeModel.Sample> v = s.run(VAL, 5000, base, .3, 25), w = s.run(VAL, 6000, h2, .3, 25);
            sum[0] += quick.testError(v) / N; sum[1] += quick.testError(w) / N; sum[2] += big.testError(v) / N; sum[3] += big.testError(w) / N;
        }
        System.out.printf("Kurz: Test %.2f cm, Kopf bewegt %.2f cm%nLang: Test %.2f cm, Kopf bewegt %.2f cm  (Verzoegerung %.0f ms, echt 140; %s; %d ms)%n", sum[0], sum[1], sum[2], sum[3], lag, d, ms);
        if (sum[3] > sum[1] || sum[2] > sum[0] * 1.1 || Math.abs(lag - 140) > 40) throw new AssertionError("lange Kalibrierung bringt nichts");
    }
    /** Gleiche Person an mehreren Orten: anderes Licht, andere Haltung. Getestet wird an einem Ort, den das Modell nicht kennt. */
    static void places() throws RuntimeException {
        double[] sum = new double[4]; int N = 3; int ok = 0, wrong = 0;
        if (System.getProperty("seeds") != null) N = Integer.parseInt(System.getProperty("seeds"));
        for (int seed = 0; seed < N; seed++) {
            Simulation s = new Simulation(300 + seed, 0.8, 1.6, 7); s.quirk = .25; SampleStore st = new SampleStore(); GazeModel one = null;
            for (int place = 0; place < 4; place++) {
                double[] h = {s.n(1.5), -5 + s.n(1.5), -32 + s.n(4), s.n(.12), -.2 + s.n(.12), s.n(.06)};
                s.cornX = s.n(.9); s.cornY = s.n(.9); s.light = .55 + .5 * s.rnd.nextDouble(); s.shade = s.n(.3);
                if (place < 3) {
                    int n = 80; double[][] p = new double[n][]; for (int i = 0; i < n; i++) p[i] = new double[]{.06 + .88 * s.rnd.nextDouble(), .05 + .9 * s.rnd.nextDouble()};
                    SampleStore.Session q = new SampleStore.Session(); q.samples = s.run(p, 0, h, .5, 12); st.add(q);
                    if (place == 0) one = st.train(4500);
                    continue;
                }
                try { java.io.ByteArrayOutputStream o = new java.io.ByteArrayOutputStream(); st.write(o); st = SampleStore.read(new java.io.ByteArrayInputStream(o.toByteArray())); }
                catch (java.io.IOException e) { throw new RuntimeException(e); }
                GazeModel all = st.train(4500); List<GazeModel.Sample> v = s.run(spread(20, s.rnd), 0, h, .4, 12);
                sum[0] += one.testError(v) / N; sum[1] += all.testError(v) / N;
                double[] prior = st.memory(all).suggest(Place.mean(v)); all.offX = prior[0]; all.offY = prior[1]; sum[3] += all.testError(v) / N; all.offX = all.offY = 0;
                // Lernpunkte am neuen Ort, manche werden ignoriert
                LocalOffset lo = new LocalOffset(); int good = 0; double[] at = {.5, .5};
                for (int i = 0; i < 16; i++) {
                    double[] next = spread(1, s.rnd)[0]; boolean look = i % 4 != 3; if (Math.hypot((next[0] - at[0]) * SW, (next[1] - at[1]) * SH) < 3) continue;
                    List<double[]> b = new ArrayList<>(), a = new ArrayList<>(); double[] of = lo.at(0, prior); all.offX = of[0]; all.offY = of[1];
                    for (GazeModel.Sample q : s.run(new double[][]{at}, 0, h, 0, 8)) b.add(all.predict(q.f));
                    double[] real = look ? next : spread(1, s.rnd)[0]; List<GazeModel.Sample> z = s.run(new double[][]{real}, 0, h, 0, 14);
                    for (GazeModel.Sample q : z) a.add(all.predict(q.f)); at = real;
                    if (LookCheck.looked(b, a, next[0] * SW, next[1] * SH, good >= 3)) {
                        if (look) ok++; else wrong++;
                        good++; double[] m = LookCheck.mid(a); lo.add(0, next[0] * SW - m[0] + of[0], next[1] * SH - m[1] + of[1], 1);
                    }
                }
                double[] of = lo.at(0, prior); all.offX = of[0]; all.offY = of[1]; sum[2] += all.testError(v) / N;
            }
        }
        // Umgebungswechsel: Licht geht aus -> genau eine Meldung, vorher keine
        Simulation w = new Simulation(9, .8, 1.6, 7); Place.Watch pw = new Place.Watch(); FrameCheck fc = new FrameCheck(); double[] hd = {0, -5, -32, 0, -.2, 0}; int before = 0, after = 0, good = 0;
        for (int i = 0; i < 400; i++) { w.light = i < 200 ? 1 : .35; EyeFeatures f = FeatureExtractor.extract(w.frame(hd, 1 + i % 5, 2 + i / 7 % 10, i * 33L)); if (fc.good(f)) good++; if (pw.add(f, i * 33L)) { if (i < 200) before++; else after++; } }
        System.out.printf("Lichtwechsel: %d falsche, %d richtige Meldung, %d/400 Bilder brauchbar%n", before, after, good);
        if (before != 0 || after != 1 || good < 340) throw new AssertionError("Umgebungswechsel");
        System.out.printf("Fremder Ort: 1 Kalibrierung %.2f cm, 3 gestapelt %.2f cm, mit Ortsgedaechtnis %.2f cm, plus Lernpunkte %.2f cm (Blicke gewertet %d, faelschlich %d)%n", sum[0], sum[1], sum[3], sum[2], ok, wrong);
        if (sum[1] > sum[0] || sum[2] > sum[1] || ok < 10 || wrong > 3) throw new AssertionError("Stapeln bringt nichts");
    }
    static double[][] spread(int n, Random r) { double[][] p = new double[n][]; for (int i = 0; i < n; i++) p[i] = new double[]{.07 + .86 * r.nextDouble(), .06 + .88 * r.nextDouble()}; return p; }
    double[] truthR(double[] head, double sx, double sy) {
        double[][] R = rot(head[3], head[4], head[5]); double[] c = mv(R, new double[]{-3.1, 3, -back}); for (int i = 0; i < 3; i++) c[i] += head[i];
        double[] g = {-(sx - SW / 2) - c[0], -(sy - CAMY) - c[1], -c[2]}; double m = Math.sqrt(g[0]*g[0]+g[1]*g[1]+g[2]*g[2]); for (int i = 0; i < 3; i++) g[i] /= m;
        g[0] -= kappa; m = Math.sqrt(g[0]*g[0]+g[1]*g[1]+g[2]*g[2]); for (int i = 0; i < 3; i++) g[i] /= m;
        return proj(new double[]{c[0] + eyeR * g[0], c[1] + eyeR * g[1], c[2] + eyeR * g[2]});
    }
}
