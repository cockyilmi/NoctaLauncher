package com.nocta.launcher;

import android.content.Context;
import android.net.Uri;

import java.io.*;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/** Import file APK Minecraft milik user ke storage internal launcher. */
public class ApkImporter {
    static final String ABI = "lib/armeabi-v7a/";

    public static File gameDir(Context c) { return new File(c.getFilesDir(), "mcpe"); }
    public static File baseApk(Context c) { return new File(gameDir(c), "base.apk"); }
    public static File libDir(Context c) { return new File(gameDir(c), "lib"); }
    public static boolean isImported(Context c) {
        return baseApk(c).exists() && new File(libDir(c), "libminecraftpe.so").exists();
    }

    public static void importApk(Context c, Uri uri) throws IOException {
        try (InputStream in = c.getContentResolver().openInputStream(uri)) { importStream(c, in); }
    }

    /** Salin APK dari app Minecraft yang ter-install (sourceDir) ke storage launcher. */
    public static void importFile(Context c, File src) throws IOException {
        try (InputStream in = new FileInputStream(src)) { importStream(c, in); }
    }

    static void importStream(Context c, InputStream in) throws IOException {
        File dir = gameDir(c);
        deleteRec(dir);
        libDir(c).mkdirs();

        // 1) salin APK apa adanya (dipakai buat dex + assets)
        File apk = baseApk(c);
        try (OutputStream out = new FileOutputStream(apk)) {
            copy(in, out);
        }

        // 2) extract lib armeabi-v7a
        boolean found = false;
        try (ZipInputStream zin = new ZipInputStream(new FileInputStream(apk))) {
            ZipEntry e;
            while ((e = zin.getNextEntry()) != null) {
                String n = e.getName();
                if (!e.isDirectory() && n.startsWith(ABI) && n.endsWith(".so")) {
                    File out = new File(libDir(c), new File(n).getName());
                    try (OutputStream os = new FileOutputStream(out)) { copy(zin, os); }
                    out.setReadable(true, false);
                    out.setExecutable(true, false);
                    found = true;
                }
            }
        }
        if (!found || !new File(libDir(c), "libminecraftpe.so").exists()) {
            deleteRec(dir);
            throw new IOException("APK ini nggak punya lib/armeabi-v7a/libminecraftpe.so");
        }
        // Android 10+ nolak dex yang bisa ditulis
        apk.setReadOnly();
    }

    /** Cek isi APK yang di-import. Return {ringkasan, peringatan-atau-null}. */
    public static String[] inspect(Context c) {
        File apk = baseApk(c);
        if (!apk.exists()) return new String[]{"", null};
        int dex = 0, assets = 0;
        boolean images = false;
        try (java.util.zip.ZipFile z = new java.util.zip.ZipFile(apk)) {
            java.util.Enumeration<? extends ZipEntry> en = z.entries();
            while (en.hasMoreElements()) {
                String n = en.nextElement().getName();
                if (n.matches("classes\\d*\\.dex")) dex++;
                if (n.startsWith("assets/")) { assets++; if (n.startsWith("assets/images/")) images = true; }
            }
        } catch (Exception e) { return new String[]{"", "APK tidak bisa dibaca: " + e.getMessage()}; }
        String ver = "";
        try {
            android.content.pm.PackageInfo pi = c.getPackageManager().getPackageArchiveInfo(apk.getPath(), 0);
            if (pi != null) ver = pi.versionName + " ";
        } catch (Throwable ignore) {}
        String warn = null;
        if (dex == 0) warn = "APK nggak punya classes.dex (bukan APK Minecraft utuh?)";
        else if (assets == 0 || !images) warn = "APK nggak punya assets/images. Kalau ini split APK, game bakal crash.";
        return new String[]{ver + "· " + assets + " asset", warn};
    }

    static void copy(InputStream in, OutputStream out) throws IOException {
        byte[] buf = new byte[64 * 1024];
        int r;
        while ((r = in.read(buf)) > 0) out.write(buf, 0, r);
    }

    static void deleteRec(File f) {
        if (f.isDirectory()) { File[] l = f.listFiles(); if (l != null) for (File x : l) deleteRec(x); }
        f.delete();
    }
}
