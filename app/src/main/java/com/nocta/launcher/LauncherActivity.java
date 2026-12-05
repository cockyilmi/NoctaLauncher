package com.nocta.launcher;

import android.animation.ObjectAnimator;
import android.Manifest;
import android.app.Activity;
import android.content.pm.PackageManager;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.database.Cursor;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.content.res.ColorStateList;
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
import java.util.List;

public class LauncherActivity extends Activity {
    static final int REQ_APK = 1, REQ_MOD = 2;
    static final int BG1 = 0xFF0C0F16, BG2 = 0xFF171C2B, CARD = 0xFF1B2130, ACCENT = 0xFF7C5CFF,
            TEXT = 0xFFF2F4FA, SUB = 0xFF8C94A8;

    FrameLayout leftPanel;
    LinearLayout pickView, modView, modList, rightCol;
    TextView modCount, emptyText, apkStatus;
    TextView btnMain, btnImportMod;
    boolean shownImported;
    float d;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        d = getResources().getDisplayMetrics().density;
        CrashLog.boot(this, "LauncherActivity.onCreate mulai", false);
        try {
            buildUi();
            CrashLog.boot(this, "UI dibangun", false);
            refresh(false);
            CrashLog.boot(this, "refresh selesai", false);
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
                .setPositiveButton("Salin", (d, w) -> {
                    ((ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE))
                            .setPrimaryClip(ClipData.newPlainText("nocta crash", log));
                    Toast.makeText(this, "Disalin", Toast.LENGTH_SHORT).show();
                })
                .setNegativeButton("Hapus", (d, w) -> CrashLog.clear(this))
                .setNeutralButton("Tutup", null)
                .show();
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
            if (a == MotionEvent.ACTION_DOWN) x.animate().scaleX(.96f).scaleY(.96f).setDuration(90).start();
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

    void buildUi() {
        FrameLayout root = new FrameLayout(this);
        GradientDrawable bg = new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[]{BG1, BG2});
        root.setBackground(bg);

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setPadding(dp(28), dp(20), dp(28), dp(20));
        root.addView(row, new FrameLayout.LayoutParams(-1, -1));

        // ===== KIRI (dari kiri sampai agak kanan) =====
        leftPanel = new FrameLayout(this);
        leftPanel.setBackground(rounded(CARD, 24));
        leftPanel.setElevation(dp(6));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -1, 3f);
        lp.rightMargin = dp(20);
        row.addView(leftPanel, lp);

        // -- tampilan sebelum APK: "Masukan APK"
        pickView = new LinearLayout(this);
        pickView.setOrientation(LinearLayout.VERTICAL);
        pickView.setGravity(Gravity.CENTER);
        TextView plus = text("+", 54, ACCENT, true);
        plus.setGravity(Gravity.CENTER);
        TextView pickTitle = text("Masukan APK", 26, TEXT, true);
        pickTitle.setGravity(Gravity.CENTER);
        apkStatus = text("Pilih file APK Minecraft 0.14.3 milik kamu", 13, SUB, false);
        apkStatus.setGravity(Gravity.CENTER);
        apkStatus.setPadding(dp(24), dp(6), dp(24), 0);
        pickView.addView(plus);
        pickView.addView(pickTitle);
        pickView.addView(apkStatus);
        ripple(pickView, 0x00000000, 24);
        pickView.setOnClickListener(v -> openPicker(REQ_APK));
        leftPanel.addView(pickView, new FrameLayout.LayoutParams(-1, -1));

        // -- tampilan sesudah APK: list mod
        modView = new LinearLayout(this);
        modView.setOrientation(LinearLayout.VERTICAL);
        modView.setPadding(dp(22), dp(18), dp(22), dp(10));
        LinearLayout head = new LinearLayout(this);
        head.setGravity(Gravity.CENTER_VERTICAL);
        TextView ttl = text("Mod", 24, TEXT, true);
        modCount = text("", 13, SUB, false);
        modCount.setPadding(dp(12), 0, 0, 0);
        View sp = new View(this);
        TextView change = text("Ganti APK", 13, ACCENT, true);
        change.setPadding(dp(12), dp(8), dp(12), dp(8));
        change.setOnClickListener(v -> openPicker(REQ_APK));
        head.addView(ttl);
        head.addView(modCount);
        head.addView(sp, new LinearLayout.LayoutParams(0, 1, 1f));
        head.addView(change);
        modView.addView(head);

