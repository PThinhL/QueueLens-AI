package com.example.queuelens.app.utils

import com.example.queuelens.app.BuildConfig

object Constants {
    const val BASE_URL = BuildConfig.QUEUELENS_API_BASE_URL

    // Cấu hình mô hình EfficientDet-Lite2 INT8
    const val MODEL_FILE_NAME = "EffDet-L2-INT8.tflite"
    const val DETECTOR_MODEL_NAME = "EffDet-L2-INT8"
    const val COUNTER_EMBEDDER_VERSION = "mobilenet_v3_small_1024_v1"
    const val CONFIDENCE_THRESHOLD = 0.15f
    const val MAX_DETECTION_RESULTS = 30
    const val PERSON_LABEL = "person"

    const val FRAME_STABILIZER_WINDOW = 5

    // Vùng quét ROI mặc định ở trung tâm màn hình [0f..1f]
    const val DEFAULT_ROI_LEFT = 0.12f
    const val DEFAULT_ROI_TOP = 0.18f
    const val DEFAULT_ROI_RIGHT = 0.88f
    const val DEFAULT_ROI_BOTTOM = 0.78f

    // Bán kính tìm kiếm lân cận mặc định (km)
    const val DEFAULT_NEARBY_RADIUS_KM = 5.0

    // Mã danh mục quầy hàng khớp với Backend
    const val CATEGORY_ADMIN_DESK = "ADMIN_DESK"
    const val CATEGORY_CANTEEN_FOOD = "CANTEEN_FOOD"
    const val CATEGORY_FNB_DRINK = "FNB_DRINK"
}
