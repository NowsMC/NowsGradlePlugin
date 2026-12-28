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
import org.gradle.api.artifacts.repositories.MavenArtifactRepository;
import org.gradle.api.plugins.JavaPlugin;
import org.gradle.api.plugins.JavaPluginExtension;
import org.gradle.api.provider.Provider;
import org.gradle.api.tasks.TaskProvider;
import org.gradle.api.tasks.compile.JavaCompile;
import org.gradle.jvm.toolchain.JavaLanguageVersion;
import org.gradle.language.jvm.tasks.ProcessResources;

import java.util.HashMap;
import java.util.Map;

/**
 * Sets up a Minecraft development environment and nothing else:
 * the Mojang-named client JAR, Minecraft's own libraries, the Java version
 * and {@code nows.mod.kdl} expansion.
 */
public final class NowsGradlePlugin implements Plugin<Project> {
    private static final String MANIFEST_URL = "https://piston-meta.mojang.com/mc/game/version_manifest_v2.json";

    @Override
    public void apply(Project project) {
        project.getPluginManager().apply(JavaPlugin.class);
        NowsExtension extension = project.getExtensions().create("nows", NowsExtension.class);
        extension.getMinecraftVersion().convention(project.getProviders().gradleProperty("minecraft_version"));

        // Content filters keep these repositories from being asked for unrelated dependencies.
        addRepository(project, "Nows", "https://files.nows.space/maven")
                .content(content -> content.includeGroupByRegex("space\\.nows(\\..*)?"));
        project.getRepositories().mavenCentral();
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

        Provider<Map<String, String>> modProperties = extension.getModProperties().map(custom -> {
            Map<String, String> values = new HashMap<>();
            values.put("minecraftVersion", minecraftVersion.get());
            values.put("version", project.getVersion().toString());
            values.putAll(custom);
            return values;
        });
        project.getTasks().withType(ProcessResources.class).configureEach(task -> {
            task.getInputs().property("nowsModProperties", modProperties);
            // Only resolve the values when there is a nows.mod.kdl to expand.
            task.filesMatching("nows.mod.kdl", details -> details.expand(new HashMap<>(modProperties.get())));
        });
    }

    private static MavenArtifactRepository addRepository(Project project, String name, String url) {
        return project.getRepositories().maven(repository -> {
            repository.setName(name);
            repository.setUrl(url);
        });
    }
}
