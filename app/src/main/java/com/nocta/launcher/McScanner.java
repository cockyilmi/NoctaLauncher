package com.nocta.launcher;

import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.graphics.drawable.Drawable;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.zip.ZipFile;

/** Cari app Minecraft PE (armv7) yang ter-install di HP, termasuk clone dengan nama package lain. */
public class McScanner {
    public static class McApp {
        public String pkg, label, version, apk;
        public long updated, size;
        public Drawable icon;
        /** Tanda versi: kalau berubah (update app) hasil import perlu diulang. */
        public String sig() { return pkg + ":" + updated + ":" + size; }
    }

    public static List<McApp> scan(Context c) {
        PackageManager pm = c.getPackageManager();
        List<McApp> out = new ArrayList<>();
        for (PackageInfo pi : pm.getInstalledPackages(0)) {
            ApplicationInfo ai = pi.applicationInfo;
            if (ai == null || ai.sourceDir == null) continue;
            if (ai.packageName.equals(c.getPackageName())) continue;
            if ((ai.flags & ApplicationInfo.FLAG_SYSTEM) != 0) continue;
            // split APK belum didukung (assets/lib terpisah-pisah)
            if (ai.splitSourceDirs != null && ai.splitSourceDirs.length > 0) continue;
            File f = new File(ai.sourceDir);
            if (!f.exists() || f.length() < 8L * 1024 * 1024) continue;
            if (!hasLib(f)) continue;
            McApp a = new McApp();
            a.pkg = ai.packageName;
            a.apk = ai.sourceDir;
            a.size = f.length();
            a.updated = pi.lastUpdateTime;
            a.version = pi.versionName == null ? "?" : pi.versionName;
            try { a.label = String.valueOf(pm.getApplicationLabel(ai)); } catch (Throwable t) { a.label = ai.packageName; }
            try { a.icon = pm.getApplicationIcon(ai); } catch (Throwable ignore) {}
            out.add(a);
        }
        Collections.sort(out, (x, y) -> {
            boolean ox = x.pkg.equals("com.mojang.minecraftpe"), oy = y.pkg.equals("com.mojang.minecraftpe");
            if (ox != oy) return ox ? -1 : 1;
            return x.label.compareToIgnoreCase(y.label);
        });
        return out;
    }

    static boolean hasLib(File apk) {
        try (ZipFile z = new ZipFile(apk)) {
            return z.getEntry("lib/armeabi-v7a/libminecraftpe.so") != null;
        } catch (Exception e) { return false; }
    }
}
