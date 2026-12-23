package de.piinteractives.eyetracker.core;

/**
 * Macht aus Gesichtspunkten eine Blickrichtung.
 * Idee: Die Augenwinkel und die Kopflage verraten, wo die Mitte des Augapfels liegt. Aus dem Versatz der Iris
 * dazu folgt die Blickrichtung, und mit dem Abstand der Punkt auf dem Bildschirm.
 */
public final class FeatureExtractor {
    static final double EYEBALL_BACK = 0.75;   // cm von der Augenwinkel-Linie bis zur Augapfelmitte
    static final double IRIS_ARM = 1.05;       // cm von der Augapfelmitte bis zur Irisebene

    // {aussen, innen, oben x3, unten x3, Irismitte, Irisring}
    static final int[] R = {33, 133, 159, 158, 160, 145, 144, 153, 468, 469};
    static final int[] L = {263, 362, 386, 385, 387, 374, 373, 380, 473, 474};

    private FeatureExtractor() { }

    private static final class Eye {
        double tanX, tanY, score, posX, posY, pogX, pogY, up, lo, netX, netY;
    }

    /** Grobe Irislage direkt aus dem Netz: {x, y, r}. */
    public static double[] netIris(FaceFrame f, boolean right) {
        int[] k = right ? R : L;
        double cx = f.x(k[8]), cy = f.y(k[8]), r = 0;
        for (int i = 0; i < 4; i++) r += Math.hypot(f.x(k[9] + i) - cx, f.y(k[9] + i) - cy) / 4;
        return new double[]{cx, cy, r};
    }

    /** Augenmitte und Breite: {x, y, breite}. */
    public static double[] eyeBox(FaceFrame f, boolean right) {
        int[] k = right ? R : L;
        return new double[]{(f.x(k[0]) + f.x(k[1])) / 2, (f.y(k[0]) + f.y(k[1])) / 2,
                Math.hypot(f.x(k[0]) - f.x(k[1]), f.y(k[0]) - f.y(k[1]))};
    }

    private static Eye eye(FaceFrame f, boolean right, double pxPerCm, double depth, double[] irisOut) {
        int[] k = right ? R : L;
        Eye e = new Eye();
        double[] net = netIris(f, right);
        double mx = (f.x(k[0]) + f.x(k[1])) / 2, my = (f.y(k[0]) + f.y(k[1])) / 2;
        // Lider senkrecht zur Augenwinkel-Linie, relativ zur Augenbreite
        double ax = f.x(k[1]) - f.x(k[0]), ay = f.y(k[1]) - f.y(k[0]);
        if (!right) { ax = -ax; ay = -ay; }
        double wd = Math.max(1, Math.hypot(ax, ay));
        double nx = -ay / wd, ny = ax / wd;                  // zeigt im Bild nach unten
        for (int i = 0; i < 3; i++) {
            e.up -= ((f.x(k[2 + i]) - mx) * nx + (f.y(k[2 + i]) - my) * ny) / wd / 3;
            e.lo += ((f.x(k[5 + i]) - mx) * nx + (f.y(k[5 + i]) - my) * ny) / wd / 3;
        }
        IrisRefiner.Result it = IrisRefiner.refine(right ? f.patchR : f.patchL,
                new IrisRefiner.Lids(mx, my, ax / wd, ay / wd, wd / 2, e.up * wd, e.lo * wd), net[0], net[1], net[2]);
        irisOut[0] = it.x; irisOut[1] = it.y; irisOut[2] = it.r; e.score = it.score;
        // Augapfelmitte: von der Augenwinkel-Linie nach hinten in den Kopf (−z des Kopfes)
        double ex = mx - pxPerCm * EYEBALL_BACK * f.rot[0][2];
        double ey = my + pxPerCm * EYEBALL_BACK * f.rot[1][2]; // Bild-y zeigt nach unten
        double[] g = dir((it.x - ex) / (pxPerCm * IRIS_ARM), (it.y - ey) / (pxPerCm * IRIS_ARM));
        e.tanX = -g[0]; e.tanY = g[1];                       // Bild ist seitenverkehrt zum Bildschirm
        double[] n = dir((net[0] - ex) / (pxPerCm * IRIS_ARM), (net[1] - ey) / (pxPerCm * IRIS_ARM));
        e.netX = -n[0]; e.netY = n[1];
        e.posX = -(mx - f.width / 2.0) / pxPerCm;
        e.posY = (my - f.height / 2.0) / pxPerCm;
        e.pogX = e.posX + depth * e.tanX;
        e.pogY = e.posY + depth * e.tanY;

        return e;
    }

    private static double[] dir(double x, double y) {
        double m = Math.hypot(x, y);
        if (m > 0.8) { x *= 0.8 / m; y *= 0.8 / m; m = 0.8; }
        double z = Math.sqrt(1 - m * m);
        return new double[]{x / z, y / z};
    }

