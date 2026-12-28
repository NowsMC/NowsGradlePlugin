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

import org.gradle.testkit.runner.BuildResult;
import org.gradle.testkit.runner.GradleRunner;
import org.gradle.testkit.runner.TaskOutcome;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.UUID;
import java.util.jar.JarFile;
import java.util.jar.JarEntry;
import java.util.jar.JarOutputStream;
import javax.tools.ToolProvider;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Runs real builds against a fake, local copy of Mojang's metadata. */
class NowsGradlePluginTest {
    @TempDir Path temp;

    /** One home for every test, so they share a single Gradle daemon and no daemon locks {@link #temp}. */
    private static final Path TEST_KIT = Path.of(System.getProperty("java.io.tmpdir"), "nows-gradle-testkit");

    /** Unique, because the plugin caches Minecraft per version id in that shared home. */
    private final String minecraft = "test-" + UUID.randomUUID();

    @Test
    void buildsAgainstPreparedMinecraftAndItsLibraries() throws Exception {
        Path mojang = Files.createDirectories(temp.resolve("mojang"));
        Path client = mojang.resolve("client.jar");
        try (JarOutputStream jar = new JarOutputStream(Files.newOutputStream(client))) {
            // Named entries make the plugin skip remapping, as with new releases.
            for (String name : new String[]{"net/minecraft/client/Minecraft.class", "net/minecraft/client/main/Main.class"}) {
                jar.putNextEntry(new JarEntry(name));
                jar.closeEntry();
            }
        }
        Path version = write(mojang.resolve("1.0.json"), """
                {"javaVersion":{"majorVersion":%d},
                 "downloads":{"client":{"url":"%s","sha1":"%s"}},
                 "libraries":[
                   {"name":"example:library:1.0"},
                   {"name":"example:natives:1.0:natives-linux"},
                   {"name":"example:blocked:1.0","rules":[{"action":"disallow"}]}]}
                """.formatted(Runtime.version().feature(), client.toUri(), sha1(client)));
        Path manifest = write(mojang.resolve("manifest.json"), """
                {"versions":[{"id":"%s","url":"%s","sha1":"%s"}]}
                """.formatted(minecraft, version.toUri(), sha1(version)));
        write(temp.resolve("repo/example/library/1.0/library-1.0.pom"), """
                <project><modelVersion>4.0.0</modelVersion>
                <groupId>example</groupId><artifactId>library</artifactId><version>1.0</version></project>
                """);
        new JarOutputStream(Files.newOutputStream(temp.resolve("repo/example/library/1.0/library-1.0.jar"))).close();

        Path project = temp.resolve("project");
        write(project.resolve("settings.gradle"), "rootProject.name = 'example'");
        write(project.resolve("gradle.properties"),
                "minecraft_version=" + minecraft + "\nnows_manifest_url=" + manifest.toUri() + "\n");
        write(project.resolve("build.gradle"), """
                plugins { id 'space.nows.gradle' }
                version = '2.0'
                repositories { clear(); maven { url = '%s' } } // keep the test offline
                nows { loader = false; modProperties.put('modId', 'example') }
                tasks.register('printClasspath') {
                    def classpath = configurations.compileClasspath
                    dependsOn classpath
                    doLast { classpath.files.each { println 'CP ' + it.name } }
                }
                """.formatted(temp.resolve("repo").toUri()));
        write(project.resolve("src/main/java/Example.java"), "public class Example {}");
        write(project.resolve("src/main/resources/nows.mod.kdl"),
                "mod id=\"${modId}\" version=\"${version}\" minecraft=\"${minecraftVersion}\"\n");

        BuildResult result = run(project, "build", "printClasspath");

        assertEquals(TaskOutcome.SUCCESS, result.task(":nowsPrepareMinecraft").getOutcome());
        assertTrue(result.getOutput().contains("CP client-dev.jar"));
        assertTrue(result.getOutput().contains("CP library-1.0.jar"));
        assertEquals("mod id=\"example\" version=\"2.0\" minecraft=\"" + minecraft + "\"",
                Files.readString(project.resolve("build/resources/main/nows.mod.kdl")).trim());
        assertEquals(TaskOutcome.UP_TO_DATE,
                run(project, "build", "--offline").task(":nowsPrepareMinecraft").getOutcome());
    }

