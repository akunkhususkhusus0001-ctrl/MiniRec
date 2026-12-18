package com.mini.rec;

import android.app.*;
import android.content.ContentValues;
import android.content.Intent;
import android.database.Cursor;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.graphics.drawable.GradientDrawable;
import android.hardware.display.DisplayManager;
import android.hardware.display.VirtualDisplay;
import android.media.MediaCodecInfo;
import android.media.MediaCodecList;
import android.media.MediaRecorder;
import android.media.projection.MediaProjection;
import android.media.projection.MediaProjectionManager;
import android.net.Uri;
import android.os.*;
import android.provider.MediaStore;
import android.util.DisplayMetrics;
import android.view.*;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

public class RecService extends Service {
    static final int[] SHORT = {540, 720, 720, 1080};
    static final int[] FPS = {20, 24, 30, 30};
    static final int[] BR = {350000, 600000, 1200000, 2500000};
    static final int[] COLORS = {0xFFFF3B30, 0xFFFFD60A, 0xFF34C759, 0xFF0A84FF, 0xFFFFFFFF};

    MediaProjection mp;
    MediaRecorder rec;
    VirtualDisplay vd;
    WindowManager wm;
    DrawView dv;
    LinearLayout bar;
    WindowManager.LayoutParams dlp, blp;
    Uri uri;
    ParcelFileDescriptor pfd;
    boolean running, paused, drawOn, stopping;
    int colorIdx;
    float dens = 3;

    @Override public IBinder onBind(Intent i) { return null; }

    int dp(int v) { return (int) (v * dens); }

    @Override
    public int onStartCommand(Intent in, int f, int id) {
        if (in != null && "stop".equals(in.getAction())) { stopRec(); return START_NOT_STICKY; }
        if (running || in == null) return START_NOT_STICKY;
        try {
            start(in);
        } catch (Exception e) {
            Toast.makeText(this, "Gagal: " + e.getMessage(), Toast.LENGTH_LONG).show();
            stopRec();
        }
        return START_NOT_STICKY;
    }

    @SuppressWarnings("deprecation")
    void start(Intent in) throws Exception {
        dens = getResources().getDisplayMetrics().density;
        boolean mic = in.getBooleanExtra("mic", false);
        boolean cap = in.getBooleanExtra("cap", true);
        int pr = in.getIntExtra("preset", 1);

        NotificationManager nm = getSystemService(NotificationManager.class);
        nm.createNotificationChannel(new NotificationChannel("rec", "Rekam", NotificationManager.IMPORTANCE_LOW));
        PendingIntent pi = PendingIntent.getService(this, 0,
            new Intent(this, RecService.class).setAction("stop"), PendingIntent.FLAG_IMMUTABLE);
        Notification n = new Notification.Builder(this, "rec")
            .setSmallIcon(android.R.drawable.ic_media_play)
            .setContentTitle("Sedang merekam layar")
            .setContentText("Ketuk Stop untuk selesai")
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Stop", pi)
            .build();
        int type = 32 | (mic ? 128 : 0); // mediaProjection | microphone
        startForeground(1, n, type);

        wm = (WindowManager) getSystemService(WINDOW_SERVICE);
        mp = ((MediaProjectionManager) getSystemService(MEDIA_PROJECTION_SERVICE))
            .getMediaProjection(in.getIntExtra("code", 0), (Intent) in.getParcelableExtra("data"));
        mp.registerCallback(new MediaProjection.Callback() {
            @Override public void onStop() { stopRec(); }
        }, new Handler(Looper.getMainLooper()));

        DisplayMetrics dm = new DisplayMetrics();
        getSystemService(DisplayManager.class).getDisplay(0).getRealMetrics(dm);
        int W = dm.widthPixels, H = dm.heightPixels;
        float sc = Math.min(1f, (float) SHORT[pr] / Math.min(W, H));
        int w = (Math.round(W * sc) / 4) * 4, h = (Math.round(H * sc) / 4) * 4;

        String name = "Rec_" + new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(new Date()) + ".mp4";
        ContentValues cv = new ContentValues();
        cv.put(MediaStore.Video.Media.DISPLAY_NAME, name);
        cv.put(MediaStore.Video.Media.MIME_TYPE, "video/mp4");
        cv.put(MediaStore.Video.Media.RELATIVE_PATH, "Movies/MiniRec");
        cv.put(MediaStore.Video.Media.IS_PENDING, 1);
        uri = getContentResolver().insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, cv);
        pfd = getContentResolver().openFileDescriptor(uri, "rw");

