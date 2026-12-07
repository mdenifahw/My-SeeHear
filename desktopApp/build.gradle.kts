import org.jetbrains.compose.desktop.application.dsl.TargetFormat
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.compose.multiplatform)
    alias(libs.plugins.kotlin.compose)
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

dependencies {
    implementation(project(":shared"))
    implementation(compose.desktop.currentOs)
    implementation(libs.kotlinx.coroutines.swing)
}

compose.desktop {
    application {
        mainClass = "id.sch.osis.paperless.desktop.MainKt"

        nativeDistributions {
            targetFormats(TargetFormat.Msi, TargetFormat.Dmg, TargetFormat.Deb)
            packageName = "MySeeHear"
            packageVersion = "1.0.9"
            description = "My SeeHear — Aplikasi Rapat Paperless OSIS & MPK SMA Negeri 15"
            vendor = "OSIS 15"
            includeAllModules = true

            windows {
                menuGroup = "My SeeHear"
                shortcut = true
                dirChooser = true
                upgradeUuid = "b84f1d22-6e9a-4f25-831c-91a45c20e015"
                iconFile.set(project.file("icons/logo15.ico"))
            }
            linux {
                iconFile.set(project.file("icons/logo15.png"))
            }
        }
    }
}
