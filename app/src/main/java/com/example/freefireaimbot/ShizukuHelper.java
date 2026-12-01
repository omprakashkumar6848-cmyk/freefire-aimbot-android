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

        public void injectSwipeSendevent(float fromX, float fromY, float toX, float toY) {
        if (!hasPermission()) return;

        DisplayMetrics metrics = new DisplayMetrics();
        WindowManager wm = (WindowManager) context.getSystemService(Context.WINDOW_SERVICE);
        wm.getDefaultDisplay().getMetrics(metrics);
        int screenW = metrics.widthPixels;
        int screenH = metrics.heightPixels;

        // Hardware limits from getevent: X=5759, Y=12895
        int devMaxX = 5759;
        int devMaxY = 12895;

        // Map landscape screen to portrait hardware
        int devFromX = (int) (fromY * devMaxX / screenH);
        int devFromY = (int) (fromX * devMaxY / screenW);
        int devToX = (int) (toY * devMaxX / screenH);
        int devToY = (int) (toX * devMaxY / screenW);

        StringBuilder sb = new StringBuilder();
        
        // ACTION_DOWN
        sb.append("sendevent /dev/input/event5 3 47 0; "); // ABS_MT_SLOT
        sb.append("sendevent /dev/input/event5 3 57 1234; "); // ABS_MT_TRACKING_ID
        sb.append("sendevent /dev/input/event5 1 330 1; "); // BTN_TOUCH DOWN
        sb.append("sendevent /dev/input/event5 1 325 1; "); // BTN_TOOL_FINGER DOWN
        
        sb.append("sendevent /dev/input/event5 3 53 ").append(devFromX).append("; "); // ABS_MT_POSITION_X
        sb.append("sendevent /dev/input/event5 3 54 ").append(devFromY).append("; "); // ABS_MT_POSITION_Y
        sb.append("sendevent /dev/input/event5 3 0 ").append(devFromX).append("; "); // ABS_X
        sb.append("sendevent /dev/input/event5 3 1 ").append(devFromY).append("; "); // ABS_Y
        
        sb.append("sendevent /dev/input/event5 0 0 0; "); // SYN_REPORT

        // ACTION_MOVE (with human-like delay)
        int steps = 5;
        for (int i = 1; i <= steps; i++) {
            int stepX = devFromX + ((devToX - devFromX) * i / steps);
            int stepY = devFromY + ((devToY - devFromY) * i / steps);
            
            sb.append("sendevent /dev/input/event5 3 53 ").append(stepX).append("; ");
            sb.append("sendevent /dev/input/event5 3 54 ").append(stepY).append("; ");
            sb.append("sendevent /dev/input/event5 3 0 ").append(stepX).append("; ");
            sb.append("sendevent /dev/input/event5 3 1 ").append(stepY).append("; ");
            sb.append("sendevent /dev/input/event5 0 0 0; ");
            
            // 10ms delay (zaroori hai swipe ke liye)
            sb.append("sleep 0.01; ");
        }

        // ACTION_UP
        sb.append("sendevent /dev/input/event5 3 57 -1; "); // ABS_MT_TRACKING_ID -1
        sb.append("sendevent /dev/input/event5 1 330 0; "); // BTN_TOUCH UP
        sb.append("sendevent /dev/input/event5 1 325 0; "); // BTN_TOOL_FINGER UP
        sb.append("sendevent /dev/input/event5 0 0 0; "); // SYN_REPORT

        executeCommand(sb.toString(), null);
    }
    public void dumpTouchEvents() {
        if (!hasPermission()) return;
        executeCommand("getevent -pl > /sdcard/touch_events.txt", null);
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
