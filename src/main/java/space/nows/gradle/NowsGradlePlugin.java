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

package space.nows.gradle;

import org.gradle.api.Plugin;
import org.gradle.api.Project;
import org.gradle.api.artifacts.repositories.MavenArtifactRepository;
import org.gradle.api.file.Directory;
import org.gradle.api.plugins.JavaPlugin;
import org.gradle.api.plugins.JavaPluginExtension;
import org.gradle.api.provider.Provider;
import org.gradle.api.tasks.Copy;
import org.gradle.api.tasks.bundling.Jar;
import org.gradle.language.jvm.tasks.ProcessResources;
import org.gradle.api.tasks.compile.JavaCompile;
import org.gradle.jvm.toolchain.JavaLanguageVersion;

import java.io.File;
import java.util.HashMap;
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
    private static final String KDL4J = "com.github.kdl-org:kdl4j:v" + NowsGradlePluginDefaults.kdl4jVersion();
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
        configureConventions(project, extension);
        project.getPluginManager().apply(JavaPlugin.class);

        ensureRepository(project, "Nows", "https://files.nows.space/maven");
        ensureRepository(project, "JitPack", "https://jitpack.io");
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
            project.getExtensions().configure(JavaPluginExtension.class, java -> {
                java.getToolchain().getLanguageVersion().set(extension.getJavaRelease().map(JavaLanguageVersion::of));
                java.withSourcesJar();
            });
            project.getTasks().withType(JavaCompile.class).configureEach(task ->
                    task.getOptions().getRelease().set(extension.getJavaRelease()));
            project.getTasks().named(JavaPlugin.JAR_TASK_NAME, Jar.class).configure(task ->
                    task.getArchiveBaseName().set(extension.getModId()));
            project.getTasks().withType(ProcessResources.class).configureEach(task -> {
                task.getInputs().property("nowsVersion", extension.getNowsVersion());
                task.getInputs().property("minecraftVersion", extension.getMinecraftVersion());
                metadataInputs(extension).forEach(task.getInputs()::property);
                task.filesMatching("nows.mod.kdl", details -> {
                    if (extension.getExpandNowsModMetadata().get()) {
                        details.expand(metadataValues(extension));
                    }
                });
            });
            project.getTasks().register("installMod", Copy.class, task -> {
                task.setGroup("nows");
                task.setDescription("Builds the mod jar and copies it to the Minecraft mods directory.");
                task.dependsOn(JavaPlugin.JAR_TASK_NAME);
                task.from(project.getTasks().named(JavaPlugin.JAR_TASK_NAME, Jar.class));
                task.into(extension.getMinecraftModsDirectory());
            });

            project.afterEvaluate(p -> {
                addNowsDependency(p, extension, "compileOnly", "space.nows.nows-loader", "core");
                addNowsDependency(p, extension, "compileOnly", "space.nows.nows-loader", "minecraft");
                if (extension.getAddMinecraftAdapter().get()) {
                    addNowsDependency(p, extension, "compileOnly",
                            "space.nows.nows-loader.minecraft",
                            "adapter-" + extension.getMinecraftVersion().get());
                }
                p.getDependencies().add("compileOnly", MOSHI);
                if (extension.getAddMinecraftLibraries().get()) {
                    p.getDependencies().add("compileOnly", BRIGADIER);
                    p.getDependencies().add("compileOnly", DATAFIXERUPPER);
                    p.getDependencies().add("compileOnly", FASTUTIL);
                }

                if (extension.getAddKdl().get()) {
                    addNowsDependency(p, extension, "compileOnly",
                            "space.nows.nows-loader.integration", "kdl");
                    p.getDependencies().add("compileOnly", KDL4J);
                }

                if (extension.getAddGeb().get()) {
                    addNowsDependency(p, extension, "compileOnly",
                            "space.nows.nows-loader.integration", "geb");
                    p.getDependencies().add("compileOnly", GEB_CORE);
                    p.getDependencies().add("annotationProcessor", GEB_PROCESSOR);
                }
                if (extension.getAddLogging().get()) {
                    addNowsDependency(p, extension, "compileOnly",
                            "space.nows.nows-loader.integration", "logging");
                }
                if (extension.getAddNetwork().get()) {
                    addNowsDependency(p, extension, "compileOnly",
                            "space.nows.nows-loader.integration", "network");
                    p.getDependencies().add("compileOnly", NETTY_BUFFER);
                }
                if (extension.getAddMixin().get()) {
                    addNowsDependency(p, extension, "compileOnly",
                            "space.nows.nows-loader.integration", "mixin");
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

    private static void configureConventions(Project project, NowsExtension extension) {
        extension.getMinecraftVersion().convention(project.getProviders().gradleProperty("minecraft_version").orElse("26.2"));
        extension.getNowsVersion().convention(project.getProviders().gradleProperty("nows_version")
                .orElse(NowsGradlePluginDefaults.nowsVersion()));
        extension.getJavaRelease().convention(extension.getMinecraftVersion().map(NowsGradlePlugin::minecraftJavaRelease));
        extension.getModId().convention(project.getProviders().gradleProperty("mod_id")
                .orElse(project.provider(() -> normalizeModId(project.getName()))));
        extension.getModName().convention(project.getProviders().gradleProperty("mod_name")
                .orElse(project.provider(() -> humanizeModName(extension.getModId().get()))));
        extension.getModVersion().convention(project.getProviders().gradleProperty("mod_version")
                .orElse(project.provider(() -> project.getVersion().toString())));
        extension.getModDescription().convention(project.getProviders().gradleProperty("mod_description")
                .orElse(project.provider(() -> extension.getModName().get() + " generated Nows mod.")));
        extension.getModAuthor().convention(project.getProviders().gradleProperty("mod_author").orElse(""));
        extension.getModLicense().convention(project.getProviders().gradleProperty("mod_license").orElse("Apache-2.0"));
        extension.getModIcon().convention(project.getProviders().gradleProperty("mod_icon").orElse(""));
        extension.getModHomepage().convention(project.getProviders().gradleProperty("mod_homepage").orElse(""));
        extension.getModSources().convention(project.getProviders().gradleProperty("mod_sources").orElse(""));
        extension.getModIssues().convention(project.getProviders().gradleProperty("mod_issues").orElse(""));

        Provider<File> defaultModsDirectory = project.getProviders().gradleProperty("minecraft_mods_dir")
                .map(File::new)
                .orElse(project.provider(() -> defaultMinecraftModsDirectory()));
        Provider<Directory> defaultModsDirectoryProvider = project.getLayout().dir(defaultModsDirectory);
        extension.getMinecraftModsDirectory().convention(defaultModsDirectoryProvider);
    }

    private static Map<String, Provider<?>> metadataInputs(NowsExtension extension) {
        Map<String, Provider<?>> inputs = new HashMap<>();
        inputs.put("modId", extension.getModId());
        inputs.put("modName", extension.getModName());
        inputs.put("modVersion", extension.getModVersion());
        inputs.put("modDescription", extension.getModDescription());
        inputs.put("modAuthor", extension.getModAuthor());
        inputs.put("modLicense", extension.getModLicense());
        inputs.put("modIcon", extension.getModIcon());
        inputs.put("modHomepage", extension.getModHomepage());
        inputs.put("modSources", extension.getModSources());
        inputs.put("modIssues", extension.getModIssues());
        return inputs;
    }

    private static Map<String, String> metadataValues(NowsExtension extension) {
        Map<String, String> values = new HashMap<>();
        values.put("minecraftVersion", extension.getMinecraftVersion().get());
        values.put("nowsVersion", extension.getNowsVersion().get());
        values.put("modId", extension.getModId().get());
        values.put("modName", extension.getModName().get());
        values.put("modVersion", extension.getModVersion().get());
        values.put("modDescription", extension.getModDescription().get());
        values.put("modAuthor", extension.getModAuthor().get());
        values.put("modLicense", extension.getModLicense().get());
        values.put("modIcon", extension.getModIcon().get());
        values.put("modHomepage", extension.getModHomepage().get());
        values.put("modSources", extension.getModSources().get());
        values.put("modIssues", extension.getModIssues().get());
        return values;
    }

    private static int minecraftJavaRelease(String minecraftVersion) {
        if (minecraftVersion.startsWith("26.")) {
            return 25;
        }
        if (minecraftVersion.startsWith("1.21.") || minecraftVersion.equals("1.20.6")) {
            return 21;
        }
        return 17;
    }

    private static File defaultMinecraftModsDirectory() {
        String os = System.getProperty("os.name").toLowerCase();
        String home = System.getProperty("user.home");
        if (os.contains("win")) {
            String appData = System.getenv("APPDATA");
            return new File((appData == null || appData.isBlank())
                    ? home + "/AppData/Roaming/.minecraft/mods"
                    : appData + "/.minecraft/mods");
        }
        if (os.contains("mac")) {
            return new File(home + "/Library/Application Support/minecraft/mods");
        }
        return new File(home + "/.minecraft/mods");
    }

    private static String normalizeModId(String value) {
        String normalized = value.trim()
                .toLowerCase()
                .replaceAll("[^a-z0-9_-]+", "_")
                .replaceAll("_+", "_")
                .replaceAll("^[^a-z]+", "")
                .replaceAll("_+$", "");
        return normalized.isBlank() ? "my_mod" : normalized;
    }

    private static String humanizeModName(String modId) {
        String[] parts = modId.replace('-', '_').split("_+");
        StringBuilder name = new StringBuilder();
        for (String part : parts) {
            if (part.isBlank()) {
                continue;
            }
            if (!name.isEmpty()) {
                name.append(' ');
            }
            name.append(Character.toUpperCase(part.charAt(0))).append(part.substring(1));
        }
        return name.isEmpty() ? "My Mod" : name.toString();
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
            String group,
            String artifactId
    ) {
        project.getDependencies().add(configuration,
                group + ":" + artifactId + ":" + extension.getNowsVersion().get());
    }
}
