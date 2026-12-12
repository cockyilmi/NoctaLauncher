package com.nocta.launcher;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Context;
import android.os.Bundle;
import android.os.PersistableBundle;

import java.lang.reflect.Field;

/** Android < 10: tidak ada onActivityPreCreated, jadi sisipkan assets lewat Instrumentation sebelum onCreate. */
public class AssetHook extends Instrumentation {
    final Instrumentation base;
    final Context ctx;

    AssetHook(Instrumentation b, Context c) { base = b; ctx = c; }

    static void install(Context c) throws Exception {
        Class<?> at = Class.forName("android.app.ActivityThread");
        Object thread = at.getDeclaredMethod("currentActivityThread").invoke(null);
        Field f = at.getDeclaredField("mInstrumentation");
        f.setAccessible(true);
        Instrumentation cur = (Instrumentation) f.get(thread);
        if (cur instanceof AssetHook) return;
        f.set(thread, new AssetHook(cur, c));
    }

    void prep(Activity a) {
        if (!a.getClass().getName().equals("com.mojang.minecraftpe.MainActivity")) return;
        try {
            int ck = GameInjector.addAssets(ctx, a.getAssets());
            CrashLog.boot(ctx, "(hook) addAssetPath cookie=" + ck, false);
        } catch (Throwable t) { CrashLog.boot(ctx, "(hook) addAssetPath gagal: " + t, false); }
    }

    @Override public void callActivityOnCreate(Activity a, Bundle b) { prep(a); base.callActivityOnCreate(a, b); }
    @Override public void callActivityOnCreate(Activity a, Bundle b, PersistableBundle p) { prep(a); base.callActivityOnCreate(a, b, p); }
}
