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

import org.gradle.api.DefaultTask;
import org.gradle.api.file.RegularFileProperty;
import org.gradle.api.provider.Property;
import org.gradle.api.tasks.Input;
import org.gradle.api.tasks.Internal;
import org.gradle.api.tasks.OutputFile;
import org.gradle.api.tasks.TaskAction;
import org.gradle.work.DisableCachingByDefault;
import space.nows.remap.MinecraftJarRemapper;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

/**
 * Produces the Mojang-named client JAR. Gradle's up-to-date check covers the
 * inputs and the plugin and remapper code; downloads are cached per user.
 */
@DisableCachingByDefault(because = "The output contains Minecraft itself and must not be shared through a build cache")
public abstract class PrepareMinecraftTask extends DefaultTask {
    @Input public abstract Property<String> getMinecraftVersion();
    @Input public abstract Property<String> getManifestUrl();
    @Internal public abstract RegularFileProperty getCacheDirectory();
    @Internal public abstract Property<Boolean> getOffline();
    @Internal public abstract Property<Boolean> getRefresh();
    @OutputFile public abstract RegularFileProperty getDevelopmentClientJar();

    @TaskAction
    public void prepare() throws Exception {
        String version = getMinecraftVersion().get();
        MojangMetadata mojang = new MojangMetadata(
                getCacheDirectory().get().getAsFile().toPath(),
                getManifestUrl().get(), getOffline().get(), getRefresh().get());
        Path output = getDevelopmentClientJar().get().getAsFile().toPath();
        Files.createDirectories(output.getParent());

        Path client = mojang.download(version, "client", "client.jar");
        // Newer Minecraft releases already ship with official names.
        if (MinecraftJarRemapper.containsNamedMinecraft(client)) {
            Files.copy(client, output, StandardCopyOption.REPLACE_EXISTING);
            getLogger().lifecycle("Nows: Minecraft {} is already Mojang-named.", version);
            return;
        }
        Path mappings = mojang.download(version, "client_mappings", "client_mappings.txt");
        MinecraftJarRemapper.remapOfficial(client, mappings, output);
        getLogger().lifecycle("Nows: remapped Minecraft {} to official Mojang names.", version);
    }
}
