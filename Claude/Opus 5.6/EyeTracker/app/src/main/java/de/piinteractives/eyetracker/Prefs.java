package de.piinteractives.eyetracker;

import android.content.Context;
import android.content.SharedPreferences;

import de.piinteractives.eyetracker.core.GazeModel;
import de.piinteractives.eyetracker.core.LocalOffset;
import de.piinteractives.eyetracker.core.Place;

final class Prefs {
    static final int POINTS = 0, FIXATIONS = 1, HEAT = 2;
    private final SharedPreferences p;
    Prefs(Context c) { p = c.getSharedPreferences("app", Context.MODE_PRIVATE); }

    int mode() { return p.getInt("mode", POINTS); }
    void mode(int m) { p.edit().putInt("mode", m).apply(); }
    /** Sekunden, die Punkte sichtbar bleiben; 0 = fuer immer. */
    int keep() { return p.getInt("keep", 10); }
    void keep(int s) { p.edit().putInt("keep", s).apply(); }
    /** Sekunden zwischen zwei Lernpunkten; 0 = aus. */
    int learnEvery() { return p.getInt("learn", 15); }
    void learnEvery(int s) { p.edit().putInt("learn", s).apply(); }

    /** Hochformat und die beiden Querformate haben getrennte Daten. */
    static int slot(int rotation) { return rotation == 2 ? 0 : rotation; }
    GazeModel model(int rotation) { String s = p.getString("model" + slot(rotation), null); return s == null ? null : GazeModel.load(s); }
    void model(int rotation, GazeModel m) { p.edit().putString("model" + slot(rotation), m == null ? null : m.save()).apply(); }
    Place.Memory memory(int rotation) { return Place.Memory.load(p.getString("orte" + slot(rotation), null)); }
    void memory(int rotation, Place.Memory m) { p.edit().putString("orte" + slot(rotation), m.save()).apply(); }
    LocalOffset local(int rotation) { return LocalOffset.load(p.getString("hier" + slot(rotation), null)); }
    void local(int rotation, LocalOffset l) { p.edit().putString("hier" + slot(rotation), l.save()).apply(); }
    boolean dirty(int rotation) { return p.getBoolean("neu" + slot(rotation), false); }
    void dirty(int rotation, boolean d) { p.edit().putBoolean("neu" + slot(rotation), d).apply(); }
}
