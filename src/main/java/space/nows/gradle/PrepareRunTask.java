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
import org.gradle.api.file.ConfigurableFileCollection;
import org.gradle.api.file.DirectoryProperty;
import org.gradle.api.file.RegularFileProperty;
import org.gradle.api.provider.Property;
import org.gradle.api.tasks.Classpath;
import org.gradle.api.tasks.Input;
import org.gradle.api.tasks.InputFile;
import org.gradle.api.tasks.InputFiles;
import org.gradle.api.tasks.Internal;
import org.gradle.api.tasks.PathSensitive;
import org.gradle.api.tasks.PathSensitivity;
import org.gradle.api.tasks.TaskAction;
import org.gradle.work.DisableCachingByDefault;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Enumeration;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;

/** Downloads assets, extracts legacy natives and puts the mod JAR into the run directory. */
@DisableCachingByDefault(because = "Writes into the user's run directory")
public abstract class PrepareRunTask extends DefaultTask {
    @Input public abstract Property<String> getMinecraftVersion();
    @Input public abstract Property<String> getManifestUrl();
    @Input public abstract Property<String> getResourcesUrl();
    @Input public abstract Property<String> getModFileName();
    @InputFile
    @PathSensitive(PathSensitivity.NONE)
    public abstract RegularFileProperty getModJar();
    @InputFiles
    @Classpath
    public abstract ConfigurableFileCollection getNativeJars();
    @Internal public abstract RegularFileProperty getCacheDirectory();
    @Internal public abstract Property<Boolean> getOffline();
    @Internal public abstract DirectoryProperty getRunDirectory();
    @Internal public abstract DirectoryProperty getNativesDirectory();

    @TaskAction
    public void prepare() throws IOException {
        new MojangMetadata(getCacheDirectory().get().getAsFile().toPath(),
                getManifestUrl().get(), getOffline().get(), false)
                .downloadAssets(getMinecraftVersion().get(), getResourcesUrl().get());

        Path natives = Files.createDirectories(getNativesDirectory().get().getAsFile().toPath());
        for (File file : getNativeJars()) {
            try (JarFile jar = new JarFile(file)) {
                Enumeration<JarEntry> entries = jar.entries();
                while (entries.hasMoreElements()) {
                    JarEntry entry = entries.nextElement();
                    String name = entry.getName().substring(entry.getName().lastIndexOf('/') + 1);
                    if (name.endsWith(".dll") || name.endsWith(".so") || name.endsWith(".dylib")
                            || name.endsWith(".jnilib")) {
                        try (InputStream input = jar.getInputStream(entry)) {
                            Files.copy(input, natives.resolve(name), StandardCopyOption.REPLACE_EXISTING);
                        }
                    }
                }
            }
        }

        Path mods = Files.createDirectories(getRunDirectory().get().getAsFile().toPath().resolve("mods"));
        // A fixed name, so a version bump does not leave a second copy of the mod behind.
        Files.copy(getModJar().get().getAsFile().toPath(), mods.resolve(getModFileName().get()),
                StandardCopyOption.REPLACE_EXISTING);
    }
}
