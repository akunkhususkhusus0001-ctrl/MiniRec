package com.mini.rec;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.media.projection.MediaProjectionManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.view.Gravity;
import android.widget.*;

public class MainActivity extends Activity {
    static final String[] NAMES = {
        "Super hemat · 540p · ±2.6 MB/menit",
        "Hemat · 720p · ±4.5 MB/menit",
        "Seimbang · 720p 30fps · ±9 MB/menit",
        "HD · 1080p 30fps · ±19 MB/menit"};
    RadioGroup rg;
    CheckBox mic, cap;
    boolean notifAsked;

    int dp(int v) { return (int) (v * getResources().getDisplayMetrics().density); }

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        int p = dp(22);
        root.setPadding(p, p * 2, p, p);

        TextView t = new TextView(this);
        t.setText("Mini Rec");
        t.setTextSize(30);
        t.setTextColor(0xFFD32F2F);
        root.addView(t);

        TextView s = new TextView(this);
        s.setText("Perekam layar super ringan + coret-coret layar.\nPilih kualitas:");
        s.setPadding(0, dp(8), 0, dp(12));
        root.addView(s);

        rg = new RadioGroup(this);
        for (int i = 0; i < NAMES.length; i++) {
            RadioButton rb = new RadioButton(this);
            rb.setId(100 + i);
            rb.setText(NAMES[i]);
            rg.addView(rb);
        }
        rg.check(101);
        root.addView(rg);

        mic = new CheckBox(this);
        mic.setText("Rekam suara mikrofon");
        root.addView(mic);

        cap = new CheckBox(this);
        cap.setText("Otomatis berhenti di 5 MB");
        cap.setChecked(true);
        root.addView(cap);

        Button go = new Button(this);
        go.setText("▶  MULAI REKAM");
        go.setOnClickListener(v -> go());
        root.addView(go);

        TextView h = new TextView(this);
        h.setText("\nCara pakai: tekan Mulai → izinkan → layar mulai direkam. "
            + "Di panel melayang: ✏️ aktifkan coret (tinta), 🎨 ganti warna, ⏳ tinta memudar, "
            + "🗑 hapus coretan, ⏸ jeda, ⏹ stop, – kecilkan panel (jadi tombol REC). "
            + "Saat ✏️ aktif, layar tidak bisa disentuh ke aplikasi di bawah.\n\n"
            + "Hasil: Galeri › Movies/MiniRec");
        h.setTextSize(13);
        h.setGravity(Gravity.START);
        root.addView(h);

        ScrollView sv = new ScrollView(this);
        sv.addView(root);
        setContentView(sv);
    }

    void go() {
        if (!Settings.canDrawOverlays(this)) {
            Toast.makeText(this, "Izinkan 'Tampil di atas aplikasi lain', lalu kembali ke sini", Toast.LENGTH_LONG).show();
            startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + getPackageName())));
            return;
        }
        if (mic.isChecked() && checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, 2);
            return;
        }
        if (Build.VERSION.SDK_INT >= 33 && !notifAsked
            && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            notifAsked = true;
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 3);
            return;
        }
        MediaProjectionManager m = (MediaProjectionManager) getSystemService(MEDIA_PROJECTION_SERVICE);
        startActivityForResult(m.createScreenCaptureIntent(), 1);
    }

    @Override
    public void onRequestPermissionsResult(int rc, String[] p, int[] g) {
        if (rc == 2 && (g.length == 0 || g[0] != PackageManager.PERMISSION_GRANTED)) mic.setChecked(false);
        go();
    }

    @Override
    protected void onActivityResult(int rq, int rc, Intent d) {
        if (rq == 1 && rc == RESULT_OK && d != null) {
            Intent s = new Intent(this, RecService.class);
            s.putExtra("code", rc);
            s.putExtra("data", d);
            s.putExtra("preset", rg.getCheckedRadioButtonId() - 100);
            s.putExtra("mic", mic.isChecked());
            s.putExtra("cap", cap.isChecked());
            startForegroundService(s);
            finish();
        }
    }
}
