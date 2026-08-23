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

import org.gradle.api.file.DirectoryProperty;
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
    private final Property<Integer> javaRelease;
    private final Property<String> modId;
    private final Property<String> modName;
    private final Property<String> modVersion;
    private final Property<String> modDescription;
    private final Property<String> modAuthor;
    private final Property<String> modLicense;
    private final Property<String> modIcon;
    private final Property<String> modHomepage;
    private final Property<String> modSources;
    private final Property<String> modIssues;
    private final RegularFileProperty developmentClientJar;
    private final DirectoryProperty minecraftModsDirectory;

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
        javaRelease = objects.property(Integer.class);
        modId = objects.property(String.class);
        modName = objects.property(String.class);
        modVersion = objects.property(String.class);
        modDescription = objects.property(String.class);
        modAuthor = objects.property(String.class);
        modLicense = objects.property(String.class);
        modIcon = objects.property(String.class);
        modHomepage = objects.property(String.class);
        modSources = objects.property(String.class);
        modIssues = objects.property(String.class);
        developmentClientJar = objects.fileProperty();
        minecraftModsDirectory = objects.directoryProperty();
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
    public Property<Integer> getJavaRelease() { return javaRelease; }
    public Property<String> getModId() { return modId; }
    public Property<String> getModName() { return modName; }
    public Property<String> getModVersion() { return modVersion; }
    public Property<String> getModDescription() { return modDescription; }
    public Property<String> getModAuthor() { return modAuthor; }
    public Property<String> getModLicense() { return modLicense; }
    public Property<String> getModIcon() { return modIcon; }
    public Property<String> getModHomepage() { return modHomepage; }
    public Property<String> getModSources() { return modSources; }
    public Property<String> getModIssues() { return modIssues; }
    public RegularFileProperty getDevelopmentClientJar() { return developmentClientJar; }
    public DirectoryProperty getMinecraftModsDirectory() { return minecraftModsDirectory; }
}
