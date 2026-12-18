package com.mini.rec;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.View;
import java.util.ArrayList;
import java.util.Iterator;

public class DrawView extends View {
    static class S { Path p = new Path(); int c; long end; }

    final ArrayList<S> list = new ArrayList<>();
    S cur;
    int color = 0xFFFF3B30;
    boolean fade = true;
    final Paint pt = new Paint(Paint.ANTI_ALIAS_FLAG);
    float lx, ly;

    public DrawView(Context c) {
        super(c);
        pt.setStyle(Paint.Style.STROKE);
        pt.setStrokeWidth(c.getResources().getDisplayMetrics().density * 6);
        pt.setStrokeCap(Paint.Cap.ROUND);
        pt.setStrokeJoin(Paint.Join.ROUND);
    }

    void clear() { list.clear(); cur = null; invalidate(); }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        float x = e.getX(), y = e.getY();
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                cur = new S(); cur.c = color;
                cur.p.moveTo(x, y); cur.p.lineTo(x + 0.1f, y);
                list.add(cur); lx = x; ly = y;
                break;
            case MotionEvent.ACTION_MOVE:
                if (cur != null) { cur.p.quadTo(lx, ly, (x + lx) / 2, (y + ly) / 2); lx = x; ly = y; }
                break;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                if (cur != null) { cur.end = SystemClock.uptimeMillis(); cur = null; }
                break;
        }
        invalidate();
        return true;
    }

    @Override
    protected void onDraw(Canvas cv) {
        long now = SystemClock.uptimeMillis();
        boolean more = false;
        for (Iterator<S> it = list.iterator(); it.hasNext(); ) {
            S s = it.next();
            int a = 255;
            if (fade && s.end > 0) {
                long age = now - s.end;
                if (age > 2500) { it.remove(); continue; }
                if (age > 1500) a = (int) (255 * (1 - (age - 1500) / 1000f));
            }
            pt.setColor(s.c);
            pt.setAlpha(a);
            cv.drawPath(s.p, pt);
            more = true;
        }
        if (more && fade) postInvalidateOnAnimation();
    }
}
