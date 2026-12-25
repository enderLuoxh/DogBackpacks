# Bedrock Creative backpack swap, offline candidate 153

## Confirmed behavior

On the exact b1352 undyed-preview Geyser base, a normal Creative swap of two separately identified ordinary backpacks of the same tier can leave both Bedrock slots using the same stack-network ID. The two backpack identities remain separate in the Java writes; this is not a finding that Paper persistently copies either item. The bridge's two setters normally preserve each slot's ID when the Bedrock item definition stays the same. The Creative swap passed the original mutable stack objects to those setters, so the first mutation could overwrite the second setter's old ID.

The fix takes local copies of both operands before either setter runs. It applies only to the three existing Creative swap operand forms (slot/slot and both cursor directions), when both are single ordinary format-3 same-carrier DogBackpacks with distinct valid instance IDs, established distinct stack IDs and no native bundle payload. That marker is only a scope check, not proof of authority. No inventory write, release gate, permission, game mode, ordering, existing packet count, UUID, asset, resource, or server storage rule is replaced. The candidate neither migrates already mis-slotted items nor tries to repair stale IDs in a connected session in place.

## Exact offline reproduction

Run `tools/Verify-CreativeSwap153.ps1` with JDK 25, a fresh output path and the externally provided pinned release packages, the patched Paper 26.3 b273 binary/library classpath and Geyser/ASM runtime classpaths. Nothing is downloaded, no Minecraft or Geyser server is launched, and no actual world or player inventory is read. All data and packets come from detached synthetic fixtures. The release149 build input is deliberately the exact existing `E886...` offline base only; this is not a patch installer for arbitrary upstream or production JARs.

```powershell
.\tools\Verify-CreativeSwap153.ps1 -JavaHome $Jdk25 -GeyserBaseJar $GeyserE886 `
  -GeyserRuntimeClasspath $GeyserRuntimeClasspath -AsmClasspath $AsmClasspath `
  -PatchedPaperJar $PaperB273 -PaperRuntimeClasspath $PaperRuntimeClasspath `
  -PaperCandidateJar $PaperF04A -FusionCandidateJar $FusionF7BA `
  -OldPaperJar $Paper551C -OldFusionJar $Fusion632C -CeExtensionJar $CraftEngineBridge `
  -CeData $CraftEngineData -CommonPack $BedrockCommon -Output $FreshOfflineOutput
```

The runner verifies exact input digests, reconstructs a single offline Geyser JAR and checks every archive entry; it changes only `PlayerInventoryTranslator.class`, adds one Java 21 helper, and compares the removed additions against the original normalized translator. The instruction inserter pins both the whole original JAR and original class, checks all three semantic anchors, and fails closed if any preimage differs. The detached Paper process produces 12 minimal synthetic ordinary backpacks using the exact F04A plugin/native b273 wire serializer. MCProtocolLib decodes those stacks for the b1352 protocol 2259 input fixture.

| Case (all six tiers) | Original alias count | Candidate alias count |
| --- | ---: | ---: |
| Creative hotbar/chest | 6 | 0 |
| Creative chest/offhand | 6 | 0 |
| Creative chest/cursor, both directions | 12 | 0 |

The Creative test also checks the response entries, one Java equipment write for cursor cases and two for ordinary slot/slot, and separate identities in final values. Direct writes are not newly made atomic: during an ordinary sequential Creative operation the first Java write can precede the second; the candidate does not change that behavior. The equivalent separate Survival input cases are checked unchanged. An unrelated vanilla Creative chestplate swap yields identical ordering, slot IDs and contents. Detached Paper native quick move, cursor place, independent hands, and taking an already-present ordinary pack out of a legacy helmet slot are also checked; if inventory is full, the original item stays unchanged. No production cleanup is proposed.

Offline rollback was checked by selecting the unchanged E886 base again after candidate verification, using the same Paper-generated stacks. It reproduced the old ID pattern while both paired artifacts kept their original hashes. This is a classpath check, not a live rollback or a deployment instruction.

The actual bridge manifest gate still accepts the exact F04A/F7BA Paper/Fusion pair with the same CE extension, CEDATA and Common pack. The real F7BA witness checks F04A classes; old mismatching Paper/Fusion packages are rejected. This verifies the archive dependency gate, not a real client pack ACK or Bedrock rendering. The original screenshot (matching head/chest/offhand icons) is still unconfirmed as the same phenomenon; real client UI acceptance is separate from this regression.
