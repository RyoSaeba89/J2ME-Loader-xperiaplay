import com.android.build.api.variant.ResValue
import java.io.File
import java.util.Properties
import java.util.jar.Attributes
import java.util.jar.Manifest

plugins {
    alias(libs.plugins.android.application)
}

var midletArchivesBaseName = ""

android {
    compileSdk = libs.versions.compileSdk.get().toInt()
    namespace = "ru.playsoftware.j2meloader"

    defaultConfig {
        applicationId = "ru.playsoftware.j2meloader"
        minSdk = libs.versions.minSdk.get().toInt()
        targetSdk = libs.versions.targetSdk.get().toInt()
        versionCode = 103
        versionName = "1.9.1"
        resValue("string", "app_name", rootProject.name)
        // no vectorDrawables.useSupportLibrary: AGP renders PNGs, which Android 2.3 can load anywhere
    }

    @Suppress("UnstableApiUsage")
    androidResources {
        generateLocaleConfig = true
    }

    signingConfigs {
        create("release") {
            val keystorePropsFile = rootProject.file("keystore.properties")
            if (keystorePropsFile.exists()) {
                val keystoreProps = Properties().apply {
                    keystorePropsFile.inputStream().use { load(it) }
                }
                keyAlias = keystoreProps.getProperty("keyAlias")
                keyPassword = keystoreProps.getProperty("keyPassword")
                storeFile = keystoreProps.getProperty("storeFile")?.let { file(it) }
                storePassword = keystoreProps.getProperty("storePassword")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            // no keystore.properties: sign with the debug key so the APK installs
            signingConfig = signingConfigs.getByName(
                if (rootProject.file("keystore.properties").exists()) "release" else "debug")
        }
        debug {
            applicationIdSuffix = ".debug"
            isJniDebuggable = true
            multiDexEnabled = true
            multiDexKeepProguard = file("multidex-config.pro")
        }
    }

    lint {
        disable += listOf("MissingTranslation", "ExtraTranslation")
    }

    flavorDimensions += "default"
    productFlavors {
        create("play") {
            buildConfigField("boolean", "FULL_EMULATOR", "true")
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
                "proguard-common.pro",
            )
            versionNameSuffix = "-play"
        }
        create("open") {
            buildConfigField("boolean", "FULL_EMULATOR", "true")
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
                "proguard-common.pro",
            )
            versionNameSuffix = "-open"
        }
        create("fdroid") {
            buildConfigField("boolean", "FULL_EMULATOR", "true")
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
                "proguard-common.pro",
            )
        }
        create("dev") {
            buildConfigField("boolean", "FULL_EMULATOR", "true")
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
                "proguard-common.pro",
            )
            versionNameSuffix = "-dev-" + generateVersionCode()
        }
        // variant dimension for create android port from J2ME app source
        create("midlet") {
            buildConfigField("boolean", "FULL_EMULATOR", "false")
            // configure midlet's port project params here, as default it read from app manifest,
            // placed to 'app/src/midlet/resources/MIDLET-META-INF/MANIFEST.MF'
            val props = getMidletManifestProperties(
                file("src/midlet/resources/MIDLET-META-INF/MANIFEST.MF"),
            )
            val midletName = props.getValue("MIDlet-Name").trim()
            val apkName = midletName.replace(Regex("""[/\\:*?"<>|]"""), "").replace(" ", "_")
            applicationId = "com.example.androidlet.${apkName.lowercase()}"
            versionName = props.getValue("MIDlet-Version")
            resValue("string", "app_name", midletName)
            midletArchivesBaseName = apkName
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-midlet.pro",
                "proguard-common.pro",
            )
        }
    }

    @Suppress("UnstableApiUsage")
    bundle {
        language {
            enableSplit = false
        }
        density {
            enableSplit = false
        }
        abi {
            enableSplit = true
        }
    }

    // native libs are built with NDK r15c (last NDK able to target API 9): see build-native.sh
    sourceSets["main"].jniLibs.directories.add("build/native/libs")

    tasks.withType<JavaCompile>().configureEach { options.compilerArgs.addAll(listOf("-Xmaxerrs", "5000")) }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }

    buildFeatures {
        viewBinding = true
        buildConfig = true
        resValues = true
    }
}

androidComponents {
    onVariants(selector().all()) { variant ->
        if (variant.buildType == "debug" && variant.flavorName != "midlet") {
            variant.resValues.put(
                variant.makeResValueKey("string", "app_name"),
                ResValue("JL-Debug", null),
            )
        }
        val baseName = if (variant.flavorName == "midlet") {
            "$midletArchivesBaseName-"
        } else {
            "${rootProject.name}-"
        }
        variant.outputs.forEach { output ->
            val versionNameProvider = output.versionName
            output.outputFileName.set(
                versionNameProvider.map { versionName ->
                    "${baseName}${versionName}-${variant.buildType}.apk"
                        .replace(Regex("-+"), "-")
                        .replace(Regex(" +"), "_")
                },
            )
        }
    }
}

fun generateVersionCode(): Int {
    val process = ProcessBuilder("git", "rev-list", "HEAD", "--count")
        .redirectErrorStream(true)
        .start()
    val output = process.inputStream.bufferedReader().use { it.readText() }.trim()
    process.waitFor()
    return output.toInt()
}

fun getMidletManifestProperties(manifestFile: File): Attributes {
    val manifest = Manifest()
    if (manifestFile.exists()) {
        manifestFile.inputStream().use { manifest.read(it) }
    }
    return manifest.mainAttributes
}


dependencies {
    implementation(project(":dexlib"))

    // Android Support Library
    implementation(libs.support.appcompat)
    implementation(libs.support.v4)
    implementation(libs.support.design)
    implementation(libs.support.preference)
    implementation(libs.support.recyclerview)
    implementation(libs.support.annotations)
    implementation(libs.constraintlayout)

    // Networking && APIs
    implementation(libs.volley)
    implementation(libs.gson)

    // Threads, Streams and Archives
    implementation(libs.rxandroid)
    implementation(libs.zip4j)

    // Audio/Video/Graphics
    implementation(libs.pngj)

    // Android UI
    implementation(libs.filepicker)
    implementation(libs.ambilwarna)

    testImplementation(libs.junit)
}
