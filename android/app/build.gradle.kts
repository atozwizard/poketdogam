plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}

val generatedDexAssets = layout.buildDirectory.dir("generated/dexAssets")

android {
    namespace = "com.twentyflags.poketdogam"
    compileSdk = 37

    defaultConfig {
        applicationId = "com.twentyflags.poketdogam"
        minSdk = 26
        targetSdk = 37
        versionCode = 1
        versionName = "0.1.0-poc"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildFeatures {
        compose = true
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
        }
    }

    lint {
        warningsAsErrors = true
        disable += "GradleDependency"
    }

    packaging {
        resources.excludes += "/META-INF/{AL2.0,LGPL2.1}"
    }

    sourceSets["main"].assets.directories.add(generatedDexAssets.get().asFile.path)
}

/**
 * 검증된 Dex·MobileNet·세대별 visual index를 assets로 동기화한다.
 * gen1은 필수. gen2–9는 파일이 있으면 복사하고, 없으면 건너뛴다.
 * 참고: gen1–9 JSON 합계는 약 7.8MB(저장소 기준, 2026-12-17 확인).
 */
val syncVerifiedDex = tasks.register<Copy>("syncVerifiedDex") {
    val visionDir = rootProject.projectDir.resolve("../data/vision")
    from(rootProject.projectDir.resolve("../data/dex.sqlite"))
    from(rootProject.projectDir.resolve("../data/dex.meta.json"))
    from(visionDir.resolve("mobilenet_v3_small.tflite"))
    from(visionDir) {
        include("gen*_visual_index.json")
    }
    into(generatedDexAssets)
    doFirst {
        val requiredAssets = listOf(
            rootProject.projectDir.resolve("../data/dex.sqlite"),
            rootProject.projectDir.resolve("../data/dex.meta.json"),
            visionDir.resolve("mobilenet_v3_small.tflite"),
            visionDir.resolve("gen1_visual_index.json"),
        )
        require(requiredAssets.all { it.exists() }) {
            "Run the validated Dex collector and Generation 1 visual index builder before Android."
        }
    }
}

tasks.named("preBuild").configure {
    dependsOn(syncVerifiedDex)
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2026.06.00")
    implementation(composeBom)
    androidTestImplementation(composeBom)

    implementation("androidx.activity:activity-compose:1.13.0")
    implementation("androidx.core:core-ktx:1.17.0")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    debugImplementation("androidx.compose.ui:ui-tooling")

    implementation("androidx.camera:camera-camera2:1.6.1")
    implementation("androidx.camera:camera-lifecycle:1.6.1")
    implementation("androidx.camera:camera-view:1.6.1")
    implementation("androidx.exifinterface:exifinterface:1.4.1")
    implementation("com.google.mlkit:text-recognition-korean:16.0.1")
    implementation("com.google.mediapipe:tasks-vision:0.10.29")

    testImplementation("junit:junit:4.13.2")
    // JVM 단위 테스트에서 android.jar stub org.json 대신 실제 구현을 쓴다.
    testImplementation("org.json:json:20250517")
    androidTestImplementation("androidx.compose.ui:ui-test-junit4")
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
    androidTestImplementation("androidx.test:rules:1.6.1")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
}
