# NowsGradlePlugin

Gradle plugin id:

```text
space.nows.mcnows
```

This project intentionally owns Minecraft/Gradle churn instead of `nows-core`.

It currently provides:

- `nowsPrepareMinecraft`;
- Mojang version metadata/client download;
- SHA-1 and size verification using Mojang metadata;
- direct use of already Mojang-named modern client JARs;
- legacy runtime-name -> official-Mojang-name remapping through Nows' own ProGuard-mapping parser and ASM remapper;
- automatic development Minecraft `compileOnly` classpath;
- Nows core API dependency;
- matching `nows-mc-<minecraft-version>` adapter dependency;
- default KDL, logging, GEB, network and Mixin compile-time wiring;
- default Minecraft-owned compile libraries used by Nows APIs;
- `nows.mod.kdl` expansion for `${nowsVersion}` and `${minecraftVersion}`.

Example:

```kotlin
plugins {
    id("space.nows.mcnows") version "0.4.0"
}

nows {
    minecraftVersion.set("26.2")
    nowsVersion.set("0.4.0")
}
```

Applying the Nows plugin also applies Gradle's Java plugin and sets Java
compilation to UTF-8.

The defaults are intentionally batteries-included. Turn pieces off only when a
mod does not use them:

```kotlin
nows {
    addKdl.set(false)
    addGeb.set(false)
    addLogging.set(false)
    addNetwork.set(false)
    addMixin.set(false)
    addMinecraftAdapter.set(false)
    addMinecraftLibraries.set(false)
    expandNowsModMetadata.set(false)
}
```

For a custom prepared Minecraft JAR:

```kotlin
nows {
    developmentClientJar.set(layout.projectDirectory.file(".nows/minecraft/26.2/client-dev.jar"))
}
```
