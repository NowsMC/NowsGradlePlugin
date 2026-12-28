rootProject.name = "NowsGradlePlugin"

// Build against a local NowsRemapper checkout: -Pnows_remapper_dir=../NowsRemapper
providers.gradleProperty("nows_remapper_dir").orNull?.let { includeBuild(it) }
