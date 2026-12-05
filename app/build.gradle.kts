import com.android.build.api.artifact.SingleArtifact
import java.util.Properties
import javax.xml.parsers.DocumentBuilderFactory
import org.w3c.dom.Element

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
}

// Release signing comes from environment variables (CI) or a git-ignored keystore.properties
// (local). Without them, assembleRelease still works and produces an unsigned APK.
val signingProperties = Properties().apply {
    rootProject.file("keystore.properties").takeIf { it.exists() }?.inputStream()?.use { load(it) }
}

fun signingValue(key: String): String? =
    providers.environmentVariable(key).orNull?.takeIf { it.isNotBlank() } ?: signingProperties.getProperty(key)

android {
    namespace = "dev.spike.desalute"
    compileSdk {
        version = release(37) { minorApiLevel = 2 }
    }

    defaultConfig {
        applicationId = "dev.spike.desalute"
        minSdk = 33
        targetSdk = 37
        versionCode = 11
        versionName = "1.7.1"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    signingConfigs {
        val storePath = signingValue("DSC_KEYSTORE_FILE")
        if (storePath != null) {
            create("release") {
                storeFile = file(storePath)
                storePassword = signingValue("DSC_KEYSTORE_PASSWORD")
                keyAlias = signingValue("DSC_KEY_ALIAS")
                keyPassword = signingValue("DSC_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            signingConfig = signingConfigs.findByName("release")
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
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

    // Room's exported schemas, for the migration tests.
    sourceSets {
        getByName("androidTest").assets.srcDir("$projectDir/schemas")
    }

    // The per-app language list is res/xml/locales_config.xml, written by hand: a generated one
    // would list every translation, including the hidden Latin one.
    androidResources {
        generateLocaleConfig = false
    }

    // Keep the APK free of the Google-encrypted dependency blob (needed for F-Droid).
    dependenciesInfo {
        includeInApk = false
        includeInBundle = false
    }

    // No NDK is installed for this pure-Kotlin app; keep native libs from dependencies as shipped
    // so builds are identical with or without an NDK (reproducible builds).
    packaging {
        jniLibs.keepDebugSymbols += "**/*.so"
    }

    lint {
        abortOnError = true
        checkReleaseBuilds = true
        lintConfig = file("lint.xml")
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.room.runtime)
    ksp(libs.androidx.room.compiler)
    implementation(libs.sqlcipher.android)
    implementation(libs.androidx.work.runtime)
    implementation(libs.androidx.datastore)

    testImplementation(libs.junit)

    androidTestImplementation(libs.junit)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.test.core)
    androidTestImplementation(libs.androidx.test.ext.junit)
    androidTestImplementation(libs.androidx.room.testing)
}

ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
    arg("room.generateKotlin", "true")
}

/**
 * Fails the build if the merged manifest (ours plus every library's) breaks the app's privacy rules:
 * no network permission, no Android backup, and nothing exported except the launcher activity.
 */
abstract class CheckManifestHardening : DefaultTask() {
    @get:InputFile
    @get:PathSensitive(PathSensitivity.NONE)
    abstract val mergedManifest: RegularFileProperty

    @get:Input
    abstract val launcherActivity: Property<String>

    @get:OutputFile
    abstract val report: RegularFileProperty

    @TaskAction
    fun check() {
        val ns = "http://schemas.android.com/apk/res/android"
        val doc = DocumentBuilderFactory.newInstance()
            .apply { isNamespaceAware = true }
            .newDocumentBuilder()
            .parse(mergedManifest.get().asFile)
        fun elements(tag: String) = doc.getElementsByTagName(tag).let { nodes ->
            (0 until nodes.length).map { nodes.item(it) as Element }
        }
        val problems = mutableListOf<String>()

        val forbiddenPermissions = setOf("android.permission.INTERNET")
        val permissions = (elements("uses-permission") + elements("uses-permission-sdk-23"))
            .map { it.getAttributeNS(ns, "name") }
        permissions.filter { it in forbiddenPermissions }.forEach {
            problems += "Forbidden permission $it: this app must never have network access."
        }

        val app = elements("application").single()
        if (app.getAttributeNS(ns, "allowBackup") != "false") {
            problems += "android:allowBackup must be \"false\"."
        }
        if (app.getAttributeNS(ns, "dataExtractionRules").isEmpty()) {
            problems += "android:dataExtractionRules must be set."
        }

        listOf("activity", "activity-alias", "service", "receiver", "provider")
            .flatMap(::elements)
            .filter { it.getAttributeNS(ns, "exported") == "true" }
            .map { it.getAttributeNS(ns, "name") }
            .filter { it != launcherActivity.get() }
            .forEach { problems += "Component $it is exported; only the launcher activity may be." }

        if (problems.isNotEmpty()) {
            throw GradleException(
                "Manifest hardening check failed:\n" + problems.joinToString("\n") { "  - $it" } +
                    "\nSee build/outputs/logs/manifest-merger-*-report.txt for which library adds what.",
            )
        }
        report.get().asFile.writeText("OK\npermissions: ${permissions.sorted().joinToString()}\n")
    }
}

val manifestChecks = mutableListOf<TaskProvider<CheckManifestHardening>>()

androidComponents {
    onVariants { variant ->
        val cap = variant.name.replaceFirstChar { it.uppercase() }
        val checkTask = tasks.register<CheckManifestHardening>("check${cap}ManifestHardening") {
            group = "verification"
            description = "Fails if the ${variant.name} merged manifest breaks the privacy rules."
            mergedManifest.set(variant.artifacts.get(SingleArtifact.MERGED_MANIFEST))
            launcherActivity.set("dev.spike.desalute.MainActivity")
            report.set(layout.buildDirectory.file("reports/manifest-hardening/${variant.name}.txt"))
        }
        manifestChecks += checkTask
        tasks.matching { it.name == "assemble$cap" }.configureEach { dependsOn(checkTask) }
    }
}

tasks.register("checkManifestHardening") {
    group = "verification"
    description = "Runs the manifest hardening check for every variant."
    dependsOn(manifestChecks)
}

tasks.named("check") { dependsOn("checkManifestHardening") }
