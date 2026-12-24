> **Current source:** read [src](../src/printer/). The original paths below are retained as historical provenance, not build inputs.

# DogBackpacks Printer Companion 0.2.2 (offline audit candidate)

Use exactly one Fabric companion matching both the Minecraft version and the printer fork/version. Every companion uses the same mod ID, dogbackpacks_printer_companion, so different builds must not coexist. See CLIENT-BUILDS.json for exact dependency versions, upstream IDs and digests, and candidate JAR SHA-256. Do not distribute the 0.2.1 Sakura 26.3 artifact: its digest disagreed with its old manifest. The 0.2.2 candidate is rebuilt from pinned upstreams rather than rehashing legacy files.

## Baseline and scope

- First runtime candidate: Java 26.4 + Fabric Loader 0.20.1 + compatible Fabric API (offline compile used 0.169.4+26.4), Litematica, MaLiLib and Sakura Litematica Printer 3.2.3. Other rows are independent exact-version builds, not runtime promises.
- The Paper 26.3 peer is the .125 base, with only PrinterMaterialBridge classes replaced. Keep that base's original Java pack and Bedrock/CraftEngine resource pair; no changes in these resources or YAML. Do not install an earlier .104 bundle or two DogBackpacks JARs. The optional client is Java Fabric only; the server's ordinary backpack features are unchanged.
- The bridge defaults OFF. After approval and isolated runtime testing only, configure the existing plugins/DogBackpacks/config.yml:

      printer-compat:
        enabled: true
        allowed-worlds:
          - approved_test_world

  Grant dogbackpacks.integration.print-materials only in explicitly approved scope. The server requires a live authenticated player, allowed world, supported realm integration, survival, and proper permission. Stock printing is independent of this bridge.
- New peers use v3 only when its request channel is advertised. Old peers can still use v2 without any response, and new clients on an old peer use v2. With no advertised channel, the shim does not assemble request candidates or send traffic. v3 responses provide only denied / unavailable / applied and their request sequence; actual server slot sync remains authoritative. Disable by restoring enabled: false (restart when approved); reversion of a JAR uses a verified backup of the exact .125 pair.
- The bridge may transfer standard unmodified stackable block items from an owned regular inventory backpack, worn regular backpack, or fused chestplate worn in the armor slot to one real empty hotbar slot. It neither creates items, injects placement, replaces any occupied hotbar slot, nor alters printing outcomes. A normal stock match always wins. The two adapter branches using MixinExtras consume Fabric Loader's included 0.5.5, not a bundled dependency.

## Build and release gate

- build-sakura-matrix.ps1 verifies official cached Minecraft, Fabric API and upstream printer digests, then checks hook descriptors and compiles every target against each recorded printer JAR. Pinned upstream caches can be copied from the earlier verified workspace; downloads are verified against recorded digests. Use -Adapter sakura/fourth/k1nse/john with that fork's list.
- build-server-v3.ps1 accepts only the pinned .125 baseline and pinned live dependency versions (read-only). It writes a separate JAR under dist/server, compares every non-bridge entry, and runs offline transaction checks. It never starts the server.
- Offline compilation, bytecode and transfer assertions do not verify actual Mixin application, rendering/frame time or the Fabric/Paper and Via network handshake. Install only in a sanctioned runtime test after review. Run stock vs companion A/B with bridge off and then on, denied/no mod, a full hotbar, unavailable then available alternative material, disconnect/reconnect, respawn/dimension transition, and all three supported bag forms. Verify stock fallback, exact conservation, no speculative slot changes and no unauthorized transfer. Repeat exact supported rows before publicly claiming the compatibility matrix.
