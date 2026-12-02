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
    implementation("org.postgresql:postgresql:42.7.4")
    implementation("com.zaxxer:HikariCP:6.3.3")
    implementation("org.slf4j:slf4j-nop:2.0.16")
}

// Local secrets (.env, gitignored): OWNER_DATABASE_URL for the db tasks,
// PIXELATE_DATABASE_URL (the app's restricted role) for `run` and packaging.
val dotEnv: Map<String, String> = file(".env").takeIf { it.exists() }?.readLines()
    ?.mapNotNull { line -> line.trim().takeIf { it.isNotEmpty() && !it.startsWith("#") && "=" in it } }
    ?.associate { it.substringBefore("=").trim() to it.substringAfter("=").trim().removeSurrounding("\"") }
    ?: emptyMap()
val appDatabaseUrl: String? = System.getenv("PIXELATE_DATABASE_URL")?.takeIf { it.isNotBlank() }
    ?: dotEnv["PIXELATE_DATABASE_URL"]

// Bakes the app role's connection string into the installer when one is available
// (CI reads it from the PIXELATE_DATABASE_URL repository secret). Without it the app
// opens a "Connect to the hub database" screen on first launch instead.
val generatedResources = layout.buildDirectory.dir("generated/pixelate-config")
val generateDbConfig by tasks.registering {
    val out = generatedResources
    val url = appDatabaseUrl ?: ""
    inputs.property("url", url)
    outputs.dir(out)
    doLast {
        val file = out.get().file("pixelate-db.properties").asFile
        file.parentFile.mkdirs()
        if (url.isBlank()) file.delete() else file.writeText("url=$url\n")
    }
}
sourceSets.main { resources.srcDir(generateDbConfig) }

compose.desktop {
    application {
        mainClass = "com.pixelate.MainKt"
        nativeDistributions {
            targetFormats(TargetFormat.Msi)
            packageName = "PixelAte"
            packageVersion = appVersion
            description = "PixelAte: one-tray ordering, queues and analytics for City Hub"
            vendor = "PixelAte"
            modules("java.instrument", "java.management", "java.naming", "java.security.jgss", "java.sql", "jdk.crypto.ec", "jdk.unsupported")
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

// Database tools: ./gradlew dbMigrate | dbSeed | dbSample [-Pclear]
sourceSets {
    create("tools") {
        compileClasspath += sourceSets.main.get().output + sourceSets.main.get().compileClasspath
        runtimeClasspath += output + compileClasspath + sourceSets.main.get().runtimeClasspath
    }
    // Dev-only: headless screenshots and icon generation
    create("preview") {
        compileClasspath += sourceSets.main.get().output + sourceSets.main.get().compileClasspath
        runtimeClasspath += output + compileClasspath + sourceSets.main.get().runtimeClasspath
    }
}

fun dbTask(name: String, command: String, what: String) = tasks.register<JavaExec>(name) {
    group = "database"
    description = what
    classpath = sourceSets["tools"].runtimeClasspath
    mainClass.set("com.pixelate.tools.DbToolKt")
    workingDir = projectDir
    args(command, if (project.hasProperty("clear")) "clear" else "")
}
dbTask("dbMigrate", "migrate", "Creates/updates tables, functions and the app's restricted role")
dbTask("dbSeed", "seed", "Adds the stalls, sample menus and staff accounts")
dbTask("dbSample", "sample", "Loads 60 days of sample orders (-Pclear removes them)")
tasks.register<JavaExec>("dbCheck") {
    group = "database"
    description = "Runs an order, queue, booking and report through the app role, then cleans up"
    classpath = sourceSets["tools"].runtimeClasspath
    mainClass.set("com.pixelate.tools.DbCheckKt")
    workingDir = projectDir
}

// The Compose plugin adds `run` late, so match it by name.
tasks.withType<JavaExec>().matching { it.name == "run" }.configureEach {
    appDatabaseUrl?.let { environment("PIXELATE_DATABASE_URL", it) }
}

tasks.register<JavaExec>("preview") {
    classpath = sourceSets["preview"].runtimeClasspath
    mainClass.set("com.pixelate.PreviewKt")
    // ./gradlew preview -Pshots=kiosk,ticket renders only those
    args((project.findProperty("shots") as String?)?.split(",") ?: emptyList<String>())
    appDatabaseUrl?.let { environment("PIXELATE_DATABASE_URL", it) }
    environment("PIXELATE_HOME", layout.buildDirectory.dir("preview-home").get().asFile.path)
    jvmArgs("-Djava.awt.headless=true")
}

tasks.register<JavaExec>("icons") {
    classpath = sourceSets["preview"].runtimeClasspath
    mainClass.set("com.pixelate.IconGenKt")
    workingDir = projectDir
    jvmArgs("-Djava.awt.headless=true")
}
