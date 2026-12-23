package de.piinteractives.eyetracker;

import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.graphics.drawable.GradientDrawable;
import android.hardware.input.InputManager;
import android.os.Build;
import android.os.SystemClock;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.WindowManager;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Zwei Fenster ueber allen Apps: die Punkte (laesst Beruehrungen durch) und eine kleine Bedienleiste. */
final class Overlay implements GazeHub.Listener {
    private final GazeService svc; private final WindowManager wm;
    private final GazeView gaze; private final Learner learner; private final LinearLayout bar; private final TextView status;
    private final ImageView rec, eye; private final View[] buttons;
    private final WindowManager.LayoutParams gp, bp;
    private double dark, backlit; private boolean open = true; private long lastFace = SystemClock.uptimeMillis();

    Overlay(GazeService s) {
        svc = s; wm = s.getSystemService(WindowManager.class);
        gaze = new GazeView(s); learner = new Learner(s, gaze);
        gp = params(WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE);
        gp.gravity = Gravity.TOP | Gravity.START;
        // Ab Android 12 gehen Beruehrungen nur durch, wenn das Fenster leicht durchsichtig ist
        gp.alpha = Build.VERSION.SDK_INT >= 31
                ? Math.min(0.8f, s.getSystemService(InputManager.class).getMaximumObscuringOpacityForTouch()) : 1f;
        size();
        wm.addView(gaze, gp);

        bar = new LinearLayout(s); bar.setGravity(Gravity.CENTER_VERTICAL);
        GradientDrawable bg = new GradientDrawable(); bg.setColor(0xF01B2129); bg.setCornerRadius(dp(26)); bg.setStroke(dp(1), 0xFF39424E);
        bar.setBackground(bg); bar.setPadding(dp(6), 0, dp(6), 0);
        status = new TextView(s); status.setTextColor(Color.WHITE); status.setTextSize(13);
        status.setGravity(Gravity.CENTER); status.setPadding(dp(10), 0, dp(8), 0); status.setMinHeight(dp(44));
        bar.addView(status);
        rec = button(R.drawable.ic_rec, "Aufnahme starten oder stoppen", () -> {
            if (svc.recording()) svc.stopRecording(); else launch(RecordPermissionActivity.class);
        });
        eye = button(R.drawable.ic_eye, "Punkte ein- oder ausblenden", this::toggle);
        View clear = button(R.drawable.ic_clear, "Punkte löschen", gaze::clear);
        View cal = button(R.drawable.ic_target, "Nachjustieren", () -> svc.startActivity(new Intent(svc, CalibrationActivity.class)
                .putExtra("quick", svc.calibrated()).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)));
        View close = button(R.drawable.ic_close, "Beenden", svc::shutdown);
        buttons = new View[]{rec, eye, clear, cal, close};
        bp = params(0); bp.width = bp.height = WindowManager.LayoutParams.WRAP_CONTENT;
        bp.gravity = Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL; bp.y = dp(84);
        drag(); wm.addView(bar, bp);
        recordingChanged(); GazeHub.add(this);
    }

    private WindowManager.LayoutParams params(int extra) {
        WindowManager.LayoutParams p = new WindowManager.LayoutParams(WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                        | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS | extra, PixelFormat.TRANSLUCENT);
        p.layoutInDisplayCutoutMode = Build.VERSION.SDK_INT >= 30
                ? WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
                : WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
        return p;
    }
    private void size() { Screen s = new Screen(svc); gp.width = s.w; gp.height = s.h; }
    private int dp(float v) { return Math.round(v * svc.getResources().getDisplayMetrics().density); }

    private ImageView button(int icon, String label, Runnable r) {
        ImageView v = new ImageView(svc); v.setImageResource(icon); v.setContentDescription(label);
        v.setPadding(dp(10), dp(10), dp(10), dp(10)); v.setOnClickListener(x -> r.run());
        bar.addView(v, new LinearLayout.LayoutParams(dp(44), dp(44)));
        return v;
    }
    private void launch(Class<?> c) { svc.startActivity(new Intent(svc, c).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); }

    private void toggle() {
        boolean on = gaze.toggle();
        eye.setImageResource(on ? R.drawable.ic_eye : R.drawable.ic_eye_off);
    }

    private void expand(boolean on) { open = on; for (View b : buttons) b.setVisibility(on ? View.VISIBLE : View.GONE); }

    /** Am Status-Text ziehen verschiebt die Leiste, antippen klappt sie ein und aus. */
    private void drag() {
        int slop = ViewConfiguration.get(svc).getScaledTouchSlop();
        status.setOnTouchListener(new View.OnTouchListener() {
            float x, y; int sx, sy; boolean moved;
            @Override public boolean onTouch(View v, MotionEvent e) {
                switch (e.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN: x = e.getRawX(); y = e.getRawY(); sx = bp.x; sy = bp.y; moved = false; return true;
                    case MotionEvent.ACTION_MOVE:
                        if (Math.hypot(e.getRawX() - x, e.getRawY() - y) > slop) moved = true;
                        if (moved) {
                            Screen s = new Screen(svc);
                            int mx = Math.max(0, (s.w - bar.getWidth()) / 2), my = Math.max(0, s.h - bar.getHeight() - dp(24));
                            bp.x = Math.max(-mx, Math.min(mx, sx + Math.round(e.getRawX() - x)));
                            bp.y = Math.max(0, Math.min(my, sy - Math.round(e.getRawY() - y)));
                            wm.updateViewLayout(bar, bp);
                        }
                        return true;
                    case MotionEvent.ACTION_UP: if (!moved) expand(!open); return true;
                    default: return true;
                }
            }
        });
    }

    void resize() { size(); wm.updateViewLayout(gaze, gp); gaze.clear(); bp.x = 0; bp.y = dp(84); wm.updateViewLayout(bar, bp); }
    void settingsChanged() { gaze.settingsChanged(); learner.settingsChanged(); }
    void beforeRotate() { learner.newSession(); }
    void recordingChanged() {
        rec.setImageResource(svc.recording() ? R.drawable.ic_stop : R.drawable.ic_rec);
        if (svc.recording()) { gaze.clear(); expand(false); } else expand(true); // im Video soll die Leiste klein sein
    }

    @Override public void onFrame(GazeHub.Frame f) {
        long now = SystemClock.uptimeMillis();
        if (f.features != null) {
            lastFace = now; double l = f.features.light;
            dark += 0.03 * ((l < 38 ? 1 : 0) - dark); backlit += 0.03 * ((f.sceneLight > 0 && l < 75 && f.sceneLight > 1.8 * l ? 1 : 0) - backlit);
        }
        String s; int c = Color.WHITE;
        if (GazeHub.cameraError != null) { s = "Kamera-Fehler"; c = 0xFFFFB199; }
        else if (now - lastFace > 700) { s = "Kein Gesicht"; c = 0xFFFFB199; }
        else if (!svc.calibrated()) { s = "Erst kalibrieren"; c = 0xFFFFD37A; }
        else if (svc.recording()) { long t = (SystemClock.elapsedRealtime() - svc.recordingSince()) / 1000; s = String.format(java.util.Locale.US, "● %d:%02d", t / 60, t % 60); c = 0xFFFF7A6B; }
        else if (learner.newPlace()) { s = "Neue Umgebung"; c = 0xFF9CC2FF; }
        else if (dark > 0.6) { s = "Zu dunkel"; c = 0xFFFFD37A; }
        else if (backlit > 0.6) { s = "Gegenlicht"; c = 0xFFFFD37A; }
        else s = learner.accepted > 0 ? "Aktiv, +" + learner.accepted + " gelernt" : "Blick aktiv";
        if (!s.contentEquals(status.getText())) { status.setText(s); status.setTextColor(c); }
        svc.updateHere();
        if (f.newPlace) { svc.placeChanged(); learner.placeChanged(); }
        if (!learner.showing()) gaze.onFrame(f); else gaze.tick(f.t);
        learner.onFrame(f, !svc.recording() && svc.calibrated()); // im Video sollen keine Lernpunkte auftauchen
    }

    void remove() { learner.stop(); GazeHub.remove(this); wm.removeView(gaze); wm.removeView(bar); }
}
