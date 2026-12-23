package de.piinteractives.eyetracker;

import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.hardware.display.DisplayManager;
import android.hardware.display.VirtualDisplay;
import android.media.MediaRecorder;
import android.media.projection.MediaProjection;
import android.media.projection.MediaProjectionManager;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.os.ParcelFileDescriptor;
import android.os.SystemClock;
import android.provider.MediaStore;
import android.util.Log;

import java.io.IOException;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/** Nimmt den ganzen Bildschirm samt Blickpunkten als MP4 auf (ohne Ton). */
final class ScreenRecorder {
    final long startedAt = SystemClock.elapsedRealtime();
    private final Context ctx; private final MediaProjection projection;
    private MediaRecorder rec; private VirtualDisplay display; private Uri uri; private ParcelFileDescriptor fd;

    ScreenRecorder(Context c, int code, Intent data, Runnable onStopped) throws IOException {
        ctx = c;
        projection = c.getSystemService(MediaProjectionManager.class).getMediaProjection(code, data);
        if (projection == null) throw new IOException("keine Freigabe");
        projection.registerCallback(new MediaProjection.Callback() {
            @Override public void onStop() { onStopped.run(); }
        }, new Handler(Looper.getMainLooper()));
        Screen s = new Screen(c);
        try {
            try { prepare(s, 1080); } catch (IOException | RuntimeException e) {
                Log.w("Blickpunkt", "1080p geht nicht, nehme 720p", e); discard(); prepare(s, 720);
            }
            display = projection.createVirtualDisplay("Blickpunkt", vw, vh, s.dpi,
                    DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR, rec.getSurface(), null, null);
            rec.start();
        } catch (IOException | RuntimeException e) {
            if (display != null) display.release();
            discard(); projection.stop(); throw e;
        }
    }

    private int vw, vh;

    private void prepare(Screen s, int shortSide) throws IOException {
        double k = Math.min(1.0, shortSide / (double) Math.min(s.w, s.h));
        vw = (int) (s.w * k) / 2 * 2; vh = (int) (s.h * k) / 2 * 2;
        ContentValues v = new ContentValues();
        v.put(MediaStore.Video.Media.DISPLAY_NAME, "Blick_" + new SimpleDateFormat("yyyy-MM-dd_HH-mm-ss", Locale.US).format(new Date()) + ".mp4");
        v.put(MediaStore.Video.Media.MIME_TYPE, "video/mp4");
        v.put(MediaStore.Video.Media.RELATIVE_PATH, "Movies/Blickpunkt");
        v.put(MediaStore.Video.Media.IS_PENDING, 1);
        uri = ctx.getContentResolver().insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, v);
        if (uri == null) throw new IOException("kein Speicherplatz in der Galerie");
        fd = ctx.getContentResolver().openFileDescriptor(uri, "rw");
        if (fd == null) throw new IOException("Datei nicht beschreibbar");
        rec = new MediaRecorder();
        rec.setVideoSource(MediaRecorder.VideoSource.SURFACE);
        rec.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4);
        rec.setVideoEncoder(MediaRecorder.VideoEncoder.H264);
        rec.setVideoSize(vw, vh); rec.setVideoFrameRate(30);
        rec.setVideoEncodingBitRate(shortSide >= 1080 ? 10_000_000 : 5_000_000);
        rec.setOutputFile(fd.getFileDescriptor());
        rec.prepare();
    }

    private void discard() {
        if (rec != null) { rec.release(); rec = null; }
        closeFd();
        if (uri != null) { ctx.getContentResolver().delete(uri, null, null); uri = null; }
    }
    private void closeFd() { try { if (fd != null) fd.close(); } catch (IOException ignored) { } fd = null; }

    boolean stop() {
        boolean ok = true;
        try { rec.stop(); } catch (RuntimeException e) { ok = false; }
        if (display != null) display.release();
        projection.stop();
        if (!ok) { discard(); return false; }
        rec.release(); rec = null; closeFd();
        ContentValues v = new ContentValues(); v.put(MediaStore.Video.Media.IS_PENDING, 0);
        ctx.getContentResolver().update(uri, v, null, null);
        return true;
    }
}
