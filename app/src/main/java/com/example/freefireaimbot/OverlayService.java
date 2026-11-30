package com.example.freefireaimbot;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.Intent;
import android.graphics.PixelFormat;
import android.os.Build;
import android.os.IBinder;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.TextView;
import android.widget.Toast;
import androidx.core.app.NotificationCompat;

import java.util.List;

public class OverlayService extends Service implements AimbotManager.AimbotCallback {
    private WindowManager windowManager;
    private View overlayView;
    private TargetOverlay targetOverlay;
    private boolean isOverlayVisible = false;
    private TextView statusText;
    private TextView fpsCounter;

    private AimbotManager aimbotManager;
    private long lastFpsUpdate = 0;
    private int frameCount = 0;
    private static final String CHANNEL_ID = "OverlayServiceChannel";

    @Override
    public void onCreate() {
        super.onCreate();
        
        // Start as Foreground Service
        createNotificationChannel();
        Notification notification = new NotificationCompat.Builder(this, CHANNEL_ID)
                .setContentTitle("Free Fire Aimbot")
                .setContentText("Aimbot is running")
                .setSmallIcon(android.R.drawable.ic_menu_camera)
                .build();
        startForeground(1, notification);

        windowManager = (WindowManager) getSystemService(WINDOW_SERVICE);

        // Initialize AimbotManager
        aimbotManager = AimbotManager.getInstance();
        aimbotManager.initialize(this, this);

        // Create overlays
        createOverlayView();
        createTargetOverlay();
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
        overlayView = LayoutInflater.from(this).inflate(R.layout.overlay_layout, null);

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

        setupOverlayButtons();
    }

    private void createTargetOverlay() {
        targetOverlay = new TargetOverlay(this);
    }

    private void setupOverlayButtons() {
        Button toggleButton = overlayView.findViewById(R.id.toggle_aimbot);
        Button settingsButton = overlayView.findViewById(R.id.settings_button);
        Button recordButton = overlayView.findViewById(R.id.record_button);
        statusText = overlayView.findViewById(R.id.status_text);
        fpsCounter = overlayView.findViewById(R.id.fps_counter);

        toggleButton.setOnClickListener(v -> {
            boolean isActive = aimbotManager.toggleAimbot();
            updateStatus(isActive);

            if (isActive) {
                targetOverlay.show();
                if (!ModelDownloader.isModelDownloaded(this)) {
                    downloadModel();
                }
            } else {
                targetOverlay.hide();
            }
        });

        settingsButton.setOnClickListener(v -> {
            Intent intent = new Intent(this, SettingsActivity.class);
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(intent);
        });

        recordButton.setOnClickListener(v -> {
            ScreenRecorder.getInstance().toggleRecording();
        });
    }

    private void updateStatus(boolean isActive) {
        if (statusText != null) {
            statusText.setText(isActive ? "Aimbot: ACTIVE" : "Aimbot: INACTIVE");
        }
    }

    private void downloadModel() {
        Toast.makeText(this, "Downloading AI model...", Toast.LENGTH_SHORT).show();

        ModelDownloader.downloadModel(this, new ModelDownloader.DownloadCallback() {
            @Override
            public void onDownloadStart() {
                if (statusText != null) statusText.setText("Downloading model...");
            }

            @Override
            public void onDownloadProgress(int progress) {
                if (statusText != null) statusText.setText("Download: " + progress + "%");
            }

            @Override
            public void onDownloadComplete(String modelPath) {
                if (statusText != null) statusText.setText("Model loaded!");
                Toast.makeText(OverlayService.this, "Model downloaded successfully!", Toast.LENGTH_SHORT).show();
            }

            @Override
            public void onDownloadError(String error) {
                if (statusText != null) statusText.setText("Download error");
                Toast.makeText(OverlayService.this, "Error: " + error, Toast.LENGTH_LONG).show();
                ModelDownloader.createDummyModel(OverlayService.this);
            }
        });
    }

    public void showOverlay() {
        if (!isOverlayVisible && overlayView != null) {
            WindowManager.LayoutParams params = (WindowManager.LayoutParams) overlayView.getLayoutParams();
            windowManager.addView(overlayView, params);
            isOverlayVisible = true;
        }
    }

    public void hideOverlay() {
        if (isOverlayVisible && overlayView != null) {
            windowManager.removeView(overlayView);
            isOverlayVisible = false;
        }

        if (targetOverlay != null && targetOverlay.isShowing()) {
            targetOverlay.hide();
        }
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        showOverlay();
        return START_STICKY;
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
        hideOverlay();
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
        updateFpsCounter();
    }

    @Override
    public void onError(String error) {
        if (statusText != null) {
            statusText.setText("Error: " + error);
        }
        Toast.makeText(this, "Aimbot error: " + error, Toast.LENGTH_SHORT).show();
    }

    private void updateFpsCounter() {
        frameCount++;
        long currentTime = System.currentTimeMillis();

        if (currentTime - lastFpsUpdate >= 1000) {
            int fps = frameCount;
            frameCount = 0;
            lastFpsUpdate = currentTime;
            if (fpsCounter != null) {
                fpsCounter.setText("FPS: " + fps);
            }
        }
    }
}