    /** @return mittlere Helligkeit */
    private static double patch(FaceFrame f, boolean right, double[] out, int off) {
        GrayPatch p = right ? f.patchR : f.patchL;
        int n = EyeFeatures.PW * EyeFeatures.PH;
        if (p == null) return 100;
        int[] k = right ? R : L;
        double x0 = f.x(right ? k[0] : k[1]), y0 = f.y(right ? k[0] : k[1]);
        double x1 = f.x(right ? k[1] : k[0]), y1 = f.y(right ? k[1] : k[0]);
        double ax = x1 - x0, ay = y1 - y0, mx = (x0 + x1) / 2, my = (y0 + y1) / 2;
        double mean = 0, var = 0;
        for (int j = 0; j < EyeFeatures.PH; j++) for (int i = 0; i < EyeFeatures.PW; i++) {
            double s = 0;
            for (int b = 0; b < 3; b++) for (int a = 0; a < 3; a++) {
                double u = ((i + (a + 0.5) / 3) / EyeFeatures.PW - 0.5) * 1.05;
                double v = ((j + (b + 0.5) / 3) / EyeFeatures.PH - 0.5) * 0.52;
                s += p.at(mx + u * ax - v * ay, my + u * ay + v * ax);
            }
            out[off + j * EyeFeatures.PW + i] = s / 9;
            mean += s / 9 / n;
        }
        for (int i = 0; i < n; i++) var += Math.pow(out[off + i] - mean, 2) / n;
        double sd = Math.max(4, Math.sqrt(var));
        for (int i = 0; i < n; i++) out[off + i] = (out[off + i] - mean) / sd;
        return mean;
    }

    public static EyeFeatures extract(FaceFrame f) {
        EyeFeatures o = new EyeFeatures();
        o.timeMs = f.timeMs;
        double fmp = f.focalMp();
        double pxPerCm = fmp / Math.max(5, f.depthMp);
        double depth = f.depthMp * (f.focalPx > 0 ? f.focalPx / fmp : 1);
        o.distanceCm = depth;
        Eye r = eye(f, true, pxPerCm, depth, o.irisR), l = eye(f, false, pxPerCm, depth, o.irisL);
        o.open = (r.up + r.lo + l.up + l.lo) / 2;
        o.physX = (r.pogX + l.pogX) / 2;
        o.physY = (r.pogY + l.pogY) / 2;
        double yaw = Math.atan2(f.rot[0][2], f.rot[2][2]);
        double pitch = Math.asin(Math.max(-1, Math.min(1, f.rot[1][2])));
        double roll = Math.atan2(f.rot[1][0], f.rot[0][0]);
        double tx = (r.tanX + l.tanX) / 2, ty = (r.tanY + l.tanY) / 2;
        double px = (r.posX + l.posX) / 2, py = (r.posY + l.posY) / 2;
        // Feste, physikalisch gewaehlte Skalen: so wird ein bei der Kalibrierung kaum bewegter Kopf nicht ueberbewertet.
        double[] g = {
                o.physX / 4, o.physY / 5, tx / 0.12, ty / 0.18,
                (r.up + l.up) / 2 / 0.05, (r.lo + l.lo) / 2 / 0.05,
                yaw / 0.35, pitch / 0.35, roll / 0.35, px / 8, py / 8, (depth - 32) / 12,
                // ab hier: Einzelaugen, Netz-Iris, Kruemmung
                r.pogX / 6, l.pogX / 6, r.pogY / 8, l.pogY / 8,
                (r.posX + depth * r.netX) / 6, (l.posX + depth * l.netX) / 6,
                (r.posY + depth * r.netY) / 8, (l.posY + depth * l.netY) / 8,
                r.up / 0.08, l.up / 0.08, r.lo / 0.08, l.lo / 0.08,
                tx * tx / 0.06, ty * ty / 0.12, tx * ty / 0.08,
                tx * yaw / 0.12, ty * pitch / 0.12, ty * yaw / 0.12, tx * pitch / 0.12,
                (r.up + l.up) / 2 * ty / 0.06, (depth - 32) * tx / 4, (depth - 32) * ty / 5
        };
        System.arraycopy(g, 0, o.geo, 0, g.length);
        double lr = Math.max(4, patch(f, true, o.app, 0)), ll = Math.max(4, patch(f, false, o.app, EyeFeatures.PW * EyeFeatures.PH));
        o.light = (lr + ll) / 2; o.shade = Math.log(lr / ll) / Math.log(2);
        o.quality = Math.min(r.score, l.score) / o.light; o.splitX = r.pogX - l.pogX; o.splitY = r.pogY - l.pogY;
        return o;
    }
}
