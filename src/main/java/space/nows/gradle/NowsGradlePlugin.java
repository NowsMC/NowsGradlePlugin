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

import org.gradle.api.GradleException;
import org.gradle.api.Plugin;
import org.gradle.api.Project;
import org.gradle.api.artifacts.Configuration;
import org.gradle.api.artifacts.ModuleDependency;
import org.gradle.api.attributes.Category;
import org.gradle.api.attributes.LibraryElements;
import org.gradle.api.attributes.Usage;
import org.gradle.api.attributes.java.TargetJvmEnvironment;
import org.gradle.api.attributes.java.TargetJvmVersion;
import org.gradle.api.file.Directory;
import org.gradle.api.file.FileCollection;
import org.gradle.api.file.RegularFile;
import org.gradle.api.model.ObjectFactory;
import org.gradle.api.tasks.Copy;
import org.gradle.api.tasks.JavaExec;
import org.gradle.jvm.tasks.Jar;
import org.gradle.jvm.toolchain.JavaToolchainService;
import org.gradle.api.artifacts.repositories.MavenArtifactRepository;
import org.gradle.api.plugins.JavaPlugin;
import org.gradle.api.plugins.JavaPluginExtension;
import org.gradle.api.provider.Provider;
import org.gradle.api.tasks.TaskProvider;
import org.gradle.api.tasks.compile.JavaCompile;
import org.gradle.jvm.toolchain.JavaLanguageVersion;
import org.gradle.language.jvm.tasks.ProcessResources;

import java.io.File;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Sets up a complete Nows mod development environment: the Mojang-named client JAR,
 * Minecraft's libraries, the Nows loader, the Java version, {@code nows.mod.kdl}
 * expansion, {@code runClient} and {@code installMod}.
 */
public final class NowsGradlePlugin implements Plugin<Project> {
    private static final String MANIFEST_URL = "https://piston-meta.mojang.com/mc/game/version_manifest_v2.json";

    private static final String DEFAULT_NOWS_VERSION = "12.0.0";
    private static final String MIXIN_VERSION = "0.8.7";
    private static final List<String> ANNOTATION_PROCESSORS = List.of(
            "foo.zaaarf.geb:processor:0.4.9",
            "org.spongepowered:mixin:" + MIXIN_VERSION,
            "com.google.code.gson:gson:2.14.0",
            "com.google.guava:guava:33.4.8-jre",
            "org.ow2.asm:asm:9.8",
            "org.ow2.asm:asm-tree:9.8",
            "org.ow2.asm:asm-commons:9.8",
            "org.ow2.asm:asm-util:9.8");

