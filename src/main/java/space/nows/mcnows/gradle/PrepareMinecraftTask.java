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

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.gradle.api.DefaultTask;
import org.gradle.api.file.DirectoryProperty;
import org.gradle.api.file.RegularFileProperty;
import org.gradle.api.provider.Property;
import org.gradle.api.tasks.Input;
import org.gradle.api.tasks.OutputDirectory;
import org.gradle.api.tasks.OutputFile;
import org.gradle.api.tasks.TaskAction;
import space.nows.mcnows.remap.MinecraftJarRemapper;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.Properties;

public abstract class PrepareMinecraftTask extends DefaultTask {
    private static final HttpClient HTTP = HttpClient.newBuilder()
            .followRedirects(HttpClient.Redirect.NORMAL)
            .build();

    @Input public abstract Property<String> getMinecraftVersion();
    @Input public abstract Property<Boolean> getOfficialMappings();
    @OutputDirectory public abstract DirectoryProperty getOutputDirectory();
    @OutputFile public abstract RegularFileProperty getDevelopmentClientJar();

    public PrepareMinecraftTask() {
        getOfficialMappings().convention(true);
        getDevelopmentClientJar().convention(
                getOutputDirectory().file(getMinecraftVersion().map(v -> v + "/client-dev.jar")));
    }

    @TaskAction
    public void prepare() throws Exception {
        String version = getMinecraftVersion().get();
        Path dir = getOutputDirectory().get().getAsFile().toPath().resolve(version);
        Files.createDirectories(dir);

        Path raw = dir.resolve("client-runtime.jar");
        Path mappings = dir.resolve("client_mappings.txt");
        Path development = getDevelopmentClientJar().get().getAsFile().toPath();
        Path metadata = development.resolveSibling(development.getFileName() + ".nows-meta.properties");

        JsonObject versionJson = resolveVersion(version);
        JsonObject downloads = versionJson.getAsJsonObject("downloads");
        DownloadSpec client = DownloadSpec.from(downloads.getAsJsonObject("client"));
        downloadVerified(client, raw);

        // Newer Minecraft releases may already ship with official names.
        if (MinecraftJarRemapper.containsNamedMinecraft(raw)) {
            Files.copy(raw, development, StandardCopyOption.REPLACE_EXISTING);
            getLogger().lifecycle("Nows: Minecraft {} is already Mojang-named; remap skipped.", version);
            return;
        }

        if (!getOfficialMappings().get()) {
            Files.copy(raw, development, StandardCopyOption.REPLACE_EXISTING);
            getLogger().warn("Nows: officialMappings=false; development JAR remains in runtime namespace.");
            return;
        }

        JsonObject mappingJson = downloads.getAsJsonObject("client_mappings");
        if (mappingJson == null) {
            throw new IOException("Minecraft " + version + " has no official client mappings");
        }
        DownloadSpec mapping = DownloadSpec.from(mappingJson);
        downloadVerified(mapping, mappings);
        String remapperFingerprint = MinecraftJarRemapper.implementationFingerprint();
        if (isPrepared(development, metadata, version, client.sha1(), mapping.sha1(), remapperFingerprint)) {
            getLogger().lifecycle("Nows: reusing prepared Mojang-named Minecraft {} at {}.", version, development);
            return;
        }
        MinecraftJarRemapper.remapOfficial(raw, mappings, development);
        writeMetadata(metadata, version, client.sha1(), mapping.sha1(), remapperFingerprint);
        getLogger().lifecycle("Nows: remapped Minecraft {} from runtime names -> official Mojang names.", version);
    }

