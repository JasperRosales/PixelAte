import org.jetbrains.compose.desktop.application.dsl.TargetFormat

plugins {
    kotlin("jvm") version "2.1.0"
    kotlin("plugin.serialization") version "2.1.0"
    id("org.jetbrains.kotlin.plugin.compose") version "2.1.0"
    id("org.jetbrains.compose") version "1.7.3"
}

group = "com.pixelate"
// CI passes -PappVersion=1.0.<run_number>; an MSI version must be MAJOR.MINOR.BUILD
val appVersion: String = (findProperty("appVersion") as String?) ?: "1.0.0"
version = appVersion

kotlin { jvmToolchain(17) }

dependencies {
    implementation(compose.desktop.currentOs)
    implementation(compose.material3)
    implementation(compose.materialIconsExtended)
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-swing:1.9.0")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.7.3")
    implementation("org.xerial:sqlite-jdbc:3.47.1.0")
    implementation("org.mindrot:jbcrypt:0.4")
    implementation("org.slf4j:slf4j-nop:2.0.16")
    testImplementation(kotlin("test"))
}

tasks.test { useJUnitPlatform() }

compose.desktop {
    application {
        mainClass = "com.pixelate.MainKt"
        nativeDistributions {
            targetFormats(TargetFormat.Msi)
            packageName = "PixelAte"
            packageVersion = appVersion
            description = "PixelAte: one-tray ordering, queues and analytics for City Hub"
            vendor = "PixelAte"
            modules("java.instrument", "java.management", "java.naming", "java.sql", "jdk.unsupported")
            windows {
                iconFile.set(project.file("packaging/pixelate.ico"))
                menuGroup = "PixelAte"
                shortcut = true
                menu = true
                dirChooser = true
                perUserInstall = true
                upgradeUuid = "2539ec1f-6f87-4cd6-82ac-25a2171bcae6"
            }
            linux { iconFile.set(project.file("src/main/resources/pixelate.png")) }
        }
    }
}

// Dev-only: headless screenshots and icon generation
sourceSets {
    create("preview") {
        compileClasspath += sourceSets.main.get().output + sourceSets.main.get().compileClasspath
        runtimeClasspath += output + compileClasspath + sourceSets.main.get().runtimeClasspath
    }
}

tasks.register<JavaExec>("preview") {
    classpath = sourceSets["preview"].runtimeClasspath
    mainClass.set("com.pixelate.PreviewKt")
    // ./gradlew preview -Pshots=kiosk,ticket renders only those
    args((project.findProperty("shots") as String?)?.split(",") ?: emptyList<String>())
    // A throwaway database with sample history, so shots never touch this PC's real one.
    environment("PIXELATE_HOME", layout.buildDirectory.dir("preview-home").get().asFile.path)
    jvmArgs("-Djava.awt.headless=true")
}

tasks.register<JavaExec>("icons") {
    classpath = sourceSets["preview"].runtimeClasspath
    mainClass.set("com.pixelate.IconGenKt")
    workingDir = projectDir
    jvmArgs("-Djava.awt.headless=true")
}
