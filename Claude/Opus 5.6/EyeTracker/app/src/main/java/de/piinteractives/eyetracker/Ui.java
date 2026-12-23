package de.piinteractives.eyetracker;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.TextView;

final class Ui {
    static final int INK = 0xFFF2EEE6, MUTED = 0xFFAEB6C0, CARD = 0xFF1B2129, LINE = 0xFF39424E, ACCENT = 0xFFFF6B4A,
            GOOD = 0xFF5FD3A5, WARN = 0xFFFFC46B, DARK = 0xFF12161C;
    private Ui() { }
    static int dp(Context c, float v) { return Math.round(v * c.getResources().getDisplayMetrics().density); }

    static LinearLayout column(Context c) {
        LinearLayout l = new LinearLayout(c); l.setOrientation(LinearLayout.VERTICAL); l.setPadding(dp(c, 24), dp(c, 16), dp(c, 24), dp(c, 16)); return l;
    }
    static TextView text(Context c, String s, float size, boolean bold, int color) {
        TextView t = new TextView(c); t.setText(s); t.setTextSize(size); t.setTextColor(color); t.setLineSpacing(0, 1.15f);
        if (bold) t.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        t.setPadding(0, 0, 0, dp(c, 10)); return t;
    }
    static GradientDrawable box(Context c, int fill, int line, float r) {
        GradientDrawable g = new GradientDrawable(); g.setColor(fill); g.setCornerRadius(dp(c, r)); if (line != 0) g.setStroke(dp(c, 1), line); return g;
    }
    static TextView button(Context c, String s, boolean primary, Runnable r) {
        TextView t = text(c, s, 17, true, primary ? DARK : INK); t.setGravity(Gravity.CENTER); t.setPadding(dp(c, 16), 0, dp(c, 16), 0);
        t.setMinHeight(dp(c, 54)); t.setClickable(true); t.setFocusable(true);
        t.setBackground(new RippleDrawable(ColorStateList.valueOf(0x33FFFFFF), box(c, primary ? ACCENT : CARD, primary ? 0 : LINE, 16), null));
        t.setOnClickListener(v -> r.run());
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2); p.topMargin = dp(c, 10); t.setLayoutParams(p); return t;
    }
}
