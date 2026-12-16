package com.screenshot.floating;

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
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

public class MainActivity extends Activity {

    private static final int REQ_CAPTURE = 1001;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        int pad = (int) (24 * getResources().getDisplayMetrics().density);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setGravity(Gravity.CENTER);
        root.setPadding(pad, pad, pad, pad);

        TextView info = new TextView(this);
        info.setText("Start दबाएँ, permission दें और \"Entire screen / पूरी स्क्रीन\" चुनें।\n"
                + "फिर कोई भी ऐप खोलें और floating कैमरा बटन दबाकर screenshot लें।\n"
                + "Screenshots: Pictures/FloatingScreenshot");
        info.setTextSize(16);
        info.setPadding(0, 0, 0, pad);

        Button start = new Button(this);
        start.setText("Start");
        start.setOnClickListener(v -> startFlow());

        Button stop = new Button(this);
        stop.setText("Stop");
        stop.setOnClickListener(v -> {
            stopService(new Intent(this, ScreenshotService.class));
            Toast.makeText(this, "बंद हो गया", Toast.LENGTH_SHORT).show();
        });

        root.addView(info);
        root.addView(start);
        root.addView(stop);
        setContentView(root);
    }

    private void startFlow() {
        if (Build.VERSION.SDK_INT >= 33
                && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 2);
        }
        if (!Settings.canDrawOverlays(this)) {
            Toast.makeText(this, "\"Display over other apps\" ऑन करें, फिर वापस आकर Start दबाएँ",
                    Toast.LENGTH_LONG).show();
            startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:" + getPackageName())));
            return;
        }
        MediaProjectionManager mpm = getSystemService(MediaProjectionManager.class);
        startActivityForResult(mpm.createScreenCaptureIntent(), REQ_CAPTURE);
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != REQ_CAPTURE) return;
        if (resultCode != RESULT_OK || data == null) {
            Toast.makeText(this, "Permission नहीं मिली", Toast.LENGTH_SHORT).show();
            return;
        }
        Intent svc = new Intent(this, ScreenshotService.class);
        svc.putExtra("code", resultCode);
        svc.putExtra("data", data);
        startForegroundService(svc);
        moveTaskToBack(true);
    }
}
