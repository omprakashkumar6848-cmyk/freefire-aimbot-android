package com.example.freefireaimbot;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.os.Build;
import android.view.View;
import android.view.WindowManager;
import android.widget.Toast;

import java.util.List;

public class TargetOverlay extends View {
    private Paint targetPaint;
    private Paint textPaint;
    private List<AimbotManager.DetectedObject> targets;
    private boolean showTargets = true;

    private WindowManager windowManager;
    private WindowManager.LayoutParams layoutParams;
    private boolean isAttached = false;

    public TargetOverlay(Context context) {
        super(context);
        initializePaints();
        setupWindowManager(context);
    }

    private void initializePaints() {
        targetPaint = new Paint();
        targetPaint.setColor(Color.RED);
        targetPaint.setStyle(Paint.Style.STROKE);
        targetPaint.setStrokeWidth(3f);
        targetPaint.setAntiAlias(true);

        textPaint = new Paint();
        textPaint.setColor(Color.WHITE);
        textPaint.setTextSize(24f);
        textPaint.setAntiAlias(true);
        textPaint.setShadowLayer(2f, 1f, 1f, Color.BLACK);
    }

    private void setupWindowManager(Context context) {
        windowManager = (WindowManager) context.getSystemService(Context.WINDOW_SERVICE);
        layoutParams = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.MATCH_PARENT,
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.O ?
                        WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY :
                        WindowManager.LayoutParams.TYPE_PHONE,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE |
                        WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE |
                        WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN |
                        WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                PixelFormat.TRANSLUCENT
        );
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (showTargets && targets != null) {
            drawTargets(canvas);
        }
    }

    private void drawTargets(Canvas canvas) {
        int textCount = 0;
        for (AimbotManager.DetectedObject target : targets) {
            float left = target.x;
            float top = target.y;
            float right = target.x + target.width;
            float bottom = target.y + target.height;

            Rect targetRect = new Rect((int) left, (int) top, (int) right, (int) bottom);
            canvas.drawRect(targetRect, targetPaint);

            float centerX = target.x + target.width / 2;
            float centerY = target.y + target.height / 2;
            canvas.drawCircle(centerX, centerY, 5f, targetPaint);

            float screenCenterX = getWidth() / 2f;
            float screenCenterY = getHeight() / 2f;
            float distance = (float) Math.sqrt(
                    Math.pow(centerX - screenCenterX, 2) + Math.pow(centerY - screenCenterY, 2)
            );

            if (distance < 400 && textCount < 3) {
                String targetInfo = String.format("%s (%.0f%%)", target.label, target.confidence * 100);
                canvas.drawText(targetInfo, left, top - 10, textPaint);
                textCount++;
            }
        }
    }

    public void updateTargets(List<AimbotManager.DetectedObject> newTargets) {
        this.targets = newTargets;
        postInvalidate();
    }

    public void show() {
        if (!isAttached && windowManager != null) {
            try {
                windowManager.addView(this, layoutParams);
                isAttached = true;
            } catch (Exception e) {}
        }
    }

    public void hide() {
        if (isAttached && windowManager != null) {
            try {
                windowManager.removeView(this);
                isAttached = false;
            } catch (Exception e) {}
        }
    }

    public boolean isShowing() { return isAttached; }

    public AimbotManager.DetectedObject getClosestTarget() {
        if (targets == null || targets.isEmpty()) return null;
        float screenCenterX = getWidth() / 2f;
        float screenCenterY = getHeight() / 2f;
        AimbotManager.DetectedObject closestTarget = null;
        float minDistance = Float.MAX_VALUE;

        for (AimbotManager.DetectedObject target : targets) {
            float targetX = target.x + (target.width / 2);
            float targetY = target.y + (target.height * 0.15f); 
            float distance = (float) Math.sqrt(Math.pow(targetX - screenCenterX, 2) + Math.pow(targetY - screenCenterY, 2));
            if (distance < minDistance) {
                minDistance = distance;
                closestTarget = target;
            }
        }
        return closestTarget;
    }

    public void aimAndShoot() {
        AimbotManager.DetectedObject target = getClosestTarget();
        if (target == null) {
            Toast.makeText(getContext(), "No Target Detected", Toast.LENGTH_SHORT).show();
            return;
        }
        
        if (!ShizukuHelper.getInstance().hasPermission()) {
            Toast.makeText(getContext(), "Shizuku Permission Not Granted", Toast.LENGTH_SHORT).show();
            return;
        }

        float screenCenterX = getWidth() / 2f;
        float screenCenterY = getHeight() / 2f;
        
        float headX = target.x + (target.width / 2);
        float headY = target.y + (target.height * 0.15f);

        float dx = headX - screenCenterX;
        float dy = headY - screenCenterY;

        if (Math.abs(dx) > 500 || Math.abs(dy) > 500) {
            Toast.makeText(getContext(), "Target Too Far: " + (int)dx + ", " + (int)dy, Toast.LENGTH_SHORT).show();
            return;
        }

        // Bada swipe test karne ke liye speedFactor 3.0f kiya hai
        float speedFactor = 3.0f; 
        float swipeX = screenCenterX + (dx * speedFactor);
        float swipeY = screenCenterY + (dy * speedFactor);

        String command = String.format("input swipe %d %d %d %d 100", 
                (int)screenCenterX, (int)screenCenterY, (int)swipeX, (int)swipeY);
        
        Toast.makeText(getContext(), "Shooting: " + command, Toast.LENGTH_SHORT).show();
        
        ShizukuHelper.getInstance().executeCommand(command, new ShizukuHelper.CommandCallback() {
            @Override
            public void onSuccess(String result) {}

            @Override
            public void onError(String error) {
                Toast.makeText(getContext(), "Shizuku Error: " + error, Toast.LENGTH_SHORT).show();
            }
        });
    }
}
