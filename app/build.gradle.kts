import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import java.util.Properties
import com.github.triplet.gradle.androidpublisher.ReleaseStatus
import com.github.triplet.gradle.androidpublisher.ResolutionStrategy


plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.ksp)
    alias(libs.plugins.compose.compiler)
    alias(libs.plugins.hilt.android)
    alias(libs.plugins.androidx.baselineprofile)
    alias(libs.plugins.play.publisher)
}

kotlin {
    jvmToolchain(17)
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

// Room schema JSONs, one per DB version, committed to the repo. These are the
// inputs MigrationTestHelper needs to assert a migration produces the schema Room
// expects — without them, migrations are only ever verified by running the app.
ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}


android {
    namespace = "com.vamshi.field"
    compileSdk = 37

    defaultConfig {
        applicationId = "com.vamshi.field"
        // 26, not lower: PasswordHasher uses PBKDF2WithHmacSHA256, which Android's
        // crypto provider only supports from API 26. On 24-25 sign-up throws
        // NoSuchAlgorithmException and the app is unusable without an account.
        minSdk = 26
        targetSdk = 36
        versionCode = 13
        versionName = "1.0.11"

        testInstrumentationRunner = "com.vamshi.field.HiltTestRunner"
    }

    // Release signing reads an untracked keystore.properties at the repo root:
    //   storeFile=C:/path/outside/repo/field-upload.jks
    //   storePassword=…
    //   keyAlias=…
    //   keyPassword=…
    // Without the file, release still builds (unsigned), so contributors and CI are not blocked.
    val keystorePropsFile = rootProject.file("keystore.properties")
    val releaseSigning = if (keystorePropsFile.exists()) {
        val props = Properties().apply { keystorePropsFile.inputStream().use { load(it) } }
        signingConfigs.create("release") {
            storeFile = file(props.getProperty("storeFile"))
            storePassword = props.getProperty("storePassword")
            keyAlias = props.getProperty("keyAlias")
            keyPassword = props.getProperty("keyPassword")
        }
    } else null

    buildTypes {
        release {
            releaseSigning?.let { signingConfig = it }
            isMinifyEnabled = true
            isShrinkResources = true
            // Play warns "native code, no debug symbols" without this; uploads them for crash reports.
            ndk { debugSymbolLevel = "FULL" }
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures {
        compose = true
    }
    // Ship the exported schema JSONs into the androidTest APK so MigrationTestHelper
    // can read the "before" and "after" schemas for each migration under test.
    sourceSets.getByName("androidTest").assets.directories.add("$projectDir/schemas")

    packaging {
        resources {
            excludes += "META-INF/INDEX.LIST"
            excludes += "META-INF/DEPENDENCIES"
        }
    }
}

// The catalog tests (TestCatalogCapturePathTest, SeedNormsConsistencyTest) read the seed CSVs
// straight off the source tree rather than through Android assets, so Gradle cannot infer that
// they depend on them. Without this, editing norms.csv leaves the test task UP-TO-DATE and the
// suite reports success in two seconds without running a single assertion — the one change type
// these tests exist to guard.
tasks.withType<Test>().configureEach {
    inputs.dir(layout.projectDirectory.dir("src/main/assets"))
        .withPropertyName("seedCatalogAssets")
        .withPathSensitivity(PathSensitivity.RELATIVE)
}

// Publishing to Google Play (Gradle Play Publisher). One command builds the signed bundle and
// uploads it to the closed-testing track:
//   gradlew publishReleaseBundle                  -> uploads and releases to Alpha testers
//   gradlew publishReleaseBundle -PplayDryRun=true -> Play checks everything, nothing is released
// Needs `playCredentials=<path to service-account JSON>` in keystore.properties (outside the repo).
// Without it the Play tasks are disabled, so contributors and CI still build.
// Version code: AUTO asks Play for its highest code and uses the next one, so it never collides.
// versionName is still set by hand above. Release notes: src/main/play/release-notes/en-US/default.txt
// (500 characters max).
val playCredentials: File? = rootProject.file("keystore.properties").takeIf { it.exists() }
    ?.let { f -> Properties().apply { f.inputStream().use { load(it) } }.getProperty("playCredentials") }
    ?.let { file(it) }
    ?.takeIf { it.exists() }

play {
    enabled.set(playCredentials != null)
    playCredentials?.let { serviceAccountCredentials.set(it) }
    track.set("alpha")
    defaultToAppBundles.set(true)
    releaseStatus.set(ReleaseStatus.COMPLETED)
    resolutionStrategy.set(ResolutionStrategy.AUTO)
    commit.set(providers.gradleProperty("playDryRun").map { it != "true" }.orElse(true))
}

// A dry run leaves its Play edit open and GPP saves its id under build/gpp/. The next run reuses
// that edit and adds its bundle beside the dry run's (versionCodes [5, 6]), and Play then refuses
// the whole edit with 403 "Version 5 … will all receive APKs with higher version codes". So once
// a dry run has validated, forget its edit and let the next run start a fresh one.
if (providers.gradleProperty("playDryRun").orNull == "true") {
    val gppDir = layout.buildDirectory.dir("gpp").get().asFile
    rootProject.tasks.matching { it.name.startsWith("commitEditFor") }.configureEach {
        doLast {
            gppDir.listFiles { f -> f.isFile }?.forEach { it.delete() }
        }
    }
}

// An upload is a side effect on Play, not a file Gradle can cache: when the bundle hasn't changed,
// Gradle marks publishReleaseBundle UP-TO-DATE, skips the upload and still reports success.
tasks.matching { it.name.startsWith("publish") && it.name.endsWith("Bundle") }.configureEach {
    outputs.upToDateWhen { false }
}

dependencies {
    constraints {
        // room3-testing's MigrationTestHelper deserializes the exported schema JSON with
        // kotlinx-serialization-json 1.8.1, but AGP's consistent resolution pins the
        // androidTest classpath to whatever the app runtime classpath resolved — and a
        // production transitive was holding serialization-core at 1.6.3. The 1.8.1
        // generated serializers then call into the 1.6.3 core and every migration test
        // dies with AbstractMethodError on GeneratedSerializer.typeParametersSerializers().
        //
        // This is a constraint, not a dependency: it raises a version already on the
        // classpath rather than adding anything new. Remove it once a prod dependency
        // pulls serialization >= 1.8.1 on its own.
        implementation("org.jetbrains.kotlinx:kotlinx-serialization-core:1.8.1") {
            because("align serialization-core with the json 1.8.1 that room3-testing requires")
        }
    }

    implementation(libs.androidx.core.splashscreen)
    implementation(libs.material)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material3.windowsizeclass)
    implementation(libs.androidx.compose.material3.adaptive)
    implementation(libs.androidx.compose.material3.adaptive.layout)
    implementation(libs.androidx.compose.material3.adaptive.navigation)
    implementation(libs.androidx.compose.material.icons.extended)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.hilt.navigation.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.sqlite.framework)
    implementation(libs.hilt.android)
    implementation(libs.gson)
    implementation(libs.coil.compose)
    // Installs the baseline profile in app/src/main/baseline-prof.txt on API 28+ so the
    // startup path is AOT-compiled on first run instead of interpreted.
    implementation(libs.androidx.profileinstaller)
    // Generates app/src/main/generated/baselineProfiles from :baselineprofile.
    baselineProfile(project(":baselineprofile"))
    ksp(libs.hilt.android.compiler)
    ksp(libs.androidx.room.compiler)
    testImplementation(libs.junit)
    testImplementation(libs.robolectric)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.androidx.test.core.ktx)
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.hilt.android.testing)
    androidTestImplementation(libs.androidx.room.testing)
    kspAndroidTest(libs.hilt.android.compiler)
    debugImplementation(libs.androidx.compose.ui.tooling)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
    implementation(libs.kotlinx.coroutines.play.services)
    
    // Backup & Sync dependencies
    implementation(libs.androidx.credentials)
    implementation(libs.androidx.credentials.play.services.auth)
    implementation(libs.play.services.auth)

    // In-app update prompt (Play installs only; quiet offline and on GitHub/debug builds)
    implementation(libs.play.app.update)
    implementation(libs.google.api.client.android)
    implementation(libs.google.api.services.drive)
}

