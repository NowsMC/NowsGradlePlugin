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

import org.gradle.api.file.RegularFileProperty;
import org.gradle.api.model.ObjectFactory;
import org.gradle.api.provider.Property;

import javax.inject.Inject;

/** Public, intentionally small configuration surface for Nows development. */
public abstract class NowsExtension {
    private final Property<String> minecraftVersion;
    private final Property<String> nowsVersion;
    private final Property<Boolean> officialMappings;
    private final Property<Boolean> addMinecraftAdapter;
    private final Property<Boolean> addMinecraftLibraries;
    private final Property<Boolean> addKdl;
    private final Property<Boolean> addGeb;
    private final Property<Boolean> addLogging;
    private final Property<Boolean> addNetwork;
    private final Property<Boolean> addMixin;
    private final Property<Boolean> expandNowsModMetadata;
    private final RegularFileProperty developmentClientJar;

    @Inject
    public NowsExtension(ObjectFactory objects) {
        minecraftVersion = objects.property(String.class).convention("26.2");
        nowsVersion = objects.property(String.class).convention(NowsGradlePluginDefaults.nowsVersion());
        officialMappings = objects.property(Boolean.class).convention(true);
        addMinecraftAdapter = objects.property(Boolean.class).convention(true);
        addMinecraftLibraries = objects.property(Boolean.class).convention(true);
        addKdl = objects.property(Boolean.class).convention(true);
        addGeb = objects.property(Boolean.class).convention(true);
        addLogging = objects.property(Boolean.class).convention(true);
        addNetwork = objects.property(Boolean.class).convention(true);
        addMixin = objects.property(Boolean.class).convention(true);
        expandNowsModMetadata = objects.property(Boolean.class).convention(true);
        developmentClientJar = objects.fileProperty();
    }

    public Property<String> getMinecraftVersion() { return minecraftVersion; }
    public Property<String> getNowsVersion() { return nowsVersion; }
    public Property<Boolean> getOfficialMappings() { return officialMappings; }
    public Property<Boolean> getAddMinecraftAdapter() { return addMinecraftAdapter; }
    public Property<Boolean> getAddMinecraftLibraries() { return addMinecraftLibraries; }
    public Property<Boolean> getAddKdl() { return addKdl; }
    public Property<Boolean> getAddGeb() { return addGeb; }
    public Property<Boolean> getAddLogging() { return addLogging; }
    public Property<Boolean> getAddNetwork() { return addNetwork; }
    public Property<Boolean> getAddMixin() { return addMixin; }
    public Property<Boolean> getExpandNowsModMetadata() { return expandNowsModMetadata; }
    public RegularFileProperty getDevelopmentClientJar() { return developmentClientJar; }
}
