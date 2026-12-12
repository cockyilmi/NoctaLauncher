package com.nocta.launcher;

import android.app.ActivityManager;
import android.app.ApplicationExitInfo;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.Build;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.util.Date;
import java.util.List;

/**
 * Android 11+: tanya sistem kenapa proses :game mati. Untuk crash native, sistem
 * menyimpan tombstone yang isinya (nama lib/fungsi, sinyal) kita ambil teksnya.
 */
public class ExitReport {
    public static void check(Context c) {
        if (Build.VERSION.SDK_INT < 30) return;
        try {
            ActivityManager am = (ActivityManager) c.getSystemService(Context.ACTIVITY_SERVICE);
            List<ApplicationExitInfo> list = am.getHistoricalProcessExitReasons(c.getPackageName(), 0, 6);
            SharedPreferences sp = c.getSharedPreferences("exit", Context.MODE_PRIVATE);
            long last = sp.getLong("ts", 0), max = last;
            for (ApplicationExitInfo i : list) {
                if (i.getTimestamp() <= last) continue;
                max = Math.max(max, i.getTimestamp());
                String proc = i.getProcessName();
                if (proc == null || !proc.endsWith(":game")) continue;
                int rr = i.getReason();
                if (rr != ApplicationExitInfo.REASON_CRASH && rr != ApplicationExitInfo.REASON_CRASH_NATIVE
                        && rr != ApplicationExitInfo.REASON_ANR
                        && rr != ApplicationExitInfo.REASON_INITIALIZATION_FAILURE) continue;

                StringBuilder sb = new StringBuilder();
                sb.append("Proses game mati: ").append(reason(i.getReason()))
                  .append(" (kode ").append(i.getReason()).append(", status ").append(i.getStatus()).append(")\n");
                sb.append("Waktu: ").append(new Date(i.getTimestamp())).append('\n');
                if (i.getDescription() != null) sb.append("Keterangan: ").append(i.getDescription()).append('\n');

                if (i.getReason() == ApplicationExitInfo.REASON_CRASH_NATIVE) {
                    try (InputStream in = i.getTraceInputStream()) {
                        if (in != null) {
                            byte[] data = readAll(in);
                            try {
                                sb.append(Tombstone.summarize(data));
                            } catch (Throwable t) {
                                sb.append("(parser gagal: ").append(t).append(")\n");
                            }
                            sb.append("--- teks mentah ---\n").append(strings(data));
                        }
                    } catch (Throwable t) { sb.append("(tombstone gagal dibaca: ").append(t).append(")\n"); }
                }
                sb.append("--- logcat proses game (pid ").append(i.getPid()).append(") ---\n")
                  .append(gameLogcat(i.getPid()));
                sb.append("--- langkah startup sebelum mati ---\n").append(CrashLog.prevBootTail(c, 22));
                CrashLog.writeText(c, "exit info", sb.toString());
            }
            sp.edit().putLong("ts", max).apply();
        } catch (Throwable t) {
            CrashLog.boot(c, "ExitReport gagal: " + t, false);
        }
    }

    /** Logcat milik UID app sendiri boleh dibaca tanpa izin; ambil baris W/E/F dan log game dari pid itu. */
    static String gameLogcat(int pid) {
        java.util.regex.Pattern pat = java.util.regex.Pattern.compile(
                "^\\S+\\s+\\S+\\s+(\\d+)\\s+(\\d+)\\s+([VDIWEF])\\s+(.*)$");
        java.util.ArrayList<String> keep = new java.util.ArrayList<>();
        try {
            Process pr = Runtime.getRuntime().exec(new String[]{"logcat", "-d", "-v", "threadtime", "-t", "4000"});
            try (java.io.BufferedReader r = new java.io.BufferedReader(
                    new java.io.InputStreamReader(pr.getInputStream()))) {
                String l;
                while ((l = r.readLine()) != null) {
                    java.util.regex.Matcher m = pat.matcher(l);
                    if (!m.matches() || Integer.parseInt(m.group(1)) != pid) continue;
                    String lv = m.group(3), rest = m.group(4);
                    boolean game = rest.startsWith("MCPE") || rest.startsWith("minecraft") || rest.contains("JNI");
                    if (lv.equals("W") || lv.equals("E") || lv.equals("F") || game) {
                        keep.add(lv + " " + (rest.length() > 220 ? rest.substring(0, 220) : rest));
                    }
                }
            }
            pr.destroy();
        } catch (Throwable t) {
            return "(logcat gagal: " + t + ")\n";
        }
        if (keep.isEmpty()) return "(tidak ada baris yang cocok)\n";
        StringBuilder sb = new StringBuilder();
        for (int k = Math.max(0, keep.size() - 45); k < keep.size(); k++) sb.append(keep.get(k)).append('\n');
        return sb.toString();
    }

    static String reason(int r) {
        switch (r) {
            case ApplicationExitInfo.REASON_CRASH: return "CRASH Java";
            case ApplicationExitInfo.REASON_CRASH_NATIVE: return "CRASH NATIVE";
            case ApplicationExitInfo.REASON_ANR: return "ANR";
            case ApplicationExitInfo.REASON_SIGNALED: return "SIGNALED";
            case ApplicationExitInfo.REASON_EXIT_SELF: return "EXIT_SELF (System.exit)";
            case ApplicationExitInfo.REASON_LOW_MEMORY: return "LOW_MEMORY";
            case ApplicationExitInfo.REASON_INITIALIZATION_FAILURE: return "INIT_FAILURE";
            case ApplicationExitInfo.REASON_PERMISSION_CHANGE: return "PERMISSION_CHANGE";
            case ApplicationExitInfo.REASON_USER_REQUESTED: return "USER_REQUESTED";
            default: return "LAINNYA";
        }
    }

    /** Ambil rangkaian karakter ASCII yang bisa dibaca dari data biner (protobuf tombstone). */
    static byte[] readAll(InputStream in) throws Exception {
        ByteArrayOutputStream bo = new ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        int r, total = 0;
        while ((r = in.read(buf)) > 0 && total < 3_000_000) { bo.write(buf, 0, r); total += r; }
        return bo.toByteArray();
    }

    static String strings(byte[] d) {
        StringBuilder out = new StringBuilder(), cur = new StringBuilder();
        for (byte b : d) {
            if (b >= 32 && b < 127) cur.append((char) b);
            else {
                if (cur.length() >= 5) out.append(cur).append('\n');
                cur.setLength(0);
            }
            if (out.length() > 1500) break;
        }
        if (cur.length() >= 5) out.append(cur);
        return out.toString();
    }
}