    @Override
    public void apply(Project project) {
        project.getPluginManager().apply(JavaPlugin.class);
        NowsExtension extension = project.getExtensions().create("nows", NowsExtension.class);
        extension.getMinecraftVersion().convention(project.getProviders().gradleProperty("minecraft_version"));

        // Content filters keep these repositories from being asked for unrelated dependencies.
        addRepository(project, "Nows", "https://files.nows.space/maven")
                .content(content -> content.includeGroupByRegex("space\\.nows(\\..*)?"));
        project.getRepositories().mavenCentral();
        addRepository(project, "SpongePowered", "https://repo.spongepowered.org/repository/maven-public/")
                .content(content -> content.includeGroup("org.spongepowered"));
        addRepository(project, "JitPack", "https://jitpack.io")
                .content(content -> content.includeGroup("com.github.kdl-org"));
        addRepository(project, "Minecraft", "https://libraries.minecraft.net")
                .content(content -> {
                    content.includeGroup("com.mojang");
                    content.includeGroup("net.minecraft");
                });

        MojangMetadata mojang = new MojangMetadata(
                project.getGradle().getGradleUserHomeDir().toPath().resolve("caches/nows"),
                project.getProviders().gradleProperty("nows_manifest_url").getOrElse(MANIFEST_URL),
                project.getGradle().getStartParameter().isOffline(),
                project.getGradle().getStartParameter().isRefreshDependencies());
        Provider<String> minecraftVersion = project.provider(() -> {
            if (!extension.getMinecraftVersion().isPresent()) {
                throw new GradleException("Set nows.minecraftVersion or the minecraft_version Gradle property.");
            }
            return extension.getMinecraftVersion().get();
        });

        extension.getNowsVersion().convention(
                project.getProviders().gradleProperty("nows_version").orElse(DEFAULT_NOWS_VERSION));
        extension.getLoader().convention(true);
        extension.getJavaRelease().convention(minecraftVersion.map(version -> Math.max(17, mojang.javaVersion(version))));

        TaskProvider<PrepareMinecraftTask> prepare = project.getTasks()
                .register("nowsPrepareMinecraft", PrepareMinecraftTask.class, task -> {
                    task.setGroup("nows");
                    task.setDescription("Downloads Minecraft and remaps it to official Mojang names.");
                    task.getMinecraftVersion().set(minecraftVersion);
                    task.getManifestUrl().set(mojang.manifestUrl());
                    task.getCacheDirectory().set(mojang.cacheDirectory().toFile());
                    task.getOffline().set(mojang.offline());
                    task.getRefresh().set(mojang.refresh());
                    task.getDevelopmentClientJar().set(project.getLayout().getBuildDirectory()
                            .file(minecraftVersion.map(v -> "nows/minecraft/" + v + "/client-dev.jar")));
                });

        Configuration libraries = project.getConfigurations().create("minecraftLibraries", configuration -> {
            configuration.setDescription("Libraries listed in Mojang's metadata for the Minecraft version.");
            configuration.setCanBeConsumed(false);
            configuration.setCanBeResolved(false);
        });
        libraries.withDependencies(dependencies -> {
            for (String notation : mojang.libraries(minecraftVersion.get())) {
                ModuleDependency dependency = (ModuleDependency) project.getDependencies().create(notation);
                dependency.setTransitive(false);
                dependencies.add(dependency);
            }
        });
        project.getConfigurations().named(JavaPlugin.COMPILE_ONLY_CONFIGURATION_NAME)
                .configure(compileOnly -> compileOnly.extendsFrom(libraries));
        project.getDependencies().add(JavaPlugin.COMPILE_ONLY_CONFIGURATION_NAME,
                project.files(prepare.flatMap(PrepareMinecraftTask::getDevelopmentClientJar)));

        JavaPluginExtension java = project.getExtensions().getByType(JavaPluginExtension.class);
        java.getToolchain().getLanguageVersion().set(extension.getJavaRelease().map(JavaLanguageVersion::of));
        java.withSourcesJar();
        project.getTasks().withType(JavaCompile.class).configureEach(task -> {
            task.getOptions().setEncoding("UTF-8");
            task.getOptions().getRelease().convention(extension.getJavaRelease());
        });

        configureLoader(project, extension, minecraftVersion);
        configureRun(project, extension, mojang, prepare, minecraftVersion);

        Provider<Map<String, String>> modProperties = extension.getModProperties().map(custom -> {
            Map<String, String> values = new HashMap<>();
            values.put("minecraftVersion", minecraftVersion.get());
            values.put("nowsVersion", extension.getNowsVersion().get());
            values.put("version", project.getVersion().toString());
            String modId = property(project, "mod_id",
                    project.getName().toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9_]", "_"));
            values.put("modId", modId);
            values.put("modName", property(project, "mod_name", modId));
            values.put("modVersion", property(project, "mod_version", project.getVersion().toString()));
            values.put("modDescription", property(project, "mod_description", ""));
            values.put("modAuthor", property(project, "mod_author", ""));
            values.put("modLicense", property(project, "mod_license", ""));
            values.put("modIcon", property(project, "mod_icon", ""));
            values.put("modHomepage", property(project, "mod_homepage", ""));
            values.put("modSources", property(project, "mod_sources", ""));
            values.put("modIssues", property(project, "mod_issues", ""));
            values.putAll(custom);
            return values;
        });
        project.getTasks().withType(ProcessResources.class).configureEach(task -> {
            task.getInputs().property("nowsModProperties", modProperties);
            // Only resolve the values when there is a nows.mod.kdl to expand.
            task.filesMatching("nows.mod.kdl", details -> details.expand(new HashMap<>(modProperties.get())));
        });
    }

