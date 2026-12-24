import java.security.MessageDigest

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}

val generatedDexAssets = layout.buildDirectory.dir("generated/dexAssets")
val generatedLocalAudioAssets = layout.buildDirectory.dir("generated/localAudioAssets")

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

    // 네이티브 라이브러리를 ABI별 APK로 나눠 한 APK에 한 종류만 담는다.
    // arm64-v8a는 노트9와 Apple Silicon 맥의 에뮬레이터용, x86_64는 ChromeOS와 인텔 PC의 에뮬레이터용이다.
    // 32비트 전용 기기(armeabi-v7a, x86)용 APK는 만들지 않는다.
    // 앱 번들(AAB)과 ABI별 APK는 한 번에 만들 수 없다(https://issuetracker.google.com/402800800).
    // 그래서 bundleRelease처럼 번들을 만드는 명령에서는 나누지 않는다.
    val buildsBundle = gradle.startParameter.taskNames.any {
        it.substringAfterLast(':').startsWith("bundle")
    }
    splits {
        abi {
            isEnable = !buildsBundle
            reset()
            include("arm64-v8a", "x86_64")
            isUniversalApk = false
        }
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
        // 대화 모델 실행 파일(llama.cpp)은 설치할 때 폴더에 풀려 있어야 실행할 수 있다.
        jniLibs.useLegacyPackaging = true
    }

    sourceSets["main"].assets.directories.add(generatedDexAssets.get().asFile.path)
    sourceSets["main"].assets.directories.add(generatedLocalAudioAssets.get().asFile.path)
}

/**
 * 원본 도감 DB에서 앱이 조회하는 표와 색인만 골라 작은 DB를 만든다.
 * 습성·사는 곳 같은 도감 글(dex_lore.tsv)도 함께 넣는다.
 * 원본은 읽기 전용으로 연다. 필요한 표가 없거나 비어 있으면 빌드가 실패한다.
 */
val buildAppDex = tasks.register<Exec>("buildAppDex") {
    val script = rootProject.projectDir.resolve("../scripts/build_android_dex.py")
    val sourceDex = rootProject.projectDir.resolve("../data/dex.sqlite")
    val appDex = layout.buildDirectory.file("generated/appDex/dex.sqlite").get().asFile
    val lore = rootProject.projectDir.resolve("../data/dex_lore.tsv")
    inputs.files(script, sourceDex, lore)
    outputs.file(appDex)
    commandLine("python3", script.path, sourceDex.path, appDex.path, lore.path)
}

/**
 * 검증된 Dex·MobileNet·실물 사진 보정 자료를 assets로 동기화한다.
 * Copy와 달리 Sync는 이제 쓰지 않는 예전 파일을 빌드 폴더에서 지운다.
 * 보정 자료(약 2.1MB)에 1,025종의 비교 값이 있어 세대별 visual index(약 7.8MB)는 앱에 넣지 않는다.
 */
val syncVerifiedDex = tasks.register<Sync>("syncVerifiedDex") {
    val visionDir = rootProject.projectDir.resolve("../data/vision")
    from(buildAppDex)
    from(rootProject.projectDir.resolve("../data/dex.meta.json"))
    from(visionDir.resolve("mobilenet_v3_small.tflite"))
    from(visionDir.resolve("photo_adapter.bin"))
    into(generatedDexAssets)
    doFirst {
        val requiredAssets = listOf(
            rootProject.projectDir.resolve("../data/dex.sqlite"),
            rootProject.projectDir.resolve("../data/dex.meta.json"),
            visionDir.resolve("mobilenet_v3_small.tflite"),
            visionDir.resolve("photo_adapter.bin"),
        )
        require(requiredAssets.all { it.exists() }) {
            "Run the validated Dex collector and photo adapter exporter before Android."
        }
    }
    doLast {
        // 로컬 풀 dex.sqlite는 compact 커밋본과 해시가 다르다. 앱용 작은 DB의 해시도 다르다.
        // 생성 assets의 dex.meta.json만 복사본 해시에 맞춘다. 저장소 meta는 바꾸지 않는다.
        val outputDir = generatedDexAssets.get().asFile
        val sqlite = outputDir.resolve("dex.sqlite")
        val metaFile = outputDir.resolve("dex.meta.json")
        val digest = MessageDigest.getInstance("SHA-256")
        sqlite.inputStream().use { input ->
            val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                digest.update(buffer, 0, read)
            }
        }
        val hex = digest.digest().joinToString("") { b -> "%02x".format(b) }
        val parsed = groovy.json.JsonSlurper().parse(metaFile) as MutableMap<*, *>
        @Suppress("UNCHECKED_CAST")
        val artifacts = parsed["artifacts"] as MutableMap<String, Any>
        @Suppress("UNCHECKED_CAST")
        val dexArtifact = (artifacts["dex.sqlite"] as MutableMap<String, Any>)
        dexArtifact["sha256"] = hex
        dexArtifact["size_bytes"] = sqlite.length()
        metaFile.writeText(groovy.json.JsonOutput.prettyPrint(groovy.json.JsonOutput.toJson(parsed)) + "\n")
    }
}

/**
 * 개인용 로컬 오디오 팩을 앱 assets로 넣는다.
 * `data/local_audio/`는 Git에 올리지 않는다. 폴더가 없어도 빌드는 계속한다.
 */
val syncLocalAudio = tasks.register<Sync>("syncLocalAudio") {
    val pack = rootProject.projectDir.resolve("../data/local_audio")
    from(pack) {
        include("cries/**", "narration/**", "lines/**")
        // 플레이어는 assets/local_audio/cries/{id} 를 읽는다. 팩 루트를 그대로 복사하면 cries/만 남아 재생되지 않는다.
        into("local_audio")
    }
    into(generatedLocalAudioAssets)
    includeEmptyDirs = false
    doFirst {
        generatedLocalAudioAssets.get().asFile.mkdirs()
        if (!pack.isDirectory) {
            pack.mkdirs()
            pack.resolve("cries").mkdirs()
            pack.resolve("narration").mkdirs()
        }
    }
}

tasks.named("preBuild").configure {
    dependsOn(syncVerifiedDex, syncLocalAudio)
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
