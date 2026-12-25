# SupportBlast158: experimental offline review only

`Verify-SupportBlast158.ps1` rebuilds two candidate JARs with JDK 25, exact 551C and F04A Paper plugin inputs, Paper 26.3 build 273 runtime/libraries, matching CraftEngine 26.11, and ASM Core/Tree 9.11.1. Run on Windows in a writable NTFS temporary directory with atomic rename support. Pass paths explicitly with `-JavaHome`, `-PaperHome`, `-Baseline`, `-F04A` and `-CraftEngine`. `-PaperHome` may be an isolated dependency directory containing the verified Paperclip JAR and its extracted runtime/libraries; no live server is needed. The script verifies those dependencies and writes only to a unique temporary directory. It never starts a Minecraft server, installs anything, modifies either input or touches a world.

Expected fresh output: two runs of `SUPPORT_BLAST157_EVENTS checks=20`, followed by label-specific parity:

| Plugin input | Expected offline candidate SHA256 |
| --- | --- |
| 551C944E68471263CC1F96385E280BB84215882BF347270D51914CEE45C87310 | E15511A6AF47D97738B5012354F81CF66563CA233FF9ECFF13426EAFA1E6B880 |
| F04A0C556B17B7BE84889870590EDD700D1B8DE1432EE4BB665F226BCE8438DD | BEED06809261893A55AB11023A5FBB283D7CDEE32D823F5DC7758FA089692632 |

Changed JAR entries: `OriginalGroundEvents56.class` and new `SupportBlast157.class`, `SupportBlast157$Key.class`, `SupportBlast157$View.class`. Source class/tool names retain 157; the sealed positive-stage revision and output use 158. Ordinary hand-break method and all other archived classes/resources are unchanged. The whole-plugin hash changed, so **the existing pinned Geyser bridge pair does not accept this JAR**. No re-seal or deployment is made here.

Scope: attributed TNT with a real nearby permitted player, a support-only blast entry, and enabled original support drop. Anonymous blasts and direct+support/carrier hits still use the preexisting protection. Existing WAL plus accepted scheduling, held-site fence and exact anchored PDC are positive requirements before letting native support destruction proceed. Other listeners retain original blast veto, list, and yield authority; a late veto cannot advance the existing settlement; normal in-game drop callbacks remain authoritative.

The fixture verifies an actual Paper event type and a real nonempty callback with a positive disk-backed SupportDrop63 STAGED row, no-op/wrong proof denials, late veto, no manual event dispatch, and linear unrelated-list behavior. It invokes the exact transformed host on an **empty** list solely to verify private lambda linkage. It does **not** run a real CraftWorld with a populated CraftEngine carrier, Residence or other installed plugins, a full explosion-to-item-to-pickup path, hard-crash test, or Bedrock pairing. Treat artifacts as offline evidence only.
