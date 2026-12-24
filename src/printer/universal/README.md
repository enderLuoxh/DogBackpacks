# DogBackpacks Printer Companion 0.2.3 universal

Optional Java Fabric client mod. Use one companion only. The printer mod, Fabric Networking API, Litematica and MaLiLib are separate user-installed prerequisites. Not a server plugin. The DogBackpacks server bridge must be enabled by its operator. Unknown/changed/overlapping printer implementations are not activated.

Source-only overlay for the exact offline JAR F782BFAD77AF78FA358AB720771D90807F039BA19CBAEA0588E51BC4FB201EA4. No Minecraft, Fabric, upstream printer source/classes, dependencies, caches, JARs, server files or production settings are bundled. Upstream releases have their own licenses. Release IDs and target class fingerprints for the 21 supported combinations are in ROUTES-PROVENANCE.json.

- UniversalInitializer/PrinterMixinGate: universal dispatcher and internal screen route. PrinterCompanion: existing transport. Four adapters: DogBackpacks-owned integration hooks. LegacyClientScreenGate and ModernClientScreenGate are corresponding API-specific source with the historical output class names.
- Runtime resources match the sealed JAR bytes exactly. GateChecks is the original quality fixture source.
- Historical build used pinned DogBackpacks 0.2.2 compiled classes as seed, verified equivalence, renamed the two screen classes in the constant pool and compiled dispatcher against JDK 25, Minecraft 26.4, Fabric Loader 0.20.1, Sponge Mixin and ASM. The portable final assembler accepts populated seed/ and classes/ directories; it does not fetch dependencies or recreate old binaries. Compiling both API-specific adapters against one Minecraft version is not supported. A clean byte-identical source rebuild has not been established.
- 217 historical offline tests covered exact routes, missing/unknown forks, invalid bytes and duplicate owners. Fabric Mixin activation and real printing/material transfers from normal inventory, worn backpacks and fused armor across direct/Via channels remain live checks.