tasks.register("generateColorsFromDesign") {
    description = "Generates Compose Color.kt from design.md"
    val designFile = rootProject.file("design.md")
    val outputDir = file("src/main/java/com/vamshi/field/ui/theme")
    val outputFile = file("$outputDir/Color.kt")
    
    inputs.file(designFile)
    outputs.file(outputFile)
    
    doLast {
        if (!designFile.exists()) return@doLast
        val lines = designFile.readLines()
        var inColorSection = false
        val colors = mutableMapOf<String, String>()
        
        for (line in lines) {
            if (line.startsWith("## 12. Color Palette")) {
                inColorSection = true
                continue
            }
            if (inColorSection && line.startsWith("## ") && !line.startsWith("## 12. Color Palette")) {
                break
            }
            if (inColorSection) {
                // Parse markdown table: | ColorName | #HEX |
                val parts = line.split("|").map { it.trim() }
                if (parts.size >= 3) {
                    val name = parts[1]
                    val hex = parts[2]
                    if (name != "Name" && name.isNotBlank() && !name.contains("-")) {
                        colors[name] = hex
                    }
                }
            }
        }
        
        val sb = StringBuilder()
        sb.append("package com.vamshi.field.ui.theme\n\n")
        sb.append("import androidx.compose.ui.graphics.Color\n\n")
        sb.append("// AUTO-GENERATED from design.md - DO NOT EDIT MANUALLY\n\n")
        for ((name, hexRaw) in colors) {
            val cleanHex = hexRaw.removePrefix("#")
            val hexVal = if (cleanHex.length == 6) "0xFF$cleanHex" else "0x$cleanHex"
            sb.append("val $name = Color($hexVal)\n")
        }
        
        outputDir.mkdirs()
        outputFile.writeText(sb.toString())
    }
}

tasks.register<Exec>("generatePrepackagedDb") {
    description = "Compiles CSV files into the pre-packaged SQLite database asset alearning.db"
    workingDir = rootDir
    commandLine = listOf("python", "${rootDir}/tools/build_prepackaged_db.py")
    
    // Only the catalog CSVs and the script feed the database. Declaring the whole assets
    // directory made the task its own input (the .db lives under assets/), so it reran on
    // every build and, because the script writes fresh UUIDs, forced a repackage each time.
    inputs.files(fileTree("${projectDir}/src/main/assets") { include("*.csv") })
        .withPropertyName("catalogCsvs")
        .withPathSensitivity(PathSensitivity.RELATIVE)
    inputs.file("${rootDir}/tools/build_prepackaged_db.py")
        .withPropertyName("scriptFile")
        .withPathSensitivity(PathSensitivity.RELATIVE)
    outputs.file("${projectDir}/src/main/assets/database/alearning.db").withPropertyName("outputDb")
}

tasks.named("preBuild") {
    dependsOn("generateColorsFromDesign")
    dependsOn("generatePrepackagedDb")
}