package net.nocta;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.view.View;
import android.view.Window;
import android.webkit.JavascriptInterface;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.widget.Toast;

public class LobbyActivity extends Activity {
    private static final String P = "net.zhuoweizhang.mcpelauncher.";
    private WebView web;
    private ValueCallback<Uri[]> chooser;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        requestWindowFeature(Window.FEATURE_NO_TITLE);
        web = new WebView(this);
        web.setBackgroundColor(Color.parseColor("#050408"));
        setContentView(web);
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setAllowFileAccess(true);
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
                    startActivityForResult(i, 7);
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
        if (req == 7 && chooser != null) {
            Uri[] u = null;
            if (res == RESULT_OK && d != null && d.getData() != null) u = new Uri[]{d.getData()};
            chooser.onReceiveValue(u);
            chooser = null;
        }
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
                    String c;
                    if ("play".equals(key)) c = P + "pro.LauncherProActivity";
                    else if ("scripts".equals(key)) c = P + "ui.ManageScriptsActivity";
                    else if ("textures".equals(key)) c = P + "ui.ManageTexturepacksActivity";
                    else if ("skins".equals(key)) c = P + "ui.ManageSkinsActivity";
                    else if ("patches".equals(key)) c = P + "ui.ManagePatchesActivity";
                    else if ("addons".equals(key)) c = P + "ui.ManageAddonsActivity";
                    else if ("options".equals(key)) c = P + "ui.MainMenuOptionsActivity";
                    else return;
                    try {
                        Intent i = new Intent();
                        i.setClassName(getPackageName(), c);
                        startActivity(i);
                    } catch (Exception e) {
                        Toast.makeText(LobbyActivity.this, "Gagal membuka: " + e, Toast.LENGTH_LONG).show();
                    }
                }
            });
        }
    }
}
