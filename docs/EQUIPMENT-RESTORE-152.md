# Equipment restore and Bedrock slot evidence

This adds regression tests only, starting from `8bfb9d1`. It does not change the server, backpack renderer, resource packs, or player data. The earlier screenshot by itself shows matching icons, not whether those icons were one server-side backpack instance. The EssentialsX `/hat` fix prevents one direct helmet write; there is no evidence yet that this route caused that screenshot.

## Detached Paper 26.3 b273

The fixture uses the actual `CraftInventoryPlayer` and native `Inventory` / `EntityEquipment` storage. The player is a detached interface fixture and no world, running Bukkit server, plugin lifecycle, command, backup store, or player file is opened. Each of the six dyed ordinary tiers is restored with a distinct instance ID, compares all 43 native slots, and verifies the independent helmet/chest/offhand fields. Tests cover a genuinely distinct same-looking offhand item and a missing offhand clearing a previously occupied destination. An already-recorded wrong slot stays only in its original slot; this is a restore comparison, not a migration of old items.

| Path | Actual entry point | Passing assertions |
| --- | --- | ---: |
| Paper | `CraftInventoryPlayer.setContents` | 1,276 |
| Multiverse-Inventories 5.3.6 | `Sharables.INVENTORY`, `ARMOR`, `OFF_HAND` via real `ProfileDataSnapshot` | 1,406 |
| DogWarzone 2.2.9 | Extract `PlayerSnapshot.capture/write/read/restore` against an in-memory `YamlConfiguration` | 1,302 |
| DogSaturdayGames 1.11.3 | `SaturdayGames.applyKit` with its snapshot's true full/armor/extra arrays | 1,276 |
| InventoryRollbackPlus 1.8.5 | Modern restore callback `ClickGUI$2.lambda$run$0`; source data already supplied | 1,276 |

These paths faithfully restored coherent snapshots, without creating copies in other slots. The test does not validate cross-world profile configuration, saved data serialization, another plugin's interactions, concurrent restoration, or already inconsistent snapshots. Separate Warzone durable restore and remote entity equipment dispatch were inspected but not exercised by this fixture.

Use trusted local inputs. No dependencies are downloaded or bundled. Provide the exact Paper bundler, patched Paper, library directory from that bundler, candidate DogBackpacks JAR, and six dependency JARs with the ASCII names listed in `tools/Verify-EquipmentRestore152.ps1`. The script pins all those inputs by SHA-256, including each bundler-selected library. Use a new, isolated, ASCII-named output path:

```powershell
.\tools\Verify-EquipmentRestore152.ps1 -JavaHome $Jdk25 -PaperBundlerJar $PaperBundler `
  -PatchedPaperJar $PaperPatched -PaperLibraries $PaperLibraries -DogBackpacksJar $DogCandidate `
  -FixtureInputs $JarFixtures -Output $FreshPaperProofOutput
```

## Bedrock protocol 2259

The existing test runs the exact b1352 `PlayerInventoryTranslator.updateInventory` and `updateSlot` method bodies with explicitly replaced item conversion and unrelated GUI seams. `-Bedrock2259` additionally encodes through the actual Geyser outbound codec, uses the bundled stock protocol 2259 decoder in the client direction and checks all the resulting slots. One synthetic palette definition is used per wire item ID; network IDs remain distinct. This runs no client, bridge session or transport connection. It checks containers `120` (helmet `0`, chest `1`), `119` (offhand) and `0` (hotbar), including full refreshes and individual updates. It cannot validate how Minecraft actually draws the inventory or attached equipment.

Against the local b1352 undyed-preview Geyser artifact (SHA-256 `E8868D588B05ACDA489F94A64369FEF93D1C88C9A61BDA9DCE6E7AB90BBEB62D`), **1,557** checks passed with byte round-trips. Supply its external runtime classpath and ASM core/tree from trusted local dependencies:

```powershell
.\tools\Verify-EquipmentWire151.ps1 -JavaHome $Jdk25 -BaseJar $GeyserCandidate `
  -ExpectedBaseSha E8868D588B05ACDA489F94A64369FEF93D1C88C9A61BDA9DCE6E7AB90BBEB62D `
  -GeyserRuntimeClasspath $GeyserClasspath -AsmClasspath $AsmClasspath `
  -Output $FreshBedrockProofOutput -Bedrock2259
```

## Outstanding screenshot verification

No new runtime fix is warranted from this evidence. To isolate a recurrence, use one uniquely dyed test backpack, a plain helmet and a plain shield; record the client/version, menu/layout and preceding restore action, then compare the authoritative slots, translated Bedrock slots and actual UI at the same moment. If Paper has independent legitimate items, do not hide them. No player inventory contents or production data are required to report that comparison.
