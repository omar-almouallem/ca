package com.yolo.detector;

import android.graphics.RectF;

/**
 * يمثّل كائناً تم اكتشافه بواسطة YOLO
 */
public class Detection {

    private final String label;      // اسم الكائن (مثل: person, car, dog)
    private final float confidence;  // نسبة الثقة (0.0 - 1.0)
    private final RectF boundingBox; // مستطيل الاكتشاف (قيم normalized 0-1)

    public Detection(String label, float confidence, RectF boundingBox) {
        this.label = label;
        this.confidence = confidence;
        this.boundingBox = boundingBox;
    }

    public String getLabel() {
        return label;
    }

    public float getConfidence() {
        return confidence;
    }

    public RectF getBoundingBox() {
        return boundingBox;
    }

    /**
     * نص الاكتشاف للعرض
     */
    public String getDisplayText() {
        return label + " " + Math.round(confidence * 100) + "%";
    }

    @Override
    public String toString() {
        return "Detection{label='" + label + "', confidence=" + confidence + ", box=" + boundingBox + "}";
    }
}
