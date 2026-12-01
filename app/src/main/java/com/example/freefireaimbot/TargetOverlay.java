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

import java.util.List;

public class TargetOverlay extends View {
    private static final String TAG = "TargetOverlay";

    private Paint targetPaint;
    private Paint crosshairPaint;
    private Paint textPaint;
    private List<AimbotManager.DetectedObject> targets;
    private boolean showTargets = true;
    private boolean showCrosshair = false;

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

        crosshairPaint = new Paint();
        crosshairPaint.setColor(Color.GREEN);
        crosshairPaint.setStyle(Paint.Style.STROKE);
        crosshairPaint.setStrokeWidth(2f);
        crosshairPaint.setAntiAlias(true);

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

        if (showCrosshair) {
            drawCrosshair(canvas);
        }

        if (showTargets && targets != null) {
            drawTargets(canvas);
        }
    }

    private void drawCrosshair(Canvas canvas) {
        int centerX = getWidth() / 2;
        int centerY = getHeight() / 2;
        int crosshairSize = 20;

        canvas.drawLine(centerX - crosshairSize, centerY,
                centerX + crosshairSize, centerY, crosshairPaint);
        canvas.drawLine(centerX, centerY - crosshairSize,
                centerX, centerY + crosshairSize, crosshairPaint);
        canvas.drawCircle(centerX, centerY, 3f, crosshairPaint);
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

            // Only draw text for up to 3 closest targets
            if (distance < 300 && textCount < 3) {
                Paint linePaint = new Paint(crosshairPaint);
                linePaint.setAlpha(128);
                canvas.drawLine(screenCenterX, screenCenterY, centerX, centerY, linePaint);
                
                String targetInfo = String.format("%s (%.0f%%)", target.label, target.confidence * 100);
                canvas.drawText(targetInfo, left, top - 10, textPaint);

                String distanceText = String.format("Dist: %.0fpx", distance);
                canvas.drawText(distanceText, left, bottom + 25, textPaint);
                textCount++;
            }
        }
    }

        public void updateTargets(List<AimbotManager.DetectedObject> newTargets) {
        this.targets = newTargets;
        postInvalidate(); // <--- YEH CHANGE KAR
    }

    public void setShowTargets(boolean show) {
        this.showTargets = show;
        invalidate();
    }

    public void setShowCrosshair(boolean show) {
        this.showCrosshair = show;
        invalidate();
    }

    public void setTargetColor(int color) {
        targetPaint.setColor(color);
        invalidate();
    }

    public void setCrosshairColor(int color) {
        crosshairPaint.setColor(color);
        invalidate();
    }

    public void show() {
        if (!isAttached && windowManager != null) {
            try {
                windowManager.addView(this, layoutParams);
                isAttached = true;
            } catch (Exception e) {
                android.util.Log.e(TAG, "Error showing target overlay", e);
            }
        }
    }

    public void hide() {
        if (isAttached && windowManager != null) {
            try {
                windowManager.removeView(this);
                isAttached = false;
            } catch (Exception e) {
                android.util.Log.e(TAG, "Error hiding target overlay", e);
            }
        }
    }

    public boolean isShowing() {
        return isAttached;
    }

    public AimbotManager.DetectedObject getClosestTarget() {
        if (targets == null || targets.isEmpty()) {
            return null;
        }

        float screenCenterX = getWidth() / 2f;
        float screenCenterY = getHeight() / 2f;

        AimbotManager.DetectedObject closestTarget = null;
        float minDistance = Float.MAX_VALUE;

        for (AimbotManager.DetectedObject target : targets) {
            float targetCenterX = target.x + target.width / 2;
            float targetCenterY = target.y + target.height / 2;

            float distance = (float) Math.sqrt(
                    Math.pow(targetCenterX - screenCenterX, 2) +
                    Math.pow(targetCenterY - screenCenterY, 2)
            );

            if (distance < minDistance) {
                minDistance = distance;
                closestTarget = target;
            }
        }
        return closestTarget;
    }
}
