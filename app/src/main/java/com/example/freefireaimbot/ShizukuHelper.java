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

        DisplayMetrics metrics = new DisplayMetrics();
        WindowManager wm = (WindowManager) context.getSystemService(Context.WINDOW_SERVICE);
        wm.getDefaultDisplay().getMetrics(metrics);
        int screenW = metrics.widthPixels;
        int screenH = metrics.heightPixels;

        int devMaxX = 5759;
        int devMaxY = 12895;

        int devFromX = (int) (fromY * devMaxX / screenH);
        int devFromY = (int) (fromX * devMaxY / screenW);
        int devToX = (int) (toY * devMaxX / screenH);
        int devToY = (int) (toX * devMaxY / screenW);

        StringBuilder sb = new StringBuilder();
        
        sb.append("sendevent /dev/input/event5 3 47 0; "); 
        sb.append("sendevent /dev/input/event5 3 57 1234; "); 
        sb.append("sendevent /dev/input/event5 1 330 1; "); 
        sb.append("sendevent /dev/input/event5 1 325 1; "); 
        sb.append("sendevent /dev/input/event5 3 53 ").append(devFromX).append("; "); 
        sb.append("sendevent /dev/input/event5 3 54 ").append(devFromY).append("; "); 
        sb.append("sendevent /dev/input/event5 3 0 ").append(devFromX).append("; "); 
        sb.append("sendevent /dev/input/event5 3 1 ").append(devFromY).append("; "); 
        sb.append("sendevent /dev/input/event5 0 0 0; "); 

        int steps = 5;
        for (int i = 1; i <= steps; i++) {
            int stepX = devFromX + ((devToX - devFromX) * i / steps);
            int stepY = devFromY + ((devToY - devFromY) * i / steps);
            
            sb.append("sendevent /dev/input/event5 3 53 ").append(stepX).append("; ");
            sb.append("sendevent /dev/input/event5 3 54 ").append(stepY).append("; ");
            sb.append("sendevent /dev/input/event5 3 0 ").append(stepX).append("; ");
            sb.append("sendevent /dev/input/event5 3 1 ").append(stepY).append("; ");
            sb.append("sendevent /dev/input/event5 0 0 0; ");
            sb.append("sleep 0.01; ");
        }

        sb.append("sendevent /dev/input/event5 3 57 -1; "); 
        sb.append("sendevent /dev/input/event5 1 330 0; "); 
        sb.append("sendevent /dev/input/event5 1 325 0; "); 
        sb.append("sendevent /dev/input/event5 0 0 0; "); 

        executeCommand(sb.toString(), null);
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
