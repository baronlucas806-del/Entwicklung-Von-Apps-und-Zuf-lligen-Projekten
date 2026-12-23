package de.piinteractives.eyetracker;

import android.app.Activity;
import android.content.Intent;
import android.media.projection.MediaProjectionConfig;
import android.media.projection.MediaProjectionManager;
import android.os.Build;
import android.os.Bundle;

import androidx.core.content.ContextCompat;

/** Unsichtbar: holt nur Androids Erlaubnis fuer die Bildschirmaufnahme. */
public final class RecordPermissionActivity extends Activity {
    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        if (b != null) return;
        MediaProjectionManager m = getSystemService(MediaProjectionManager.class);
        Intent i = Build.VERSION.SDK_INT >= 34
                ? m.createScreenCaptureIntent(MediaProjectionConfig.createConfigForDefaultDisplay())
                : m.createScreenCaptureIntent();
        startActivityForResult(i, 1);
    }

    @Override protected void onActivityResult(int req, int code, Intent data) {
        super.onActivityResult(req, code, data);
        if (code == RESULT_OK && data != null)
            ContextCompat.startForegroundService(this, new Intent(this, GazeService.class).setAction(GazeService.RECORD)
                    .putExtra("code", code).putExtra("data", data));
        finish();
    }
}
