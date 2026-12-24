#!/usr/bin/env bash
# Verify actual source classes with official runtime dependencies, not a game session.
set -euo pipefail
if [[ $# != 7 ]]; then
  echo 'Usage: Verify-Paper150Pair.sh <JDK25> <ASM core/tree classpath> <official b1352.jar> <Paper runtime classpath> <exact-551C.jar> <verified-paper150.jar> <new output directory>' >&2
  exit 2
fi
jdk="$(realpath "$1")"
asm="$2"
geyser="$(realpath "$3")"
paper="$4"
old="$(realpath "$5")"
fresh="$(realpath "$6")"
out="$7"
repo="$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")/.." && pwd)"
release="$repo/src/bedrock/release149"
check="$repo/src/test/paper/public-beta/SealPaper150PairChecks.java"
[[ "$(sha256sum -- "$geyser"|cut -d' ' -f1)" == '8f680aa87cd4fb4e8f8369584e32709610b0351cda5d094d71ec9f05a0c77829' ]]
[[ "$(sha256sum -- "$old"|cut -d' ' -f1)" == '551c944e68471263cc1f96385e280bb84215882bf347270d51914cee45c87310' ]]
mkdir -- "$out"
out="$(realpath "$out")"
mkdir -- "$out/site" "$out/classes"
cat > "$out/site/WearNative138.java" <<'JAVA'
package org.geysermc.geyser.session;
final class WearNative138 { static final String HIDE="dogbackpacks.wear138.hideVerified", FUSED_HIDE="dogbackpacks.wear143.fusedDedupeLocal"; }
JAVA
cat > "$out/site/MergedBedrockPack146.java" <<'JAVA'
package org.geysermc.geyser.session;
final class MergedBedrockPack146 { static final String PATH="fixture.unusedCommon"; }
JAVA
"$jdk/bin/javac" --release 25 -cp "$asm:$geyser:$paper" -d "$out/classes" \
   "$out/site/WearNative138.java" "$out/site/MergedBedrockPack146.java" \
   "$release/src/core/org/geysermc/geyser/session/BedrockRelease149.java" \
   "$release/src/extension-reference/cn/bigblackdog/backpacks/proof/PaperFused141.java" \
   "$release/tools/java/SealPaper150Pair.java" "$check"
"$jdk/bin/java" -Xverify:all -cp "$out/classes:$asm:$geyser:$paper" \
  SealPaper150PairChecks "$out/classes" "$old" "$fresh"
