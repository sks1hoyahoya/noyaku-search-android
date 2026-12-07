import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

val keystoreProps = Properties().apply {
    val f = rootProject.file("signing/keystore.properties")
    if (f.isFile) f.inputStream().use { load(it) }
}

fun ks(key: String, env: String, default: String? = null): String? =
    keystoreProps.getProperty(key)?.takeIf { it.isNotBlank() }
        ?: System.getenv(env)?.takeIf { it.isNotBlank() }
        ?: default

val releaseStoreFile = ks("storeFile", "NOYAKU_STORE_FILE", "signing/release.keystore")
    ?.let { rootProject.file(it) }
val releaseStorePassword = ks("storePassword", "NOYAKU_STORE_PASSWORD")
val releaseKeyAlias = ks("keyAlias", "NOYAKU_KEY_ALIAS", "noyaku")
val releaseKeyPassword = ks("keyPassword", "NOYAKU_KEY_PASSWORD")
val hasReleaseKeystore = releaseStoreFile?.isFile == true &&
    !releaseStorePassword.isNullOrBlank() &&
    !releaseKeyAlias.isNullOrBlank() &&
    !releaseKeyPassword.isNullOrBlank()

android {
    namespace = "jp.noyaku.app"
    compileSdk = 35

    defaultConfig {
        applicationId = "jp.noyaku.app"
        minSdk = 24
        targetSdk = 35
        versionCode = 10
        versionName = "0.5.2"
    }

    if (hasReleaseKeystore) {
        signingConfigs {
            // リリース署名鍵。パスとパスワードは signing/keystore.properties または環境変数から読む（git 管理外）
            create("release") {
                storeFile = releaseStoreFile
                storePassword = releaseStorePassword
                keyAlias = releaseKeyAlias
                keyPassword = releaseKeyPassword
                // v1（JAR）＋v2＋v3 を付ける（Play Protect が一般的な署名形式として扱いやすいように）
                enableV1Signing = true
                enableV2Signing = true
                enableV3Signing = true
            }
        }
    }

    buildTypes {
        debug {
            if (hasReleaseKeystore) {
                signingConfig = signingConfigs.getByName("release")
            }
        }
        release {
            isMinifyEnabled = false
            if (hasReleaseKeystore) {
                signingConfig = signingConfigs.getByName("release")
            }
        }
    }

    androidResources {
        // 同梱 DB は圧縮して APK を小さくする（初回起動時に展開）
        noCompress.clear()
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
    buildFeatures {
        buildConfig = true
        viewBinding = true
    }
    testOptions {
        unitTests.all { it.systemProperty("noyaku.root", rootProject.projectDir.absolutePath) }
    }
}

dependencies {
    testImplementation("junit:junit:4.13.2")
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("androidx.recyclerview:recyclerview:1.3.2")
    implementation("com.google.android.material:material:1.12.0")
}

// 同梱 DB（assets/noyaku.db）は data-src/ の FAMIC CSV から tools/build_data.py で生成する（git には入れない）
val buildNoyakuDb by tasks.registering(Exec::class) {
    val db = file("src/main/assets/noyaku.db")
    onlyIf { !db.exists() }
    workingDir = rootProject.projectDir
    commandLine("python3", "tools/build_data.py")
}
tasks.named("preBuild") { dependsOn(buildNoyakuDb) }
