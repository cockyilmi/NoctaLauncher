package com.nocta.launcher;

import android.app.Application;
import android.content.Context;
import android.os.Build;
import android.util.Log;

import java.io.*;
import java.util.Arrays;
import java.util.Date;

/** Catat error ke Android/data/com.nocta.launcher/files/crash.log (dibaca launcher pas dibuka lagi). */
public class CrashLog {
    public static File file(Context c) {
        File d = c.getExternalFilesDir(null);
        if (d == null) d = c.getFilesDir();
        return new File(d, "crash.log");
    }

    public static synchronized void write(Context c, String where, Throwable t) {
        try (FileWriter w = new FileWriter(file(c), true)) {
            w.write("== " + new Date() + " [" + where + "]\n");
            w.write(Build.MANUFACTURER + " " + Build.MODEL + " | Android " + Build.VERSION.RELEASE
                    + " (API " + Build.VERSION.SDK_INT + ") | " + Arrays.toString(Build.SUPPORTED_ABIS) + "\n");
            w.write((t == null ? "(info)" : Log.getStackTraceString(t)) + "\n\n");
        } catch (Throwable ignore) {}
    }

    /** Jejak langkah startup -> files/boot.log. reset=true menimpa file lama. */
    public static synchronized void boot(Context c, String msg, boolean reset) {
        try {
            File d = c.getExternalFilesDir(null);
            if (d == null) d = c.getFilesDir();
            try (FileWriter w = new FileWriter(new File(d, "boot.log"), !reset)) {
                w.write(new Date() + " | build " + NoctaApp.BUILD + " | " + msg + "\n");
            }
        } catch (Throwable ignore) {}
    }

    public static synchronized void writeText(Context c, String where, String text) {
        try (FileWriter w = new FileWriter(file(c), true)) {
            w.write("== " + new Date() + " [" + where + "]\n");
            w.write(Build.MANUFACTURER + " " + Build.MODEL + " | Android " + Build.VERSION.RELEASE
                    + " (API " + Build.VERSION.SDK_INT + ")\n" + text + "\n\n");
        } catch (Throwable ignore) {}
    }

    public static String read(Context c) {
        File f = file(c);
        if (!f.exists() || f.length() == 0) return null;
        try (BufferedReader r = new BufferedReader(new FileReader(f))) {
            StringBuilder sb = new StringBuilder();
            String l;
            while ((l = r.readLine()) != null) sb.append(l).append('\n');
            return sb.toString();
        } catch (IOException e) { return null; }
    }

    public static void clear(Context c) { file(c).delete(); }

    public static void install(final Application a) {
        final Thread.UncaughtExceptionHandler old = Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler((th, e) -> {
            write(a, "crash proses " + (NoctaApp.isGameProcess() ? "game" : "launcher"), e);
            if (old != null) old.uncaughtException(th, e);
        });
    }
}