    private static void configureLoader(Project project, NowsExtension extension, Provider<String> minecraftVersion) {
        Configuration compile = bucket(project, "nowsLibraries", "Nows API for compiling a mod.");
        compile.withDependencies(dependencies -> {
            if (!extension.getLoader().get()) {
                return;
            }
            String nows = extension.getNowsVersion().get();
            List<String> notations = new ArrayList<>(List.of(
                    "space.nows.nows-loader:core:" + nows,
                    "space.nows.nows-loader:minecraft:" + nows,
                    "space.nows.nows-loader.minecraft:adapter-" + minecraftVersion.get() + ":" + nows,
                    "org.spongepowered:mixin:" + MIXIN_VERSION));
            for (String integration : List.of("kdl", "geb", "logging", "network", "mixin")) {
                notations.add("space.nows.nows-loader.integration:" + integration + ":" + nows);
            }
            notations.forEach(notation -> dependencies.add(project.getDependencies().create(notation)));
        });
        project.getConfigurations().named(JavaPlugin.COMPILE_ONLY_CONFIGURATION_NAME)
                .configure(compileOnly -> compileOnly.extendsFrom(compile));

        Configuration processors = bucket(project, "nowsProcessors", "Annotation processors used by Nows mods.");
        processors.withDependencies(dependencies -> {
            if (!extension.getLoader().get()) {
                return;
            }
            for (String notation : ANNOTATION_PROCESSORS) {
                dependencies.add(project.getDependencies().create(notation));
            }
        });
        project.getConfigurations().named(JavaPlugin.ANNOTATION_PROCESSOR_CONFIGURATION_NAME)
                .configure(processor -> processor.extendsFrom(processors));
    }

    private static void configureRun(Project project, NowsExtension extension, MojangMetadata mojang,
                                     TaskProvider<PrepareMinecraftTask> prepare, Provider<String> minecraftVersion) {
        Configuration loader = bucket(project, "nowsRuntime", "The Nows loader that launches the game.");
        loader.withDependencies(dependencies -> {
            if (extension.getLoader().get()) {
                dependencies.add(project.getDependencies()
                        .create("space.nows.nows-loader:runtime:" + extension.getNowsVersion().get()));
            }
        });
        Configuration gameLibraries = bucket(project, "minecraftRuntime", "Libraries needed to run Minecraft.");
        gameLibraries.withDependencies(dependencies -> mojang.runtimeLibraries(minecraftVersion.get())
                .forEach(notation -> dependencies.add(single(project, notation))));

        Configuration runClasspath = runtime(project, extension, "nowsRunClasspath");
        runClasspath.extendsFrom(loader, gameLibraries,
                project.getConfigurations().getByName(JavaPlugin.IMPLEMENTATION_CONFIGURATION_NAME),
                project.getConfigurations().getByName(JavaPlugin.RUNTIME_ONLY_CONFIGURATION_NAME));

        // The loader puts the adapter into the game class loader, so it must stay off the classpath.
        Configuration adapter = runtime(project, extension, "nowsAdapter");
        adapter.withDependencies(dependencies -> {
            if (extension.getLoader().get()) {
                dependencies.add(single(project, "space.nows.nows-loader.minecraft:adapter-"
                        + minecraftVersion.get() + ":" + extension.getNowsVersion().get()));
            }
        });
        // A plain FileCollection, which the configuration cache can store.
        FileCollection adapterJar = project.files(adapter);
        Configuration natives = runtime(project, extension, "minecraftNatives");
        natives.withDependencies(dependencies -> mojang.nativeLibraries(minecraftVersion.get())
                .forEach(notation -> dependencies.add(single(project, notation))));

        Directory runDirectory = project.getLayout().getProjectDirectory().dir("run");
        Provider<Directory> nativesDirectory = project.getLayout().getBuildDirectory().dir("nows/natives");
        TaskProvider<Jar> jar = project.getTasks().named(JavaPlugin.JAR_TASK_NAME, Jar.class);
        File assets = mojang.cacheDirectory().resolve("assets").toFile();

        TaskProvider<PrepareRunTask> prepareRun = project.getTasks()
                .register("nowsPrepareRun", PrepareRunTask.class, task -> {
                    task.setGroup("nows");
                    task.setDescription("Downloads assets and copies the mod into run/mods.");
                    task.getMinecraftVersion().set(minecraftVersion);
                    task.getManifestUrl().set(mojang.manifestUrl());
                    task.getResourcesUrl().set(project.getProviders().gradleProperty("nows_resources_url")
                            .orElse("https://resources.download.minecraft.net/"));
                    task.getModFileName().set(project.getName() + "-dev.jar");
                    task.getModJar().set(jar.flatMap(Jar::getArchiveFile));
                    task.getNativeJars().from(natives);
                    task.getCacheDirectory().set(mojang.cacheDirectory().toFile());
                    task.getOffline().set(mojang.offline());
                    task.getRunDirectory().set(runDirectory);
                    task.getNativesDirectory().set(nativesDirectory);
                });

        Provider<String> assetIndex = minecraftVersion.map(mojang::assetIndexId);
        Provider<RegularFile> clientJar = prepare.flatMap(PrepareMinecraftTask::getDevelopmentClientJar);
        JavaPluginExtension java = project.getExtensions().getByType(JavaPluginExtension.class);
        JavaToolchainService toolchains = project.getExtensions().getByType(JavaToolchainService.class);

        project.getTasks().register("runClient", JavaExec.class, task -> {
            task.setGroup("nows");
            task.setDescription("Starts Minecraft with the Nows loader and this mod.");
            task.dependsOn(prepareRun, prepare, adapterJar);
            task.classpath(runClasspath);
            task.getMainClass().set("space.nows.loader.runtime.NowsLauncher");
            task.getJavaLauncher().set(toolchains.launcherFor(java.getToolchain()));
            task.setWorkingDir(runDirectory.getAsFile());
            task.getJvmArgumentProviders().add(() -> {
                List<String> args = new ArrayList<>();
                args.add("-Dnows.clientJar=" + clientJar.get().getAsFile().getAbsolutePath());
                args.add("-Dnows.minecraftAdapterPath=" + adapterJar.getSingleFile().getAbsolutePath());
                args.add("-Djava.library.path=" + nativesDirectory.get().getAsFile().getAbsolutePath());
                if (MojangMetadata.os().equals("osx")) {
                    args.add("-XstartOnFirstThread");
                }
                return args;
            });
            task.getArgumentProviders().add(() -> List.of(
                    "--nowsMinecraftVersion", minecraftVersion.get(),
                    "--version", "nows-dev",
                    "--gameDir", runDirectory.getAsFile().getAbsolutePath(),
                    "--assetsDir", assets.getAbsolutePath(),
                    "--assetIndex", assetIndex.get(),
                    "--username", "Dev",
                    "--uuid", "00000000000000000000000000000000",
                    "--accessToken", "0",
                    "--userType", "legacy"));
        });

        Provider<Directory> modsDirectory = project.getLayout().dir(
                project.getProviders().gradleProperty("minecraft_mods_dir").map(File::new)
                        .orElse(project.provider(NowsGradlePlugin::defaultModsDirectory)));
        project.getTasks().register("installMod", Copy.class, task -> {
            task.setGroup("nows");
            task.setDescription("Copies the mod JAR into the Minecraft mods directory.");
            task.from(jar);
            task.into(modsDirectory);
        });
    }

