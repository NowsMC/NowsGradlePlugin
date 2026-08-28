plugins {
    `java-gradle-plugin`
    `maven-publish`
}

val nowsVersion = providers.gradleProperty("nows_version").orElse("development")
val gebCoreVersion = providers.gradleProperty("geb_core_version").orElse("0.5.4")
val gebProcessorVersion = providers.gradleProperty("geb_processor_version").orElse("0.4.9")
val nettyVersion = providers.gradleProperty("netty_version").orElse("4.2.15.Final")
val mixinVersion = providers.gradleProperty("mixin_version").orElse("0.8.7")
val moshiVersion = providers.gradleProperty("moshi_version").orElse("1.15.2")
val brigadierVersion = providers.gradleProperty("brigadier_version").orElse("1.3.10")
val datafixerupperVersion = providers.gradleProperty("datafixerupper_version").orElse("10.0.21")
val fastutilVersion = providers.gradleProperty("fastutil_version").orElse("8.5.18")

repositories {
    mavenCentral()
    maven("https://repo.spongepowered.org/repository/maven-public/")
}

dependencies {
    val rootRemapper = rootProject.findProject(":repos:NowsRemapper")
    if (rootRemapper != null) {
        implementation(rootRemapper)
    } else {
        implementation("space.nows:nows-remapper:${nowsVersion.get()}")
    }
    implementation("com.google.code.gson:gson:2.14.0")
    testImplementation(platform("org.junit:junit-bom:5.12.2"))
    testImplementation("org.junit.jupiter:junit-jupiter")
    testImplementation(gradleTestKit())
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

val pluginDefaultsDir = layout.buildDirectory.dir("generated/plugin-defaults")
val preparePluginDefaults by tasks.registering {
    inputs.property("nowsVersion", nowsVersion)
    inputs.property("gebCoreVersion", gebCoreVersion)
    inputs.property("gebProcessorVersion", gebProcessorVersion)
    inputs.property("nettyVersion", nettyVersion)
    inputs.property("mixinVersion", mixinVersion)
    inputs.property("moshiVersion", moshiVersion)
    inputs.property("brigadierVersion", brigadierVersion)
    inputs.property("datafixerupperVersion", datafixerupperVersion)
    inputs.property("fastutilVersion", fastutilVersion)
    outputs.dir(pluginDefaultsDir)

    doLast {
        val output = pluginDefaultsDir.get().file("defaults.properties").asFile
        output.parentFile.mkdirs()
        output.writeText(
            """
            nows.version=${nowsVersion.get()}
            geb.core.version=${gebCoreVersion.get()}
            geb.processor.version=${gebProcessorVersion.get()}
            netty.version=${nettyVersion.get()}
            mixin.version=${mixinVersion.get()}
            moshi.version=${moshiVersion.get()}
            brigadier.version=${brigadierVersion.get()}
            datafixerupper.version=${datafixerupperVersion.get()}
            fastutil.version=${fastutilVersion.get()}
            """.trimIndent() + "\n"
        )
    }
}

tasks.processResources {
    dependsOn(preparePluginDefaults)
    from(pluginDefaultsDir) { into("META-INF/nows/gradle-plugin") }
}

gradlePlugin {
    plugins {
        create("nows") {
            id = "space.nows.gradle"
            implementationClass = "space.nows.gradle.NowsGradlePlugin"
            displayName = "Nows Gradle Plugin"
            description = "Official Mojang mappings, Minecraft dev classpath and Nows mod tooling."
        }
    }
}

tasks.jar { archiveBaseName.set("NowsGradlePlugin") }

tasks.test {
    useJUnitPlatform()
}
