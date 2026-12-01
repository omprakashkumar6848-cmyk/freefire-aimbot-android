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

        // Initialize AimbotManager
        try {
            aimbotManager = AimbotManager.getInstance();
            aimbotManager.initialize(this, this);
        } catch (Exception e) {
            Toast.makeText(this, "AimbotManager failed: " + e.getMessage(), Toast.LENGTH_LONG).show();
        }

        // Create overlays
        createOverlayView();

        try {
            targetOverlay = new TargetOverlay(this);
        } catch (Exception e) {
            Toast.makeText(this, "TargetOverlay failed: " + e.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    private void createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel serviceChannel = new NotificationChannel(
                    CHANNEL_ID,
                    "Overlay Service Channel",
                    NotificationManager.IMPORTANCE_DEFAULT
            );
            NotificationManager manager = getSystemService(NotificationManager.class);
            if (manager != null) {
                manager.createNotificationChannel(serviceChannel);
            }
        }
    }

    private void createOverlayView() {
        overlayView = new LinearLayout(this);
        overlayView.setOrientation(LinearLayout.VERTICAL);
        overlayView.setBackgroundColor(Color.parseColor("#88000000"));
        overlayView.setPadding(20, 20, 20, 20);

        statusText = new TextView(this);
        statusText.setText("Aimbot: INACTIVE");
        statusText.setTextColor(Color.WHITE);
        statusText.setTextSize(12);
        overlayView.addView(statusText);

        LinearLayout buttonLayout = new LinearLayout(this);
        buttonLayout.setOrientation(LinearLayout.HORIZONTAL);

        Button toggleButton = new Button(this);
        toggleButton.setText("AIM");
        toggleButton.setOnClickListener(v -> {
            if (aimbotManager != null) {
                boolean isActive = aimbotManager.toggleAimbot();
                statusText.setText(isActive ? "Aimbot: ACTIVE" : "Aimbot: INACTIVE");
                if (isActive && targetOverlay != null) {
                    targetOverlay.show();
                } else if (targetOverlay != null) {
                    targetOverlay.hide();
                }
            } else {
                Toast.makeText(this, "AimbotManager not initialized", Toast.LENGTH_SHORT).show();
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
        recordButton.setOnClickListener(v -> {
            ScreenRecorder.getInstance().toggleRecording();
        });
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
        if (isOverlayVisible && overlayView != null) {
            windowManager.removeView(overlayView);
        }
        if (targetOverlay != null && targetOverlay.isShowing()) {
            targetOverlay.hide();
        }
        if (aimbotManager != null) {
            aimbotManager.cleanup();
        }
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    @Override
    public void onTargetDetected(List<AimbotManager.DetectedObject> targets) {
        if (targetOverlay != null) {
            targetOverlay.updateTargets(targets);
        }
    }

    @Override
    public void onError(String error) {
        Toast.makeText(this, "Aimbot error: " + error, Toast.LENGTH_SHORT).show();
    }

    @Override
    public void onDebug(String msg) {
        new Handler(Looper.getMainLooper()).post(() ->
                Toast.makeText(OverlayService.this, msg, Toast.LENGTH_LONG).show()
        );
    }
}
