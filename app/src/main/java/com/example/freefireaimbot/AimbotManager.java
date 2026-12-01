package com.example.freefireaimbot;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.PixelFormat;
import android.media.Image;
import android.media.ImageReader;
import android.media.projection.MediaProjection;
import android.os.Handler;
import android.os.HandlerThread;
import android.util.DisplayMetrics;
import android.util.Log;
import android.view.Display;
import android.view.WindowManager;

import org.tensorflow.lite.Interpreter;
import org.tensorflow.lite.support.common.FileUtil;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class AimbotManager {
    private static final String TAG = "AimbotManager";
    private static final String MODEL_FILE = "object_detection_model.tflite";
    private static final int INPUT_SIZE = 640;
    
    private static final float CONFIDENCE_THRESHOLD = 0.55f; 
    private static final float NMS_IOU_THRESHOLD = 0.45f;

    public int frameCount = 0;
    public float maxDebugConf = 0f;
    public String modelType = "";

    private static AimbotManager instance;
    private Context context;
    private Interpreter tfliteInterpreter;
    private boolean isActive = false;
    private boolean isInitialized = false;

    private MediaProjection mediaProjection;
    private ImageReader imageReader;
    private HandlerThread backgroundThread;
    private Handler backgroundHandler;

    private List<DetectedObject> detectedObjects = new ArrayList<>();
    private AimbotCallback callback;
    
    private int frameSkipCounter = 0;

    public interface AimbotCallback {
        void onTargetDetected(List<DetectedObject> targets);
        void onError(String error);
        void onDebug(String msg);
    }

    public static class DetectedObject {
        public float x, y, width, height;
        public float confidence;
        public String label;

        public DetectedObject(float x, float y, float width, float height, float confidence, String label) {
            this.x = x;
            this.y = y;
            this.width = width;
            this.height = height;
            this.confidence = confidence;
            this.label = label;
        }
    }

    private AimbotManager() {}

    public static synchronized AimbotManager getInstance() {
        if (instance == null) instance = new AimbotManager();
        return instance;
    }

    public void initialize(Context context, AimbotCallback callback) {
        this.context = context;
        this.callback = callback;
        try {
            initializeTensorFlowLite();
            setupScreenCapture();
            isInitialized = true;
            Log.d(TAG, "AimbotManager initialized");
        } catch (Exception e) {
            Log.e(TAG, "init failed", e);
            if (callback != null) callback.onError("Init failed: " + e.getMessage());
        }
    }

    private void initializeTensorFlowLite() throws IOException {
        ByteBuffer modelBuffer = FileUtil.loadMappedFile(context, MODEL_FILE);
        Interpreter.Options options = new Interpreter.Options();
        options.setNumThreads(4);
        tfliteInterpreter = new Interpreter(modelBuffer, options);

        int[] inShape = tfliteInterpreter.getInputTensor(0).shape();
        int[] outShape = tfliteInterpreter.getOutputTensor(0).shape();
        modelType = tfliteInterpreter.getInputTensor(0).dataType().name();
        
        Log.d(TAG, "IN: " + java.util.Arrays.toString(inShape) + " OUT: " + java.util.Arrays.toString(outShape) + " TYPE: " + modelType);
    }

    private void setupScreenCapture() {
        WindowManager wm = (WindowManager) context.getSystemService(Context.WINDOW_SERVICE);
        Display display = wm.getDefaultDisplay();
        DisplayMetrics metrics = new DisplayMetrics();
        display.getMetrics(metrics);

        imageReader = ImageReader.newInstance(
                1280, 
                720, 
                PixelFormat.RGBA_8888,
                2
        );

        backgroundThread = new HandlerThread("AimbotBackground");
        backgroundThread.start();
        backgroundHandler = new Handler(backgroundThread.getLooper());

        imageReader.setOnImageAvailableListener(imageAvailableListener, backgroundHandler);
    }

    private final ImageReader.OnImageAvailableListener imageAvailableListener = reader -> {
        if (!isActive) {
            Image img = reader.acquireLatestImage();
            if (img != null) img.close();
            return;
        }
        Image image = reader.acquireLatestImage();
        if (image != null) {
            frameSkipCounter++;
            if (frameSkipCounter % 3 == 0) { // Har 3rd frame process karega
                try {
                    processImage(image);
                } catch (Exception e) {
                    Log.e(TAG, "processImage error", e);
                }
            }
            image.close();
        }
    };

    private void processImage(Image image) {
        frameCount++;
        Image.Plane[] planes = image.getPlanes();
        ByteBuffer buffer = planes[0].getBuffer();
        int pixelStride = planes[0].getPixelStride();
        int rowStride = planes[0].getRowStride();
        
        int imageWidth = image.getWidth();
        int imageHeight = image.getHeight();
        
        int[] inShape = tfliteInterpreter.getInputTensor(0).shape();
        boolean nchw = (inShape.length == 4 && inShape[1] == 3);
        boolean isUint8 = modelType.equals("UINT8");
        
        ByteBuffer input = ByteBuffer.allocateDirect(1 * INPUT_SIZE * INPUT_SIZE * 3 * 4);
        input.order(ByteOrder.nativeOrder());
        
        float scale = isUint8 ? 1.0f : 1.0f / 255.0f; 

        if (nchw) {
            for (int c = 0; c < 3; c++) {
                for (int y = 0; y < INPUT_SIZE; y++) {
                    int srcY = (y * imageHeight) / INPUT_SIZE;
                    int rowOffset = srcY * rowStride;
                    for (int x = 0; x < INPUT_SIZE; x++) {
                        int srcX = (x * imageWidth) / INPUT_SIZE;
                        int offset = rowOffset + srcX * pixelStride;
                        if (offset < buffer.capacity() - 3) {
                            int val = buffer.get(offset + c) & 0xFF;
                            if (isUint8) input.put((byte) val);
                            else input.putFloat(val * scale);
                        }
                    }
                }
            }
        } else {
            for (int y = 0; y < INPUT_SIZE; y++) {
                int srcY = (y * imageHeight) / INPUT_SIZE;
                int rowOffset = srcY * rowStride;
                for (int x = 0; x < INPUT_SIZE; x++) {
                    int srcX = (x * imageWidth) / INPUT_SIZE;
                    int offset = rowOffset + srcX * pixelStride;
                    if (offset < buffer.capacity() - 3) {
                        if (isUint8) {
                            input.put(buffer.get(offset));
                            input.put(buffer.get(offset + 1));
                            input.put(buffer.get(offset + 2));
                        } else {
                            input.putFloat((buffer.get(offset) & 0xFF) * scale);
                            input.putFloat((buffer.get(offset + 1) & 0xFF) * scale);
                            input.putFloat((buffer.get(offset + 2) & 0xFF) * scale);
                        }
                    }
                }
            }
        }
        
        input.rewind();
        runInference(input);
    }

    private void runInference(ByteBuffer input) {
        int[] shape = tfliteInterpreter.getOutputTensor(0).shape();
        boolean channelFirst = shape[1] < shape[2];
        int numAttrs = channelFirst ? shape[1] : shape[2];
        int numBoxes = channelFirst ? shape[2] : shape[1];
        int numClasses = numAttrs - 4;

        float[][][] output = new float[1][shape[1]][shape[2]];
        Object[] inputs = { input };
        Map<Integer, Object> outputs = new HashMap<>();
        outputs.put(0, output);
        tfliteInterpreter.runForMultipleInputsOutputs(inputs, outputs);

        processYoloResults(output[0], numClasses, numBoxes, channelFirst);
    }

    private void processYoloResults(float[][] out, int numClasses, int numBoxes, boolean channelFirst) {
        detectedObjects.clear();
        WindowManager wm = (WindowManager) context.getSystemService(Context.WINDOW_SERVICE);
        DisplayMetrics metrics = new DisplayMetrics();
        wm.getDefaultDisplay().getMetrics(metrics);
        int screenW = metrics.widthPixels;
        int screenH = metrics.heightPixels;

        List<DetectedObject> raw = new ArrayList<>();

        for (int i = 0; i < numBoxes; i++) {
            float maxScore = 0f;
            int maxClassIdx = -1;

            for (int c = 0; c < numClasses; c++) {
                float score = channelFirst ? out[4 + c][i] : out[i][4 + c];
                if (score > maxScore) {
                    maxScore = score;
                    maxClassIdx = c;
                }
            }

            if (maxScore > maxDebugConf) maxDebugConf = maxScore;

            if (maxScore < CONFIDENCE_THRESHOLD) continue;
            if (maxClassIdx != 0) continue; // ONLY ENEMY

            float cx = channelFirst ? out[0][i] : out[i][0];
            float cy = channelFirst ? out[1][i] : out[i][1];
            float w  = channelFirst ? out[2][i] : out[i][2];
            float h  = channelFirst ? out[3][i] : out[i][3];

            if (cx <= 2f && cy <= 2f && w <= 2f && h <= 2f) {
                cx *= INPUT_SIZE; cy *= INPUT_SIZE;
                w  *= INPUT_SIZE; h  *= INPUT_SIZE;
            }

            float sx = (float) screenW / INPUT_SIZE;
            float sy = (float) screenH / INPUT_SIZE;

            float x = (cx - w / 2f) * sx;
            float y = (cy - h / 2f) * sy;
            float bw = w * sx;
            float bh = h * sy;

            String label = getClassLabel(maxClassIdx);
            raw.add(new DetectedObject(x, y, bw, bh, maxScore, label));
        }

        List<DetectedObject> kept = nms(raw, NMS_IOU_THRESHOLD);
        detectedObjects.addAll(kept);

        if (callback != null) {
            callback.onTargetDetected(new ArrayList<>(kept));
        }
    }

    private List<DetectedObject> nms(List<DetectedObject> boxes, float iouThresh) {
        boxes.sort((a, b) -> Float.compare(b.confidence, a.confidence));
        List<DetectedObject> keep = new ArrayList<>();
        boolean[] removed = new boolean[boxes.size()];
        for (int i = 0; i < boxes.size(); i++) {
            if (removed[i]) continue;
            DetectedObject a = boxes.get(i);
            keep.add(a);
            for (int j = i + 1; j < boxes.size(); j++) {
                if (removed[j]) continue;
                if (iou(a, boxes.get(j)) > iouThresh) removed[j] = true;
            }
        }
        return keep;
    }

    private float iou(DetectedObject a, DetectedObject b) {
        float ax1 = a.x, ay1 = a.y, ax2 = a.x + a.width, ay2 = a.y + a.height;
        float bx1 = b.x, by1 = b.y, bx2 = b.x + b.width, by2 = b.y + b.height;
        float ix1 = Math.max(ax1, bx1), iy1 = Math.max(ay1, by1);
        float ix2 = Math.min(ax2, bx2), iy2 = Math.min(ay2, by2);
        float iw = Math.max(0f, ix2 - ix1), ih = Math.max(0f, iy2 - iy1);
        float inter = iw * ih;
        float union = (a.width * a.height) + (b.width * b.height) - inter;
        return union > 0 ? inter / union : 0f;
    }

    private String getClassLabel(int idx) {
        return idx == 0 ? "enemy" : "obj_" + idx;
    }

    public boolean toggleAimbot() {
        if (!isInitialized) return false;
        isActive = !isActive;
        return isActive;
    }

    public boolean isActive() { return isActive; }
    public List<DetectedObject> getDetectedObjects() { return new ArrayList<>(detectedObjects); }

    public void setMediaProjection(MediaProjection projection) {
        this.mediaProjection = projection;
        if (imageReader == null) return;

        DisplayMetrics metrics = new DisplayMetrics();
        WindowManager wm = (WindowManager) context.getSystemService(Context.WINDOW_SERVICE);
        wm.getDefaultDisplay().getMetrics(metrics);

        try {
            projection.createVirtualDisplay(
                    "ScreenCapture",
                    imageReader.getWidth(),
                    imageReader.getHeight(),
                    metrics.densityDpi,
                    android.hardware.display.DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
                    imageReader.getSurface(),
                    null,
                    backgroundHandler
            );
        } catch (Exception e) {
            Log.e(TAG, "VD FAIL", e);
        }
    }

    public void cleanup() {
        isActive = false;
        if (tfliteInterpreter != null) { tfliteInterpreter.close(); tfliteInterpreter = null; }
        if (imageReader != null) { imageReader.close(); imageReader = null; }
        if (backgroundThread != null) {
            backgroundThread.quitSafely();
            try { backgroundThread.join(); } catch (InterruptedException ignored) {}
            backgroundThread = null;
            backgroundHandler = null;
        }
        if (mediaProjection != null) { mediaProjection.stop(); mediaProjection = null; }
        isInitialized = false;
    }
}
