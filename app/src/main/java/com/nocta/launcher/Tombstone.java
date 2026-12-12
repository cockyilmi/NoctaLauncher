package com.nocta.launcher;

import java.nio.charset.Charset;
import java.util.HashMap;
import java.util.Map;

/** Parser protobuf minimal untuk tombstone Android: ambil sinyal, alamat crash, backtrace thread yang crash. */
public class Tombstone {
    static class R {
        final byte[] d; int p; final int end;
        R(byte[] d, int p, int end) { this.d = d; this.p = p; this.end = end; }
        boolean more() { return p < end; }
        long varint() {
            long r = 0; int s = 0;
            while (true) {
                int b = d[p++] & 0xff;
                r |= (long) (b & 0x7f) << s;
                if ((b & 0x80) == 0) break;
                s += 7;
            }
            return r;
        }
        R bytes() { int len = (int) varint(); R r = new R(d, p, p + len); p += len; return r; }
        String str() { int len = (int) varint(); String s = new String(d, p, len, Charset.forName("UTF-8")); p += len; return s; }
        void skip(int wt) {
            switch (wt) {
                case 0: varint(); break;
                case 1: p += 8; break;
                case 2: { int l = (int) varint(); p += l; break; }
                case 5: p += 4; break;
                default: throw new IllegalStateException("wire type " + wt);
            }
        }
    }

    static String base(String f) { int i = f.lastIndexOf('/'); return i >= 0 ? f.substring(i + 1) : f; }

    public static String summarize(byte[] data) {
        StringBuilder o = new StringBuilder();
        R top = new R(data, 0, data.length);
        long tid = -1;
        String abort = null;
        Map<Long, R> threads = new HashMap<>();
        StringBuilder sig = new StringBuilder(), causes = new StringBuilder();

        while (top.more()) {
            int tag = (int) top.varint();
            int f = tag >>> 3, wt = tag & 7;
            if (f == 6 && wt == 0) tid = top.varint();
            else if (f == 14 && wt == 2) abort = top.str();
            else if (f == 10 && wt == 2) {
                R s = top.bytes();
                String name = "", cname = ""; long fault = 0; boolean hasFault = false;
                while (s.more()) {
                    int t = (int) s.varint(); int ff = t >>> 3, w = t & 7;
                    if (ff == 2 && w == 2) name = s.str();
                    else if (ff == 4 && w == 2) cname = s.str();
                    else if (ff == 8 && w == 0) hasFault = s.varint() != 0;
                    else if (ff == 9 && w == 0) fault = s.varint();
                    else s.skip(w);
                }
                sig.append(name).append(' ').append(cname);
                if (hasFault) sig.append(" fault_addr=0x").append(Long.toHexString(fault));
            } else if (f == 15 && wt == 2) {
                R c = top.bytes();
                while (c.more()) {
                    int t = (int) c.varint(); int ff = t >>> 3, w = t & 7;
                    if (ff == 1 && w == 2) causes.append(c.str()).append('\n'); else c.skip(w);
                }
            } else if (f == 16 && wt == 2) {
                R e = top.bytes();
                long key = -1; R val = null;
                while (e.more()) {
                    int t = (int) e.varint(); int ff = t >>> 3, w = t & 7;
                    if (ff == 1 && w == 0) key = e.varint();
                    else if (ff == 2 && w == 2) val = e.bytes();
                    else e.skip(w);
                }
                if (val != null) threads.put(key, val);
            } else top.skip(wt);
        }

        o.append("Sinyal: ").append(sig).append('\n');
        if (causes.length() > 0) o.append("Penyebab: ").append(causes);
        if (abort != null) o.append("Abort: ").append(abort).append('\n');

        R t = threads.get(tid);
        if (t == null) { o.append("(thread crash tid=").append(tid).append(" tidak ketemu)\n"); return o.toString(); }
        String tname = "";
        StringBuilder regs = new StringBuilder(), frames = new StringBuilder();
        int n = 0;
        while (t.more()) {
            int tag = (int) t.varint(); int f = tag >>> 3, wt = tag & 7;
            if (f == 2 && wt == 2) tname = t.str();
            else if (f == 3 && wt == 2) {
                R r = t.bytes(); String rn = ""; long v = 0;
                while (r.more()) {
                    int tt = (int) r.varint(); int ff = tt >>> 3, w = tt & 7;
                    if (ff == 1 && w == 2) rn = r.str(); else if (ff == 2 && w == 0) v = r.varint(); else r.skip(w);
                }
                if (rn.equals("pc") || rn.equals("lr") || rn.equals("r0") || rn.equals("r1"))
                    regs.append(rn).append("=0x").append(Long.toHexString(v)).append(' ');
            } else if (f == 4 && wt == 2) {
                R fr = t.bytes();
                long rel = 0; String file = "", fn = ""; long off = 0;
                while (fr.more()) {
                    int tt = (int) fr.varint(); int ff = tt >>> 3, w = tt & 7;
                    if (ff == 1 && w == 0) rel = fr.varint();
                    else if (ff == 4 && w == 2) fn = fr.str();
                    else if (ff == 5 && w == 0) off = fr.varint();
                    else if (ff == 6 && w == 2) file = fr.str();
                    else if (ff == 9 && w == 2) fn = fr.str();
                    else fr.skip(w);
                }
                if (n < 14) {
                    frames.append("  #").append(n).append(" ").append(base(file)).append(" +0x").append(Long.toHexString(rel));
                    if (!fn.isEmpty()) frames.append(" (").append(fn).append("+").append(off).append(")");
                    frames.append('\n');
                }
                n++;
            } else t.skip(wt);
        }
        o.append("Thread crash: ").append(tname).append(" (tid ").append(tid).append(")\n");
        o.append("Register: ").append(regs).append('\n');
        o.append("Backtrace:\n").append(frames);
        return o.toString();
    }
}
