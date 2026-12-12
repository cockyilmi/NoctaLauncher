package com.nocta.launcher;

import android.animation.ArgbEvaluator;
import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.View;
import android.view.animation.DecelerateInterpolator;

public class SmoothSwitch extends View {
    static final int OFF = 0xFF3A4152, ON = 0xFF7C5CFF;
    final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    final float d;
    float t; // 0..1
    boolean checked;
    ValueAnimator anim;

    public SmoothSwitch(Context c) { super(c); d = c.getResources().getDisplayMetrics().density; }

    public boolean isChecked() { return checked; }

    public void setChecked(boolean on, boolean animate) {
        checked = on;
        if (anim != null) anim.cancel();
        if (!animate) { t = on ? 1 : 0; invalidate(); return; }
        anim = ValueAnimator.ofFloat(t, on ? 1 : 0);
        anim.setDuration(220);
        anim.setInterpolator(new DecelerateInterpolator());
        anim.addUpdateListener(a -> { t = (float) a.getAnimatedValue(); invalidate(); });
        anim.start();
    }

    @Override protected void onMeasure(int w, int h) { setMeasuredDimension((int) (50 * d), (int) (30 * d)); }

    @Override protected void onDraw(Canvas c) {
        float w = getWidth(), h = getHeight(), r = h / 2f;
        p.setColor((Integer) new ArgbEvaluator().evaluate(t, OFF, ON));
        c.drawRoundRect(0, 0, w, h, r, r, p);
        float tr = r - 3 * d;
        float cx = r + t * (w - 2 * r);
        p.setColor(0xFFFFFFFF);
        c.drawCircle(cx, r, tr + t * 1.5f * d, p);
    }
}
