package com.nocta.launcher;

import android.app.Activity;
import android.app.Application;
import android.content.Context;
import android.os.Bundle;
import android.util.Log;

public class NoctaApp extends Application {
    static final String TAG = "Nocta";
    public static final String BUILD = "1.0 (10)";

    @Override
    protected void attachBaseContext(Context base) {
        super.attachBaseContext(base);
        // Harus di sini: sebelum activity apa pun dibuat
        CrashLog.install(this);
        if (!isGameProcess()) return;
        try {
            GameInjector.inject(this);
        } catch (Throwable t) {
            Log.e(TAG, "inject gagal", t);
            CrashLog.write(this, "inject gagal", t);
        }
    }

    static boolean isGameProcess() {
        try (java.io.BufferedReader r = new java.io.BufferedReader(new java.io.FileReader("/proc/self/cmdline"))) {
            String n = r.readLine();
            return n != null && n.trim().endsWith(":game");
        } catch (Exception e) { return false; }
    }

    @Override
    public void onCreate() {
        super.onCreate();
        CrashLog.boot(this, "Application.onCreate proses " + (isGameProcess() ? "game" : "launcher"), !isGameProcess());
        registerActivityLifecycleCallbacks(new ActivityLifecycleCallbacks() {
            // Dipanggil setelah onCreate() activity game selesai (libminecraftpe sudah ke-load)
            @Override public void onActivityCreated(Activity a, Bundle b) {
                if (a.getClass().getName().equals("com.mojang.minecraftpe.MainActivity")) {
                    CrashLog.boot(a, "MainActivity onCreate selesai", false);
                    ModManager.onGameCreated(a);
                }
            }
            @Override public void onActivityPreCreated(Activity a, Bundle b) {
                if (a.getClass().getName().equals("com.mojang.minecraftpe.MainActivity")) {
                    try {
                        int cookie = GameInjector.addAssets(a, a.getAssets());
                        CrashLog.boot(a, "addAssetPath activity cookie=" + cookie, false);
                    } catch (Throwable e) { CrashLog.boot(a, "addAssetPath gagal: " + e, false); }
                    try {
                        String[] l = a.getAssets().list("");
                        String t = java.util.Arrays.toString(l);
                        CrashLog.boot(a, "assets root (" + (l == null ? 0 : l.length) + "): "
                                + (t.length() > 200 ? t.substring(0, 200) : t), false);
                    } catch (Throwable e) { CrashLog.boot(a, "assets error: " + e, false); }
                }
            }
            @Override public void onActivityStarted(Activity a) {}
            @Override public void onActivityResumed(Activity a) {
                if (a.getClass().getName().equals("com.mojang.minecraftpe.MainActivity"))
                    CrashLog.boot(a, "MainActivity resumed", false);
            }
            @Override public void onActivityPaused(Activity a) {}
            @Override public void onActivityStopped(Activity a) {}
            @Override public void onActivitySaveInstanceState(Activity a, Bundle b) {}
            @Override public void onActivityDestroyed(Activity a) {
                if (a.getClass().getName().equals("com.mojang.minecraftpe.MainActivity")) {
                    CrashLog.boot(a, "MainActivity destroyed (finishing=" + a.isFinishing() + ")", false);
                    ModManager.onGameDestroyed();
                    // Keluar normal: matikan proses :game supaya main berikutnya mulai bersih
                    // (status native Minecraft tidak aman dipakai ulang) dan mod on/off terbaca ulang
                    if (a.isFinishing()) {
                        new android.os.Handler(android.os.Looper.getMainLooper())
                                .postDelayed(() -> System.exit(0), 400);
                    }
                }
            }
        });
    }
}
