# Nows Gradle Plugin

The official Gradle plugin for developing Minecraft mods against Nows Loader.

The plugin owns Minecraft development setup and resolves the Nows Loader API,
version adapter, and optional integrations automatically. A mod project only
needs to apply the plugin and select its Minecraft version.

## Apply the plugin

```kotlin
plugins {
    id("space.nows.gradle") version "1.0.0"
}

group = "com.example"
version = "1.0.0"

nows {
    minecraftVersion.set("1.21.1")
}
```

The default Nows Loader dependency version is `12.0.0`. Override it in
`gradle.properties` when needed:

```properties
nows_version=12.0.0
```

No explicit Nows Loader dependencies are needed in the mod's `dependencies`
block. The plugin adds the compile-time dependencies for:

- Nows Core API
- Nows Minecraft API
- the adapter matching `minecraftVersion`
- KDL, GEB, Logging, Network, and Mixin integrations
- the libraries required to compile against those APIs
- the Mojang-mapped Minecraft development JAR

The Minecraft JAR is downloaded, verified against Mojang metadata, and prepared
by `nowsPrepareMinecraft` before Java compilation.

## Optional integrations

All integrations are enabled by default. Disable any integration that the mod
does not use:

```kotlin
nows {
    addKdl.set(false)
    addGeb.set(false)
    addLogging.set(false)
    addNetwork.set(false)
    addMixin.set(false)
}
```

Other available switches:

```kotlin
nows {
    addMinecraftAdapter.set(true)
    addMinecraftLibraries.set(true)
    officialMappings.set(true)
    expandNowsModMetadata.set(true)
}
```

## Tasks

```shell
./gradlew build
./gradlew nowsPrepareMinecraft
./gradlew installMod
```

`installMod` copies the built mod JAR into the default Minecraft `mods`
directory. Override the destination with `-Pminecraft_mods_dir=/path/to/mods`.

## Versioning

The Gradle plugin has its own version, independent of Nows Loader:

- Gradle plugin: `1.0.0`
- Default Nows Loader API: `12.0.0`

The plugin build uses `plugin_version` and `nows_loader_version` from this
repository's `gradle.properties`. Consumers select the Loader version with
`nows_version` or `nows.nowsVersion`.
