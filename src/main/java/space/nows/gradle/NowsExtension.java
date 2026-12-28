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

import org.gradle.api.provider.MapProperty;
import org.gradle.api.provider.Property;

/** The {@code nows { }} block. */
public abstract class NowsExtension {
    /** Required. Falls back to the {@code minecraft_version} Gradle property. */
    public abstract Property<String> getMinecraftVersion();

    /** Nows loader version. Falls back to the {@code nows_version} Gradle property, then 12.0.0. */
    public abstract Property<String> getNowsVersion();

    /**
     * Adds the Nows loader, its integrations, the Minecraft adapter and annotation processors.
     * Only the Nows build itself should turn this off.
     */
    public abstract Property<Boolean> getLoader();

    /** Defaults to the Java version Mojang lists for the Minecraft version, but at least 17. */
    public abstract Property<Integer> getJavaRelease();

    /** Extra or replacement {@code ${name}} values for {@code nows.mod.kdl}. */
    public abstract MapProperty<String, String> getModProperties();
}
