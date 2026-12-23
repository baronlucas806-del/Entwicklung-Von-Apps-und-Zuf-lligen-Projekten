package de.piinteractives.eyetracker;

import android.content.Context;
import android.graphics.Bitmap;

import com.google.mediapipe.framework.image.BitmapImageBuilder;
import com.google.mediapipe.framework.image.MPImage;
import com.google.mediapipe.tasks.components.containers.NormalizedLandmark;
import com.google.mediapipe.tasks.core.BaseOptions;
import com.google.mediapipe.tasks.vision.core.RunningMode;
import com.google.mediapipe.tasks.vision.facelandmarker.FaceLandmarker;
import com.google.mediapipe.tasks.vision.facelandmarker.FaceLandmarkerResult;

import java.util.List;

import de.piinteractives.eyetracker.core.FaceFrame;
import de.piinteractives.eyetracker.core.FeatureExtractor;
import de.piinteractives.eyetracker.core.GrayPatch;

/** Findet Gesicht und Augen im Kamerabild (MediaPipe, laeuft komplett auf dem Geraet). */
final class FaceTracker implements AutoCloseable {
    private final FaceLandmarker lm;
    private long lastTs;

    FaceTracker(Context c) {
        lm = FaceLandmarker.createFromOptions(c, FaceLandmarker.FaceLandmarkerOptions.builder()
                .setBaseOptions(BaseOptions.builder().setModelAssetPath("face_landmarker.task").build())
                .setRunningMode(RunningMode.VIDEO).setNumFaces(1)
                .setOutputFacialTransformationMatrixes(true).build());
    }

    /** @return null, wenn kein Gesicht zu sehen ist. */
    FaceFrame detect(Bitmap bmp, long tMs, double focalPx) {
        lastTs = Math.max(tMs, lastTs + 1);
        FaceLandmarkerResult res;
        MPImage img = new BitmapImageBuilder(bmp).build(); // nicht schliessen: close() wuerde das Bitmap freigeben, das unten noch gebraucht wird
        res = lm.detectForVideo(img, lastTs);
        if (res.faceLandmarks().isEmpty() || !res.facialTransformationMatrixes().isPresent()
                || res.facialTransformationMatrixes().get().isEmpty()) return null;
        List<NormalizedLandmark> p = res.faceLandmarks().get(0);
        if (p.size() < 478) return null;
        FaceFrame f = new FaceFrame();
        f.timeMs = tMs; f.width = bmp.getWidth(); f.height = bmp.getHeight(); f.focalPx = focalPx;
        f.pts = new float[956];
        for (int i = 0; i < 478; i++) { f.pts[2 * i] = p.get(i).x() * f.width; f.pts[2 * i + 1] = p.get(i).y() * f.height; }
        float[] m = res.facialTransformationMatrixes().get().get(0);
        // 4x4-Matrix: die Verschiebung verraet, ob spalten- oder zeilenweise gespeichert ist
        boolean col = Math.abs(m[14]) > Math.abs(m[11]);
        f.rot = new double[3][3];
        for (int r = 0; r < 3; r++) for (int c = 0; c < 3; c++) f.rot[r][c] = col ? m[c * 4 + r] : m[r * 4 + c];
        for (int c = 0; c < 3; c++) { // Massstab herausnehmen
            double n = Math.sqrt(f.rot[0][c] * f.rot[0][c] + f.rot[1][c] * f.rot[1][c] + f.rot[2][c] * f.rot[2][c]);
            for (int r = 0; r < 3; r++) f.rot[r][c] /= Math.max(1e-6, n);
        }
        f.depthMp = Math.abs(col ? m[14] : m[11]);
        f.patchR = patch(bmp, FeatureExtractor.eyeBox(f, true));
        f.patchL = patch(bmp, FeatureExtractor.eyeBox(f, false));
        return f;
    }

    private static GrayPatch patch(Bitmap b, double[] box) {
        int w = (int) (box[2] * 1.4), h = (int) (box[2] * 0.9);
        int x0 = Math.max(0, (int) (box[0] - w / 2.0)), y0 = Math.max(0, (int) (box[1] - h / 2.0));
        w = Math.min(w, b.getWidth() - x0); h = Math.min(h, b.getHeight() - y0);
        if (w < 12 || h < 8) return null;
        int[] px = new int[w * h]; float[] v = new float[w * h];
        b.getPixels(px, 0, w, x0, y0, w, h);
        for (int i = 0; i < px.length; i++) {
            int c = px[i];
            // Rot staerker gewichtet: dunkle Iris und Haut trennen sich dort vom Weiss am besten
            v[i] = 0.45f * ((c >> 16) & 255) + 0.45f * ((c >> 8) & 255) + 0.1f * (c & 255);
        }
        return new GrayPatch(x0, y0, w, h, v);
    }

    @Override public void close() { lm.close(); }
}
