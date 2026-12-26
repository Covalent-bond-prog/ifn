# Integrated Factory Network · 集成工厂网络

An Applied Energistics 2 add-on for Minecraft 1.21.1 on NeoForge. Assign IPv4 addresses to ME devices, build a factory subnet, and write LoomScript programs that move resources and fulfill ME crafting orders.

给 ME 网络接入根服务器，在工厂子网中用 LoomScript 调度机器，让 ME 终端直接下单脚本制作的物品。游戏中将鼠标放在根服务器控制器单元上，长按 G 打开分步指南。

[IFN changelog / 更新说明](CHANGELOG.md)

[MPM addon registration API](docs/mpm-api.md)

[LoomVM hardware draft 0.1 / L100 虚拟硬件规范草案](docs/loomvm/README.md)

## Play

Install on the client and server. Use Minecraft 1.21.1, NeoForge 21.1.250 or newer for that Minecraft version, and Applied Energistics 2 19.2.18 or newer with its required GuideME dependency.

- [English guide](src/main/resources/assets/ifn/ae2guide/index.md)
- [简体中文指南](src/main/resources/assets/ifn/ae2guide/_zh_cn/index.md)

## Build from source

Use JDK 21 and Python 3. Run these commands from the repository root. The first downloads the pinned compile-time mod JARs from their distribution servers and checks their SHA-256 hashes.

```sh
python tools/fetch-compile-mods.py
./gradlew build
python tools/check-production.py
```

On Windows, use `gradlew.bat build`. The build writes `build/libs/Applied Energistics 2 - Integrated Factory Network-<x.y.z>.jar`. The file name and in-game version both use `mod_version` from `gradle.properties`. Patch versions mark small updates, minor versions mark releases, and major versions mark stable milestones.

## License

IFN's original work is available under the [MIT License](LICENSE). See [third-party notices](THIRD-PARTY.md) for the Gradle Wrapper and dependency licensing.
