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
import rikka.shizuku.ShizukuBinderWrapper;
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

    // YEH NAYA TARIKA HAI (InputManager via Shizuku)
    public void injectSwipeSendevent(float fromX, float fromY, float toX, float toY, CommandCallback callback) {
        if (!hasPermission()) {
            if (callback != null) callback.onError("Shizuku Permission Denied");
            return;
        }

        try {
            IBinder inputBinder = SystemServiceHelper.getSystemService("input");
            Object inputManager = Class.forName("android.hardware.input.IInputManager$Stub")
                    .getMethod("asInterface", IBinder.class)
                    .invoke(null, new ShizukuBinderWrapper(inputBinder));

            Method injectMethod = inputManager.getClass().getMethod("injectInputEvent", InputEvent.class, int.class);

            // 0 = INJECT_INPUT_EVENT_MODE_ASYNC
            long downTime = SystemClock.uptimeMillis();
            long eventTime = SystemClock.uptimeMillis();

            // DOWN
            MotionEvent downEvent = MotionEvent.obtain(downTime, eventTime, MotionEvent.ACTION_DOWN, fromX, fromY, 0);
            injectMethod.invoke(inputManager, downEvent, 0);

            // MOVE
            eventTime = SystemClock.uptimeMillis();
            MotionEvent moveEvent = MotionEvent.obtain(downTime, eventTime, MotionEvent.ACTION_MOVE, toX, toY, 0);
            injectMethod.invoke(inputManager, moveEvent, 0);

            // UP
            eventTime = SystemClock.uptimeMillis();
            MotionEvent upEvent = MotionEvent.obtain(downTime, eventTime, MotionEvent.ACTION_UP, toX, toY, 0);
            injectMethod.invoke(inputManager, upEvent, 0);

            if (callback != null) callback.onSuccess("Injected via InputManager");

        } catch (Exception e) {
            Log.e(TAG, "InputManager injection failed", e);
            if (callback != null) callback.onError(e.getMessage());
        }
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
