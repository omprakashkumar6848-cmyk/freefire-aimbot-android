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
import android.view.Gravity;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import androidx.core.app.NotificationCompat;

import java.util.List;

public class OverlayService extends Service implements AimbotManager.AimbotCallback {
    private WindowManager windowManager;
    private LinearLayout overlayView;
    private boolean isOverlayVisible = false;
    private TextView statusText;

    private AimbotManager aimbotManager;
    private TargetOverlay targetOverlay;
    private static final String CHANNEL_ID = "OverlayServiceChannel";

    private Handler uiHandler;
    private Runnable statusUpdater;

    @Override
    public void onCreate() {
        super.onCreate();

        createNotificationChannel();
        Notification notification = new NotificationCompat.Builder(this, CHANNEL_ID)
                .setContentTitle("Free Fire Aimbot")
                .setContentText("Aimbot is running")
                .setSmallIcon(android.R.drawable.ic_menu_camera)
                .build();
        startForeground(1, notification);

        windowManager = (WindowManager) getSystemService(WINDOW_SERVICE);

        try {
            aimbotManager = AimbotManager.getInstance();
            aimbotManager.initialize(this, this);
        } catch (Exception e) {
            Toast.makeText(this, "AimbotManager failed: " + e.getMessage(), Toast.LENGTH_LONG).show();
        }

        createOverlayView();

        try {
            targetOverlay = new TargetOverlay(this);
        } catch (Exception e) {
            Toast.makeText(this, "TargetOverlay failed: " + e.getMessage(), Toast.LENGTH_LONG).show();
        }

        // DEBUG: Status updater
        uiHandler = new Handler(Looper.getMainLooper());
        statusUpdater = new Runnable() {
            @Override
            public void run() {
                if (statusText != null && aimbotManager != null) {
                    String status = "Aimbot: " + (aimbotManager.isActive() ? "ACTIVE" : "INACTIVE");
                    status += "\nFrames: " + aimbotManager.frameCount;
                    status += "\nMaxConf: " + String.format("%.3f", aimbotManager.maxDebugConf);
                    status += "\nType: " + aimbotManager.modelType; 
                    statusText.setText(status);
                    aimbotManager.maxDebugConf = 0f; // reset for next cycle
                }
                uiHandler.postDelayed(this, 1000);
            }
        };
        uiHandler.post(statusUpdater);
    }

    private void createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel serviceChannel = new NotificationChannel(
                    CHANNEL_ID, "Overlay Service Channel", NotificationManager.IMPORTANCE_DEFAULT);
            NotificationManager manager = getSystemService(NotificationManager.class);
            if (manager != null) manager.createNotificationChannel(serviceChannel);
        }
    }

    private void createOverlayView() {
        overlayView = new LinearLayout(this);
        overlayView.setOrientation(LinearLayout.VERTICAL);
        overlayView.setBackgroundColor(Color.parseColor("#AA000000"));
        overlayView.setPadding(30, 30, 30, 30);

        statusText = new TextView(this);
        statusText.setText("Aimbot: INACTIVE\nFrames: 0\nMaxConf: 0.000\nType: 0");
        statusText.setTextColor(Color.WHITE);
        statusText.setTextSize(14);
        overlayView.addView(statusText);

        LinearLayout buttonLayout = new LinearLayout(this);
        buttonLayout.setOrientation(LinearLayout.HORIZONTAL);

        Button toggleButton = new Button(this);
        toggleButton.setText("AIM");
        toggleButton.setOnClickListener(v -> {
            if (aimbotManager != null) {
                boolean isActive = aimbotManager.toggleAimbot();
                if (isActive && targetOverlay != null) targetOverlay.show();
                else if (targetOverlay != null) targetOverlay.hide();
            }
        });
        buttonLayout.addView(toggleButton);

        Button settingsButton = new Button(this);
        settingsButton.setText("SET");
        settingsButton.setOnClickListener(v -> {
            Intent intent = new Intent(this, SettingsActivity.class);
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(intent);
        });
        buttonLayout.addView(settingsButton);

        Button recordButton = new Button(this);
        recordButton.setText("REC");
        recordButton.setOnClickListener(v -> ScreenRecorder.getInstance().toggleRecording());
        buttonLayout.addView(recordButton);

        overlayView.addView(buttonLayout);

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

        params.gravity = Gravity.TOP | Gravity.LEFT;
        params.x = 100; params.y = 100;

        windowManager.addView(overlayView, params);
        isOverlayVisible = true;
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) { return START_STICKY; }

    @Override
    public void onDestroy() {
        super.onDestroy();
        if (uiHandler != null && statusUpdater != null) uiHandler.removeCallbacks(statusUpdater);
        if (isOverlayVisible && overlayView != null) windowManager.removeView(overlayView);
        if (targetOverlay != null && targetOverlay.isShowing()) targetOverlay.hide();
        if (aimbotManager != null) aimbotManager.cleanup();
    }

    @Override
    public IBinder onBind(Intent intent) { return null; }

    @Override
    public void onTargetDetected(List<AimbotManager.DetectedObject> targets) {
        if (targetOverlay != null) targetOverlay.updateTargets(targets);
    }

    @Override
    public void onError(String error) {
        Toast.makeText(this, "Aimbot error: " + error, Toast.LENGTH_SHORT).show();
    }

    @Override
    public void onDebug(String msg) {
        new Handler(Looper.getMainLooper()).post(() ->
                Toast.makeText(OverlayService.this, msg, Toast.LENGTH_LONG).show());
    }
}
