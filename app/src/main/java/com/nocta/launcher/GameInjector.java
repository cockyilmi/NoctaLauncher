package com.nocta.launcher;

import android.content.Context;
import android.content.res.AssetManager;
import android.util.Log;

import android.os.Build;

import dalvik.system.DexClassLoader;

import java.io.File;
import java.lang.reflect.Array;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;

/**
 * Gabungin dex + native lib + assets dari APK Minecraft ke classloader/AssetManager app ini,
 * jadi class com.mojang.minecraftpe.MainActivity yang ada di manifest bisa ketemu.
 */
public class GameInjector {

    public static void inject(Context app) throws Exception {
        if (!ApkImporter.isImported(app)) return;

        // Android 9+ blok reflection ke internal ART; buka dulu
        if (Build.VERSION.SDK_INT >= 28) {
            try { exemptHiddenApis(); }
            catch (Throwable t) { CrashLog.write(app, "hidden api bypass gagal", t); }
        }

        File apk = ApkImporter.baseApk(app);
        File lib = ApkImporter.libDir(app);
        File opt = new File(app.getCodeCacheDir(), "mcpe_opt");
        opt.mkdirs();

        ClassLoader base = app.getClassLoader();
        DexClassLoader game = new DexClassLoader(apk.getAbsolutePath(), opt.getAbsolutePath(),
                lib.getAbsolutePath(), base.getParent());

        Object basePL = get(base, "pathList");
        Object gamePL = get(game, "pathList");

        combine(basePL, gamePL, "dexElements");
        try { combine(basePL, gamePL, "nativeLibraryPathElements"); } catch (NoSuchFieldException ignore) {}

        @SuppressWarnings("unchecked")
        List<File> dirs = new ArrayList<>((List<File>) get(basePL, "nativeLibraryDirectories"));
        dirs.add(lib);
        set(basePL, "nativeLibraryDirectories", dirs);

        // assets + resources punya game
        AssetManager am = app.getAssets();
        Method add = AssetManager.class.getDeclaredMethod("addAssetPath", String.class);
        add.setAccessible(true);
        add.invoke(am, apk.getAbsolutePath());

        // Cek hasil: class game harus ketemu
        try {
            Class.forName("com.mojang.minecraftpe.MainActivity", false, app.getClassLoader());
            Log.i(NoctaApp.TAG, "Game ter-inject dari " + apk);
        } catch (Throwable t) {
            CrashLog.write(app, "MainActivity tidak ketemu setelah inject (apk=" + apk.length() + " byte, lib="
                    + java.util.Arrays.toString(lib.list()) + ")", t);
        }
    }

    /** Buka blokir reflection Android 9+ lewat double-reflection ke VMRuntime. */
    private static void exemptHiddenApis() throws Exception {
        Method forName = Class.class.getDeclaredMethod("forName", String.class);
        Method getDeclared = Class.class.getDeclaredMethod("getDeclaredMethod", String.class, Class[].class);
        Class<?> vm = (Class<?>) forName.invoke(null, "dalvik.system.VMRuntime");
        Method getRuntime = (Method) getDeclared.invoke(vm, "getRuntime", null);
        Method setEx = (Method) getDeclared.invoke(vm, "setHiddenApiExemptions", new Class[]{String[].class});
        Object runtime = getRuntime.invoke(null);
        setEx.invoke(runtime, (Object) new String[]{"L"});
    }

    private static void combine(Object basePL, Object gamePL, String name) throws Exception {
        Object a = get(basePL, name), b = get(gamePL, name);
        int la = Array.getLength(a), lb = Array.getLength(b);
        Object merged = Array.newInstance(a.getClass().getComponentType(), la + lb);
        System.arraycopy(a, 0, merged, 0, la);
        System.arraycopy(b, 0, merged, la, lb);
        set(basePL, name, merged);
    }

    private static Field field(Object o, String name) throws NoSuchFieldException {
        for (Class<?> c = o.getClass(); c != null; c = c.getSuperclass()) {
            try { Field f = c.getDeclaredField(name); f.setAccessible(true); return f; }
            catch (NoSuchFieldException ignore) {}
        }
        throw new NoSuchFieldException(name);
    }
    private static Object get(Object o, String n) throws Exception { return field(o, n).get(o); }
    private static void set(Object o, String n, Object v) throws Exception { field(o, n).set(o, v); }
}