        ScrollView sv = new ScrollView(this);
        sv.setVerticalScrollBarEnabled(false);
        sv.setOverScrollMode(View.OVER_SCROLL_NEVER);
        modList = new LinearLayout(this);
        modList.setOrientation(LinearLayout.VERTICAL);
        sv.addView(modList, new ViewGroup.LayoutParams(-1, -2));
        modView.addView(sv, new LinearLayout.LayoutParams(-1, 0, 1f));

        emptyText = text("Belum ada mod.\nTekan \"Import Mod\" untuk menambah file .js", 14, SUB, false);
        emptyText.setGravity(Gravity.CENTER);
        FrameLayout.LayoutParams ep = new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER);
        leftPanel.addView(modView, new FrameLayout.LayoutParams(-1, -1));
        leftPanel.addView(emptyText, ep);

        // ===== KANAN: Main + Import Mod =====
        rightCol = new LinearLayout(this);
        rightCol.setOrientation(LinearLayout.VERTICAL);
        rightCol.setGravity(Gravity.CENTER_VERTICAL);
        row.addView(rightCol, new LinearLayout.LayoutParams(0, -1, 1f));

        ImageView logo = new ImageView(this);
        logo.setImageResource(R.drawable.nocta_logo);
        logo.setAdjustViewBounds(true);
        LinearLayout.LayoutParams lg = new LinearLayout.LayoutParams(dp(84), dp(84));
        lg.gravity = Gravity.CENTER_HORIZONTAL;
        lg.bottomMargin = dp(16);
        rightCol.addView(logo, lg);

        btnMain = button("Main", ACCENT);
        btnMain.setOnClickListener(v -> play());
        rightCol.addView(btnMain, new LinearLayout.LayoutParams(-1, dp(84)));

        btnImportMod = button("Import Mod", 0xFF262D40);
        btnImportMod.setTextSize(16);
        btnImportMod.setOnClickListener(v -> openPicker(REQ_MOD));
        LinearLayout.LayoutParams ip = new LinearLayout.LayoutParams(-1, dp(60));
        ip.topMargin = dp(14);
        rightCol.addView(btnImportMod, ip);

        TextView ver = text("v" + NoctaApp.BUILD, 11, SUB, false);
        ver.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams vp = new LinearLayout.LayoutParams(-1, -2);
        vp.topMargin = dp(12);
        rightCol.addView(ver, vp);

        setContentView(root);
    }

    // ---------------- state ----------------
    void refresh(boolean animate) {
        boolean imported = ApkImporter.isImported(this);
        boolean first = !animate;
        if (!is32BitOk()) {
            apkStatus.setText("HP ini tidak support aplikasi 32-bit, jadi Minecraft 0.14.3 tidak bisa jalan di sini.");
        }

        if (first) {
            pickView.setVisibility(imported ? View.GONE : View.VISIBLE);
            modView.setVisibility(imported ? View.VISIBLE : View.GONE);
            btnImportMod.setVisibility(imported ? View.VISIBLE : View.GONE);
            btnMain.setAlpha(imported ? 1f : .4f);
            shownImported = imported;
            if (imported) fillMods(true);
            else emptyText.setVisibility(View.GONE);
            return;
        }

        if (imported && !shownImported) {
            // morph: "Masukan APK" -> list mod, Import Mod slide masuk dari kanan
            fadeOut(pickView);
            modView.setVisibility(View.VISIBLE);
            modView.setAlpha(0f);
            modView.animate().alpha(1f).setStartDelay(150).setDuration(300).start();
            fillMods(true);
            btnImportMod.setVisibility(View.VISIBLE);
            btnImportMod.setAlpha(0f);
            btnImportMod.setTranslationX(dp(60));
            btnImportMod.animate().alpha(1f).translationX(0).setStartDelay(250).setDuration(380)
                    .setInterpolator(new DecelerateInterpolator(2f)).start();
            btnMain.animate().alpha(1f).setDuration(300).start();
        } else if (imported) {
            fillMods(false);
        }
        shownImported = imported;
    }

    void fadeOut(final View v) {
        v.animate().alpha(0f).scaleX(.96f).scaleY(.96f).setDuration(220).withEndAction(() -> {
            v.setVisibility(View.GONE);
            v.setAlpha(1f); v.setScaleX(1f); v.setScaleY(1f);
        }).start();
    }

    boolean is32BitOk() {
        return Build.VERSION.SDK_INT < 21 || Build.SUPPORTED_32_BIT_ABIS.length > 0;
    }

    void fillMods(boolean stagger) {
        modList.removeAllViews();
        List<File> mods = ModStore.list(this);
        String[] info = ApkImporter.inspect(this);
        modCount.setText(mods.size() + " mod  " + info[0]);
        if (info[1] != null) Toast.makeText(this, info[1], Toast.LENGTH_LONG).show();
        emptyText.setVisibility(mods.isEmpty() ? View.VISIBLE : View.GONE);
        int i = 0;
        for (final File f : mods) {
            View r = modRow(f);
            modList.addView(r);
            r.setAlpha(0f);
            r.setTranslationX(dp(36));
            r.animate().alpha(1f).translationX(0).setStartDelay(stagger ? Math.min(i, 8) * 45L : 0)
                    .setDuration(320).setInterpolator(new DecelerateInterpolator(2f)).start();
            i++;
        }
    }

    View modRow(final File f) {
        LinearLayout r = new LinearLayout(this);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPadding(dp(16), dp(12), dp(14), dp(12));
        ripple(r, 0xFF232A3D, 16);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = dp(10);
        r.setLayoutParams(lp);

        LinearLayout info = new LinearLayout(this);
        info.setOrientation(LinearLayout.VERTICAL);
        String name = f.getName().replaceAll("\\.js$", "");
        TextView n = text(name, 16, TEXT, true);
        n.setSingleLine(true);
        TextView s = text(ModStore.desc(f), 12, SUB, false);
        s.setSingleLine(true);
        info.addView(n);
        info.addView(s);
        r.addView(info, new LinearLayout.LayoutParams(0, -2, 1f));

        TextView del = text("✕", 16, SUB, false);
        del.setPadding(dp(14), dp(8), dp(14), dp(8));
        del.setOnClickListener(v -> v.animate().alpha(0).setDuration(1).start());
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

    // ---------------- actions ----------------
    void openPicker(int req) {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("*/*");
        if (req == REQ_MOD) i.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
        startActivityForResult(i, req);
    }

    void play() {
        if (!is32BitOk() || !ApkImporter.isImported(this)) {
            ObjectAnimator.ofFloat(btnMain, "translationX", 0, -dp(10), dp(10), -dp(6), dp(6), 0).setDuration(320).start();
            Toast.makeText(this, is32BitOk() ? "Masukan APK dulu" : "HP ini tidak support 32-bit", Toast.LENGTH_SHORT).show();
            return;
        }
        if (Build.VERSION.SDK_INT >= 23
                && checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.WRITE_EXTERNAL_STORAGE,
                    Manifest.permission.READ_EXTERNAL_STORAGE}, 77);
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

    @Override protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (res != RESULT_OK || data == null) return;

        if (req == REQ_APK) {
            final Uri uri = data.getData();
            apkStatus.setText("Mengimpor...");
            new Thread(() -> {
                try {
                    ApkImporter.importApk(this, uri);
                    runOnUiThread(() -> refresh(true));
                } catch (final Exception e) {
                    runOnUiThread(() -> {
                        apkStatus.setText("Gagal: " + e.getMessage());
                    });
                }
            }).start();
        } else if (req == REQ_MOD) {
            int ok = 0, bad = 0;
            if (data.getClipData() != null) {
                for (int i = 0; i < data.getClipData().getItemCount(); i++)
                    if (importMod(data.getClipData().getItemAt(i).getUri())) ok++; else bad++;
            } else if (data.getData() != null) {
                if (importMod(data.getData())) ok++; else bad++;
            }
            if (bad > 0) Toast.makeText(this, bad + " file ditolak (harus .js)", Toast.LENGTH_SHORT).show();
            fillMods(false);
        }
    }

    @Override public void onRequestPermissionsResult(int code, String[] perms, int[] res) {
        super.onRequestPermissionsResult(code, perms, res);
        if (code != 77) return;
        if (res.length > 0 && res[0] == PackageManager.PERMISSION_GRANTED) play();
        else Toast.makeText(this, "Izin penyimpanan dibutuhkan buat main", Toast.LENGTH_LONG).show();
    }

    boolean importMod(Uri uri) {
        String name = null;
        try (Cursor c = getContentResolver().query(uri, null, null, null, null)) {
            if (c != null && c.moveToFirst()) name = c.getString(c.getColumnIndex(OpenableColumns.DISPLAY_NAME));
        } catch (Exception ignore) {}
        if (name == null || !name.toLowerCase().endsWith(".js")) return false;
        name = name.replaceAll("[^A-Za-z0-9._ -]", "_");
        try (InputStream in = getContentResolver().openInputStream(uri);
             OutputStream out = new FileOutputStream(new File(ModStore.dir(this), name))) {
            ApkImporter.copy(in, out);
            ModStore.setEnabled(this, name, true);
            return true;
        } catch (IOException e) { return false; }
    }
}
