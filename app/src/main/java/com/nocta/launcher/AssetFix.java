package com.nocta.launcher;

import android.app.Activity;
import android.content.res.AssetManager;
import android.content.res.Resources;

import java.io.InputStream;
import java.lang.reflect.Field;
import java.lang.reflect.Method;

/**
 * Pastikan AssetManager milik activity game bisa membaca assets APK Minecraft.
 * 1) addAssetPath ke AssetManager activity.  2) kalau file contoh tetap tidak terbaca,
 * ganti Resources activity dengan yang berisi launcher + APK game + texture pack.
 */
public class AssetFix {
    static final String PROBE = "images/terrain-atlas.tga";

    public static String apply(Activity a) {
        StringBuilder sb = new StringBuilder();
        try {
            int ck = GameInjector.addAssets(a, a.getAssets());
            sb.append("addAssetPath cookie=").append(ck);
        } catch (Throwable t) { sb.append("addAssetPath gagal: ").append(t); }

        boolean ok = probe(a.getAssets());
        sb.append("; probe=").append(ok);
        if (!ok) {
            try {
                replaceResources(a);
                ok = probe(a.getAssets());
                sb.append("; fallback Resources probe=").append(ok);
            } catch (Throwable t) { sb.append("; fallback gagal: ").append(t); }
        }
        return sb.toString();
    }

    static boolean probe(AssetManager am) {
        try (InputStream in = am.open(PROBE)) { return in.read() >= 0; }
        catch (Throwable t) { return false; }
    }

    static void replaceResources(Activity a) throws Exception {
        AssetManager am = AssetManager.class.getDeclaredConstructor().newInstance();
        Method add = AssetManager.class.getDeclaredMethod("addAssetPath", String.class);
        add.setAccessible(true);
        add.invoke(am, a.getApplicationInfo().sourceDir); // resource launcher sendiri
        GameInjector.addAssets(a, am);                      // APK game + texture pack
        Resources old = a.getResources();
        Resources res = new Resources(am, old.getDisplayMetrics(), old.getConfiguration());
        Field f = Class.forName("android.view.ContextThemeWrapper").getDeclaredField("mResources");
        f.setAccessible(true);
        f.set(a, res);
    }
}
