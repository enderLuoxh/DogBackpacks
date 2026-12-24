#!/usr/bin/env python3
"""Rebuild a sealed candidate if all authorized local inputs are present."""
import argparse
import hashlib
import json
import os
import shutil
import subprocess
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]

def digest(path):
    with path.open("rb") as file:
        return hashlib.file_digest(file, "sha256").hexdigest().upper()

def main():
    p = argparse.ArgumentParser()
    for arg in ("old", "new", "donor", "asm", "asm-tree", "out"):
        p.add_argument("--" + arg, type=Path, required=True)
    a = p.parse_args()
    out = a.out.resolve()
    if out.exists() or out.is_relative_to(ROOT):
        raise SystemExit("Choose a new output directory separate from this source tree and the live installation.")
    pins = json.loads((ROOT / "artifact-inputs.json").read_text(encoding="utf-8-sig"))["sha256"]
    for f, key in ((a.old, "official_geyser_b1344"), (a.new, "official_geyser_b1352"), (a.donor, "release149_b1344_donor")):
        if not f.is_file() or digest(f) != pins[key]:
            raise SystemExit("Wrong or missing exact licensed input: " + key)
    for asm in (a.asm, a.asm_tree):
        if not asm.is_file():
            raise SystemExit("Local ASM 9.11.1 core/tree are required.")
    java_home = os.environ.get("JAVA_HOME")
    def cmd(name):
        if not java_home:
            return shutil.which(name) or name
        return str(Path(java_home) / "bin" / (name + (".exe" if os.name == "nt" else "")))
    out.mkdir(parents=True, exist_ok=False)
    out_classes = out / "build-tools"
    out_classes.mkdir()
    java_cp = os.pathsep.join(map(str, (a.asm.resolve(), a.asm_tree.resolve())))
    tools = ROOT / "tools" / "java"
    def run(args):
        subprocess.run([str(x) for x in args], check=True)
    run([cmd("javac"), "-encoding", "UTF-8", "-cp", java_cp, "-d", out_classes, tools/"RebaseRelease149.java", tools/"SealB1352SetSlot.java"])
    cp = os.pathsep.join((str(out_classes), java_cp))
    slot = out / "b1352-rebased-slot.class"
    run([cmd("java"), "-cp", cp, "SealB1352SetSlot", a.new.resolve(), a.donor.resolve(), slot])
    target = out / "Geyser-DogBackpacks-Release149-b1352-CANDIDATE.jar"
    run([cmd("java"), "-cp", cp, "RebaseRelease149", a.old.resolve(), a.new.resolve(), a.donor.resolve(), target, slot])
    result = digest(target)
    print("JAR SHA256:", result)
    if result != pins["release149_b1352_verified_reference"]:
        raise SystemExit("Output does not reproduce the recorded reference; retain only for inspection, do not deploy.")

if __name__ == "__main__":
    main()
