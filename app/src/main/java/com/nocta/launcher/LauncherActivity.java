package com.nocta.launcher;

import android.Manifest;
import android.animation.ObjectAnimator;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.database.Cursor;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.OpenableColumns;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.OvershootInterpolator;
import android.widget.*;

import java.io.*;
import java.util.ArrayList;
import java.util.List;

public class LauncherActivity extends Activity {
    static final int REQ_APK = 1, REQ_MOD = 2, REQ_TEX = 3, REQ_PERM = 77;
    static final int BG1 = 0xFF0C0F16, BG2 = 0xFF171C2B, CARD = 0xFF1B2130, ROW = 0xFF232A3D,
            ACCENT = 0xFF7C5CFF, TEXT = 0xFFF2F4FA, SUB = 0xFF8C94A8;
    static final int TAB_W = 92; // dp
    static final String[] TAB_NAMES = {"Mod", "Texture", "Aplikasi"};
    static final String[] ACTION_NAMES = {"Import Mod", "Import Texture", "Cari Ulang"};

    SharedPreferences sp;
    float d;
    View[] panes = new View[3];
    TextView[] tabs = new TextView[3];
    View indicator;
    LinearLayout modList, texList, appList;
    TextView info, btnMain, btnAction;
    int curTab = -1;
    List<McScanner.McApp> apps = new ArrayList<>();
    boolean importing, scanning;
    String importingPkg;
    String warnedSig = "";

