package com.yolo.detector;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.View;

import java.util.ArrayList;
import java.util.List;

/**
 * View مخصّص لرسم صناديق الاكتشاف فوق الكاميرا
 */
public class DetectionOverlayView extends View {

    private List<Detection> detections = new ArrayList<>();
    private int imageWidth = 1;
    private int imageHeight = 1;
    private int rotationDegrees = 0;

    private final Paint boxPaint;
    private final Paint textPaint;
    private final Paint textBgPaint;
    private final Paint counterPaint;

    // ألوان متنوعة للكلاسات المختلفة
    private static final int[] CLASS_COLORS = {
            0xFF00E676, // أخضر
            0xFF2196F3, // أزرق
            0xFFFF5722, // برتقالي
            0xFFE91E63, // وردي
            0xFFFFEB3B, // أصفر
            0xFF9C27B0, // بنفسجي
            0xFF00BCD4, // سماوي
            0xFFFF9800, // برتقالي داكن
            0xFF8BC34A, // أخضر فاتح
            0xFFF44336, // أحمر
    };

    public DetectionOverlayView(Context context) {
        this(context, null);
    }

    public DetectionOverlayView(Context context, AttributeSet attrs) {
        super(context, attrs);

        // إعداد ريشة الصندوق
        boxPaint = new Paint();
        boxPaint.setStyle(Paint.Style.STROKE);
        boxPaint.setStrokeWidth(5f);
        boxPaint.setAntiAlias(true);

        // إعداد ريشة النص
        textPaint = new Paint();
        textPaint.setColor(Color.WHITE);
        textPaint.setTextSize(40f);
        textPaint.setAntiAlias(true);
        textPaint.setFakeBoldText(true);

        // خلفية النص
        textBgPaint = new Paint();
        textBgPaint.setStyle(Paint.Style.FILL);
        textBgPaint.setAntiAlias(true);

        // ريشة العداد
        counterPaint = new Paint();
        counterPaint.setColor(Color.WHITE);
        counterPaint.setTextSize(36f);
        counterPaint.setAntiAlias(true);
        counterPaint.setFakeBoldText(true);
    }

    /**
     * تحديث قائمة الاكتشافات ورسمها
     */
    public void setDetections(List<Detection> detections, int imgW, int imgH, int rotation) {
        this.detections = detections != null ? detections : new ArrayList<>();
        this.imageWidth = imgW;
        this.imageHeight = imgH;
        this.rotationDegrees = rotation;
        postInvalidate(); // إعادة الرسم على الـ UI thread
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);

        if (detections.isEmpty()) {
            drawIdleMessage(canvas);
            return;
        }

        int viewWidth = getWidth();
        int viewHeight = getHeight();

        // حساب التحويل من إحداثيات النموذج إلى إحداثيات الشاشة
        Matrix matrix = getTransformMatrix(viewWidth, viewHeight);

        for (int i = 0; i < detections.size(); i++) {
            Detection det = detections.get(i);
            int color = CLASS_COLORS[Math.abs(det.getLabel().hashCode()) % CLASS_COLORS.length];

            // تحويل إحداثيات الصندوق
            RectF box = new RectF(det.getBoundingBox());
            box.set(
                    box.left * viewWidth,
                    box.top * viewHeight,
                    box.right * viewWidth,
                    box.bottom * viewHeight
            );

            // رسم الصندوق مع زوايا مدورة وتأثير توهج
            drawGlowBox(canvas, box, color);

            // رسم تسمية مع الخلفية
            drawLabel(canvas, det.getDisplayText(), box, color);
        }

