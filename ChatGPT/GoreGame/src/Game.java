package de.goregame.city;

import android.app.Activity;
import android.os.Bundle;
import android.view.View;
import android.view.Gravity;
import android.widget.Button;
import android.util.Log;
import android.view.WindowManager;
import android.webkit.*;
import java.io.IOException;

public final class Game extends Activity {
    private WebView view;
    private static final String ORIGIN = "https://game.invalid/";

    // A single, offline origin for fonts, scripts and local saves. No JS bridge.
    private final class Assets extends WebViewClient {
        @Override public boolean shouldOverrideUrlLoading(WebView w, WebResourceRequest request) {
            return true;
        }
        @Override public boolean onRenderProcessGone(WebView w, RenderProcessGoneDetail detail) {
            if (w != view) return true;
            view = null;
            Button retry = new Button(Game.this);
            retry.setGravity(Gravity.CENTER);
            retry.setBackgroundColor(0xff171126);
            retry.setTextColor(0xffffda35);
            retry.setText("Android WebView wurde beendet. Tippe hier, um GoreGame neu zu starten.");
            retry.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { loadGame(); }
            });
            setContentView(retry);
            w.destroy();
            return true;
        }
        @Override public void onPageFinished(WebView w, String url) {
            if (url.equals(ORIGIN + "index.html")) {
                w.evaluateJavascript("typeof window.gameBack === 'function'",
                    new ValueCallback<String>() {
                        @Override public void onReceiveValue(String ok) {
                            Log.i("GoreGame", "Game scripts ready = " + ok);
                        }
                    });
            }
        }
        @Override public WebResourceResponse shouldInterceptRequest(WebView w, WebResourceRequest request) {
            String url = request.getUrl().toString();
            if (url.startsWith(ORIGIN)) {
                String name = url.substring(ORIGIN.length());
                if (name.matches("[A-Za-z0-9_-]+[.][a-z]+")) {
                    String mime = name.endsWith(".js") ? "application/javascript" :
                        name.endsWith(".css") ? "text/css" : name.endsWith(".svg") ? "image/svg+xml" :
                        name.endsWith(".ttf") ? "font/ttf" : "text/html";
                    try {
                        return new WebResourceResponse(mime, name.endsWith(".ttf") ? null : "UTF-8",
                            getAssets().open(name));
                    } catch (IOException missing) { /* Return an empty response below. */ }
                }
            }
            return new WebResourceResponse("text/plain", "UTF-8", null);
        }
    }

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        loadGame();
    }
    private void loadGame() {
        view = new WebView(this);
        view.setBackgroundColor(0xff171126);
        WebSettings settings = view.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setAllowFileAccess(false);
        settings.setAllowContentAccess(false);
        settings.setBlockNetworkLoads(true);
        view.setWebViewClient(new Assets());
        setContentView(view);
        view.loadUrl(ORIGIN + "index.html");
    }
    @Override public void onWindowFocusChanged(boolean focus) {
        super.onWindowFocusChanged(focus);
        if (focus) getWindow().getDecorView().setSystemUiVisibility(
            View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY | View.SYSTEM_UI_FLAG_FULLSCREEN |
            View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_LAYOUT_STABLE |
            View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN);
    }
    @Override public void onBackPressed() {
        if (view == null) { finish(); return; }
        view.evaluateJavascript("window.gameBack && gameBack()", new ValueCallback<String>() {
            @Override public void onReceiveValue(String handled) {
                if (!"true".equals(handled)) finish();
            }
        });
    }
    @Override protected void onPause() {
        if (view != null) {
            view.evaluateJavascript("window.pauseGame && pauseGame()", null);
            view.onPause();
        }
        super.onPause();
    }
    @Override protected void onResume() {
        super.onResume();
        if (view != null) view.onResume();
    }
    @Override protected void onDestroy() {
        if (view != null) view.destroy();
        super.onDestroy();
    }
}
