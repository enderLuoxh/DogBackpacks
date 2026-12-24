# Third-party boundaries

- Geyser code and API references derive from [GeyserMC/Geyser](https://github.com/GeyserMC/Geyser), MIT. `LICENSE-GEYSER-MIT.txt` contains the MIT notice from the matching original upstream b1352 distribution. This overlay is a separate patch/review target; no Geyser upstream classes or JAR are distributed here.
- [Floodgate API](https://geysermc.org/wiki/floodgate/api/) is an external integration; no Floodgate code, keys, or account information is vendored.
- CraftEngine, Minecraft assets, other mods, and runtime packs are external inputs under their own terms. This overlay is not permission to redistribute them. In particular, don't publish CEDATA, assets copied from a current game installation, target runtime caches, paired binaries, or locally generated identifiers.
- Classes under `org.geysermc` are integration code with matching package names to accommodate the target binary. This is not an official Geyser release.
