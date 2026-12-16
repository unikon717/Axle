# Axle for Minecraft 1.20.1 Forge

Build from the repository root with a Java 17 toolchain available to Gradle.

```powershell
.\gradlew.bat -p forge build
```

Install the reobfuscated JAR from `forge/build/libs` on both sides. The development JAR in `build/devlibs` is for named mappings only. Forge 47.4.0 is the tested baseline. The jar includes MixinExtras for Forge.

This standalone Gradle project imports the shared source and tests through `sources.gradle`. Loader lifecycle, packet transport and movement block access live under `forge/src`. Review the transformations after changing the shared source. For 1.20.1 the player base jump power is 0.42F. The mapped JUMP_STRENGTH on that version is a horse attribute. Player speed uses the actual movement attribute including other mods' modifiers.

The release must contain axle.refmap.json, the access transformer, and the embedded MixinExtras dependency. The test harness and TaCZ are not distributed with Axle.
