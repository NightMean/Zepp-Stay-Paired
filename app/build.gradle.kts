import com.android.build.gradle.internal.api.BaseVariantOutputImpl
import java.util.Properties

plugins { id("com.android.application") }

// Written to the module log, so that a problem can be matched to a build.
fun git(vararg args: String): String? = runCatching {
    providers.exec {
        commandLine("git", *args)
        isIgnoreExitValue = true
    }.standardOutput.asText.orNull?.trim()
}.getOrNull()

val gitHash: String = git("rev-parse", "--short", "HEAD").orEmpty().ifEmpty { "unknown" } +
        if (git("status", "--porcelain").isNullOrEmpty()) "" else "-dirty"

fun readProperties(file: File): Properties = Properties().apply { file.inputStream().use { load(it) } }

fun Properties.require(key: String, source: File): String = getProperty(key)
    ?: throw GradleException("$source: missing \"$key\". See keystore.properties.example.")

val signingFile: File? = rootProject.file("local.properties").takeIf { it.exists() }
    ?.let { readProperties(it).getProperty("release.signing") }?.let { file(it) }

android {
    namespace = "dev.nightmean.zeppkeepwatch"
    compileSdk = 36
    defaultConfig {
        applicationId = "dev.nightmean.zeppkeepwatch"
        minSdk = 29
        targetSdk = 36
        versionCode = 2
        versionName = "1.0.1"
        buildConfigField("String", "GIT_HASH", "\"$gitHash\"")
        ndk { abiFilters += "arm64-v8a" }
    }
    buildFeatures { buildConfig = true }
    signingConfigs {
        if (signingFile != null) {
            create("release") {
                val signing = readProperties(signingFile)
                storeFile = signingFile.resolveSibling(signing.require("storeFile", signingFile))
                storePassword = signing.require("storePassword", signingFile)
                keyAlias = signing.require("keyAlias", signingFile)
                keyPassword = signing.require("keyPassword", signingFile)
            }
        }
    }
    buildTypes {
        release {
            signingConfig = signingConfigs.findByName("release")
            isMinifyEnabled = false
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    applicationVariants.all {
        if (buildType.name == "release" && signingFile != null) {
            outputs.all {
                (this as BaseVariantOutputImpl).outputFileName = "Zepp_Stay_Paired_${versionName}_Android.apk"
            }
        }
    }
}

dependencies {
    compileOnly("de.robv.android.xposed:api:82")
    implementation("org.luckypray:dexkit:2.3.1")
}
