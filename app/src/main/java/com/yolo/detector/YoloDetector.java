package com.yolo.detector;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.RectF;
import android.util.Log;

import androidx.camera.core.ImageProxy;

import org.tensorflow.lite.Interpreter;
import org.tensorflow.lite.gpu.GpuDelegate;
import org.tensorflow.lite.support.common.FileUtil;
import org.tensorflow.lite.support.image.ImageProcessor;
import org.tensorflow.lite.support.image.TensorImage;
import org.tensorflow.lite.support.image.ops.ResizeOp;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.List;

/**
 * محرّك اكتشاف YOLO باستخدام TensorFlow Lite
 *
 * لاستخدام هذا الكود تحتاج:
 * 1. ملف النموذج: assets/yolov5.tflite
 *    - حمّله من: https://github.com/ultralytics/yolov5 (Export → TFLite)
 *    - أو استخدم: https://github.com/zldrobit/yolov5 للـ TFLite version
 *
 * 2. ملف التسميات: assets/coco_labels.txt
 *    - يحتوي على 80 فئة من COCO dataset
 */
public class YoloDetector {

    private static final String TAG = "YoloDetector";

    // إعدادات النموذج - عدّلها حسب النموذج الذي تستخدمه
    private static final String MODEL_FILE = "yolov5.tflite";
    private static final String LABELS_FILE = "coco_labels.txt";

    private static final int INPUT_SIZE = 640;        // حجم الصورة المدخلة (YOLOv5)
    private static final float CONFIDENCE_THRESHOLD = 0.40f; // الحد الأدنى للثقة
    private static final float IOU_THRESHOLD = 0.45f;        // عتبة NMS
    private static final int MAX_DETECTIONS = 25;             // أقصى عدد اكتشافات

    // أبعاد مخرجات YOLOv5 (batch=1, 25200 anchors, 85 = 5 + 80 classes)
    private static final int OUTPUT_ROWS = 25200;
    private static final int OUTPUT_COLS = 85; // x, y, w, h, obj_conf, class_scores[80]

    private Interpreter interpreter;
    private GpuDelegate gpuDelegate;
    private List<String> labels;
    private ImageProcessor imageProcessor;

    public YoloDetector(Context context) throws IOException {
        // تحميل النموذج
        ByteBuffer modelBuffer = FileUtil.loadMappedFile(context, MODEL_FILE);

        // إعداد GPU Delegate لتسريع الاستنتاج
        GpuDelegate.Options gpuOptions = new GpuDelegate.Options();
        gpuDelegate = new GpuDelegate(gpuOptions);

        Interpreter.Options options = new Interpreter.Options();
        options.addDelegate(gpuDelegate);
        options.setNumThreads(4);

        try {
            interpreter = new Interpreter(modelBuffer, options);
            Log.d(TAG, "✅ Model loaded with GPU acceleration");
        } catch (Exception e) {
            // Fallback to CPU if GPU fails
            Log.w(TAG, "GPU delegate failed, using CPU: " + e.getMessage());
            options = new Interpreter.Options();
            options.setNumThreads(4);
            interpreter = new Interpreter(modelBuffer, options);
        }

        // تحميل التسميات
        labels = loadLabels(context, LABELS_FILE);
        Log.d(TAG, "✅ Loaded " + labels.size() + " labels");

        // معالج الصور
        imageProcessor = new ImageProcessor.Builder()
                .add(new ResizeOp(INPUT_SIZE, INPUT_SIZE, ResizeOp.ResizeMethod.BILINEAR))
                .build();
    }

    /**
     * الدالة الرئيسية للكشف عن الأشياء
     */
    public List<Detection> detect(ImageProxy imageProxy) {
        try {
            // تحويل ImageProxy إلى Bitmap
            Bitmap bitmap = imageProxyToBitmap(imageProxy);
            if (bitmap == null) return new ArrayList<>();

            return detect(bitmap);
        } catch (Exception e) {
            Log.e(TAG, "Detection error: " + e.getMessage());
            return new ArrayList<>();
        }
    }

    /**
     * الكشف من Bitmap مباشرة
     */
    public List<Detection> detect(Bitmap bitmap) {
        // تحضير الصورة
        TensorImage tensorImage = new TensorImage(org.tensorflow.lite.DataType.FLOAT32);
        tensorImage.load(bitmap);
        tensorImage = imageProcessor.process(tensorImage);

        // تشغيل النموذج
        float[][][] output = new float[1][OUTPUT_ROWS][OUTPUT_COLS];
        interpreter.run(tensorImage.getBuffer(), output);

        // معالجة المخرجات
        return parseOutputs(output[0], bitmap.getWidth(), bitmap.getHeight());
    }