    @Test
    void remapsAnObfuscatedClientWithOfficialMappings() throws Exception {
        Path source = write(temp.resolve("obf/a.java"), "public class a {}");
        assertEquals(0, ToolProvider.getSystemJavaCompiler().run(null, null, null, "--release", "17", source.toString()));
        Path client = temp.resolve("client.jar");
        try (JarOutputStream jar = new JarOutputStream(Files.newOutputStream(client))) {
            jar.putNextEntry(new JarEntry("a.class"));
            Files.copy(temp.resolve("obf/a.class"), jar);
        }
        Path mappings = write(temp.resolve("mappings.txt"), "net.minecraft.Example -> a:\n");
        Path version = write(temp.resolve("1.0.json"), """
                {"javaVersion":{"majorVersion":%d},"libraries":[],
                 "downloads":{"client":{"url":"%s","sha1":"%s"},"client_mappings":{"url":"%s","sha1":"%s"}}}
                """.formatted(Runtime.version().feature(),
                client.toUri(), sha1(client), mappings.toUri(), sha1(mappings)));
        Path manifest = write(temp.resolve("manifest.json"), """
                {"versions":[{"id":"%s","url":"%s","sha1":"%s"}]}
                """.formatted(minecraft, version.toUri(), sha1(version)));

        Path project = temp.resolve("project");
        write(project.resolve("settings.gradle"), "rootProject.name = 'example'");
        write(project.resolve("gradle.properties"),
                "minecraft_version=" + minecraft + "\nnows_manifest_url=" + manifest.toUri() + "\n");
        write(project.resolve("build.gradle"), "plugins { id 'space.nows.gradle' }\nnows { loader = false }");

        run(project, "nowsPrepareMinecraft");

        try (JarFile jar = new JarFile(project.resolve("build/nows/minecraft/" + minecraft + "/client-dev.jar").toFile())) {
            assertNotNull(jar.getEntry("net/minecraft/Example.class"));
        }
    }

    @Test
    void declaresTheNowsLoaderForAMod() throws Exception {
        Path mojang = Files.createDirectories(temp.resolve("mojang"));
        Path version = write(mojang.resolve("1.0.json"),
                "{\"javaVersion\":{\"majorVersion\":" + Runtime.version().feature() + "},\"libraries\":[]}");
        Path manifest = write(mojang.resolve("manifest.json"), """
                {"versions":[{"id":"%s","url":"%s","sha1":"%s"}]}
                """.formatted(minecraft, version.toUri(), sha1(version)));
        Path project = temp.resolve("project");
        write(project.resolve("settings.gradle"), "rootProject.name = 'example'");
        write(project.resolve("gradle.properties"),
                "minecraft_version=" + minecraft + "\nnows_version=9.9.9\nnows_manifest_url=" + manifest.toUri() + "\n");
        write(project.resolve("build.gradle"), """
                plugins { id 'space.nows.gradle' }
                repositories { clear() }
                """);

        String output = run(project, "dependencies", "--configuration", "compileClasspath").getOutput();

        assertTrue(output.contains("space.nows.nows-loader:core:9.9.9"));
        assertTrue(output.contains("space.nows.nows-loader.minecraft:adapter-" + minecraft + ":9.9.9"));
    }

    private BuildResult run(Path project, String... arguments) {
        String[] all = new String[arguments.length + 3];
        System.arraycopy(arguments, 0, all, 0, arguments.length);
        all[arguments.length] = "--configuration-cache";
        all[arguments.length + 1] = "--stacktrace";
        // File system watching keeps handles open on Windows, which breaks @TempDir cleanup.
        all[arguments.length + 2] = "--no-watch-fs";
        return GradleRunner.create()
                .withProjectDir(project.toFile())
                .withTestKitDir(TEST_KIT.toFile())
                .withPluginClasspath()
                .withArguments(all)
                .build();
    }

    private static Path write(Path file, String content) throws IOException {
        Files.createDirectories(file.getParent());
        return Files.writeString(file, content);
    }

    private static String sha1(Path file) throws Exception {
        return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-1").digest(Files.readAllBytes(file)));
    }
}
