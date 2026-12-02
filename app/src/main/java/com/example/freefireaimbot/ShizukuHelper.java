package com.example.freefireaimbot;

import android.content.Context;
import android.content.pm.PackageManager;
import android.os.IBinder;
import android.os.SystemClock;
import android.util.DisplayMetrics;
import android.util.Log;
import android.view.InputDevice;
import android.view.InputEvent;
import android.view.MotionEvent;
import android.view.WindowManager;

import java.lang.reflect.Method;

import rikka.shizuku.Shizuku;
import rikka.shizuku.SystemServiceHelper;

public class ShizukuHelper {
    private static final String TAG = "ShizukuHelper";
    private static final int SHIZUKU_REQUEST_CODE = 1002;

    private static ShizukuHelper instance;
    private Context context;
    private boolean isShizukuAvailable = false;
    private boolean isPermissionGranted = false;
    private ShizukuCallback callback;

    public interface ShizukuCallback {
        void onShizukuReady();
        void onShizukuPermissionGranted();
        void onShizukuPermissionDenied();
        void onShizukuError(String error);
    }

    public interface CommandCallback {
        void onSuccess(String result);
        void onError(String error);
    }

    private ShizukuHelper() {}

    public static synchronized ShizukuHelper getInstance() {
        if (instance == null) {
            instance = new ShizukuHelper();
        }
        return instance;
    }

    public void initialize(Context context, ShizukuCallback callback) {
        this.context = context;
        this.callback = callback;

        checkShizukuAvailability();

        Shizuku.addRequestPermissionResultListener(requestPermissionResultListener);
        Shizuku.addBinderReceivedListenerSticky(binderReceivedListener);
        Shizuku.addBinderDeadListener(binderDeadListener);
    }

    private void checkShizukuAvailability() {
        try {
            PackageManager pm = context.getPackageManager();
            pm.getPackageInfo("moe.shizuku.privileged.api", 0);

            if (Shizuku.pingBinder()) {
                isShizukuAvailable = true;
                checkPermissions();
                if (callback != null) callback.onShizukuReady();
            }
        } catch (Exception e) {
            if (callback != null) callback.onShizukuError("Shizuku is not installed.");
        }
    }

    private void checkPermissions() {
        if (Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED) {
            isPermissionGranted = true;
            if (callback != null) callback.onShizukuPermissionGranted();
        }
    }

    public void requestPermission() {
        if (!isShizukuAvailable) {
            if (callback != null) callback.onShizukuError("Shizuku is not available");
            return;
        }
        if (isPermissionGranted) {
            if (callback != null) callback.onShizukuPermissionGranted();
            return;
        }
        Shizuku.requestPermission(SHIZUKU_REQUEST_CODE);
    }

    public boolean hasPermission() {
        return isPermissionGranted && isShizukuAvailable;
    }

    public boolean isAvailable() {
        return isShizukuAvailable;
    }

    public void executeCommand(String command, CommandCallback commandCallback) {
        if (!hasPermission()) {
            if (commandCallback != null) commandCallback.onError("No Permission");
            return;
        }
        try {
            Method newProcessMethod = rikka.shizuku.Shizuku.class.getDeclaredMethod("newProcess", String[].class, String[].class, String.class);
            newProcessMethod.setAccessible(true);
            Object processObj = newProcessMethod.invoke(null, new String[]{"sh", "-c", command}, null, null);
            
            if (processObj instanceof Process) {
                Process process = (Process) processObj;
                new Thread(() -> {
                    try {
                        int exitCode = process.waitFor();
                        if (exitCode == 0) {
                            if (commandCallback != null) commandCallback.onSuccess("Success");
                        } else {
                            if (commandCallback != null) commandCallback.onError("Exit code: " + exitCode);
                        }
                    } catch (Exception e) {
                        if (commandCallback != null) commandCallback.onError(e.getMessage());
                    }
                }).start();
            }
        } catch (Exception e) {
            Log.e(TAG, "Command execution failed", e);
            if (commandCallback != null) commandCallback.onError(e.getMessage());
        }
    }

    public void injectSwipeSendevent(float fromX, float fromY, float toX, float toY) {
        if (!hasPermission()) return;

        int x1 = (int) fromX;
        int y1 = (int) fromY;
        int x2 = (int) toX;
        int y2 = (int) toY;

        String command = "input swipe " + x1 + " " + y1 + " " + x2 + " " + y2 + " 50";
        
        executeCommand(command, new CommandCallback() {
            @Override
            public void onSuccess(String result) {
                Log.d(TAG, "input swipe executed successfully");
            }

            @Override
            public void onError(String error) {
                Log.e(TAG, "input swipe failed: " + error);
            }
        });
    }

    public void dumpTouchEvents() {
        if (!hasPermission()) return;
        executeCommand("getevent -pl > /sdcard/touch_events.txt", null);
    }

    private final Shizuku.OnRequestPermissionResultListener requestPermissionResultListener = (requestCode, grantResult) -> {
        if (requestCode == SHIZUKU_REQUEST_CODE) {
            if (grantResult == PackageManager.PERMISSION_GRANTED) {
                isPermissionGranted = true;
                if (callback != null) callback.onShizukuPermissionGranted();
            } else {
                isPermissionGranted = false;
                if (callback != null) callback.onShizukuPermissionDenied();
            }
        }
    };

    private final Shizuku.OnBinderReceivedListener binderReceivedListener = () -> {
        isShizukuAvailable = true;
        checkPermissions();
        if (callback != null) callback.onShizukuReady();
    };

    private final Shizuku.OnBinderDeadListener binderDeadListener = () -> {
        isShizukuAvailable = false;
        isPermissionGranted = false;
        if (callback != null) callback.onShizukuError("Connection to Shizuku lost");
    };

    public void cleanup() {
        Shizuku.removeRequestPermissionResultListener(requestPermissionResultListener);
        Shizuku.removeBinderReceivedListener(binderReceivedListener);
        Shizuku.removeBinderDeadListener(binderDeadListener);
        isShizukuAvailable = false;
        isPermissionGranted = false;
        context = null;
        callback = null;
    }
}
