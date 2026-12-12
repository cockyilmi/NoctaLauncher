package com.nocta.launcher;

import android.content.Context;
import android.content.SharedPreferences;

import java.io.*;
import java.util.*;
import java.util.zip.*;

/**
 * Texture pack: zip berisi folder images/ (boleh di dalam subfolder). Saat dipilih, zip disusun ulang
 * jadi active.zip dengan awalan assets/ lalu didaftarkan ke AssetManager setelah APK game,
 * sehingga file di pack menimpa file asli.
 */
public class TexStore {
    static SharedPreferences sp(Context c) { return c.getSharedPreferences("nocta", Context.MODE_PRIVATE); }
    public static File packs(Context c) { File d = new File(c.getFilesDir(), "textures/packs"); d.mkdirs(); return d; }
    static File activeZip(Context c) { return new File(c.getFilesDir(), "textures/active.zip"); }

    public static List<File> list(Context c) {
        File[] fs = packs(c).listFiles((d, n) -> n.toLowerCase().endsWith(".zip"));
        List<File> out = new ArrayList<>();
        if (fs != null) out.addAll(Arrays.asList(fs));
        Collections.sort(out, (a, b) -> a.getName().compareToIgnoreCase(b.getName()));
        return out;
    }

    public static String activeName(Context c) { return sp(c).getString("tex_active", null); }

    /** File yang akan ditambahkan ke AssetManager game, atau null. */
    public static File activeFile(Context c) {
        File f = activeZip(c);
        return f.exists() ? f : null;
    }

    public static void delete(Context c, File pack) throws IOException {
        if (pack.getName().equals(activeName(c))) setActive(c, null);
        pack.delete();
    }

    /** name = null untuk mematikan texture pack. */
    public static void setActive(Context c, String name) throws IOException {
        File out = activeZip(c);
        out.delete();
        if (name == null) { sp(c).edit().remove("tex_active").commit(); return; }

        File src = new File(packs(c), name);
        try (ZipFile z = new ZipFile(src)) {
            String prefix = null;
            Enumeration<? extends ZipEntry> en = z.entries();
            while (en.hasMoreElements()) {
                String n = en.nextElement().getName().replace('\\', '/');
                int i = n.indexOf("images/");
                if (i >= 0 && (i == 0 || n.charAt(i - 1) == '/')) { prefix = n.substring(0, i); break; }
            }
            if (prefix == null) throw new IOException("Texture pack nggak punya folder images/");

            out.getParentFile().mkdirs();
            try (ZipOutputStream zo = new ZipOutputStream(new FileOutputStream(out))) {
                en = z.entries();
                while (en.hasMoreElements()) {
                    ZipEntry e = en.nextElement();
                    String n = e.getName().replace('\\', '/');
                    if (e.isDirectory() || !n.startsWith(prefix)) continue;
                    zo.putNextEntry(new ZipEntry("assets/" + n.substring(prefix.length())));
                    try (InputStream in = z.getInputStream(e)) { ApkImporter.copy(in, zo); }
                    zo.closeEntry();
                }
            }
        } catch (IOException e) {
            out.delete();
            throw e;
        }
        out.setReadOnly();
        sp(c).edit().putString("tex_active", name).commit();
    }
}
