package com.example.freefireaimbot;

import android.content.Context;
import android.content.pm.PackageManager;
import android.os.IBinder;
import android.os.SystemClock;
import android.util.Log;
import android.view.InputDevice;
import android.view.InputEvent;
import android.view.MotionEvent;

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
                Log.d(TAG, "Shizuku is available and running");
                checkPermissions();
                if (callback != null) {
                    callback.onShizukuReady();
                }
            }
        } catch (Exception e) {
            Log.w(TAG, "Shizuku is not installed or running");
        }
    }

    private void checkPermissions() {
        if (Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED) {
            isPermissionGranted = true;
            if (callback != null) {
                callback.onShizukuPermissionGranted();
            }
        }
    }

    public void requestPermission() {
        if (!isShizukuAvailable) return;
        if (isPermissionGranted) return;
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
            java.lang.reflect.Method newProcessMethod = rikka.shizuku.Shizuku.class.getDeclaredMethod("newProcess", String[].class, String[].class, String.class);
            newProcessMethod.setAccessible(true);
            rikka.shizuku.ShizukuRemoteProcess process = (rikka.shizuku.ShizukuRemoteProcess) newProcessMethod.invoke(null, new String[]{"sh", "-c", command}, null, null);
            
            new Thread(() -> {
                try {
                    process.waitFor();
                } catch (InterruptedException e) {}
            }).start();
        } catch (Exception e) {}
    }

    public void dumpTouchEvents() {
        if (!hasPermission()) {
            new android.os.Handler(android.os.Looper.getMainLooper()).post(() -> 
                android.widget.Toast.makeText(context, "No Shizuku Permission", android.widget.Toast.LENGTH_SHORT).show()
            );
            return;
        }
        String command = "getevent -pl > /sdcard/touch_events.txt";
        executeCommand(command, new CommandCallback() {
            @Override
            public void onSuccess(String result) {
                new android.os.Handler(android.os.Looper.getMainLooper()).post(() -> 
                    android.widget.Toast.makeText(context, "Saved to /sdcard/touch_events.txt", android.widget.Toast.LENGTH_LONG).show()
                );
            }

            @Override
            public void onError(String error) {
                new android.os.Handler(android.os.Looper.getMainLooper()).post(() -> 
                    android.widget.Toast.makeText(context, "Error: " + error, android.widget.Toast.LENGTH_LONG).show()
                );
            }
        });
    }

    public void enableAccessibilityService(String packageName, CommandCallback callback) {
        String command = "settings put secure enabled_accessibility_services " + packageName;
        executeCommand(command, callback);
    }

    public void grantPermission(String packageName, String permission, CommandCallback callback) {
        String command = "pm grant " + packageName + " " + permission;
        executeCommand(command, callback);
    }

    public void setSystemProperty(String key, String value, CommandCallback callback) {
        String command = "setprop " + key + " " + value;
        executeCommand(command, callback);
    }

    public void killProcess(String packageName, CommandCallback callback) {
        String command = "am force-stop " + packageName;
        executeCommand(command, callback);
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
