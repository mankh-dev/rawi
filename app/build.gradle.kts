plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

fun prop(n: String, d: String = ""): String = (project.findProperty(n) as String?) ?: d

android {
    namespace = "com.rawi.app"
    compileSdk = 35
    defaultConfig {
        // باكدج مستقل عن تطبيق الراوي الحقيقي عشان الاتنين يعيشوا على نفس الجهاز.
        applicationId = "com.rawi.probe"
        minSdk = 26
        targetSdk = 35
        versionCode = 1
        versionName = "1.0.0"
        buildConfigField("String", "CATALOG_URL", "\"${prop("rawi.catalogUrl")}\"")
        buildConfigField("String", "UPDATE_URL", "\"${prop("rawi.updateUrl")}\"")
        buildConfigField("String", "SUPPORT_URL", "\"${prop("rawi.supportUrl")}\"")
        buildConfigField("String", "FEEDBACK_EMAIL", "\"${prop("rawi.feedbackEmail")}\"")
        buildConfigField("String", "APP_LINK", "\"${prop("rawi.appLink")}\"")
        resourceConfigurations += listOf("ar", "en", "es", "fr", "zh")
    }
    buildFeatures { compose = true; buildConfig = true }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    packaging { resources.excludes += "/META-INF/{AL2.0,LGPL2.1}" }
    testOptions {
        unitTests.isIncludeAndroidResources = true
        // لقطات الشاشة بتتسجّل لما نطلبها، مش في كل تشغيل.
        unitTests.all { it.systemProperty("roborazzi.test.record", "true") }
    }
    // نسخة التسليم: R8 بيقلّل الحجم عشان الأبكيه يعدّي حد الإرسال.
    buildTypes {
        release {
            isMinifyEnabled = false
            isShrinkResources = false
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2024.10.01"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.media3:media3-exoplayer:1.4.1")
    implementation("androidx.media3:media3-session:1.4.1")
    implementation("com.tom-roush:pdfbox-android:2.0.27.0")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.14.1")
    testImplementation("androidx.test:core:1.6.1")
    testImplementation("io.github.takahirom.roborazzi:roborazzi:1.32.0")
}
