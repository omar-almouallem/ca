# 🤖 YOLO Detector - Android App

تطبيق Android يفتح الكاميرا ويكتشف الأشياء في الوقت الفعلي باستخدام موديل YOLOv5.

---

## 📁 هيكل المشروع

```
YoloDetector/
├── app/
│   ├── build.gradle                    ← إعدادات Gradle والمكتبات
│   └── src/main/
│       ├── AndroidManifest.xml         ← صلاحيات الكاميرا
│       ├── assets/
│       │   ├── yolov5.tflite           ← ⚠️ أنت تضيفه (انظر أدناه)
│       │   └── coco_labels.txt         ← 80 فئة من COCO dataset
│       ├── java/com/yolo/detector/
│       │   ├── MainActivity.java       ← يشغّل الكاميرا ويربطها بـ YOLO
│       │   ├── YoloDetector.java       ← محرك الاستنتاج (TFLite + GPU)
│       │   ├── DetectionOverlayView.java ← رسم الصناديق فوق الكاميرا
│       │   └── Detection.java          ← نموذج بيانات الاكتشاف
│       └── res/
│           ├── layout/activity_main.xml ← واجهة المستخدم
│           └── values/themes.xml        ← التصميم الداكن
```

---

## ⚠️ خطوة مطلوبة: تحميل موديل YOLO

التطبيق يحتاج ملف `yolov5.tflite` في مجلد `app/src/main/assets/`

### الطريقة الأسرع (YOLOv5n - خفيف وسريع):

```bash
# تثبيت المتطلبات
pip install ultralytics

# تصدير النموذج
python -c "
from ultralytics import YOLO
model = YOLO('yolov5n.pt')  # yolov5n=خفيف، yolov5s=متوسط، yolov5m=دقيق
model.export(format='tflite', imgsz=640)
"
# انسخ الملف الناتج إلى assets/yolov5.tflite
```

### أو تحميل مباشر:
- YOLOv5n TFLite: https://github.com/ultralytics/assets/releases/
- ابحث عن: `yolov5n-fp16.tflite`

---

## 🚀 كيفية تشغيل المشروع

1. افتح **Android Studio**
2. اختر **File → Open** وحدد مجلد `YoloDetector`
3. أضف ملف `yolov5.tflite` إلى `app/src/main/assets/`
4. اضغط **Run** ▶️

**المتطلبات:**
- Android Studio Hedgehog أو أحدث
- Android SDK 34
- جهاز Android 7.0 (API 24) أو أحدث

---

## ⚙️ الإعدادات القابلة للتعديل في `YoloDetector.java`

```java
private static final String MODEL_FILE = "yolov5.tflite"; // اسم الموديل
private static final int INPUT_SIZE = 640;        // 320 للأسرع، 640 للأدق
private static final float CONFIDENCE_THRESHOLD = 0.40f; // رفع = أقل نتائج
private static final float IOU_THRESHOLD = 0.45f;        // لتنقية التكرار
private static final int MAX_DETECTIONS = 25;    // أقصى عدد اكتشافات
```

---

## 🏗️ المكتبات المستخدمة

| المكتبة | الغرض |
|---------|-------|
| CameraX | التحكم في الكاميرا |
| TensorFlow Lite | تشغيل موديل YOLO |
| TFLite GPU Delegate | تسريع باستخدام GPU |
| TFLite Support | معالجة الصور |

---

## 🔄 دعم موديلات أخرى

يمكنك استبدال YOLOv5 بـ:
- **YOLOv8** (الأحدث): `from ultralytics import YOLO; YOLO('yolov8n.pt').export(format='tflite')`
- **YOLOv10**: متوفر في نفس مكتبة ultralytics
- أي موديل TFLite يقبل صورة وينتج إحداثيات + ثقة

لتغيير النموذج فقط عدّل:
```java
private static final String MODEL_FILE = "yolov8n.tflite";
private static final int OUTPUT_ROWS = 8400; // يختلف حسب الموديل
```

---

## 📱 مثال على الواجهة

```
┌─────────────────────────────┐
│ 🤖 YOLO Detector   YOLOv5  │  ← شريط العنوان
├─────────────────────────────┤
│                             │
│   ┌──────────┐              │
│   │  person  │              │  ← صندوق الاكتشاف
│   │   87%    │              │
│   └──────────┘              │
│              ┌────────┐     │
│              │  car   │     │
│              │  92%   │     │
│              └────────┘     │
│                    🎯 2 كائن│
│                             │
├─────────────────────────────┤
│ 🟢 الكاميرا نشطة           │  ← شريط الحالة
└─────────────────────────────┘
```
