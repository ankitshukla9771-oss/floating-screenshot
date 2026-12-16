package com.screenshot.floating;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.graphics.Bitmap;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.drawable.GradientDrawable;
import android.hardware.display.DisplayManager;
import android.hardware.display.VirtualDisplay;
import android.media.Image;
import android.media.ImageReader;
import android.media.projection.MediaProjection;
import android.media.projection.MediaProjectionManager;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.provider.MediaStore;
import android.util.DisplayMetrics;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.ImageView;
import android.widget.Toast;

import java.io.OutputStream;
import java.nio.ByteBuffer;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

public class ScreenshotService extends Service {

    private static final String CHANNEL = "shot";

    private MediaProjection projection;
    private VirtualDisplay virtualDisplay;
    private ImageReader reader;
    private WindowManager wm;
    private ImageView button;
    private Handler handler;
    private int width, height;
    private boolean busy = false;
    private volatile boolean pendingSave = false;

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent == null) {
            stopSelf();
            return START_NOT_STICKY;
        }
        startAsForeground();
        if (projection != null) return START_NOT_STICKY;

        int code = intent.getIntExtra("code", 0);
        Intent data = Build.VERSION.SDK_INT >= 33
                ? intent.getParcelableExtra("data", Intent.class)
                : intent.getParcelableExtra("data");
        if (data == null) {
            stopSelf();
            return START_NOT_STICKY;
        }

        handler = new Handler(Looper.getMainLooper());
        MediaProjectionManager mpm = getSystemService(MediaProjectionManager.class);
        projection = mpm.getMediaProjection(code, data);
        if (projection == null) {
            stopSelf();
            return START_NOT_STICKY;
        }
        projection.registerCallback(new MediaProjection.Callback() {
            @Override
            public void onStop() {
                handler.post(ScreenshotService.this::stopSelf);
            }
        }, handler);

        setupDisplay();
        addFloatingButton();
        return START_NOT_STICKY;
    }

    private void startAsForeground() {
        NotificationManager nm = getSystemService(NotificationManager.class);
        nm.createNotificationChannel(new NotificationChannel(
                CHANNEL, "Screenshot", NotificationManager.IMPORTANCE_LOW));
        Notification n = new Notification.Builder(this, CHANNEL)
                .setContentTitle("Floating Screenshot चालू है")
                .setContentText("कैमरा बटन दबाकर screenshot लें")
                .setSmallIcon(android.R.drawable.ic_menu_camera)
                .setOngoing(true)
                .build();
        startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION);
    }

    private void setupDisplay() {
        wm = getSystemService(WindowManager.class);
        int dpi = getResources().getDisplayMetrics().densityDpi;
        if (Build.VERSION.SDK_INT >= 30) {
            Rect b = wm.getMaximumWindowMetrics().getBounds();
            width = b.width();
            height = b.height();
        } else {
            DisplayMetrics m = new DisplayMetrics();
            wm.getDefaultDisplay().getRealMetrics(m);
            width = m.widthPixels;
            height = m.heightPixels;
        }
        reader = ImageReader.newInstance(width, height, PixelFormat.RGBA_8888, 2);
        reader.setOnImageAvailableListener(r -> onFrame(), handler);
        virtualDisplay = projection.createVirtualDisplay("FloatingScreenshot",
                width, height, dpi,
                DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
                reader.getSurface(), null, handler);
    }

    private void onFrame() {
        if (reader == null) return;
        Image image = null;
        try {
            image = reader.acquireLatestImage();
        } catch (Exception ignored) {
        }
        if (image == null) return;
        if (pendingSave) {
            pendingSave = false;
            Bitmap bmp = toBitmap(image);
            finishCapture(bmp);
        } else {
            image.close();
        }
    }

    private void finishCapture(Bitmap bmp) {
        button.setVisibility(View.VISIBLE);
        busy = false;
        if (bmp == null) {
            toast("Screenshot नहीं मिला, दोबारा try करें");
            return;
        }
        new Thread(() -> save(bmp)).start();
    }

    private void addFloatingButton() {
        float density = getResources().getDisplayMetrics().density;
        int size = (int) (56 * density);
        int pad = (int) (14 * density);

        button = new ImageView(this);
        button.setImageResource(android.R.drawable.ic_menu_camera);
        button.setPadding(pad, pad, pad, pad);
        GradientDrawable bg = new GradientDrawable();
        bg.setShape(GradientDrawable.OVAL);
        bg.setColor(0xDD1E88E5);
        button.setBackground(bg);

        final WindowManager.LayoutParams lp = new WindowManager.LayoutParams(
                size, size,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
                PixelFormat.TRANSLUCENT);
        lp.gravity = Gravity.TOP | Gravity.START;
        lp.x = 0;
        lp.y = (int) (200 * density);

        final int touchSlop = (int) (10 * density);
        button.setOnTouchListener(new View.OnTouchListener() {
            int startX, startY;
            float downX, downY;
            boolean moved;

            @Override
            public boolean onTouch(View v, MotionEvent e) {
                switch (e.getAction()) {
                    case MotionEvent.ACTION_DOWN:
                        startX = lp.x;
                        startY = lp.y;
                        downX = e.getRawX();
                        downY = e.getRawY();
                        moved = false;
                        return true;
                    case MotionEvent.ACTION_MOVE:
                        int dx = (int) (e.getRawX() - downX);
                        int dy = (int) (e.getRawY() - downY);
                        if (Math.abs(dx) > touchSlop || Math.abs(dy) > touchSlop) moved = true;
                        if (moved) {
                            lp.x = startX + dx;
                            lp.y = startY + dy;
                            wm.updateViewLayout(button, lp);
                        }
                        return true;
                    case MotionEvent.ACTION_UP:
                        if (!moved) capture();
                        return true;
                }
                return false;
            }
        });
        wm.addView(button, lp);
    }

    private void capture() {
        if (busy || reader == null) return;
        busy = true;
        pendingSave = true;
        // Hiding the button changes the screen, which forces a fresh frame
        // to arrive at the listener (onFrame), so the button isn't in the shot.
        button.setVisibility(View.INVISIBLE);
        handler.postDelayed(this::captureFallback, 1500);
    }

    private void captureFallback() {
        if (!pendingSave) return;
        pendingSave = false;
        Image img = null;
        try {
            img = reader == null ? null : reader.acquireLatestImage();
        } catch (Exception ignored) {
        }
        finishCapture(img == null ? null : toBitmap(img));
    }

    private Bitmap toBitmap(Image img) {
        try {
            Image.Plane plane = img.getPlanes()[0];
            ByteBuffer buf = plane.getBuffer();
            int pixelStride = plane.getPixelStride();
            int rowStride = plane.getRowStride();
            Bitmap full = Bitmap.createBitmap(rowStride / pixelStride, height, Bitmap.Config.ARGB_8888);
            full.copyPixelsFromBuffer(buf);
            if (full.getWidth() == width) return full;
            Bitmap cropped = Bitmap.createBitmap(full, 0, 0, width, height);
            full.recycle();
            return cropped;
        } finally {
            img.close();
        }
    }

    private void save(Bitmap bmp) {
        String name = "Screenshot_"
                + new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(new Date()) + ".png";
        ContentValues v = new ContentValues();
        v.put(MediaStore.Images.Media.DISPLAY_NAME, name);
        v.put(MediaStore.Images.Media.MIME_TYPE, "image/png");
        v.put(MediaStore.Images.Media.RELATIVE_PATH,
                Environment.DIRECTORY_PICTURES + "/FloatingScreenshot");
        v.put(MediaStore.Images.Media.IS_PENDING, 1);

        ContentResolver cr = getContentResolver();
        Uri uri = cr.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, v);
        boolean ok = false;
        if (uri != null) {
            try (OutputStream os = cr.openOutputStream(uri)) {
                ok = os != null && bmp.compress(Bitmap.CompressFormat.PNG, 100, os);
            } catch (Exception ignored) {
            }
            if (ok) {
                v.clear();
                v.put(MediaStore.Images.Media.IS_PENDING, 0);
                cr.update(uri, v, null, null);
            } else {
                cr.delete(uri, null, null);
            }
        }
        bmp.recycle();
        final boolean saved = ok;
        handler.post(() -> toast(saved
                ? "Saved: Pictures/FloatingScreenshot"
                : "Save नहीं हुआ"));
    }

    private void toast(String msg) {
        Toast.makeText(this, msg, Toast.LENGTH_SHORT).show();
    }

    @Override
    public void onDestroy() {
        if (button != null && wm != null) {
            try {
                wm.removeView(button);
            } catch (Exception ignored) {
            }
            button = null;
        }
        if (virtualDisplay != null) {
            virtualDisplay.release();
            virtualDisplay = null;
        }
        if (reader != null) {
            reader.close();
            reader = null;
        }
        if (projection != null) {
            MediaProjection p = projection;
            projection = null;
            p.stop();
        }
        super.onDestroy();
    }
}
