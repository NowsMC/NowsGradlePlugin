plugins {
    `java-gradle-plugin`
    `maven-publish`
    signing
}

group = "space.nows"
version = providers.gradleProperty("plugin_version").get()

repositories {
    providers.gradleProperty("nows_remapper_dir").orNull ?: maven("https://files.nows.space/maven")
    mavenCentral()
}

dependencies {
    implementation("space.nows:nows-remapper:${providers.gradleProperty("nows_remapper_version").get()}")
    testImplementation(platform("org.junit:junit-bom:5.12.2"))
    testImplementation("org.junit.jupiter:junit-jupiter")
    testImplementation(gradleTestKit())
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

tasks.withType<JavaCompile>().configureEach {
    options.encoding = "UTF-8"
    options.release.set(17)
}

gradlePlugin {
    plugins {
        create("nows") {
            id = "space.nows.gradle"
            implementationClass = "space.nows.gradle.NowsGradlePlugin"
            displayName = "Nows Gradle Plugin"
            description = "Minecraft development environment with official Mojang names."
        }
    }
}

publishing {
    repositories {
        maven {
            name = "PublishingMaven"
            url = uri(layout.projectDirectory.dir(".publishing/maven"))
        }
    }
}

if (hasProperty("signing.gnupg.keyName")) {
    signing {
        useGpgCmd()
        sign(publishing.publications)
    }
}

tasks.jar { archiveBaseName.set("NowsGradlePlugin") }

tasks.test { useJUnitPlatform() }
