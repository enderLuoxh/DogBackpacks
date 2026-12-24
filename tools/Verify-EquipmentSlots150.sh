#!/usr/bin/env bash
set -euo pipefail
if [[ $# != 4 ]]; then
  echo 'Usage: Verify-EquipmentSlots150.sh <JDK25 home> <official b1352.jar> <ASM core/tree classpath> <new output directory>' >&2
  exit 2
fi
jdk="$(realpath "$1")"
geyser="$(realpath "$2")"
asm="$3"
out="$4"
repo="$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")/.." && pwd)"
[[ "$(sha256sum -- "$geyser"|cut -d' ' -f1)" == '8f680aa87cd4fb4e8f8369584e32709610b0351cda5d094d71ec9f05a0c77829' ]]
mkdir -- "$out"
out="$(realpath "$out")"
"$jdk/bin/javac" --release 25 -cp "$geyser:$asm" -d "$out" "$repo/src/test/paper/public-beta/EquipmentSlot150Checks.java"
"$jdk/bin/java" -Xverify:all -cp "$out:$geyser:$asm" EquipmentSlot150Checks