        // عداد الاكتشافات
        drawCounter(canvas, detections.size());
    }

    /**
     * رسم صندوق بتأثير توهج
     */
    private void drawGlowBox(Canvas canvas, RectF box, int color) {
        // طبقة التوهج الخارجية
        boxPaint.setColor(color & 0x55FFFFFF); // شفافية 33%
        boxPaint.setStrokeWidth(12f);
        canvas.drawRoundRect(box, 12f, 12f, boxPaint);

        // الصندوق الرئيسي
        boxPaint.setColor(color);
        boxPaint.setStrokeWidth(4f);
        canvas.drawRoundRect(box, 8f, 8f, boxPaint);

        // زوايا مزخرفة
        drawCornerAccents(canvas, box, color);
    }

    /**
     * رسم زوايا مزخرفة في أركان الصندوق
     */
    private void drawCornerAccents(Canvas canvas, RectF box, int color) {
        float cornerLen = Math.min(box.width(), box.height()) * 0.2f;
        boxPaint.setColor(Color.WHITE);
        boxPaint.setStrokeWidth(6f);

        // زاوية علوية يسار
        canvas.drawLine(box.left, box.top + cornerLen, box.left, box.top, boxPaint);
        canvas.drawLine(box.left, box.top, box.left + cornerLen, box.top, boxPaint);

        // زاوية علوية يمين
        canvas.drawLine(box.right - cornerLen, box.top, box.right, box.top, boxPaint);
        canvas.drawLine(box.right, box.top, box.right, box.top + cornerLen, boxPaint);

        // زاوية سفلية يسار
        canvas.drawLine(box.left, box.bottom - cornerLen, box.left, box.bottom, boxPaint);
        canvas.drawLine(box.left, box.bottom, box.left + cornerLen, box.bottom, boxPaint);

        // زاوية سفلية يمين
        canvas.drawLine(box.right - cornerLen, box.bottom, box.right, box.bottom, boxPaint);
        canvas.drawLine(box.right, box.bottom, box.right, box.bottom - cornerLen, boxPaint);
    }

    /**
     * رسم تسمية الكائن
     */
    private void drawLabel(Canvas canvas, String text, RectF box, int color) {
        float textWidth = textPaint.measureText(text);
        float textHeight = textPaint.getTextSize();
        float padding = 10f;

        float labelLeft = box.left;
        float labelTop = box.top - textHeight - padding * 2;
        float labelRight = labelLeft + textWidth + padding * 2;
        float labelBottom = box.top;

        // التأكد من أن التسمية داخل الشاشة
        if (labelTop < 0) {
            labelTop = box.top + padding;
            labelBottom = labelTop + textHeight + padding * 2;
        }

        // خلفية التسمية
        textBgPaint.setColor(color);
        RectF labelBg = new RectF(labelLeft, labelTop, labelRight, labelBottom);
        canvas.drawRoundRect(labelBg, 8f, 8f, textBgPaint);

        // نص التسمية
        canvas.drawText(text, labelLeft + padding, labelBottom - padding, textPaint);
    }

    /**
     * رسم عداد الاكتشافات
     */
    private void drawCounter(Canvas canvas, int count) {
        String text = "🎯 " + count + " كائن";
        float textWidth = counterPaint.measureText(text);
        float padding = 20f;
        float margin = 20f;

        float bgLeft = getWidth() - textWidth - padding * 2 - margin;
        float bgTop = margin;
        float bgRight = getWidth() - margin;
        float bgBottom = bgTop + counterPaint.getTextSize() + padding;

        Paint bgPaint = new Paint();
        bgPaint.setColor(0xCC000000);
        bgPaint.setAntiAlias(true);
        RectF bg = new RectF(bgLeft, bgTop, bgRight, bgBottom);
        canvas.drawRoundRect(bg, 16f, 16f, bgPaint);

        canvas.drawText(text, bgLeft + padding, bgBottom - padding * 0.5f, counterPaint);
    }

    /**
     * رسالة الانتظار حين لا توجد اكتشافات
     */
    private void drawIdleMessage(Canvas canvas) {
        Paint p = new Paint();
        p.setColor(0x88FFFFFF);
        p.setTextSize(32f);
        p.setAntiAlias(true);
        p.setTextAlign(Paint.Align.CENTER);

        String msg = "جارٍ البحث عن كائنات...";
        canvas.drawText(msg, getWidth() / 2f, getHeight() - 80f, p);
    }

    private Matrix getTransformMatrix(int viewWidth, int viewHeight) {
        Matrix matrix = new Matrix();
        // يمكن تطوير هذا لدعم التدوير إذا احتجت
        return matrix;
    }
}
