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

    public void injectSwipe(float fromX, float fromY, float toX, float toY, long duration) {
        if (!hasPermission()) return;
        
        try {
            IBinder inputBinder = SystemServiceHelper.getSystemService(Context.INPUT_SERVICE);
            if (inputBinder == null) return;

            Class<?> iInputManagerStubClass = Class.forName("android.hardware.input.IInputManager$Stub");
            Object inputManager = iInputManagerStubClass.getMethod("asInterface", IBinder.class).invoke(null, inputBinder);

            Method injectInputEventMethod = inputManager.getClass().getMethod("injectInputEvent", InputEvent.class, int.class);
            
            long downTime = SystemClock.uptimeMillis();
            long eventTime = SystemClock.uptimeMillis();
            
            MotionEvent.PointerProperties[] properties = new MotionEvent.PointerProperties[1];
            properties[0] = new MotionEvent.PointerProperties();
            properties[0].id = 0;
            properties[0].toolType = MotionEvent.TOOL_TYPE_FINGER;

            MotionEvent.PointerCoords[] coords = new MotionEvent.PointerCoords[1];
            coords[0] = new MotionEvent.PointerCoords();
            
            // ACTION_DOWN
            coords[0].x = fromX;
            coords[0].y = fromY;
            MotionEvent event = MotionEvent.obtain(downTime, eventTime, MotionEvent.ACTION_DOWN, 1, properties, coords, 0, 0, 1f, 1f, 0, 0, InputDevice.SOURCE_TOUCHSCREEN, 0);
            injectInputEventMethod.invoke(inputManager, event, 0);
            event.recycle();

            // ACTION_MOVE
            int steps = 10;
            for (int i = 1; i <= steps; i++) {
                eventTime = SystemClock.uptimeMillis();
                coords[0].x = fromX + (toX - fromX) * i / steps;
                coords[0].y = fromY + (toY - fromY) * i / steps;
                event = MotionEvent.obtain(downTime, eventTime, MotionEvent.ACTION_MOVE, 1, properties, coords, 0, 0, 1f, 1f, 0, 0, InputDevice.SOURCE_TOUCHSCREEN, 0);
                injectInputEventMethod.invoke(inputManager, event, 0);
                event.recycle();
                try { Thread.sleep(duration / steps); } catch (InterruptedException e) {}
            }

            // ACTION_UP
            eventTime = SystemClock.uptimeMillis();
            event = MotionEvent.obtain(downTime, eventTime, MotionEvent.ACTION_UP, 1, properties, coords, 0, 0, 1f, 1f, 0, 0, InputDevice.SOURCE_TOUCHSCREEN, 0);
            injectInputEventMethod.invoke(inputManager, event, 0);
            event.recycle();

        } catch (final Exception e) {
            Log.e(TAG, "InputManager inject failed", e);
            Throwable cause = e.getCause() != null ? e.getCause() : e;
            final String err = cause.getClass().getSimpleName() + ": " + cause.getMessage();
            new android.os.Handler(android.os.Looper.getMainLooper()).post(() -> {
                android.widget.Toast.makeText(context, "Inject Error: " + err, android.widget.Toast.LENGTH_LONG).show();
            });
        }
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
