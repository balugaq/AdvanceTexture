plugins {
    java
    alias(libs.plugins.shadow)
}

group = "me.matl114"
version = providers.gradleProperty("version").get()

repositories {
    mavenCentral()
    maven("https://repo.papermc.io/repository/maven-public/")
    maven("https://jitpack.io")
    maven("https://repo.codemc.io/repository/maven-snapshots/")
    maven("https://repo.codemc.io/repository/maven-releases/")
}

dependencies {
    compileOnly(libs.paper.api)
    compileOnly(libs.guizhan.lib.plugin)
    compileOnly(libs.lombok)
    annotationProcessor(libs.lombok)

    implementation(libs.matlib.all)
    implementation(libs.packetevents.spigot)
    implementation(libs.adventure.api)
}

tasks {
    compileJava {
        options.release = 21
        options.encoding = "UTF-8"
    }

    processResources {
        filesMatching("plugin.yml") {
            expand("version" to project.version.toString())
        }
    }

    // 普通 jar 与 shadowJar 同名会让 build/libs 出现两个带 plugin.yml 的 jar，服务端会重复加载
    jar {
        enabled = false
    }

    shadowJar {
        archiveBaseName.set("AdvanceTexture")
        archiveVersion.set(project.version.toString())
        archiveClassifier.set("")

        minimize()

        relocate("me.matl114.matlib", "me.matl114.astShadow.matlib")
        relocate("com.github.retrooper", "me.matl114.astShadow.com.github.retrooper")
        relocate("io.github.retrooper", "me.matl114.astShadow.io.github.retrooper")
        relocate("net.kyori", "me.matl114.astShadow.net.kyori")

        exclude("META-INF/*")
        duplicatesStrategy = DuplicatesStrategy.EXCLUDE
        mergeServiceFiles()
    }

    build {
        dependsOn(shadowJar)
    }
}

defaultTasks("clean", "build")