    private static Configuration bucket(Project project, String name, String description) {
        return project.getConfigurations().create(name, configuration -> {
            configuration.setDescription(description);
            configuration.setCanBeConsumed(false);
            configuration.setCanBeResolved(false);
        });
    }

    private static Configuration runtime(Project project, NowsExtension extension, String name) {
        ObjectFactory objects = project.getObjects();
        return project.getConfigurations().create(name, configuration -> {
            configuration.setCanBeConsumed(false);
            configuration.attributes(attributes -> {
                attributes.attribute(Usage.USAGE_ATTRIBUTE, objects.named(Usage.class, Usage.JAVA_RUNTIME));
                attributes.attribute(Category.CATEGORY_ATTRIBUTE, objects.named(Category.class, Category.LIBRARY));
                attributes.attribute(LibraryElements.LIBRARY_ELEMENTS_ATTRIBUTE,
                        objects.named(LibraryElements.class, LibraryElements.JAR));
                attributes.attribute(TargetJvmEnvironment.TARGET_JVM_ENVIRONMENT_ATTRIBUTE,
                        objects.named(TargetJvmEnvironment.class, TargetJvmEnvironment.STANDARD_JVM));
                attributes.attributeProvider(TargetJvmVersion.TARGET_JVM_VERSION_ATTRIBUTE,
                        extension.getJavaRelease());
            });
        });
    }

    private static ModuleDependency single(Project project, String notation) {
        ModuleDependency dependency = (ModuleDependency) project.getDependencies().create(notation);
        dependency.setTransitive(false);
        return dependency;
    }

    private static String property(Project project, String name, String fallback) {
        return project.getProviders().gradleProperty(name).getOrElse(fallback);
    }

    private static File defaultModsDirectory() {
        String home = System.getProperty("user.home");
        String appData = System.getenv("APPDATA");
        return switch (MojangMetadata.os()) {
            case "windows" -> new File(appData == null ? home + "/AppData/Roaming" : appData, ".minecraft/mods");
            case "osx" -> new File(home, "Library/Application Support/minecraft/mods");
            default -> new File(home, ".minecraft/mods");
        };
    }

    private static MavenArtifactRepository addRepository(Project project, String name, String url) {
        return project.getRepositories().maven(repository -> {
            repository.setName(name);
            repository.setUrl(url);
        });
    }
}
