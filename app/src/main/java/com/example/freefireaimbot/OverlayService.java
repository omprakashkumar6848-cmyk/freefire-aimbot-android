package com.example.freefireaimbot;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.util.DisplayMetrics;
import android.view.Gravity;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.Toast;
import androidx.core.app.NotificationCompat;

import java.util.List;

public class OverlayService extends Service implements AimbotManager.AimbotCallback {
    private WindowManager windowManager;
    private LinearLayout overlayView;
    private boolean isOverlayVisible = false;
    private AimbotManager aimbotManager;
    private TargetOverlay targetOverlay;
    private static final String CHANNEL_ID = "OverlayServiceChannel";

    @Override
    public void onCreate() {
        super.onCreate();
        createNotificationChannel();
        Notification notification = new NotificationCompat.Builder(this, CHANNEL_ID)
                .setContentTitle("Free Fire Aimbot")
                .setContentText("Running")
                .setSmallIcon(android.R.drawable.ic_menu_camera)
                .build();
        startForeground(1, notification);

        windowManager = (WindowManager) getSystemService(WINDOW_SERVICE);
        
        // 1. Initialize Shizuku FIRST
        ShizukuHelper.getInstance().initialize(this, null);
        
        // 2. Initialize AimbotManager
        aimbotManager = AimbotManager.getInstance();
        aimbotManager.initialize(this, this);

        // 3. Create UI and TargetOverlay
        createOverlayView();
        targetOverlay = new TargetOverlay(this);
    }

    private void createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel serviceChannel = new NotificationChannel(CHANNEL_ID, "Overlay Service", NotificationManager.IMPORTANCE_DEFAULT);
            getSystemService(NotificationManager.class).createNotificationChannel(serviceChannel);
        }
    }

    private void createOverlayView() {
        overlayView = new LinearLayout(this);
        overlayView.setOrientation(LinearLayout.VERTICAL);
        overlayView.setBackgroundColor(Color.parseColor("#88000000"));
        overlayView.setPadding(30, 30, 30, 30);

        Button aimBtn = new Button(this);
        aimBtn.setText("AIM: OFF");
        aimBtn.setOnClickListener(v -> {
            if (aimbotManager != null) {
                boolean isActive = aimbotManager.toggleAimbot();
                aimBtn.setText(isActive ? "AIM: ON" : "AIM: OFF");
                if (isActive && targetOverlay != null) targetOverlay.show();
                else if (targetOverlay != null) targetOverlay.hide();
            }
        });
        overlayView.addView(aimBtn);

        Button dragBtn = new Button(this);
        dragBtn.setText("TEST TOUCH");
        dragBtn.setOnClickListener(v -> {
            ShizukuHelper.getInstance().injectSwipeSendevent(0, 0, 0, 0, new ShizukuHelper.CommandCallback() {
                @Override
                public void onSuccess(String result) {
                    // Fix: Show Toast on Main Thread
                    new Handler(Looper.getMainLooper()).post(() -> 
                        Toast.makeText(OverlayService.this, "Touch Success", Toast.LENGTH_SHORT).show()
                    );
                }

                @Override
                public void onError(String error) {
                    // Fix: Show Toast on Main Thread
                    new Handler(Looper.getMainLooper()).post(() -> 
                        Toast.makeText(OverlayService.this, "Touch Failed: " + error, Toast.LENGTH_SHORT).show()
                    );
                }
            });
        });
        overlayView.addView(dragBtn);

        Button dumpBtn = new Button(this);
        dumpBtn.setText("DUMP TOUCH");
        dumpBtn.setOnClickListener(v -> ShizukuHelper.getInstance().dumpTouchEvents());
        overlayView.addView(dumpBtn);

        WindowManager.LayoutParams params = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.O ?
                        WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY :
                        WindowManager.LayoutParams.TYPE_PHONE,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE |
                        WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL |
                        WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH,
                PixelFormat.TRANSLUCENT
        );

        // Right side alignment
        params.gravity = Gravity.TOP | Gravity.RIGHT;
        params.x = 100;
        params.y = 100;

        windowManager.addView(overlayView, params);
        isOverlayVisible = true;
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        return START_STICKY;
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
        if (isOverlayVisible && overlayView != null) windowManager.removeView(overlayView);
        if (targetOverlay != null && targetOverlay.isShowing()) targetOverlay.hide();
        if (aimbotManager != null) aimbotManager.cleanup();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    @Override
    public void onTargetDetected(List<AimbotManager.DetectedObject> targets) {
        if (targetOverlay != null) targetOverlay.updateTargets(targets);
    }

    @Override
    public void onError(String error) {
    }

    @Override
    public void onDebug(String msg) {
        android.util.Log.d("OverlayService", msg);
    }
}
