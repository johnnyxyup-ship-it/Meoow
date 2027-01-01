# Meoow

A starter Fabric mod project targeting **Minecraft 1.21.11** and **Java 21**.

## Build locally

Install a **Java 25 JDK** to run the current Fabric Loom build tools. The mod is still compiled to Java 21 bytecode for Minecraft 1.21.11. Then run:

- Windows: `gradlew.bat build`
- Linux/macOS: `./gradlew build`

The first run downloads the pinned Gradle distribution automatically. The compiled mod JAR is written to `build/libs/`. The regular mod JAR is the one without `-sources` in its filename.

## Add your mod source code

- Put common Java classes in `src/main/java/`.
- Put client-only classes in `src/client/java/`.
- Put mod metadata, mixin configs, and assets in `src/main/resources/`.
- Update `src/main/resources/fabric.mod.json` if your entrypoint class or mod ID changes.

The initial `Meoow` initializer is only a compile-ready placeholder. Replace it with your mod's actual implementation.

## Automatic builds on GitHub

Every push and pull request runs the **Build Meoow JAR** workflow. To build manually, open the repository's **Actions** tab, select the workflow, and choose **Run workflow**.

After a successful run, open that run and download the `meoow-mod-...` artifact. It contains the compiled JAR files from `build/libs/`.

## Versions

- Minecraft: 1.21.11
- Java bytecode target: 21
- Build JDK: 25 (required by Fabric Loom 1.20-SNAPSHOT)
- Fabric Loader: 0.20.1
- Fabric API: 0.141.7+1.21.11
- Fabric Loom: 1.20-SNAPSHOT
- Gradle: 9.9.4
