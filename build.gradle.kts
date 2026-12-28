plugins {
    `java-gradle-plugin`
    `maven-publish`
}

group = "space.nows"
version = providers.gradleProperty("plugin_version").orElse("1.0.0").get()

val nowsLoaderVersion = providers.gradleProperty("nows_loader_version").orElse("12.0.0")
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

tasks.withType<JavaCompile>().configureEach {
    options.encoding = "UTF-8"
    options.release.set(17)
}

dependencies {
    implementation("com.google.code.gson:gson:2.14.0")
    implementation("org.ow2.asm:asm:9.8")
    implementation("org.ow2.asm:asm-commons:9.8")
    testImplementation(platform("org.junit:junit-bom:5.12.2"))
    testImplementation("org.junit.jupiter:junit-jupiter")
    testImplementation(gradleTestKit())
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

val pluginDefaultsDir = layout.buildDirectory.dir("generated/plugin-defaults")
val preparePluginDefaults by tasks.registering {
    inputs.property("nowsLoaderVersion", nowsLoaderVersion)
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
            nows.version=${nowsLoaderVersion.get()}
            geb.core.version=${gebCoreVersion.get()}
            geb.processor.version=${gebProcessorVersion.get()}
            netty.version=${nettyVersion.get()}
            mixin.version=${mixinVersion.get()}
            moshi.version=${moshiVersion.get()}
            kdl4j.version=${providers.gradleProperty("kdl4j_version").orElse("1.0.1").get()}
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
