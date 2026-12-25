#!/usr/bin/env bash
# Sources and offline evidence only. Do not run this on a production host.
set -euo pipefail
if [[ $# != 5 ]]; then
  echo 'Usage: Verify-Paper150.sh <JDK25 home> <exact-551C.jar> <ASM core/tree classpath> <patched Paper runtime classpath> <new output dir>' >&2
  exit 2
fi
jdk="$(realpath "$1")"
base="$(realpath "$2")"
asm="$3"
paper="$4"
out="$5"
repo="$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")/.." && pwd)"
[[ "$("$jdk/bin/javac" -version 2>&1)" == 'javac 25.'* ]]
[[ "$(sha256sum -- "$base" | cut -d' ' -f1)" == '551c944e68471263cc1f96385e280bb84215882bf347270d51914cee45c87310' ]]
mkdir -- "$out"
out="$(realpath "$out")"
mkdir -- "$out/tool" "$out/classes" "$out/tests" "$out/fixture-only"
pkg="$repo/src/paper/cn/bigblackdog/backpacks/integration"
"$jdk/bin/javac" --release 25 -cp "$asm" -d "$out/tool" "$repo/tools/TrimPaper150.java"
"$jdk/bin/javac" --release 25 -cp "$base:$paper" -d "$out/classes" "$pkg/GroundHopper65Native.java" "$pkg/HandWear150.java" "$pkg/WearSlot151.java" "$pkg/EssentialsHat151.java" "$pkg/../menu/PortableWorkbench151.java"
"$jdk/bin/java" -Xverify:all -cp "$out/tool:$asm" TrimPaper150 "$base" "$out/classes" "$repo/src/paper/config.yml" "$out/paper150-offline.jar"
"$jdk/bin/javac" --release 25 -cp "$out/paper150-offline.jar:$paper" -d "$out/tests"   "$repo/src/test/paper/public-beta/TrimPaper150Checks.java"
cd "$out/fixture-only"
tester='cn.bigblackdog.backpacks.integration.TrimPaper150Checks'
"$jdk/bin/java" -Xverify:all -cp "$out/tests:$base:$paper" "$tester" baseline
"$jdk/bin/java" -Xverify:all -cp "$out/tests:$out/paper150-offline.jar:$paper" "$tester" candidate
"$jdk/bin/javac" --release 25 -cp "$out/tool:$asm" -d "$out/tests" "$repo/src/test/paper/public-beta/PaperDistribution150Checks.java"
"$jdk/bin/java" -Xverify:all -cp "$out/tests:$out/tool:$asm" PaperDistribution150Checks "$base" "$out/paper150-offline.jar"
"$jdk/bin/javac" --release 25 -cp "$out/paper150-offline.jar" -d "$out/tests" "$repo/src/test/paper/public-beta/PlacementScope150Checks.java"
"$jdk/bin/java" -Xverify:all -cp "$out/tests:$out/paper150-offline.jar" cn.bigblackdog.backpacks.integration.PlacementScope150Checks
sha256sum "$out/paper150-offline.jar"