    private static boolean isPrepared(
            Path development,
            Path metadata,
            String version,
            String runtimeSha1,
            String mappingsSha1,
            String remapperFingerprint
    ) throws IOException {
        if (!Files.isRegularFile(development) || !Files.isRegularFile(metadata)
                || !MinecraftJarRemapper.containsNamedMinecraft(development)) {
            return false;
        }
        Properties properties = new Properties();
        try (InputStream input = Files.newInputStream(metadata)) {
            properties.load(input);
        }
        return version.equals(properties.getProperty("minecraft.version"))
                && runtimeSha1.equalsIgnoreCase(properties.getProperty("runtime.sha1"))
                && mappingsSha1.equalsIgnoreCase(properties.getProperty("mappings.sha1"))
                && remapperFingerprint.equals(properties.getProperty("remapper.fingerprint"));
    }

    private static void writeMetadata(
            Path metadata,
            String version,
            String runtimeSha1,
            String mappingsSha1,
            String remapperFingerprint
    ) throws IOException {
        Files.createDirectories(metadata.getParent());
        Properties properties = new Properties();
        properties.setProperty("minecraft.version", version);
        properties.setProperty("runtime.sha1", runtimeSha1);
        properties.setProperty("mappings.sha1", mappingsSha1);
        properties.setProperty("remapper.fingerprint", remapperFingerprint);
        try (OutputStream output = Files.newOutputStream(metadata)) {
            properties.store(output, "Generated by NowsGradlePlugin");
        }
    }

    private static JsonObject resolveVersion(String id) throws Exception {
        JsonObject manifest = getJson("https://piston-meta.mojang.com/mc/game/version_manifest_v2.json");
        String url = manifest.getAsJsonArray("versions").asList().stream()
                .map(e -> e.getAsJsonObject())
                .filter(v -> id.equals(v.get("id").getAsString()))
                .map(v -> v.get("url").getAsString())
                .findFirst()
                .orElseThrow(() -> new IOException("Minecraft version not found: " + id));
        return getJson(url);
    }

    private static JsonObject getJson(String url) throws Exception {
        HttpResponse<String> response = HTTP.send(
                HttpRequest.newBuilder(URI.create(url)).GET().build(),
                HttpResponse.BodyHandlers.ofString());
        if (response.statusCode() / 100 != 2) {
            throw new IOException("HTTP " + response.statusCode() + " for " + url);
        }
        return JsonParser.parseString(response.body()).getAsJsonObject();
    }

    private static void downloadVerified(DownloadSpec spec, Path target) throws Exception {
        if (isValid(target, spec)) return;

        Files.createDirectories(target.getParent());
        Path part = target.resolveSibling(target.getFileName() + ".part");
        Files.deleteIfExists(part);
        HttpResponse<Path> response = HTTP.send(
                HttpRequest.newBuilder(spec.url()).GET().build(),
                HttpResponse.BodyHandlers.ofFile(part));
        if (response.statusCode() / 100 != 2) {
            Files.deleteIfExists(part);
            throw new IOException("HTTP " + response.statusCode() + " for " + spec.url());
        }
        if (!isValid(part, spec)) {
            Files.deleteIfExists(part);
            throw new IOException("Minecraft download failed SHA-1/size validation: " + spec.url());
        }
        Files.move(part, target, StandardCopyOption.REPLACE_EXISTING);
    }

    private static boolean isValid(Path path, DownloadSpec spec) throws IOException {
        return Files.isRegularFile(path)
                && Files.size(path) == spec.size()
                && sha1(path).equalsIgnoreCase(spec.sha1());
    }

    private static String sha1(Path path) throws IOException {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-1");
            try (InputStream input = Files.newInputStream(path)) {
                byte[] buffer = new byte[65536];
                int read;
                while ((read = input.read(buffer)) >= 0) digest.update(buffer, 0, read);
            }
            return HexFormat.of().formatHex(digest.digest());
        } catch (java.security.NoSuchAlgorithmException e) {
            throw new AssertionError(e);
        }
    }

    private record DownloadSpec(URI url, String sha1, long size) {
        static DownloadSpec from(JsonObject object) {
            return new DownloadSpec(
                    URI.create(object.get("url").getAsString()),
                    object.get("sha1").getAsString(),
                    object.get("size").getAsLong());
        }
    }

}
