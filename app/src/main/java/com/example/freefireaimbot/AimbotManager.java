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
import org.tensorflow.lite.support.image.ImageProcessor;
import org.tensorflow.lite.support.image.TensorImage;
import org.tensorflow.lite.support.image.ops.ResizeOp;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class AimbotManager {
    private static final String TAG = "AimbotManager";
    private static final String MODEL_FILE = "object_detection_model.tflite";
    private static final int INPUT_SIZE = 640;
    private static final float CONFIDENCE_THRESHOLD = 0.5f;

    private static AimbotManager instance;
    private Context context;
    private Interpreter tfliteInterpreter;
    private ImageProcessor imageProcessor;
    private boolean isActive = false;
    private boolean isInitialized = false;

    private MediaProjection mediaProjection;
    private ImageReader imageReader;
    private HandlerThread backgroundThread;
    private Handler backgroundHandler;

    private List<DetectedObject> detectedObjects = new ArrayList<>();
    private AimbotCallback callback;

    public interface AimbotCallback {
        void onTargetDetected(List<DetectedObject> targets);
        void onError(String error);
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
        if (instance == null) {
            instance = new AimbotManager();
        }
        return instance;
    }

    public void initialize(Context context, AimbotCallback callback) {
        this.context = context;
        this.callback = callback;

        try {
            initializeTensorFlowLite();
            setupImageProcessor();
            setupScreenCapture();
            isInitialized = true;
            Log.d(TAG, "AimbotManager initialized successfully");
        } catch (Exception e) {
            Log.e(TAG, "Failed to initialize AimbotManager", e);
            if (callback != null) {
                callback.onError("Initialization failed: " + e.getMessage());
            }
        }
    }

    private void initializeTensorFlowLite() throws IOException {
        ByteBuffer modelBuffer = FileUtil.loadMappedFile(context, MODEL_FILE);
        Interpreter.Options options = new Interpreter.Options();
        options.setNumThreads(4);
        tfliteInterpreter = new Interpreter(modelBuffer, options);
        Log.d(TAG, "TensorFlow Lite model loaded successfully");
    }

    private void setupImageProcessor() {
        imageProcessor = new ImageProcessor.Builder()
                .add(new ResizeOp(INPUT_SIZE, INPUT_SIZE, ResizeOp.ResizeMethod.BILINEAR))
                .build();
    }

    private void setupScreenCapture() {
        WindowManager windowManager = (WindowManager) context.getSystemService(Context.WINDOW_SERVICE);
        Display display = windowManager.getDefaultDisplay();
        DisplayMetrics metrics = new DisplayMetrics();
        display.getMetrics(metrics);

        imageReader = ImageReader.newInstance(
                metrics.widthPixels,
                metrics.heightPixels,
                PixelFormat.RGBA_8888,
                2
        );

        backgroundThread = new HandlerThread("AimbotBackground");
        backgroundThread.start();
        backgroundHandler = new Handler(backgroundThread.getLooper());

        imageReader.setOnImageAvailableListener(imageAvailableListener, backgroundHandler);
    }

    private final ImageReader.OnImageAvailableListener imageAvailableListener =
            new ImageReader.OnImageAvailableListener() {
                @Override
                public void onImageAvailable(ImageReader reader) {
                    if (!isActive) return;

                    Image image = reader.acquireLatestImage();
                    if (image != null) {
                        processImage(image);
                        image.close();
                    }
                }
            };

    private void processImage(Image image) {
        try {
            Bitmap bitmap = imageToBitmap(image);
            TensorImage tensorImage = new TensorImage();
            tensorImage.load(bitmap);
            tensorImage = imageProcessor.process(tensorImage);
            runInference(tensorImage);
        } catch (Exception e) {
            Log.e(TAG, "Error processing image", e);
            if (callback != null) {
                callback.onError("Error processing: " + e.getMessage());
            }
        }
    }

    private Bitmap imageToBitmap(Image image) {
        Image.Plane[] planes = image.getPlanes();
        ByteBuffer buffer = planes[0].getBuffer();
        int pixelStride = planes[0].getPixelStride();
        int rowStride = planes[0].getRowStride();
        int rowPadding = rowStride - pixelStride * image.getWidth();

        Bitmap bitmap = Bitmap.createBitmap(
                image.getWidth() + rowPadding / pixelStride,
                image.getHeight(),
                Bitmap.Config.ARGB_8888
        );
        bitmap.copyPixelsFromBuffer(buffer);

        return Bitmap.createBitmap(bitmap, 0, 0, image.getWidth(), image.getHeight());
    }

    private void runInference(TensorImage tensorImage) {
        int[] shape = tfliteInterpreter.getOutputTensor(0).shape();
        int numClasses = shape[1] - 4;
        int numBoxes = shape[2];

        float[][][] output = new float[1][shape[1]][shape[2]];
        Object[] inputs = {tensorImage.getBuffer()};
        Map<Integer, Object> outputs = new java.util.HashMap<>();
        outputs.put(0, output);

        tfliteInterpreter.runForMultipleInputsOutputs(inputs, outputs);

        processYoloResults(output[0], numClasses, numBoxes);
    }

    private void processYoloResults(float[][] output, int numClasses, int numBoxes) {
        detectedObjects.clear();
        
        WindowManager windowManager = (WindowManager) context.getSystemService(Context.WINDOW_SERVICE);
        DisplayMetrics metrics = new DisplayMetrics();
        windowManager.getDefaultDisplay().getMetrics(metrics);
        int screenWidth = metrics.widthPixels;
        int screenHeight = metrics.heightPixels;

        for (int i = 0; i < numBoxes; i++) {
            float maxScore = 0;
            int maxClassIndex = -1;
            
            for (int c = 0; c < numClasses; c++) {
                float score = output[4 + c][i];
                if (score > maxScore) {
                    maxScore = score;
                    maxClassIndex = c;
                }
            }

            if (maxScore > CONFIDENCE_THRESHOLD) {
                float xCenter = output[0][i];
                float yCenter = output[1][i];
                float width = output[2][i];
                float height = output[3][i];

                float x = xCenter - width / 2;
                float y = yCenter - height / 2;

                float scaleX = (float) screenWidth / INPUT_SIZE;
                float scaleY = (float) screenHeight / INPUT_SIZE;

                x = x * scaleX;
                y = y * scaleY;
                width = width * scaleX;
                height = height * scaleY;

                String label = getClassLabel(maxClassIndex);

                if (isValidTarget(label)) {
                    DetectedObject obj = new DetectedObject(x, y, width, height, maxScore, label);
                    detectedObjects.add(obj);
                }
            }
        }

        if (callback != null && !detectedObjects.isEmpty()) {
            callback.onTargetDetected(new ArrayList<>(detectedObjects));
        }
    }

    private String getClassLabel(int classIndex) {
        String[] labels = {"head", "body", "person", "enemy"}; 
        if (classIndex >= 0 && classIndex < labels.length) {
            return labels[classIndex];
        }
        return "unknown";
    }

    private boolean isValidTarget(String label) {
        return label.equals("person") || label.equals("player") ||
                label.equals("enemy") || label.equals("character") ||
                label.equals("head") || label.equals("body");
    }

    public boolean toggleAimbot() {
        if (!isInitialized) return false;
        isActive = !isActive;
        return isActive;
    }

    public boolean isActive() {
        return isActive;
    }

    public List<DetectedObject> getDetectedObjects() {
        return new ArrayList<>(detectedObjects);
    }

    public void setMediaProjection(MediaProjection projection) {
        this.mediaProjection = projection;
        if (imageReader != null) {
            projection.createVirtualDisplay(
                    "ScreenCapture",
                    imageReader.getWidth(),
                    imageReader.getHeight(),
                    1,
                    0,
                    imageReader.getSurface(),
                    null,
                    backgroundHandler
            );
        }
    }

    public void cleanup() {
        isActive = false;
        if (tfliteInterpreter != null) tfliteInterpreter.close();
        if (imageReader != null) imageReader.close();
        if (backgroundThread != null) {
            backgroundThread.quitSafely();
            try { backgroundThread.join(); } catch (InterruptedException e) {}
            backgroundThread = null;
            backgroundHandler = null;
        }
        if (mediaProjection != null) {
            mediaProjection.stop();
            mediaProjection = null;
        }
        isInitialized = false;
    }
}
