package com.example.freefireaimbot;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.hardware.display.DisplayManager;
import android.hardware.display.VirtualDisplay;
import android.media.MediaRecorder;
import android.media.projection.MediaProjection;
import android.media.projection.MediaProjectionManager;
import android.os.Environment;
import android.util.DisplayMetrics;
import android.util.Log;
import android.view.Display;
import android.view.WindowManager;

import java.io.File;
import java.io.IOException;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

public class ScreenRecorder {
    private static final String TAG = "ScreenRecorder";
    private static final int SCREEN_RECORD_REQUEST_CODE = 1003;

    private static ScreenRecorder instance;
    private Context context;
    private MediaProjectionManager projectionManager;
    private MediaProjection mediaProjection;
    private MediaRecorder mediaRecorder;
    private VirtualDisplay virtualDisplay;

    private boolean isRecording = false;
    private String outputFilePath;
    private RecordingCallback callback;

    // Recording configurations
    private int screenWidth;
    private int screenHeight;
    private int screenDensity;
    private int videoBitRate = 5000000; // 5 Mbps
    private int videoFrameRate = 30;
    private int audioSampleRate = 44100;
    private int audioBitRate = 128000;
    private boolean isAudioEnabled = false; // Default to false to prevent crashes

    public interface RecordingCallback {
        void onRecordingStarted(String filePath);
        void onRecordingStopped(String filePath);
        void onRecordingError(String error);
    }

    private ScreenRecorder() {}

    public static synchronized ScreenRecorder getInstance() {
        if (instance == null) {
            instance = new ScreenRecorder();
        }
        return instance;
    }

    public void initialize(Context context, RecordingCallback callback) {
        this.context = context;
        this.callback = callback;

        projectionManager = (MediaProjectionManager) context.getSystemService(Context.MEDIA_PROJECTION_SERVICE);

        // Get screen dimensions
        WindowManager windowManager = (WindowManager) context.getSystemService(Context.WINDOW_SERVICE);
        Display display = windowManager.getDefaultDisplay();
        DisplayMetrics metrics = new DisplayMetrics();
        display.getMetrics(metrics);

        screenWidth = metrics.widthPixels;
        screenHeight = metrics.heightPixels;
        screenDensity = metrics.densityDpi;

        Log.d(TAG, "Screen dimensions: " + screenWidth + "x" + screenHeight + " @ " + screenDensity + " dpi");
    }

    public Intent createScreenCaptureIntent() {
        if (projectionManager != null) {
            return projectionManager.createScreenCaptureIntent();
        }
        return null;
    }

        public void setMediaProjection(int resultCode, Intent data) {
        if (projectionManager != null) {
            mediaProjection = projectionManager.getMediaProjection(resultCode, data);
            Log.d(TAG, "MediaProjection obtained");
            
            // YEH LINE:
            AimbotManager.getInstance().setMediaProjection(mediaProjection);
        }
    }
    public boolean toggleRecording() {
        if (isRecording) {
            stopRecording();
            return false;
        } else {
            startRecording();
            return true;
        }
    }

        public void startRecording() {
        if (isRecording) {
            Log.w(TAG, "Recording already in progress");
            return;
        }

        if (mediaProjection == null) {
            Log.e(TAG, "MediaProjection not available");
            if (callback != null) {
                callback.onRecordingError("Screen capture permission not granted");
            }
            return;
        }

        try {
            setupMediaRecorder();
            // setupVirtualDisplay();  <--- ISKO COMMENT KAR DE
            // mediaRecorder.start();  <--- ISKO BHI COMMENT KAR DE

            isRecording = true;

            Log.d(TAG, "Screen recording started: " + outputFilePath);
            if (callback != null) {
                callback.onRecordingStarted(outputFilePath);
            }

        } catch (Exception e) {
            Log.e(TAG, "Error starting screen recording", e);
            if (callback != null) {
                callback.onRecordingError("Error starting recording: " + e.getMessage());
            }
            cleanup();
        }
    }

    public void stopRecording() {
        if (!isRecording) {
            Log.w(TAG, "No recording in progress");
            return;
        }

        isRecording = false;

        try {
            if (mediaRecorder != null) {
                mediaRecorder.stop();
                mediaRecorder.reset();
            }
        } catch (Exception e) {
            Log.e(TAG, "Error stopping recording", e);
        }

        cleanup();

        Log.d(TAG, "Screen recording stopped: " + outputFilePath);
        if (callback != null) {
            callback.onRecordingStopped(outputFilePath);
        }
    }

    private void setupMediaRecorder() throws IOException {
        // Create output file
        String timestamp = new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault()).format(new Date());
        String fileName = "FF_Aimbot_" + timestamp + ".mp4";
        
        File moviesDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MOVIES);
        File appDir = new File(moviesDir, "FreeFireAimbot");
        if (!appDir.exists()) {
            appDir.mkdirs();
        }
        
        File outputFile = new File(appDir, fileName);
        outputFilePath = outputFile.getAbsolutePath();

        mediaRecorder = new MediaRecorder();
        
        if (isAudioEnabled) {
            mediaRecorder.setAudioSource(MediaRecorder.AudioSource.MIC);
        }
        mediaRecorder.setVideoSource(MediaRecorder.VideoSource.SURFACE);
        
        mediaRecorder.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4);
        mediaRecorder.setOutputFile(outputFilePath);
        
        mediaRecorder.setVideoSize(screenWidth, screenHeight);
        mediaRecorder.setVideoEncoder(MediaRecorder.VideoEncoder.H264);
        mediaRecorder.setVideoEncodingBitRate(videoBitRate);
        mediaRecorder.setVideoFrameRate(videoFrameRate);
        
        if (isAudioEnabled) {
            mediaRecorder.setAudioEncoder(MediaRecorder.AudioEncoder.AAC);
            mediaRecorder.setAudioEncodingBitRate(audioBitRate);
            mediaRecorder.setAudioSamplingRate(audioSampleRate);
        }
        
        mediaRecorder.prepare();
    }

    private void setupVirtualDisplay() {
        virtualDisplay = mediaProjection.createVirtualDisplay(
                "ScreenRecording",
                screenWidth,
                screenHeight,
                screenDensity,
                DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
                mediaRecorder.getSurface(),
                null,
                null
        );
    }

    private void cleanup() {
        if (virtualDisplay != null) {
            virtualDisplay.release();
            virtualDisplay = null;
        }

        if (mediaRecorder != null) {
            mediaRecorder.reset();
            mediaRecorder.release();
            mediaRecorder = null;
        }

        if (mediaProjection != null) {
            mediaProjection.stop();
            mediaProjection = null;
        }
    }

    public void destroy() {
        if (isRecording) {
            stopRecording();
        }
        cleanup();
    }

    public boolean isRecording() {
        return isRecording;
    }

    public void setAudioEnabled(boolean enabled) {
        this.isAudioEnabled = enabled;
    }

    public MediaProjection getMediaProjection() {
        return mediaProjection;
    }

    public String getOutputFilePath() {
        return outputFilePath;
    }
}