    // ------------------------------------------------------------ lifecycle
    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        d = getResources().getDisplayMetrics().density;
        sp = getSharedPreferences("nocta", MODE_PRIVATE);
        CrashLog.boot(this, "LauncherActivity.onCreate mulai", false);
        try {
            buildUi();
            CrashLog.boot(this, "UI dibangun", false);
            selectTab(ApkImporter.isImported(this) ? 0 : 2, false);
            refreshAll(true);
            CrashLog.boot(this, "refresh selesai", false);
            rescan();
        } catch (Throwable t) {
            CrashLog.write(this, "launcher UI", t);
            ScrollView sv = new ScrollView(this);
            TextView tv = new TextView(this);
            tv.setText("Nocta Launcher error:\n" + android.util.Log.getStackTraceString(t));
            tv.setTextIsSelectable(true);
            sv.addView(tv);
            setContentView(sv);
        }
    }

    @Override protected void onResume() {
        super.onResume();
        CrashLog.boot(this, "onResume", false);
        ExitReport.check(this);
        showCrashIfAny();
        getWindow().getDecorView().setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY | View.SYSTEM_UI_FLAG_FULLSCREEN
                        | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                        | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
    }

    void showCrashIfAny() {
        final String log = CrashLog.read(this);
        if (log == null) return;
        String shown = log.length() > 3500 ? "...\n" + log.substring(log.length() - 3500) : log;
        TextView tv = new TextView(this);
        tv.setText(shown);
        tv.setTextSize(11);
        tv.setTextIsSelectable(true);
        tv.setPadding(dp(16), dp(8), dp(16), dp(8));
        ScrollView sv = new ScrollView(this);
        sv.addView(tv);
        new AlertDialog.Builder(this)
                .setTitle("Laporan error terakhir")
                .setView(sv)
                .setPositiveButton("Salin", (dl, w) -> {
                    ((ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE))
                            .setPrimaryClip(ClipData.newPlainText("nocta crash", log));
                    Toast.makeText(this, "Disalin", Toast.LENGTH_SHORT).show();
                })
                .setNegativeButton("Hapus", (dl, w) -> CrashLog.clear(this))
                .setNeutralButton("Tutup", null)
                .show();
    }

    // ------------------------------------------------------------ helpers UI
    int dp(float v) { return (int) (v * d + .5f); }

    GradientDrawable rounded(int color, float r) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(dp(r));
        return g;
    }

    View ripple(View v, int color, float r) {
        v.setBackground(new RippleDrawable(ColorStateList.valueOf(0x33FFFFFF), rounded(color, r), rounded(Color.WHITE, r)));
        v.setOnTouchListener((x, e) -> {
            int a = e.getActionMasked();
            if (a == MotionEvent.ACTION_DOWN) x.animate().scaleX(.97f).scaleY(.97f).setDuration(90).start();
            else if (a == MotionEvent.ACTION_UP || a == MotionEvent.ACTION_CANCEL)
                x.animate().scaleX(1f).scaleY(1f).setDuration(160).setInterpolator(new OvershootInterpolator(2f)).start();
            return false;
        });
        return v;
    }

    TextView text(String s, float sp, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(color);
        if (bold) t.setTypeface(Typeface.DEFAULT_BOLD);
        return t;
    }

    TextView button(String s, int color) {
        TextView t = text(s, 18, TEXT, true);
        t.setGravity(Gravity.CENTER);
        ripple(t, color, 18);
        return t;
    }

    TextView hint(String s) {
        TextView t = text(s, 14, SUB, false);
        t.setGravity(Gravity.CENTER);
        t.setPadding(dp(16), dp(40), dp(16), dp(16));
        return t;
    }

    LinearLayout baseRow() {
        LinearLayout r = new LinearLayout(this);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPadding(dp(16), dp(12), dp(14), dp(12));
        ripple(r, ROW, 16);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = dp(10);
        r.setLayoutParams(lp);
        return r;
    }

    LinearLayout titleBlock(String title, String sub) {
        LinearLayout info = new LinearLayout(this);
        info.setOrientation(LinearLayout.VERTICAL);
        TextView n = text(title, 16, TEXT, true);
        n.setSingleLine(true);
        TextView s = text(sub, 12, SUB, false);
        s.setSingleLine(true);
        info.addView(n);
        info.addView(s);
        info.setLayoutParams(new LinearLayout.LayoutParams(0, -2, 1f));
        return info;
    }

    void animateIn(View v, int index, boolean stagger) {
        v.setAlpha(0f);
        v.setTranslationX(dp(36));
        v.animate().alpha(1f).translationX(0).setStartDelay(stagger ? Math.min(index, 8) * 45L : 0)
                .setDuration(320).setInterpolator(new DecelerateInterpolator(2f)).start();
    }

    ScrollView scroll(LinearLayout content) {
        ScrollView sv = new ScrollView(this);
        sv.setVerticalScrollBarEnabled(false);
        sv.setOverScrollMode(View.OVER_SCROLL_NEVER);
        sv.addView(content, new ViewGroup.LayoutParams(-1, -2));
        return sv;
    }

    // ------------------------------------------------------------ UI
    void buildUi() {
        FrameLayout root = new FrameLayout(this);
        root.setBackground(new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[]{BG1, BG2}));

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setPadding(dp(28), dp(20), dp(28), dp(20));
        root.addView(row, new FrameLayout.LayoutParams(-1, -1));

        // ===== KIRI: tab Mod | Texture | Aplikasi =====
        LinearLayout left = new LinearLayout(this);
        left.setOrientation(LinearLayout.VERTICAL);
        left.setBackground(rounded(CARD, 24));
        left.setElevation(dp(6));
        left.setPadding(dp(20), dp(16), dp(20), dp(10));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -1, 3f);
        lp.rightMargin = dp(20);
        row.addView(left, lp);

        LinearLayout head = new LinearLayout(this);
        head.setGravity(Gravity.CENTER_VERTICAL);

        FrameLayout tabBox = new FrameLayout(this);
        tabBox.setBackground(rounded(0xFF121724, 14));
        tabBox.setPadding(dp(4), dp(4), dp(4), dp(4));
        indicator = new View(this);
        indicator.setBackground(rounded(ACCENT, 11));
        tabBox.addView(indicator, new FrameLayout.LayoutParams(dp(TAB_W), dp(36)));
        LinearLayout tabRow = new LinearLayout(this);
        for (int i = 0; i < 3; i++) {
            final int idx = i;
            TextView t = text(TAB_NAMES[i], 14, SUB, true);
            t.setGravity(Gravity.CENTER);
            t.setOnClickListener(v -> selectTab(idx, true));
            tabs[i] = t;
            tabRow.addView(t, new LinearLayout.LayoutParams(dp(TAB_W), dp(36)));
        }
        tabBox.addView(tabRow, new FrameLayout.LayoutParams(-2, -2));
        head.addView(tabBox);

        View sp1 = new View(this);
        head.addView(sp1, new LinearLayout.LayoutParams(0, 1, 1f));
        info = text("", 12, SUB, false);
        info.setGravity(Gravity.END);
        info.setSingleLine(true);
        head.addView(info);
        left.addView(head);

        FrameLayout holder = new FrameLayout(this);
        left.addView(holder, new LinearLayout.LayoutParams(-1, 0, 1f));

        modList = new LinearLayout(this); modList.setOrientation(LinearLayout.VERTICAL);
        texList = new LinearLayout(this); texList.setOrientation(LinearLayout.VERTICAL);
        appList = new LinearLayout(this); appList.setOrientation(LinearLayout.VERTICAL);

        panes[0] = scroll(modList);
        panes[1] = scroll(texList);

        LinearLayout appPane = new LinearLayout(this);
        appPane.setOrientation(LinearLayout.VERTICAL);
        appPane.addView(scroll(appList), new LinearLayout.LayoutParams(-1, 0, 1f));
        TextView manual = text("Atau pilih file APK manual", 13, ACCENT, true);
        manual.setGravity(Gravity.CENTER);
        manual.setPadding(dp(8), dp(10), dp(8), dp(4));
        manual.setOnClickListener(v -> openPicker(REQ_APK));
        appPane.addView(manual, new LinearLayout.LayoutParams(-1, -2));
        panes[2] = appPane;

        for (View p : panes) {
            p.setVisibility(View.GONE);
            holder.addView(p, new FrameLayout.LayoutParams(-1, -1));
        }

        // ===== KANAN: logo, Main, aksi sesuai tab =====
        LinearLayout right = new LinearLayout(this);
        right.setOrientation(LinearLayout.VERTICAL);
        right.setGravity(Gravity.CENTER_VERTICAL);
        row.addView(right, new LinearLayout.LayoutParams(0, -1, 1f));

        ImageView logo = new ImageView(this);
        logo.setImageResource(R.drawable.nocta_logo);
        logo.setAdjustViewBounds(true);
        LinearLayout.LayoutParams lg = new LinearLayout.LayoutParams(dp(84), dp(84));
        lg.gravity = Gravity.CENTER_HORIZONTAL;
        lg.bottomMargin = dp(16);
        right.addView(logo, lg);

        btnMain = button("Main", ACCENT);
        btnMain.setOnClickListener(v -> play());
        right.addView(btnMain, new LinearLayout.LayoutParams(-1, dp(84)));

        btnAction = button(ACTION_NAMES[0], 0xFF262D40);
        btnAction.setTextSize(16);
        btnAction.setOnClickListener(v -> {
            if (curTab == 0) openPicker(REQ_MOD);
            else if (curTab == 1) openPicker(REQ_TEX);
            else rescan();
        });
        LinearLayout.LayoutParams ip = new LinearLayout.LayoutParams(-1, dp(60));
        ip.topMargin = dp(14);
        right.addView(btnAction, ip);

        TextView ver = text("v" + NoctaApp.BUILD, 11, SUB, false);
        ver.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams vp = new LinearLayout.LayoutParams(-1, -2);
        vp.topMargin = dp(12);
        right.addView(ver, vp);

        setContentView(root);
    }

    void selectTab(final int i, boolean animate) {
        if (i == curTab) return;
        final int prev = curTab;
        curTab = i;
        for (int k = 0; k < 3; k++) tabs[k].setTextColor(k == i ? TEXT : SUB);
        float tx = i * dp(TAB_W);
        if (!animate || prev < 0) {
            indicator.setTranslationX(tx);
            for (int k = 0; k < 3; k++) panes[k].setVisibility(k == i ? View.VISIBLE : View.GONE);
            btnAction.setText(ACTION_NAMES[i]);
            return;
        }
        indicator.animate().translationX(tx).setDuration(260).setInterpolator(new DecelerateInterpolator(2f)).start();
        final View old = panes[prev], nw = panes[i];
        old.animate().alpha(0f).setDuration(140).withEndAction(() -> {
            if (curTab != prev) old.setVisibility(View.GONE);
            old.setAlpha(1f);
        }).start();
        nw.setVisibility(View.VISIBLE);
        nw.setAlpha(0f);
        nw.setTranslationY(dp(12));
        nw.animate().alpha(1f).translationY(0).setStartDelay(120).setDuration(260).start();
        btnAction.animate().alpha(0f).setDuration(100).withEndAction(() -> {
            btnAction.setText(ACTION_NAMES[curTab]);
            btnAction.animate().alpha(1f).setDuration(160).start();
        }).start();
    }

    // ------------------------------------------------------------ data -> UI
    void refreshAll(boolean stagger) {
        fillMods(stagger);
        fillTex(stagger);
        fillApps(stagger);
        updateInfo();
    }

    void updateInfo() {
        boolean imported = ApkImporter.isImported(this);
        btnMain.animate().alpha(imported ? 1f : .4f).setDuration(250).start();
        if (!imported) { info.setText("Belum ada Minecraft dipilih"); return; }
        String[] i = ApkImporter.inspect(this);
        info.setText(i[0]);
        String sig = sp.getString("app_sig", "");
        if (i[1] != null && !sig.equals(warnedSig)) {
            warnedSig = sig;
            Toast.makeText(this, i[1], Toast.LENGTH_LONG).show();
        }
    }

    void fillMods(boolean stagger) {
        modList.removeAllViews();
        List<File> mods = ModStore.list(this);
        if (mods.isEmpty()) modList.addView(hint("Belum ada mod.\nTekan \"Import Mod\" untuk menambah file .js"));
        int i = 0;
        for (File f : mods) { View r = modRow(f); modList.addView(r); animateIn(r, i++, stagger); }
    }

    View modRow(final File f) {
        LinearLayout r = baseRow();
        r.addView(titleBlock(f.getName().replaceAll("\\.js$", ""), ModStore.desc(f)));
        TextView del = text("✕", 16, SUB, false);
        del.setPadding(dp(14), dp(8), dp(14), dp(8));
        final SmoothSwitch sw = new SmoothSwitch(this);
        sw.setChecked(ModStore.enabled(this, f.getName()), false);
        r.addView(del);
        r.addView(sw);
        r.setOnClickListener(v -> {
            boolean on = !sw.isChecked();
            sw.setChecked(on, true);
            ModStore.setEnabled(this, f.getName(), on);
        });
        del.setOnClickListener(v -> {
            final View row = (View) v.getParent();
            row.animate().alpha(0f).translationX(dp(60)).setDuration(220).withEndAction(() -> {
                ModStore.delete(this, f);
                fillMods(false);
            }).start();
        });
        return r;
    }

    void fillTex(boolean stagger) {
        texList.removeAllViews();
        List<File> packs = TexStore.list(this);
        if (packs.isEmpty()) texList.addView(hint("Belum ada texture pack.\nTekan \"Import Texture\" dan pilih file .zip"));
        int i = 0;
        for (File f : packs) { View r = texRow(f); texList.addView(r); animateIn(r, i++, stagger); }
    }

    View texRow(final File f) {
        LinearLayout r = baseRow();
        final boolean active = f.getName().equals(TexStore.activeName(this));
        r.addView(titleBlock(f.getName().replaceAll("(?i)\\.zip$", ""), (f.length() / 1024) + " KB" + (active ? " · aktif" : "")));
        TextView del = text("✕", 16, SUB, false);
        del.setPadding(dp(14), dp(8), dp(14), dp(8));
        final SmoothSwitch sw = new SmoothSwitch(this);
        sw.setChecked(active, false);
        r.addView(del);
        r.addView(sw);
        r.setOnClickListener(v -> {
            sw.setChecked(!active, true);
            setTexture(active ? null : f.getName());
        });
        del.setOnClickListener(v -> new Thread(() -> {
            try { TexStore.delete(this, f); } catch (IOException ignore) {}
            runOnUiThread(() -> fillTex(false));
        }).start());
        return r;
    }

    void setTexture(final String name) {
        new Thread(() -> {
            String err = null;
            try { TexStore.setActive(this, name); } catch (Exception e) { err = e.getMessage(); }
            final String msg = err;
            runOnUiThread(() -> {
                if (msg != null) Toast.makeText(this, "Texture pack gagal: " + msg, Toast.LENGTH_LONG).show();
                fillTex(false);
            });
        }).start();
    }

    void fillApps(boolean stagger) {
        appList.removeAllViews();
        if (!is32BitOk())
            appList.addView(hint("HP ini tidak support aplikasi 32-bit, Minecraft 0.14.3 tidak bisa jalan di sini."));
        else if (scanning && apps.isEmpty()) appList.addView(hint("Mencari Minecraft di HP..."));
        else if (apps.isEmpty()) appList.addView(hint("Minecraft (armv7) tidak ketemu di HP ini.\nInstall dulu, atau pilih file APK manual di bawah."));
        int i = 0;
        for (McScanner.McApp a : apps) { View r = appRow(a); appList.addView(r); animateIn(r, i++, stagger); }
    }

    View appRow(final McScanner.McApp a) {
        LinearLayout r = baseRow();
        ImageView ic = new ImageView(this);
        if (a.icon != null) ic.setImageDrawable(a.icon);
        LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(dp(40), dp(40));
        ilp.rightMargin = dp(14);
        r.addView(ic, ilp);

        boolean selected = a.pkg.equals(sp.getString("app_pkg", "")) && ApkImporter.isImported(this);
        boolean busy = importing && a.pkg.equals(importingPkg);
        String status = busy ? " · menyiapkan..." : (selected ? " · dipakai" : "");
        r.addView(titleBlock(a.label, a.pkg + " · " + a.version + status));
        final SmoothSwitch sw = new SmoothSwitch(this);
        sw.setChecked(selected || busy, false);
        r.addView(sw);
        r.setOnClickListener(v -> selectApp(a));
        return r;
    }

    // ------------------------------------------------------------ scan & import
    void rescan() {
        if (scanning) return;
        scanning = true;
        fillApps(false);
        new Thread(() -> {
            final List<McScanner.McApp> found = McScanner.scan(this);
            runOnUiThread(() -> { scanning = false; apps = found; onScanned(); });
        }).start();
    }

    void onScanned() {
        String selPkg = sp.getString("app_pkg", "");
        McScanner.McApp sel = null;
        for (McScanner.McApp a : apps) if (a.pkg.equals(selPkg)) sel = a;
        boolean imported = ApkImporter.isImported(this);

        if (sel != null && (!imported || !sel.sig().equals(sp.getString("app_sig", "")))) {
            selectApp(sel); // belum di-import atau app-nya di-update
            return;
        }
        if (!imported) {
            if (apps.size() == 1) { selectApp(apps.get(0)); return; }
            if (apps.size() > 1) {
                Toast.makeText(this, "Ada " + apps.size() + " Minecraft di HP ini, pilih salah satu", Toast.LENGTH_LONG).show();
                selectTab(2, true);
            }
        }
        fillApps(true);
        updateInfo();
    }

    void selectApp(final McScanner.McApp a) {
        if (importing) return;
        if (a.pkg.equals(sp.getString("app_pkg", "")) && a.sig().equals(sp.getString("app_sig", ""))
                && ApkImporter.isImported(this)) return; // sudah dipakai
        importing = true;
        importingPkg = a.pkg;
        fillApps(false);
        new Thread(() -> {
            String err = null;
            try {
                ApkImporter.importFile(this, new File(a.apk));
                sp.edit().putString("app_pkg", a.pkg).putString("app_sig", a.sig()).commit();
            } catch (Exception e) { err = e.getMessage(); }
            final String msg = err;
            runOnUiThread(() -> {
                importing = false;
                importingPkg = null;
                if (msg != null) Toast.makeText(this, "Gagal: " + msg, Toast.LENGTH_LONG).show();
                else if (curTab == 2 && ApkImporter.isImported(this)) selectTab(0, true);
                fillApps(false);
                updateInfo();
            });
        }).start();
    }

    // ------------------------------------------------------------ actions
    boolean is32BitOk() {
        return Build.VERSION.SDK_INT < 21 || Build.SUPPORTED_32_BIT_ABIS.length > 0;
    }

    void openPicker(int req) {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("*/*");
        if (req != REQ_APK) i.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
        startActivityForResult(i, req);
    }

    void shake(View v) {
        ObjectAnimator.ofFloat(v, "translationX", 0, -dp(10), dp(10), -dp(6), dp(6), 0).setDuration(320).start();
    }

    void play() {
        if (!is32BitOk()) {
            shake(btnMain);
            Toast.makeText(this, "HP ini tidak support 32-bit", Toast.LENGTH_SHORT).show();
            return;
        }
        if (!ApkImporter.isImported(this)) {
            shake(btnMain);
            selectTab(2, true);
            Toast.makeText(this, "Pilih Minecraft di tab Aplikasi dulu", Toast.LENGTH_SHORT).show();
            return;
        }
        if (importing) { Toast.makeText(this, "Masih menyiapkan Minecraft...", Toast.LENGTH_SHORT).show(); return; }
        if (Build.VERSION.SDK_INT >= 23
                && checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.WRITE_EXTERNAL_STORAGE,
                    Manifest.permission.READ_EXTERNAL_STORAGE}, REQ_PERM);
            return;
        }
        try {
            ModManager.modsDir(this);
            Intent i = new Intent();
            i.setClassName(getPackageName(), "com.mojang.minecraftpe.MainActivity");
            startActivity(i);
            overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out);
        } catch (Throwable t) {
            CrashLog.write(this, "start game", t);
            showCrashIfAny();
        }
    }

    @Override public void onRequestPermissionsResult(int code, String[] perms, int[] res) {
        super.onRequestPermissionsResult(code, perms, res);
        if (code != REQ_PERM) return;
        if (res.length > 0 && res[0] == PackageManager.PERMISSION_GRANTED) play();
        else Toast.makeText(this, "Izin penyimpanan dibutuhkan buat main", Toast.LENGTH_LONG).show();
    }

    @Override protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (res != RESULT_OK || data == null) return;

        if (req == REQ_APK) {
            final Uri uri = data.getData();
            importing = true;
            importingPkg = null;
            info.setText("Mengimpor...");
            new Thread(() -> {
                String err = null;
                try {
                    ApkImporter.importApk(this, uri);
                    sp.edit().putString("app_pkg", "file").putString("app_sig", "file:" + System.currentTimeMillis()).commit();
                } catch (Exception e) { err = e.getMessage(); }
                final String msg = err;
                runOnUiThread(() -> {
                    importing = false;
                    if (msg != null) Toast.makeText(this, "Gagal: " + msg, Toast.LENGTH_LONG).show();
                    else selectTab(0, true);
                    fillApps(false);
                    updateInfo();
                });
            }).start();
            return;
        }

        List<Uri> uris = new ArrayList<>();
        if (data.getClipData() != null)
            for (int i = 0; i < data.getClipData().getItemCount(); i++) uris.add(data.getClipData().getItemAt(i).getUri());
        else if (data.getData() != null) uris.add(data.getData());

        int ok = 0, bad = 0;
        for (Uri u : uris) {
            boolean good = req == REQ_MOD ? importFile(u, ModStore.dir(this), ".js", true)
                    : importFile(u, TexStore.packs(this), ".zip", false);
            if (good) ok++; else bad++;
        }
        if (bad > 0) Toast.makeText(this, bad + " file ditolak (harus " + (req == REQ_MOD ? ".js" : ".zip") + ")",
                Toast.LENGTH_SHORT).show();
        if (req == REQ_MOD) fillMods(false); else fillTex(false);
    }

    String displayName(Uri uri) {
        try (Cursor c = getContentResolver().query(uri, null, null, null, null)) {
            if (c != null && c.moveToFirst()) return c.getString(c.getColumnIndex(OpenableColumns.DISPLAY_NAME));
        } catch (Exception ignore) {}
        return null;
    }

    boolean importFile(Uri uri, File dir, String ext, boolean enableMod) {
        String name = displayName(uri);
        if (name == null || !name.toLowerCase().endsWith(ext)) return false;
        name = name.replaceAll("[^A-Za-z0-9._ -]", "_");
        dir.mkdirs();
        try (InputStream in = getContentResolver().openInputStream(uri);
             OutputStream out = new FileOutputStream(new File(dir, name))) {
            ApkImporter.copy(in, out);
            if (enableMod) ModStore.setEnabled(this, name, true);
            return true;
        } catch (IOException e) { return false; }
    }
}