        boolean hevc = hasHevc();
        try {
            prep(mic, cap, w, h, pr, hevc);
        } catch (Exception e) {
            if (!hevc) throw e;
            prep(mic, cap, w, h, pr, false);
        }
        vd = mp.createVirtualDisplay("rec", w, h, dm.densityDpi,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR, rec.getSurface(), null, null);
        rec.start();
        running = true;
        addOverlay();
    }

    boolean hasHevc() {
        for (MediaCodecInfo i : new MediaCodecList(MediaCodecList.REGULAR_CODECS).getCodecInfos()) {
            if (!i.isEncoder()) continue;
            for (String t : i.getSupportedTypes()) if (t.equalsIgnoreCase("video/hevc")) return true;
        }
        return false;
    }

    @SuppressWarnings("deprecation")
    void prep(boolean mic, boolean cap, int w, int h, int pr, boolean hevc) throws Exception {
        if (rec != null) rec.release();
        rec = new MediaRecorder();
        if (mic) rec.setAudioSource(MediaRecorder.AudioSource.MIC);
        rec.setVideoSource(MediaRecorder.VideoSource.SURFACE);
        rec.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4);
        rec.setVideoEncoder(hevc ? MediaRecorder.VideoEncoder.HEVC : MediaRecorder.VideoEncoder.H264);
        if (mic) {
            rec.setAudioEncoder(MediaRecorder.AudioEncoder.AAC);
            rec.setAudioChannels(1);
            rec.setAudioSamplingRate(44100);
            rec.setAudioEncodingBitRate(48000);
        }
        rec.setVideoSize(w, h);
        rec.setVideoFrameRate(FPS[pr]);
        rec.setVideoEncodingBitRate(hevc ? BR[pr] : (int) (BR[pr] * 1.4));
        if (cap) rec.setMaxFileSize(5000000L);
        rec.setOutputFile(pfd.getFileDescriptor());
        rec.setOnInfoListener((mr, what, extra) -> {
            if (what == MediaRecorder.MEDIA_RECORDER_INFO_MAX_FILESIZE_REACHED) stopRec();
        });
        rec.prepare();
    }

    TextView btn(String s) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(20);
        t.setTextColor(Color.WHITE);
        t.setGravity(Gravity.CENTER);
        t.setPadding(dp(8), dp(6), dp(8), dp(6));
        return t;
    }

    class Drag implements View.OnTouchListener {
        float sx, sy; int ox, oy; boolean moved;
        @Override public boolean onTouch(View v, MotionEvent e) {
            switch (e.getAction()) {
                case MotionEvent.ACTION_DOWN:
                    sx = e.getRawX(); sy = e.getRawY(); ox = blp.x; oy = blp.y; moved = false; return true;
                case MotionEvent.ACTION_MOVE:
                    float dx = e.getRawX() - sx, dy = e.getRawY() - sy;
                    if (Math.abs(dx) + Math.abs(dy) > dp(6)) moved = true;
                    if (moved) { blp.x = ox + (int) dx; blp.y = oy + (int) dy; wm.updateViewLayout(bar, blp); }
                    return true;
                case MotionEvent.ACTION_UP:
                    if (!moved) v.performClick();
                    return true;
            }
            return false;
        }
    }

    void addOverlay() {
        int T = WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY;
        dv = new DrawView(this);
        dlp = new WindowManager.LayoutParams(-1, -1, T,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT);
        dlp.gravity = Gravity.TOP | Gravity.LEFT;
        wm.addView(dv, dlp);

        bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(0xCC202020);
        bg.setCornerRadius(dp(26));
        bar.setBackground(bg);
        bar.setPadding(dp(4), dp(2), dp(4), dp(2));

        final TextView grip = btn("≡"), pen = btn("✏️"), col = btn("●"), fad = btn("⏳"),
            clr = btn("🗑"), pau = btn("⏸"), stp = btn("⏹"), min = btn("–"), bub = btn("REC");
        col.setTextColor(COLORS[0]);
        pen.setAlpha(0.5f);
        bub.setTextSize(13);
        GradientDrawable bb = new GradientDrawable();
        bb.setColor(0xFFD32F2F); bb.setCornerRadius(dp(20));
        bub.setBackground(bb);
        bub.setVisibility(View.GONE);
        final View[] items = {grip, pen, col, fad, clr, pau, stp, min};
        for (View v : items) bar.addView(v);
        bar.addView(bub);

        Drag d = new Drag();
        grip.setOnTouchListener(d);
        bub.setOnTouchListener(d);

        pen.setOnClickListener(v -> {
            drawOn = !drawOn;
            if (drawOn) dlp.flags &= ~WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE;
            else dlp.flags |= WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE;
            wm.updateViewLayout(dv, dlp);
            pen.setAlpha(drawOn ? 1f : 0.5f);
        });
        col.setOnClickListener(v -> {
            colorIdx = (colorIdx + 1) % COLORS.length;
            dv.color = COLORS[colorIdx];
            col.setTextColor(COLORS[colorIdx]);
        });
        fad.setOnClickListener(v -> { dv.fade = !dv.fade; fad.setAlpha(dv.fade ? 1f : 0.5f); dv.invalidate(); });
        clr.setOnClickListener(v -> dv.clear());
        pau.setOnClickListener(v -> {
            try {
                if (!paused) { rec.pause(); paused = true; pau.setText("▶"); }
                else { rec.resume(); paused = false; pau.setText("⏸"); }
            } catch (Exception e) { }
        });
        stp.setOnClickListener(v -> stopRec());
        min.setOnClickListener(v -> {
            for (View x : items) x.setVisibility(View.GONE);
            bub.setVisibility(View.VISIBLE);
        });
        bub.setOnClickListener(v -> {
            for (View x : items) x.setVisibility(View.VISIBLE);
            bub.setVisibility(View.GONE);
        });

        blp = new WindowManager.LayoutParams(-2, -2, T,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE, PixelFormat.TRANSLUCENT);
        blp.gravity = Gravity.TOP | Gravity.LEFT;
        blp.x = dp(12); blp.y = dp(160);
        wm.addView(bar, blp);
    }

    void removeOverlay() {
        try { if (dv != null) wm.removeView(dv); } catch (Exception e) { }
        try { if (bar != null) wm.removeView(bar); } catch (Exception e) { }
        dv = null; bar = null;
    }

    void stopRec() {
        if (stopping) return;
        stopping = true;
        boolean ok = false;
        try { if (rec != null && running) { rec.stop(); ok = true; } } catch (RuntimeException e) { }
        try { if (rec != null) rec.release(); } catch (Exception e) { }
        rec = null;
        try { if (vd != null) vd.release(); } catch (Exception e) { }
        try { if (mp != null) mp.stop(); } catch (Exception e) { }
        removeOverlay();
        try { if (pfd != null) pfd.close(); } catch (Exception e) { }
        if (uri != null) {
            try {
                if (ok) {
                    ContentValues cv = new ContentValues();
                    cv.put(MediaStore.Video.Media.IS_PENDING, 0);
                    getContentResolver().update(uri, cv, null, null);
                    long size = 0;
                    Cursor c = getContentResolver().query(uri, new String[]{MediaStore.MediaColumns.SIZE}, null, null, null);
                    if (c != null) { if (c.moveToFirst()) size = c.getLong(0); c.close(); }
                    Toast.makeText(this, String.format(Locale.US, "Tersimpan di Movies/MiniRec (%.1f MB)", size / 1048576.0),
                        Toast.LENGTH_LONG).show();
                } else {
                    getContentResolver().delete(uri, null, null);
                }
            } catch (Exception e) { }
        }
        running = false;
        stopForeground(STOP_FOREGROUND_REMOVE);
        stopSelf();
    }
}
