# DragonTale

[![Build & Test](https://github.com/SoSly/DragonTale/actions/workflows/build-and-test.yaml/badge.svg)](https://github.com/SoSly/DragonTale/actions/workflows/build-and-test.yaml)
![Minecraft](https://img.shields.io/badge/Minecraft-1.21.1-green)
[![NeoForge](https://img.shields.io/badge/NeoForge-21.1.269-orange)](https://neoforged.net/)
[![Fabric](https://img.shields.io/badge/Fabric-0.20.1-lightgray)](https://fabricmc.net/)
[![License](https://img.shields.io/badge/License-MIT-blue)](LICENSE)
![Version](https://img.shields.io/badge/Version-0.1.0--alpha-red.svg)

[![DragonTale](src/main/resources/dragontale.png)](https://github.com/SoSly/DragonTale)

Explore a world where dragons rule. Seven elemental dragons have claimed their territory, each with its own powers, its own dangers, and its own way to kill you, from searing fire to consuming your soul.

## Vision

DragonTale adds seven elemental dragons to Minecraft, each a new variant of the Ender Dragon with a lair of her own. Track one down and fight her on her home ground, or slip in and steal her egg. But be warned: a mother will not part lightly with her child, and your walls were not built with her in mind.

## Requirements

DragonTale requires Minecraft Java Edition 1.21.1 and Java 21. Choose the JAR that matches your loader:

- **NeoForge:** [NeoForge](https://neoforged.net/) 21.1.269 or later in the 21.1 series.
- **Fabric:** [Fabric Loader](https://fabricmc.net/) 0.20.1 or later and [Fabric API](https://modrinth.com/mod/fabric-api) 0.116.19+1.21.1 or later for Minecraft 1.21.1.

For multiplayer, install DragonTale with the same loader on the server and every client.

## Development

Follow current work on the [Tales Series project board](https://github.com/orgs/SoSly/projects/8).

<details>
<summary>Build and run DragonTale from source</summary>

Install JDK 21 and set `JAVA_HOME` to it. From the repository root, run `./gradlew build` (`gradlew.bat build` on Windows). The wrapper downloads Gradle and the Minecraft dependencies. Both targets use Parchment 2024.11.17.

| Loader | Installable JAR | Development client | Dedicated server |
| --- | --- | --- | --- |
| NeoForge | `neoforge/build/libs/dragontale-1.21.1-neoforge-0.1.0-alpha.jar` | `./gradlew :neoforge:runClient` | `./gradlew :neoforge:runServer` |
| Fabric | `fabric/build/libs/dragontale-1.21.1-fabric-0.1.0-alpha.jar` | `./gradlew :fabric:runClient` | `./gradlew :fabric:runServer` |

For a development server, run the command once to generate `eula.txt` in the loader's `run/` directory. Read the [Minecraft EULA](https://aka.ms/MinecraftEULA). If you agree, set `eula=true` in that file and rerun the command. Wait for `Done`, then use `stop` to shut down.

Run `./gradlew check` for lint and tests only. To test and package one loader, run `./gradlew :neoforge:build` or `./gradlew :fabric:build`.

</details>

## License

MIT—See [LICENSE](LICENSE) for details.
