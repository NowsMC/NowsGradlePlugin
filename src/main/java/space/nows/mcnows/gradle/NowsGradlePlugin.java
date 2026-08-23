/*
 * Copyright 2026 TamKungZ_ (Nows MC — https://nows.space)
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 * http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package space.nows.mcnows.gradle;

import org.gradle.api.Plugin;
import org.gradle.api.Project;
import org.gradle.api.artifacts.repositories.MavenArtifactRepository;
import org.gradle.api.plugins.JavaPlugin;
import org.gradle.language.jvm.tasks.ProcessResources;
import org.gradle.api.tasks.compile.JavaCompile;

import java.util.Map;

/**
 * Keeps Minecraft/Gradle churn outside the loader core.
 *
 * <p>This plugin owns the development Minecraft JAR, Mojang mappings and the
 * compile-time Nows/Mixin/GEB/network wiring. It is deliberately a separate repo module
 * so Gradle changes never require changing nows-core.</p>
 */
public final class NowsGradlePlugin implements Plugin<Project> {
    private static final String GEB_CORE = "foo.zaaarf.geb:core:" + NowsGradlePluginDefaults.gebCoreVersion();
    private static final String GEB_PROCESSOR = "foo.zaaarf.geb:processor:" + NowsGradlePluginDefaults.gebProcessorVersion();
    private static final String NETTY_BUFFER = "io.netty:netty-buffer:" + NowsGradlePluginDefaults.nettyVersion();
    private static final String MIXIN = "org.spongepowered:mixin:" + NowsGradlePluginDefaults.mixinVersion();
    private static final String MOSHI = "com.squareup.moshi:moshi:" + NowsGradlePluginDefaults.moshiVersion();
    private static final String BRIGADIER = "com.mojang:brigadier:" + NowsGradlePluginDefaults.brigadierVersion();
    private static final String DATAFIXERUPPER = "com.mojang:datafixerupper:" + NowsGradlePluginDefaults.datafixerupperVersion();
    private static final String FASTUTIL = "it.unimi.dsi:fastutil:" + NowsGradlePluginDefaults.fastutilVersion();
    private static final String GSON = "com.google.code.gson:gson:2.14.0";
    private static final String GUAVA = "com.google.guava:guava:33.4.8-jre";
    private static final String ASM = "org.ow2.asm:asm:9.8";
    private static final String ASM_TREE = "org.ow2.asm:asm-tree:9.8";
    private static final String ASM_COMMONS = "org.ow2.asm:asm-commons:9.8";
    private static final String ASM_UTIL = "org.ow2.asm:asm-util:9.8";

