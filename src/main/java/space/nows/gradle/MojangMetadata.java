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

import groovy.json.JsonSlurper;
import org.gradle.api.GradleException;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.net.URI;
import java.net.URLConnection;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Reads Mojang's version metadata and keeps verified downloads in the Gradle user home. */
record MojangMetadata(Path cacheDirectory, String manifestUrl, boolean offline, boolean refresh) {

    int javaVersion(String version) {
        Map<?, ?> java = (Map<?, ?>) versionJson(version).get("javaVersion");
        return java == null ? 8 : ((Number) java.get("majorVersion")).intValue();
    }

    /** {@code group:artifact:version} of each library for this OS, without native classifiers. */
    List<String> libraries(String version) {
        LinkedHashSet<String> result = new LinkedHashSet<>();
        for (Object entry : (List<?>) versionJson(version).get("libraries")) {
            Map<?, ?> library = (Map<?, ?>) entry;
            String name = (String) library.get("name");
            Map<?, ?> downloads = (Map<?, ?>) library.get("downloads");
            boolean hasJar = downloads == null || downloads.containsKey("artifact");
            if (hasJar && name.split(":").length == 3 && allowed((List<?>) library.get("rules"))) {
                result.add(name);
            }
        }
        return new ArrayList<>(result);
    }

    Path download(String version, String key, String fileName) {
        Map<?, ?> download = (Map<?, ?>) ((Map<?, ?>) versionJson(version).get("downloads")).get(key);
        if (download == null) {
            throw new GradleException("Minecraft " + version + " has no '" + key + "' download");
        }
        String sha1 = (String) download.get("sha1");
        Path target = cacheDirectory.resolve(version).resolve(fileName);
        if (!Files.isRegularFile(target) || !sha1(target).equalsIgnoreCase(sha1)) {
            fetch((String) download.get("url"), target, sha1);
        }
        return target;
    }

    private Map<?, ?> versionJson(String version) {
        Path target = cacheDirectory.resolve(version).resolve("version.json");
        if (!Files.isRegularFile(target) || (refresh && !offline)) {
            Path manifest = cacheDirectory.resolve("version_manifest_v2.json");
            fetch(manifestUrl, manifest, null);
            Map<?, ?> found = ((List<?>) parse(manifest).get("versions")).stream()
                    .map(entry -> (Map<?, ?>) entry)
                    .filter(entry -> version.equals(entry.get("id")))
                    .findFirst()
                    .orElseThrow(() -> new GradleException("Minecraft version not found: " + version));
            fetch((String) found.get("url"), target, (String) found.get("sha1"));
        }
        return parse(target);
    }

    private void fetch(String url, Path target, String sha1) {
        if (offline) {
            throw new GradleException("Offline mode, and not cached yet: " + url);
        }
        try {
            Files.createDirectories(target.getParent());
            Path part = Files.createTempFile(target.getParent(), "download", ".part");
            try {
                URLConnection connection = URI.create(url).toURL().openConnection();
                connection.setConnectTimeout(30_000);
                connection.setReadTimeout(60_000);
                try (InputStream input = connection.getInputStream()) {
                    Files.copy(input, part, StandardCopyOption.REPLACE_EXISTING);
                }
                if (sha1 != null && !sha1(part).equalsIgnoreCase(sha1)) {
                    throw new GradleException("SHA-1 mismatch: " + url);
                }
                Files.move(part, target, StandardCopyOption.REPLACE_EXISTING);
            } finally {
                Files.deleteIfExists(part);
            }
        } catch (IOException e) {
            throw new UncheckedIOException("Could not download " + url, e);
        }
    }

    /** Mojang's rule list: no rules means allowed, otherwise the last matching rule wins. */
    private static boolean allowed(List<?> rules) {
        if (rules == null) {
            return true;
        }
        String name = System.getProperty("os.name").toLowerCase(Locale.ROOT);
        String current = name.contains("win") ? "windows" : name.contains("mac") ? "osx" : "linux";
        boolean allowed = false;
        for (Object entry : rules) {
            Map<?, ?> rule = (Map<?, ?>) entry;
            Map<?, ?> os = (Map<?, ?>) rule.get("os");
            if (os == null || os.get("name") == null || current.equals(os.get("name"))) {
                allowed = "allow".equals(rule.get("action"));
            }
        }
        return allowed;
    }

    private static Map<?, ?> parse(Path json) {
        try {
            return (Map<?, ?>) new JsonSlurper().parseText(Files.readString(json, StandardCharsets.UTF_8));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static String sha1(Path path) {
        try (InputStream input = Files.newInputStream(path)) {
            MessageDigest digest = MessageDigest.getInstance("SHA-1");
            byte[] buffer = new byte[65536];
            for (int read; (read = input.read(buffer)) >= 0; ) {
                digest.update(buffer, 0, read);
            }
            return HexFormat.of().formatHex(digest.digest());
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } catch (NoSuchAlgorithmException e) {
            throw new AssertionError(e);
        }
    }
}
