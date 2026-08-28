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

import org.gradle.api.Project;
import org.gradle.api.Task;
import org.gradle.api.plugins.JavaPlugin;
import org.gradle.api.tasks.TaskProvider;
import org.gradle.api.tasks.compile.JavaCompile;
import org.gradle.testfixtures.ProjectBuilder;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class NowsGradlePluginTest {
    @Test
    void registersMinecraftPreparationBeforeJavaCompilation() {
        Project project = ProjectBuilder.builder()
                .withName("Example Mod")
                .build();

        project.getPluginManager().apply(NowsGradlePlugin.class);

        NowsExtension extension = project.getExtensions().getByType(NowsExtension.class);
        assertEquals("26.2", extension.getMinecraftVersion().get());
        assertEquals(25, extension.getJavaRelease().get());
        assertEquals("example_mod", extension.getModId().get());
        Task prepareMinecraft = project.getTasks().getByName("nowsPrepareMinecraft");
        assertNotNull(prepareMinecraft);
        assertNotNull(project.getTasks().findByName("installMod"));
        assertTrue(project.getPluginManager().hasPlugin("java"));

        TaskProvider<JavaCompile> compileJava = project.getTasks()
                .named(JavaPlugin.COMPILE_JAVA_TASK_NAME, JavaCompile.class);
        assertTrue(compileJava.get().getTaskDependencies()
                .getDependencies(compileJava.get())
                .contains(prepareMinecraft));
    }
}