    /**
     * تحليل مخرجات النموذج واستخراج الاكتشافات
     */
    private List<Detection> parseOutputs(float[][] outputs, int imgWidth, int imgHeight) {
        List<Detection> candidates = new ArrayList<>();

        for (float[] row : outputs) {
            float objectness = row[4]; // ثقة وجود كائن

            if (objectness < CONFIDENCE_THRESHOLD) continue;

            // إيجاد أعلى فئة
            int bestClass = -1;
            float bestScore = 0;
            for (int c = 5; c < row.length && c < 5 + labels.size(); c++) {
                float classScore = row[c] * objectness;
                if (classScore > bestScore) {
                    bestScore = classScore;
                    bestClass = c - 5;
                }
            }

            if (bestClass < 0 || bestScore < CONFIDENCE_THRESHOLD) continue;

            // تحويل إحداثيات YOLO (cx, cy, w, h) → (left, top, right, bottom)
            float cx = row[0] / INPUT_SIZE;
            float cy = row[1] / INPUT_SIZE;
            float w  = row[2] / INPUT_SIZE;
            float h  = row[3] / INPUT_SIZE;

            RectF box = new RectF(
                    cx - w / 2f,
                    cy - h / 2f,
                    cx + w / 2f,
                    cy + h / 2f
            );

            // تأكد من أن الصندوق داخل حدود الصورة
            box.left   = Math.max(0, box.left);
            box.top    = Math.max(0, box.top);
            box.right  = Math.min(1, box.right);
            box.bottom = Math.min(1, box.bottom);

            String labelName = bestClass < labels.size() ? labels.get(bestClass) : "unknown";
            candidates.add(new Detection(labelName, bestScore, box));
        }

        // تطبيق Non-Maximum Suppression لإزالة التكرارات
        return nonMaxSuppression(candidates);
    }

    /**
     * NMS - إزالة الصناديق المتداخلة والاحتفاظ بالأقوى
     */
    private List<Detection> nonMaxSuppression(List<Detection> detections) {
        // ترتيب حسب الثقة تنازلياً
        detections.sort((a, b) -> Float.compare(b.getConfidence(), a.getConfidence()));

        List<Detection> result = new ArrayList<>();
        boolean[] suppressed = new boolean[detections.size()];

        for (int i = 0; i < detections.size() && result.size() < MAX_DETECTIONS; i++) {
            if (suppressed[i]) continue;

            Detection det = detections.get(i);
            result.add(det);

            for (int j = i + 1; j < detections.size(); j++) {
                if (suppressed[j]) continue;
                if (!detections.get(j).getLabel().equals(det.getLabel())) continue;

                float iou = calculateIoU(det.getBoundingBox(), detections.get(j).getBoundingBox());
                if (iou > IOU_THRESHOLD) {
                    suppressed[j] = true;
                }
            }
        }

        return result;
    }

    /**
     * حساب Intersection over Union بين صندوقين
     */
    private float calculateIoU(RectF a, RectF b) {
        float interLeft   = Math.max(a.left, b.left);
        float interTop    = Math.max(a.top, b.top);
        float interRight  = Math.min(a.right, b.right);
        float interBottom = Math.min(a.bottom, b.bottom);

        if (interRight <= interLeft || interBottom <= interTop) return 0f;

        float intersection = (interRight - interLeft) * (interBottom - interTop);
        float aArea = a.width() * a.height();
        float bArea = b.width() * b.height();
        float union = aArea + bArea - intersection;

        return union <= 0 ? 0f : intersection / union;
    }

    /**
     * تحويل ImageProxy إلى Bitmap
     */
    private Bitmap imageProxyToBitmap(ImageProxy imageProxy) {
        try {
            if (imageProxy.getFormat() == android.graphics.PixelFormat.RGBA_8888) {
                ImageProxy.PlaneProxy plane = imageProxy.getPlanes()[0];
                ByteBuffer buffer = plane.getBuffer();
                int width = imageProxy.getWidth();
                int height = imageProxy.getHeight();
                int pixelStride = plane.getPixelStride();
                int rowStride = plane.getRowStride();
                int rowPadding = rowStride - pixelStride * width;

                Bitmap bitmap = Bitmap.createBitmap(
                        width + rowPadding / pixelStride,
                        height,
                        Bitmap.Config.ARGB_8888
                );
                bitmap.copyPixelsFromBuffer(buffer);

                // اقتصاص لإزالة الحشو
                if (rowPadding > 0) {
                    bitmap = Bitmap.createBitmap(bitmap, 0, 0, width, height);
                }
                return bitmap;
            }
        } catch (Exception e) {
            Log.e(TAG, "Bitmap conversion error: " + e.getMessage());
        }
        return null;
    }

    /**
     * تحميل قائمة التسميات من ملف نصي
     */
    private List<String> loadLabels(Context context, String filename) throws IOException {
        List<String> result = new ArrayList<>();
        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(context.getAssets().open(filename)))) {
            String line;
            while ((line = reader.readLine()) != null) {
                String trimmed = line.trim();
                if (!trimmed.isEmpty()) {
                    result.add(trimmed);
                }
            }
        }
        return result;
    }

    /**
     * تحرير الموارد
     */
    public void close() {
        if (interpreter != null) {
            interpreter.close();
            interpreter = null;
        }
        if (gpuDelegate != null) {
            gpuDelegate.close();
            gpuDelegate = null;
        }
    }
}
