package com.example.freefireaimbot;

import android.Manifest;
import android.app.Activity;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.media.projection.MediaProjectionManager;
import android.os.Build;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.TextView;
import android.widget.Toast;

public class MainActivity extends Activity {

    private static final int SCREEN_CAPTURE_REQUEST_CODE = 1005;

    private Button startOverlayButton;
    private Button stopOverlayButton;
    private Button settingsButton;
    private Button recordButton;
    private TextView statusText;
    private TextView recordingStatusText;

    private SharedPreferences preferences;
    private BroadcastReceiver recordingReceiver;
    private boolean isRecording = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        // Request Notification Permission for Android 13+
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 101);
            }
        }

        preferences = getSharedPreferences("aimbot_settings", MODE_PRIVATE);

        initializeViews();
        setupClickListeners();
        checkOverlayPermission();
        registerRecordingReceiver();
        updateUI();
    }

    private void initializeViews() {
        startOverlayButton = findViewById(R.id.start_overlay_button);
        stopOverlayButton = findViewById(R.id.stop_overlay_button);
        settingsButton = findViewById(R.id.settings_button);
        recordButton = findViewById(R.id.record_button);
        statusText = findViewById(R.id.status_text);
        recordingStatusText = findViewById(R.id.recording_status_text);
    }

    private void setupClickListeners() {
        startOverlayButton.setOnClickListener(v -> {
            if (OverlayPermissionHelper.hasOverlayPermission(this)) {
                Intent intent = new Intent(this, OverlayService.class);
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    startForegroundService(intent);
                } else {
                    startService(intent);
                }
                Toast.makeText(this, "Overlay started", Toast.LENGTH_SHORT).show();
                updateUI();
            } else {
                OverlayPermissionHelper.requestOverlayPermission(this);
            }
        });

        stopOverlayButton.setOnClickListener(v -> {
            Intent intent = new Intent(this, OverlayService.class);
            stopService(intent);
            Toast.makeText(this, "Overlay stopped", Toast.LENGTH_SHORT).show();
            updateUI();
        });

        settingsButton.setOnClickListener(v -> {
            Intent intent = new Intent(this, SettingsActivity.class);
            startActivity(intent);
        });

        recordButton.setOnClickListener(v -> {
            if (isRecording) {
                ScreenRecordingService.stopRecording(this);
            } else {
                requestScreenCapture();
            }
        });
    }

    private void requestScreenCapture() {
        MediaProjectionManager projectionManager = 
                (MediaProjectionManager) getSystemService(Context.MEDIA_PROJECTION_SERVICE);

        if (projectionManager != null) {
            Intent captureIntent = projectionManager.createScreenCaptureIntent();
            startActivityForResult(captureIntent, SCREEN_CAPTURE_REQUEST_CODE);
        }
    }

    private void checkOverlayPermission() {
        if (!OverlayPermissionHelper.hasOverlayPermission(this)) {
            Toast.makeText(this, "Overlay permission required", Toast.LENGTH_LONG).show();
        }
    }

    private void updateUI() {
        boolean aimbotEnabled = preferences.getBoolean("aimbot_enabled", false);
        int sensitivity = preferences.getInt("sensitivity", 50);
        int confidence = preferences.getInt("confidence", 70);

        StringBuilder status = new StringBuilder();
        status.append("Aimbot: ").append(aimbotEnabled ? "ENABLED" : "DISABLED").append("\n");
        status.append("Sensitivity: ").append(sensitivity).append("%\n");
        status.append("Confidence: ").append(confidence).append("%");

        statusText.setText(status.toString());
        recordButton.setText(isRecording ? "Stop Recording" : "Start Recording");
    }

    private void registerRecordingReceiver() {
        recordingReceiver = new BroadcastReceiver() {
            @Override
            public void onReceive(Context context, Intent intent) {
                String action = intent.getAction();
                if ("com.example.freefireaimbot.RECORDING_STARTED".equals(action)) {
                    isRecording = true;
                    String filePath = intent.getStringExtra("filePath");
                    recordingStatusText.setText("Recording: " + filePath);
                    recordingStatusText.setVisibility(View.VISIBLE);
                    updateUI();
                } else if ("com.example.freefireaimbot.RECORDING_STOPPED".equals(action)) {
                    isRecording = false;
                    String filePath = intent.getStringExtra("filePath");
                    recordingStatusText.setText("Recording saved: " + filePath);
                    updateUI();

                    new android.os.Handler().postDelayed(() -> {
                        recordingStatusText.setVisibility(View.GONE);
                    }, 3000);
                } else if ("com.example.freefireaimbot.RECORDING_ERROR".equals(action)) {
                    isRecording = false;
                    String error = intent.getStringExtra("error");
                    recordingStatusText.setText("Error: " + error);
                    recordingStatusText.setVisibility(View.VISIBLE);
                    updateUI();
                }
            }
        };

        IntentFilter filter = new IntentFilter();
        filter.addAction("com.example.freefireaimbot.RECORDING_STARTED");
        filter.addAction("com.example.freefireaimbot.RECORDING_STOPPED");
        filter.addAction("com.example.freefireaimbot.RECORDING_ERROR");
        registerReceiver(recordingReceiver, filter);
    }

    @Override
    protected void onResume() {
        super.onResume();
        updateUI();
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);

        if (requestCode == OverlayPermissionHelper.OVERLAY_PERMISSION_REQUEST_CODE) {
            if (OverlayPermissionHelper.hasOverlayPermission(this)) {
                Toast.makeText(this, "Permission granted!", Toast.LENGTH_SHORT).show();
            } else {
                Toast.makeText(this, "Permission denied", Toast.LENGTH_SHORT).show();
            }
        } else if (requestCode == SCREEN_CAPTURE_REQUEST_CODE) {
            if (resultCode == RESULT_OK) {
                ScreenRecordingService.startRecording(this, resultCode, data);
                Toast.makeText(this, "Starting recording...", Toast.LENGTH_SHORT).show();
            } else {
                Toast.makeText(this, "Screen capture permission denied", Toast.LENGTH_SHORT).show();
            }
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (recordingReceiver != null) {
            unregisterReceiver(recordingReceiver);
        }
    }
}
