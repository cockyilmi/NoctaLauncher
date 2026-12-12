package com.nocta.launcher;

import android.app.Activity;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.widget.Toast;

import org.mozilla.javascript.Context;
import org.mozilla.javascript.Function;
import org.mozilla.javascript.ScriptableObject;

import java.io.File;
import java.io.FileReader;
import java.util.ArrayList;
import java.util.List;

/**
 * Struktur folder (getExternalFilesDir/mods):
 *   scripts/*.js   -> script JS (Rhino)
 *   native/*.so    -> mod native, di-System.load setelah libminecraftpe.so ke-load
 */
public class ModManager {
    static final String TAG = "NoctaMod";
    static Activity game;
    static final Handler ui = new Handler(Looper.getMainLooper());
    static final List<ScriptableObject> scopes = new ArrayList<>();
    static boolean ticking;

    public static File modsDir(android.content.Context c) {
        File d = new File(c.getExternalFilesDir(null), "mods");
        new File(d, "scripts").mkdirs();
        new File(d, "native").mkdirs();
        return d;
    }

    static void onGameCreated(Activity a) {
        game = a;
        File root = modsDir(a);
        loadNative(new File(root, "native"));
        loadScripts(new File(root, "scripts"));
        callAll("onGameStart");
        ticking = true;
        ui.post(tick);
    }

    static void onGameDestroyed() {
        ticking = false;
        callAll("onGameStop");
        scopes.clear();
        game = null;
    }

    static void loadNative(File dir) {
        File[] fs = dir.listFiles((d, n) -> n.endsWith(".so"));
        if (fs == null) return;
        for (File f : fs) {
            try { System.load(f.getAbsolutePath()); Log.i(TAG, "native: " + f.getName()); }
            catch (Throwable t) { Log.e(TAG, "native gagal: " + f.getName(), t); }
        }
    }

    static void loadScripts(File dir) {
        File[] fs = dir.listFiles((d, n) -> n.endsWith(".js"));
        if (fs == null) return;
        for (File f : fs) {
            if (game != null && !ModStore.enabled(game, f.getName())) continue;
            Context cx = Context.enter();
            try {
                cx.setOptimizationLevel(-1); // wajib di Android
                ScriptableObject scope = cx.initStandardObjects();
                ScriptableObject.putProperty(scope, "Nocta", Context.javaToJS(new Api(), scope));
                cx.evaluateReader(scope, new FileReader(f), f.getName(), 1, null);
                scopes.add(scope);
                Log.i(TAG, "script: " + f.getName());
            } catch (Throwable t) {
                Log.e(TAG, "script gagal: " + f.getName(), t);
            } finally { Context.exit(); }
        }
    }

    static void callAll(String fn, Object... args) {
        for (ScriptableObject s : scopes) {
            Context cx = Context.enter();
            try {
                cx.setOptimizationLevel(-1);
                Object f = ScriptableObject.getProperty(s, fn);
                if (f instanceof Function) ((Function) f).call(cx, s, s, args);
            } catch (Throwable t) { Log.e(TAG, fn + " error", t); }
            finally { Context.exit(); }
        }
    }

    static final Runnable tick = new Runnable() {
        @Override public void run() {
            if (!ticking) return;
            callAll("modTick");
            ui.postDelayed(this, 50);
        }
    };

    /** Objek `Nocta` yang bisa dipanggil dari JS. Tambah fungsi lain di sini. */
    public static class Api {
        public void log(String s) { Log.i(TAG, s); }
        public void toast(final String s) {
            ui.post(() -> { if (game != null) Toast.makeText(game, s, Toast.LENGTH_SHORT).show(); });
        }
    }
}
