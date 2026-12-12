package com.nocta.launcher;

import android.content.Context;
import android.content.SharedPreferences;

import java.io.*;
import java.util.*;

/** Daftar mod .js + status on/off. */
public class ModStore {
    static SharedPreferences sp(Context c) { return c.getSharedPreferences("mods", Context.MODE_PRIVATE); }

    public static File dir(Context c) { return new File(ModManager.modsDir(c), "scripts"); }

    public static List<File> list(Context c) {
        File[] fs = dir(c).listFiles((d, n) -> n.endsWith(".js"));
        List<File> out = new ArrayList<>();
        if (fs != null) out.addAll(Arrays.asList(fs));
        Collections.sort(out, (a, b) -> a.getName().compareToIgnoreCase(b.getName()));
        return out;
    }

    public static boolean enabled(Context c, String file) { return sp(c).getBoolean(file, true); }

    public static void setEnabled(Context c, String file, boolean on) {
        sp(c).edit().putBoolean(file, on).commit(); // commit: proses :game baca langsung
    }

    public static void delete(Context c, File f) {
        f.delete();
        sp(c).edit().remove(f.getName()).commit();
    }

    /** Baca "// @desc ..." dari 10 baris pertama. */
    public static String desc(File f) {
        try (BufferedReader r = new BufferedReader(new FileReader(f))) {
            String l;
            for (int i = 0; i < 10 && (l = r.readLine()) != null; i++) {
                int k = l.indexOf("@desc");
                if (k >= 0) return l.substring(k + 5).trim();
            }
        } catch (IOException ignore) {}
        return (f.length() / 1024 + 1) + " KB";
    }
}
