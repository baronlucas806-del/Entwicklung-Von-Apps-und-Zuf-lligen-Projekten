package de.piinteractives.eyetracker;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.MediaStore;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.Locale;

import de.piinteractives.eyetracker.core.GazeModel;

public final class MainActivity extends Activity {
    private LinearLayout page; private Prefs prefs;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        prefs = new Prefs(this);
        ScrollView s = new ScrollView(this); page = Ui.column(this); s.addView(page); setContentView(s);
    }
    @Override protected void onResume() { super.onResume(); build(); }
    @Override public void onRequestPermissionsResult(int r, String[] p, int[] g) {
        super.onRequestPermissionsResult(r, p, g);
        if (r == 1 && !camera() && !shouldShowRequestPermissionRationale(Manifest.permission.CAMERA)) appSettings();
        build();
    }

    private boolean camera() { return checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED; }
    private boolean overlay() { return Settings.canDrawOverlays(this); }
    private void appSettings() { startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + getPackageName()))); }

    private void build() {
        page.removeAllViews();
        GazeModel m = prefs.model(new Screen(this).rotation);
        boolean ready = camera() && overlay() && m != null;
        boolean running = GazeHub.service != null && GazeHub.service.overlayRunning();
        TextView t = Ui.text(this, "Blickpunkt", 32, true, Ui.INK); t.setPadding(0, Ui.dp(this, 14), 0, Ui.dp(this, 2)); page.addView(t);
        page.addView(Ui.text(this, "Zeigt live auf dem Bildschirm, wo deine Augen gerade hinschauen.", 16, false, Ui.MUTED));

        step(camera(), "Kamera erlauben", "Die Frontkamera beobachtet deine Augen.", () -> requestPermissions(Build.VERSION.SDK_INT >= 33
                ? new String[]{Manifest.permission.CAMERA, Manifest.permission.POST_NOTIFICATIONS} : new String[]{Manifest.permission.CAMERA}, 1));
        step(overlay(), "Über anderen Apps anzeigen", "Damit die Punkte überall zu sehen sind. Schalte in der Liste „Blickpunkt“ ein.", () -> {
            try { startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + getPackageName()))); }
            catch (RuntimeException e) { appSettings(); }
        });
        if (!overlay() && Build.VERSION.SDK_INT >= 33) {
            TextView h = Ui.text(this, "Schalter ausgegraut? Hier tippen, dann oben rechts auf die drei Punkte und „Eingeschränkte Einstellungen zulassen“.", 14, false, Ui.WARN);
            h.setPadding(Ui.dp(this, 4), Ui.dp(this, 10), 0, 0); h.setMinHeight(Ui.dp(this, 48)); h.setOnClickListener(v -> appSettings()); page.addView(h);
        }
        step(m != null, "Kalibrieren", m == null ? "Punkten, Bildern und kleinen Filmen folgen, dann kennt die App deine Augen. 6 Minuten sind ideal."
                : String.format(Locale.GERMANY, "Genau auf etwa %.2f cm. Antippen für eine neue Kalibrierung.", m.errorCm), () -> {
            if (!camera()) { Toast.makeText(this, "Erlaube zuerst die Kamera.", Toast.LENGTH_SHORT).show(); return; }
            startActivity(new Intent(this, CalibrationActivity.class));
        });

        label("Anzeige");
        choice(new String[]{"Punkte", "Fixationen", "Wärmekarte"}, new int[]{Prefs.POINTS, Prefs.FIXATIONS, Prefs.HEAT}, prefs.mode(), v -> prefs.mode(v));
        label("Sichtbar bleiben");
        choice(new String[]{"3 Sek.", "10 Sek.", "Immer"}, new int[]{3, 10, 0}, prefs.keep(), v -> prefs.keep(v));

        View go = Ui.button(this, running ? "Beenden" : "Starten", true, () -> {
            if (running) { GazeHub.service.shutdown(); page.postDelayed(this::build, 200); }
            else if (ready) { GazeService.start(this, GazeService.SHOW); page.postDelayed(this::build, 400); }
            else Toast.makeText(this, "Mach zuerst die drei Schritte oben.", Toast.LENGTH_SHORT).show();
        });
        ((LinearLayout.LayoutParams) go.getLayoutParams()).topMargin = Ui.dp(this, 26);
        go.setAlpha(ready || running ? 1 : .4f); page.addView(go);
        page.addView(Ui.button(this, "Aufnahmen ansehen", false, () -> {
            try { startActivity(new Intent(Intent.ACTION_VIEW).setType("vnd.android.cursor.dir/video").setData(MediaStore.Video.Media.EXTERNAL_CONTENT_URI)); }
            catch (RuntimeException e) { Toast.makeText(this, "Öffne die Galerie, Ordner Blickpunkt.", Toast.LENGTH_LONG).show(); }
        }));
        TextView f = Ui.text(this, "Nach dem Start schwebt unten eine kleine Leiste. Der rote Knopf nimmt den Bildschirm samt Punkten auf. "
                + "Mit dem Fadenkreuz justierst du nach, wenn die Punkte versetzt sind.\n\nAlles wird auf dem Handy berechnet. Die App hat keinen Internetzugriff.", 14, false, Ui.MUTED);
        f.setPadding(0, Ui.dp(this, 18), 0, Ui.dp(this, 24)); page.addView(f);
    }

    private void step(boolean done, String title, String sub, Runnable r) {
        LinearLayout row = new LinearLayout(this); row.setGravity(Gravity.CENTER_VERTICAL); int q = Ui.dp(this, 16); row.setPadding(q, Ui.dp(this, 14), q, Ui.dp(this, 14));
        row.setBackground(Ui.box(this, Ui.CARD, done ? 0 : Ui.LINE, 16));
        LinearLayout tx = new LinearLayout(this); tx.setOrientation(LinearLayout.VERTICAL);
        TextView a = Ui.text(this, title, 17, true, Ui.INK), b = Ui.text(this, sub, 14, false, Ui.MUTED); a.setPadding(0, 0, 0, Ui.dp(this, 2)); b.setPadding(0, 0, 0, 0);
        tx.addView(a); tx.addView(b); row.addView(tx, new LinearLayout.LayoutParams(0, -2, 1));
        TextView s = Ui.text(this, done ? "Fertig" : "Öffnen", 14, true, done ? Ui.GOOD : Ui.ACCENT); s.setPadding(Ui.dp(this, 12), 0, 0, 0); row.addView(s);
        row.setOnClickListener(v -> r.run());
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2); p.topMargin = Ui.dp(this, 10); page.addView(row, p);
    }

    private void label(String s) { TextView t = Ui.text(this, s, 14, true, Ui.MUTED); t.setPadding(0, Ui.dp(this, 22), 0, Ui.dp(this, 8)); page.addView(t); }

    private interface Pick { void set(int v); }
    private void choice(String[] names, int[] vals, int cur, Pick pick) {
        LinearLayout row = new LinearLayout(this); row.setBackground(Ui.box(this, Ui.CARD, 0, 14)); int g = Ui.dp(this, 4); row.setPadding(g, g, g, g);
        for (int i = 0; i < names.length; i++) {
            boolean on = vals[i] == cur; int v = vals[i];
            TextView t = Ui.text(this, names[i], 15, on, on ? Ui.DARK : Ui.INK); t.setGravity(Gravity.CENTER); t.setPadding(0, 0, 0, 0); t.setMinHeight(Ui.dp(this, 44));
            if (on) t.setBackground(Ui.box(this, Ui.INK, 0, 11));
            t.setSelected(on);
            t.setOnClickListener(x -> { pick.set(v); if (GazeHub.service != null) GazeHub.service.settingsChanged(); build(); });
            row.addView(t, new LinearLayout.LayoutParams(0, -2, 1));
        }
        page.addView(row);
    }
}