    @Override
    public void apply(Project project) {
        NowsExtension extension = project.getExtensions().create("nows", NowsExtension.class);
        project.getPluginManager().apply(JavaPlugin.class);

        ensureRepository(project, "Nows", "https://files.nows.space/maven");
        ensureRepository(project, "SpongePowered", "https://repo.spongepowered.org/repository/maven-public/");
        project.getRepositories().mavenCentral();

        var prepare = project.getTasks().register("nowsPrepareMinecraft", PrepareMinecraftTask.class, task -> {
            task.setGroup("nows");
            task.setDescription("Downloads Minecraft and prepares the official Mojang-mapped development JAR.");
            task.getMinecraftVersion().set(extension.getMinecraftVersion());
            task.getOfficialMappings().set(extension.getOfficialMappings());
            task.getOutputDirectory().set(project.getLayout().getBuildDirectory().dir("nows/minecraft"));
            task.getDevelopmentClientJar().set(extension.getDevelopmentClientJar().orElse(
                    task.getOutputDirectory().file(extension.getMinecraftVersion().map(v -> v + "/client-dev.jar"))));
        });

        project.getPlugins().withType(JavaPlugin.class, ignored -> {
            project.getDependencies().add("compileOnly", project.files(
                    prepare.flatMap(PrepareMinecraftTask::getDevelopmentClientJar)));

            project.getTasks().withType(JavaCompile.class).configureEach(task -> task.dependsOn(prepare));
            project.getTasks().withType(JavaCompile.class).configureEach(task -> task.getOptions().setEncoding("UTF-8"));
            project.getTasks().withType(ProcessResources.class).configureEach(task -> {
                task.getInputs().property("nowsVersion", extension.getNowsVersion());
                task.getInputs().property("minecraftVersion", extension.getMinecraftVersion());
                task.filesMatching("nows.mod.kdl", details -> {
                    if (extension.getExpandNowsModMetadata().get()) {
                        details.expand(Map.of(
                                "nowsVersion", extension.getNowsVersion().get(),
                                "minecraftVersion", extension.getMinecraftVersion().get()
                        ));
                    }
                });
            });

            project.afterEvaluate(p -> {
                addNowsDependency(p, extension, "compileOnly", ":core", "nows-core");
                if (extension.getAddMinecraftAdapter().get()) {
                    addNowsDependency(p, extension, "compileOnly",
                            ":mc:" + extension.getMinecraftVersion().get(),
                            "nows-mc-" + extension.getMinecraftVersion().get());
                }
                p.getDependencies().add("compileOnly", MOSHI);
                if (extension.getAddMinecraftLibraries().get()) {
                    p.getDependencies().add("compileOnly", BRIGADIER);
                    p.getDependencies().add("compileOnly", DATAFIXERUPPER);
                    p.getDependencies().add("compileOnly", FASTUTIL);
                }

                if (extension.getAddKdl().get()) {
                    addNowsDependency(p, extension, "compileOnly", ":integrations:kdl", "nows-integration-kdl");
                }

                if (extension.getAddGeb().get()) {
                    addNowsDependency(p, extension, "compileOnly", ":integrations:geb", "nows-integration-geb");
                    p.getDependencies().add("compileOnly", GEB_CORE);
                    p.getDependencies().add("annotationProcessor", GEB_PROCESSOR);
                }
                if (extension.getAddLogging().get()) {
                    addNowsDependency(p, extension, "compileOnly", ":integrations:logging", "nows-integration-logging");
                }
                if (extension.getAddNetwork().get()) {
                    addNowsDependency(p, extension, "compileOnly", ":integrations:network", "nows-integration-network");
                    p.getDependencies().add("compileOnly", NETTY_BUFFER);
                }
                if (extension.getAddMixin().get()) {
                    addNowsDependency(p, extension, "compileOnly", ":integrations:mixin", "nows-integration-mixin");
                    p.getDependencies().add("compileOnly", MIXIN);
                    p.getDependencies().add("annotationProcessor", MIXIN);
                    p.getDependencies().add("annotationProcessor", GSON);
                    p.getDependencies().add("annotationProcessor", GUAVA);
                    p.getDependencies().add("annotationProcessor", ASM);
                    p.getDependencies().add("annotationProcessor", ASM_TREE);
                    p.getDependencies().add("annotationProcessor", ASM_COMMONS);
                    p.getDependencies().add("annotationProcessor", ASM_UTIL);
                }
            });
        });
    }

    private static void ensureRepository(Project project, String name, String url) {
        boolean exists = false;
        for (var repository : project.getRepositories()) {
            if (repository instanceof MavenArtifactRepository maven) {
                String existing = maven.getUrl().toString();
                if (existing.equals(url) || existing.equals(url + "/")) {
                    exists = true;
                    break;
                }
            }
        }
        if (!exists) {
            project.getRepositories().maven(repo -> {
                repo.setName(name);
                repo.setUrl(url);
            });
        }
    }

    private static void addNowsDependency(
            Project project,
            NowsExtension extension,
            String configuration,
            String projectPath,
            String artifactId
    ) {
        Project local = project.findProject(projectPath);
        project.getDependencies().add(configuration, local != null
                ? local
                : "space.nows.mcnows:" + artifactId + ":" + extension.getNowsVersion().get());
    }
}
