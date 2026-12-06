package net.nocta.launcher;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.view.View;
import android.webkit.JavascriptInterface;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.widget.Toast;

public class MainActivity extends Activity {
    private static final String PKG = "net.zhuoweizhang.mcpelauncher.pro";
    private static final int PICK_IMG = 7, PICK_SCRIPT = 11, PICK_TEX = 12;
    private WebView web;
    private ValueCallback<Uri[]> chooser;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        web = new WebView(this);
        web.setBackgroundColor(Color.parseColor("#050408"));
        setContentView(web);
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        web.addJavascriptInterface(new Bridge(), "Nocta");
        web.setWebChromeClient(new WebChromeClient() {
            @Override
            public boolean onShowFileChooser(WebView v, ValueCallback<Uri[]> cb, FileChooserParams p) {
                if (chooser != null) chooser.onReceiveValue(null);
                chooser = cb;
                Intent i = new Intent(Intent.ACTION_GET_CONTENT);
                i.addCategory(Intent.CATEGORY_OPENABLE);
                i.setType("image/*");
                try {
                    startActivityForResult(i, PICK_IMG);
                } catch (Exception e) {
                    chooser = null;
                    return false;
                }
                return true;
            }
        });
        web.loadUrl("file:///android_asset/lobby.html");
    }

    @Override
    protected void onActivityResult(int req, int res, Intent d) {
        Uri u = (res == RESULT_OK && d != null) ? d.getData() : null;
        if (req == PICK_IMG) {
            if (chooser != null) {
                chooser.onReceiveValue(u == null ? null : new Uri[]{u});
                chooser = null;
            }
        } else if (u != null && req == PICK_SCRIPT) {
            sendToGame("net.zhuoweizhang.mcpelauncher.action.IMPORT_SCRIPT", u);
        } else if (u != null && req == PICK_TEX) {
            sendToGame("net.zhuoweizhang.mcpelauncher.action.SET_TEXTUREPACK", u);
        }
    }

    private void sendToGame(String action, Uri u) {
        try {
            Intent i = new Intent(action);
            i.setPackage(PKG);
            i.setData(u);
            i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivity(i);
        } catch (Exception e) {
            toast("BlockLauncher menolak file ini: " + e.getMessage());
        }
    }

    private void launchGame() {
        Intent i = getPackageManager().getLaunchIntentForPackage(PKG);
        if (i == null) {
            toast("BlockLauncher belum terpasang");
            return;
        }
        startActivity(i);
    }

    private void pick(int code) {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("*/*");
        startActivityForResult(i, code);
    }

    private void toast(String t) {
        Toast.makeText(this, t, Toast.LENGTH_LONG).show();
    }

    @Override
    public void onWindowFocusChanged(boolean f) {
        super.onWindowFocusChanged(f);
        if (f) getWindow().getDecorView().setSystemUiVisibility(
            View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
            | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY | View.SYSTEM_UI_FLAG_LAYOUT_STABLE);
    }

    private class Bridge {
        @JavascriptInterface
        public void open(final String key) {
            runOnUiThread(new Runnable() {
                public void run() {
                    if ("scripts".equals(key)) pick(PICK_SCRIPT);
                    else if ("textures".equals(key)) pick(PICK_TEX);
                    else launchGame();
                }
            });
        }
    }
}
