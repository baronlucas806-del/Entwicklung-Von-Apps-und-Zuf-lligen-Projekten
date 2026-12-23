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
                : String.format(Locale.GERMANY, "Genau auf etwa %.2f cm. Antippen, um eine weitere dazuzulernen.", m.errorCm), () -> {
            if (!camera()) { Toast.makeText(this, "Erlaube zuerst die Kamera.", Toast.LENGTH_SHORT).show(); return; }
            startActivity(new Intent(this, CalibrationActivity.class));
        });

        View go = Ui.button(this, running ? "Beenden" : "Starten", true, () -> {
            if (running) { GazeHub.service.shutdown(); page.postDelayed(this::build, 200); }
            else if (ready) { GazeService.start(this, GazeService.SHOW); page.postDelayed(this::build, 400); }
            else Toast.makeText(this, "Mach zuerst die drei Schritte oben.", Toast.LENGTH_SHORT).show();
        });
        ((LinearLayout.LayoutParams) go.getLayoutParams()).topMargin = Ui.dp(this, 16);
        go.setAlpha(ready || running ? 1 : .4f); page.addView(go);

        label("Nebenbei lernen");
        choice(new String[]{"Aus", "5 Sek.", "15 Sek.", "1 Min."}, new int[]{0, 5, 15, 60}, prefs.learnEvery(), v -> prefs.learnEvery(v));
        note("Während die App läuft, taucht ab und zu ein blauer Punkt auf. Schau kurz hin, bis er grün wird. So passt sich die App an Ort und Licht an.");
        label("Gelernt"); learned = Ui.text(this, "…", 16, false, Ui.INK); page.addView(learned); int rot = new Screen(this).rotation;
        Brain.get(this).info(rot, i -> learned.setText(i.sessions.isEmpty() ? "Noch nichts. Fang mit einer Kalibrierung an."
                : (i.full == 1 ? "1 Kalibrierung" : i.full + " Kalibrierungen") + (i.places == 0 ? "" : i.places == 1 ? ", 1 Runde nebenbei" : ", " + i.places + " Runden nebenbei") + ", zusammen " + i.targets + " Punkte"));
        LinearLayout row = new LinearLayout(this); page.addView(row); String[] n = {"Verwalten", "Sichern", "Laden"}; Runnable[] act = {() -> manage(rot),
                () -> pick(new Intent(Intent.ACTION_CREATE_DOCUMENT).setType("application/octet-stream").putExtra(Intent.EXTRA_TITLE, "Blickpunkt_Lerndaten.bin"), 2), () -> pick(new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("*/*"), 3)};
        for (int k = 0; k < 3; k++) { TextView x = Ui.button(this, n[k], false, act[k]); x.setTextSize(15); x.setPadding(0, 0, 0, 0); LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, Ui.dp(this, 48), 1); if (k > 0) lp.leftMargin = Ui.dp(this, 8); row.addView(x, lp); }

        label("Anzeige");
        choice(new String[]{"Punkte", "Fixationen", "Wärmekarte"}, new int[]{Prefs.POINTS, Prefs.FIXATIONS, Prefs.HEAT}, prefs.mode(), v -> prefs.mode(v));
        label("Sichtbar bleiben");
        choice(new String[]{"3 Sek.", "10 Sek.", "Immer"}, new int[]{3, 10, 0}, prefs.keep(), v -> prefs.keep(v));

        page.addView(Ui.button(this, "Aufnahmen ansehen", false, () -> {
            try { startActivity(new Intent(Intent.ACTION_VIEW).setType("vnd.android.cursor.dir/video").setData(MediaStore.Video.Media.EXTERNAL_CONTENT_URI)); }
            catch (RuntimeException e) { Toast.makeText(this, "Öffne die Galerie, Ordner Blickpunkt.", Toast.LENGTH_LONG).show(); }
        }));
        TextView f = Ui.text(this, "Nach dem Start schwebt unten eine kleine Leiste. Der rote Knopf nimmt den Bildschirm samt Punkten auf. "
                + "Mit dem Fadenkreuz justierst du nach, wenn die Punkte versetzt sind.\n\nAlles wird auf dem Handy berechnet. Die App hat keinen Internetzugriff.", 14, false, Ui.MUTED);
        f.setPadding(0, Ui.dp(this, 18), 0, Ui.dp(this, 24)); page.addView(f);
    }

    private TextView learned;
    private void note(String s) { TextView t = Ui.text(this, s, 14, false, Ui.MUTED); t.setPadding(Ui.dp(this, 4), Ui.dp(this, 8), 0, 0); page.addView(t); }
    private void toast(String s) { Toast.makeText(this, s, Toast.LENGTH_LONG).show(); }
    private void pick(Intent i, int code) { try { startActivityForResult(i.addCategory(Intent.CATEGORY_OPENABLE), code); } catch (RuntimeException e) { toast("Dafür fehlt auf dem Handy eine Dateien-App."); } }

    @Override protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data); if (res != RESULT_OK || data == null || data.getData() == null) return;
        try {
            if (req == 2) Brain.get(this).backup(getContentResolver().openOutputStream(data.getData()), ok -> toast(ok ? "Lerndaten gesichert." : "Das Sichern hat nicht geklappt."));
            if (req == 3) { toast("Lade und lerne …"); Brain.get(this).restore(getContentResolver().openInputStream(data.getData()), n -> { toast(n < 0 ? "Das ist keine Blickpunkt-Sicherung." : n == 0 ? "Alles davon war schon da." : n + " Runden geladen."); if (!isDestroyed()) build(); }); }
        } catch (java.io.IOException | RuntimeException e) { toast("Die Datei ließ sich nicht öffnen."); }
    }

    /** Einzelne Kalibrierungen oder alles vergessen. */
    private void manage(int rot) {
        Brain.get(this).info(rot, i -> {
            if (isFinishing()) return; if (i.sessions.isEmpty()) { toast("Es ist noch nichts gespeichert."); return; }
            java.text.DateFormat df = new java.text.SimpleDateFormat("d. MMM, HH:mm", Locale.GERMANY); int n = i.sessions.size(); String[] names = new String[n + 1];
            for (int k = 0; k < n; k++) { de.piinteractives.eyetracker.core.SampleStore.Session s = i.sessions.get(k);
                names[k] = (s.kind == 0 ? "Kalibrierung" : "Nebenbei") + ", " + df.format(new java.util.Date(s.time)) + "\n" + s.targets() + " Punkte" + (Double.isNaN(s.errorCm) ? "" : String.format(Locale.GERMANY, ", %.2f cm", s.errorCm)); }
            names[n] = "Alles vergessen";
            new android.app.AlertDialog.Builder(this).setTitle("Antippen zum Löschen").setNegativeButton("Schließen", null).setItems(names, (d, k) ->
                    new android.app.AlertDialog.Builder(this).setMessage(k == n ? "Wirklich alles Gelernte löschen?" : "Diese Runde löschen?\n\n" + names[k]).setNegativeButton("Behalten", null)
                            .setPositiveButton("Löschen", (a, b) -> { toast("Lerne neu …"); Brain.get(this).forget(rot, k == n ? null : i.sessions.get(k), () -> { if (!isDestroyed()) build(); }); }).show()).show();
        });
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
