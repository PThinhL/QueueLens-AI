import java.net.URI

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.google.services)
}

val queueLensApiUrlProp = providers.gradleProperty("QUEUELENS_API_BASE_URL")
val queueLensApiUrl = queueLensApiUrlProp
    .orElse("http://10.0.2.2:3000/api/")
    .get()
val apiUri = URI(queueLensApiUrl)
val facebookAppId = providers.gradleProperty("QUEUELENS_FACEBOOK_APP_ID").orElse("").get().trim()
val facebookClientToken = providers.gradleProperty("QUEUELENS_FACEBOOK_CLIENT_TOKEN").orElse("").get().trim()
val facebookLoginConfigured = facebookAppId.isNotEmpty() && facebookClientToken.isNotEmpty()
require(
    (queueLensApiUrl == "http://127.0.0.1:3000/api/" ||
            queueLensApiUrl == "http://10.0.2.2:3000/api/" ||
            apiUri.scheme == "https") &&
            apiUri.host != null && apiUri.userInfo == null && apiUri.rawQuery == null &&
            apiUri.rawFragment == null && apiUri.rawPath.endsWith("/api/") &&
            apiUri.toASCIIString() == queueLensApiUrl
) {
    "QUEUELENS_API_BASE_URL must be http://127.0.0.1:3000/api/, http://10.0.2.2:3000/api/, or an HTTPS URL ending in /api/."
}

android {
    namespace = "com.example.queuelens.app"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        applicationId = "com.example.queuelens.app"
        minSdk = 24
        targetSdk = 37
        versionCode = 1
        versionName = "1.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        buildConfigField("String", "QUEUELENS_API_BASE_URL", "\"$queueLensApiUrl\"")
        buildConfigField("boolean", "FACEBOOK_LOGIN_CONFIGURED", facebookLoginConfigured.toString())
        resValue("string", "facebook_app_id", facebookAppId)
        resValue("string", "facebook_client_token", facebookClientToken)
        resValue("string", "fb_login_protocol_scheme", if (facebookLoginConfigured) "fb$facebookAppId" else "")
    }

    buildTypes {
        getByName("debug") {
            // Mặc định vẫn giữ server HTTPS máy ảo của partner; cho phép ghi đè qua gradle.properties cá nhân hoặc cờ -P
            val debugApiUrl = queueLensApiUrlProp
                .orElse("https://10.0.2.2:3443/api/")
                .get()
            buildConfigField("String", "QUEUELENS_API_BASE_URL", "\"$debugApiUrl\"")
        }
    }

    buildFeatures {
        buildConfig = true
        resValues = true
        viewBinding = true
    }

    androidResources {
        noCompress += "tflite"
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
}

dependencies {
    implementation(platform(libs.firebase.bom))
    implementation(libs.firebase.auth)
    implementation(libs.facebook.login)
    implementation(libs.androidx.credentials)
    implementation(libs.androidx.credentials.play.services)
    implementation(libs.google.identity.googleid)

    implementation(libs.androidx.activity.ktx)
    implementation("androidx.exifinterface:exifinterface:1.4.2")
    implementation(libs.androidx.appcompat)
    implementation(libs.androidx.constraintlayout)
    implementation(libs.androidx.core.ktx)
    implementation(libs.material)
    testImplementation(libs.junit)

    // Material Design & SwipeRefreshLayout

    // Architecture Components (ViewModel, LiveData, Fragment KTX) & Coroutines
    implementation("androidx.lifecycle:lifecycle-livedata-ktx:2.8.7")
    implementation("androidx.fragment:fragment-ktx:1.8.5")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.8.1")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-play-services:1.8.1")

    // CameraX (Xử lý luồng camera trực tiếp)
    val cameraxVersion = "1.4.1"
    implementation("androidx.camera:camera-core:$cameraxVersion")
    implementation("androidx.camera:camera-camera2:$cameraxVersion")
    implementation("androidx.camera:camera-lifecycle:$cameraxVersion")
    implementation("androidx.camera:camera-view:$cameraxVersion")

    // Retrofit 2 & OkHttp (Kết nối REST API Backend)
    implementation("com.squareup.retrofit2:retrofit:2.11.0")
    implementation("com.squareup.retrofit2:converter-gson:2.11.0")
    implementation("com.squareup.okhttp3:logging-interceptor:4.12.0")

    // Google Play Services Location (Lấy tọa độ GPS)
    implementation("com.google.android.gms:play-services-location:21.3.0")

    implementation("androidx.swiperefreshlayout:swiperefreshlayout:1.1.0")

    //TensorFlowLite
    implementation("org.tensorflow:tensorflow-lite:2.16.1")

    testImplementation(libs.junit)
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.espresso.core)
}
