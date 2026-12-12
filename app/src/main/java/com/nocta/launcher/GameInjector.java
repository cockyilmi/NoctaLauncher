package com.nocta.launcher;

import android.content.Context;
import android.content.res.AssetManager;
import android.util.Log;

import android.content.pm.ApplicationInfo;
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

        // assets game: Android 7+ bikin AssetManager activity sendiri dari ApplicationInfo,
        // jadi APK game didaftarkan lewat sharedLibraryFiles (dibaca saat activity dibuat)
        if (Build.VERSION.SDK_INT <= 28) {
            ApplicationInfo ai = app.getApplicationInfo();
            String[] prev = ai.sharedLibraryFiles;
            String[] now = new String[prev == null ? 1 : prev.length + 1];
            if (prev != null) System.arraycopy(prev, 0, now, 0, prev.length);
            now[now.length - 1] = apk.getAbsolutePath();
            ai.sharedLibraryFiles = now;
        }
        if (Build.VERSION.SDK_INT < 24) {
            AssetManager am = app.getAssets();
            Method add = AssetManager.class.getDeclaredMethod("addAssetPath", String.class);
            add.setAccessible(true);
            add.invoke(am, apk.getAbsolutePath());
        }
        if (Build.VERSION.SDK_INT < 29) {
            try { AssetHook.install(app); }
            catch (Throwable t) { CrashLog.boot(app, "AssetHook gagal: " + t, false); }
        }
        CrashLog.boot(app, "inject: dex+assets terdaftar", false);

        // load lib pendukung (libfmod dll) dulu, supaya dependensi libminecraftpe.so ketemu
        preload(app, lib);

        // Cek hasil: class game harus ketemu
        try {
            Class.forName("com.mojang.minecraftpe.MainActivity", false, app.getClassLoader());
            Log.i(NoctaApp.TAG, "Game ter-inject dari " + apk);
            CrashLog.boot(app, "MainActivity ditemukan di classloader", false);
        } catch (Throwable t) {
            CrashLog.write(app, "MainActivity tidak ketemu setelah inject (apk=" + apk.length() + " byte, lib="
                    + java.util.Arrays.toString(lib.list()) + ")", t);
        }
    }

    /** Daftarkan APK game ke AssetManager milik activity (dipanggil sebelum onCreate game). Return cookie, 0 = gagal. */
    public static int addAssets(Context c, AssetManager am) throws Exception {
        Method add = AssetManager.class.getDeclaredMethod("addAssetPath", String.class);
        add.setAccessible(true);
        Object r = add.invoke(am, ApkImporter.baseApk(c).getAbsolutePath());
        // texture pack aktif didaftarkan terakhir supaya filenya menimpa asset asli
        java.io.File tp = TexStore.activeFile(c);
        if (tp != null) {
            try { add.invoke(am, tp.getAbsolutePath()); CrashLog.boot(c, "texture pack aktif: " + tp.length() + " byte", false); }
            catch (Throwable t) { CrashLog.boot(c, "texture pack gagal: " + t, false); }
        }
        return (r instanceof Integer) ? (Integer) r : -1;
    }

    private static void preload(Context app, File lib) {
        File[] fs = lib.listFiles();
        if (fs == null) return;
        List<File> pending = new ArrayList<>();
        for (File f : fs)
            if (f.getName().endsWith(".so") && !f.getName().equals("libminecraftpe.so")) pending.add(f);
        boolean progress = true;
        while (!pending.isEmpty() && progress) {
            progress = false;
            for (java.util.Iterator<File> it = pending.iterator(); it.hasNext(); ) {
                File f = it.next();
                try {
                    System.load(f.getAbsolutePath());
                    CrashLog.boot(app, "preload ok: " + f.getName(), false);
                    it.remove();
                    progress = true;
                } catch (Throwable t) { /* coba lagi di putaran berikut */ }
            }
        }
        for (File f : pending) CrashLog.boot(app, "preload GAGAL: " + f.getName(), false);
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
