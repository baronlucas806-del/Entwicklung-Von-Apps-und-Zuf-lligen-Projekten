package de.piinteractives.eyetracker;

import android.content.Context;
import android.hardware.display.DisplayManager;
import android.util.DisplayMetrics;
import android.view.Display;

/** Groesse und Drehung des ganzen Bildschirms, Umrechnung cm <-> Pixel. */
final class Screen {
    final int w, h, rotation, dpi; final double pxPerCmX, pxPerCmY;

    Screen(Context c) {
        Display d = c.getSystemService(DisplayManager.class).getDisplay(Display.DEFAULT_DISPLAY);
        DisplayMetrics m = new DisplayMetrics(); d.getRealMetrics(m);
        w = m.widthPixels; h = m.heightPixels; rotation = d.getRotation(); dpi = m.densityDpi;
        pxPerCmX = (m.xdpi > 60 ? m.xdpi : m.densityDpi) / 2.54;
        pxPerCmY = (m.ydpi > 60 ? m.ydpi : m.densityDpi) / 2.54;
    }
}
