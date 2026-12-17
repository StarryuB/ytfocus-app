plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

android {
    packaging {
        resources.excludes += "META-INF/versions/9/OSGI-INF/MANIFEST.MF"
        resources.pickFirsts += "META-INF/LICENSE.md"
        /* datastore-core ships a native counter for MultiProcessDataStore. This app uses DataStore in
           one process, R8 dropped MultiProcessDataStore and every caller of the counter, and the dex
           has no string naming the library, so nothing can load it. Each .so costs a whole 16 KB page
           slot, so the four ABI copies were 65,536 bytes of the APK. */
        jniLibs.excludes += "**/libdatastore_shared_counter.so"
        /* Files the app never reads, kept in the APK because a library shipped them:
           .version and LICENSE.txt files - androidx build stamps and licence copies; attribution lives
           in assets/licenses/third-party.txt, which stays. versions/ - multi-release jar manifests.
           The kotlin/ metadata directory and DebugProbesKt.bin - Kotlin reflection metadata; the app
           has no kotlin-reflect. CertPathReviewerMessages.properties - BouncyCastle's debug text for a
           cert-path validator the app does not use (it builds certificates, it does not validate
           chains). META-INF/services is deliberately NOT excluded: it holds R8-renamed ServiceLoader
           entries. */
        resources.excludes += "META-INF/*.version"
        resources.excludes += "META-INF/androidx/**"
        resources.excludes += "META-INF/LICENSE.md"
        resources.excludes += "META-INF/versions/**"
        resources.excludes += "kotlin/**"
        resources.excludes += "DebugProbesKt.bin"
        resources.excludes += "kotlin-tooling-metadata.json"
        resources.excludes += "org/bouncycastle/**/CertPathReviewerMessages*.properties"
    }
    namespace = "com.ytfocus.app"
    compileSdk = 36

    // Lint as a gate on ERRORS only. The tree carries 78 warnings and 17 hints (measured
    // 2026-12-17 with :app:lintDebug); promoting those would make the gate unlandable, so
    // warnings stay warnings and only severity Error fails the build.
    lint {
        abortOnError = true
        warningsAsErrors = false
        checkReleaseBuilds = false
    }

    /* The app's own UI is English and Vietnamese (L10n.supported), plus Spanish for the library
       strings; everything else in the APK came from androidx translations nobody can select. 86
       locale configs of the string table cost 100 KB of resources.arsc, which is stored uncompressed
       on API 30+, so they are dropped at merge time rather than shrunk later. */
    androidResources {
        localeFilters += listOf("en", "vi", "es")
    }

    defaultConfig {
        applicationId = "com.ytfocus.app"
        minSdk = 30
        targetSdk = 36
        versionCode = 79
        versionName = "1.1"
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }

    kotlin {
        compilerOptions {
            jvmTarget = org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_11
        }
    }

    signingConfigs {
        create("release") {
            // keystore lives outside the repo; path/passwords come from env
            val ks = System.getenv("YTF_KEYSTORE")
            if (ks != null) {
                storeFile = file(ks)
                storePassword = System.getenv("YTF_KS_PASS")
                keyAlias = "ytf"
                keyPassword = System.getenv("YTF_KS_PASS")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            if (System.getenv("YTF_KEYSTORE") != null) signingConfig = signingConfigs.getByName("release")
        }
        debug {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }

    sourceSets.getByName("main").assets.srcDir("../filters")

    buildFeatures {
        compose = true
    }

    testOptions {
        unitTests.isIncludeAndroidResources = true
        /* the test worker defaults to 512 MB: the relay tests hold 16-50 MB bodies and several copies at once (HYPOTHESIS for the r11 Http1 cluster: OOM is swallowed by the relay threads and every later relay answers empty) */
    }
}

/* One worker JVM for the whole suite ran with Gradle's 512 MB default heap and process-wide relay state: tests that build 40-70 MB bodies
   and a fuzz run pushed later tests into OOM or a full budget. A bigger heap and a fresh JVM every 60 test classes bound both. */
tasks.withType<Test>().configureEach {
    maxHeapSize = "1536m"
    forkEvery = 60
    maxParallelForks = 1
    /* gradle-config-audit: a cached test result must never stand in for a run (the build cache once hid red tests); XML results are always written
       (the RC counts <skipped); a failure prints its whole cause chain; failed and skipped tests are named; one summary line for the RC to grep. */
    outputs.cacheIf { false }
    reports.junitXml.required.set(true)
    reports.html.required.set(true)
    testLogging {
        events("failed", "skipped")
        exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL
        showCauses = true
        showStackTraces = true
    }
    afterSuite(KotlinClosure2<TestDescriptor, TestResult, Unit>({ desc, res ->
        if (desc.parent == null) println("TEST SUMMARY tests=${res.testCount} failed=${res.failedTestCount} skipped=${res.skippedTestCount}")
    }))
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.ui)
    implementation(libs.androidx.ui.graphics)
    implementation(libs.androidx.ui.tooling.preview)
    implementation(libs.androidx.material3)
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.bcprov.jdk18on)
    implementation(libs.bcpkix.jdk18on)
    implementation(libs.slf4j.nop)
    testImplementation(libs.junit)
    testImplementation(libs.org.json)
    testImplementation("org.robolectric:robolectric:4.14.1")
    testImplementation(platform(libs.androidx.compose.bom))
    testImplementation("androidx.compose.ui:ui-test-junit4")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
}