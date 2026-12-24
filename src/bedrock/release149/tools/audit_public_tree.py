#!/usr/bin/env python3
"""Fail on binary, accidental identifier literals, or a dangling resource placeholder."""
import json
import re
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
files = sorted(p for p in ROOT.rglob("*") if p.is_file())
bad_file = re.compile(r"(?i)\.(jar|class|zip|mcpack|cedata|bin|exe|dll|pem|key|sqlite|log|pyc)$")
markers = {
    "Uuid": r"(?i)(?<![0-9a-f])[0-9a-f]{8}-(?:[0-9a-f]{4}-){3}[0-9a-f]{12}(?![0-9a-f])",
    "IPv4": r"(?<![\w.])\d{1,3}(?:\.\d{1,3}){3}(?![\w.])",
    "machine path": r"(?im)(?<![\w])(?:[c-z]:[\\/]|/(?:home|tmp|opt)/|/Users/)",
    "secret block": r"\bBEGIN [A-Z ]*(?:PRIVATE KEY|CERTIFICATE)\b",
    "identity-like numeric literal": r'(?<![\da-f])["\x27][1-9]\d{11,19}["\x27]',
}
keys = set(json.loads((ROOT / "artifact-ids.example.json").read_text(encoding="utf-8-sig")))
used = set()
for path in files:
    relative = path.relative_to(ROOT)
    if bad_file.search(str(relative)) or path.is_symlink():
        raise SystemExit(f"Forbidden deliverable: {relative}")
    try:
        source = path.read_text(encoding="utf-8-sig")
    except UnicodeError as err:
        raise SystemExit(f"Nontext file: {relative}") from err
    if "\x00" in source:
        raise SystemExit(f"Binary marker: {relative}")
    # This scanner contains policy examples, not runtime values.
    if path.name != "audit_public_tree.py":
        for k, pattern in markers.items():
            if re.search(pattern, source):
                raise SystemExit(f"Unredacted {k}: {relative}")
    if path.name.endswith(".java.in"):
        used.update(re.findall(r"@@(ASSET_\d{3})@@", source))
    elif path.suffix == ".java" and "@@ASSET_" in source:
        raise SystemExit(f"Unlabeled Java template: {relative}")
if used != keys:
    raise SystemExit("Template key list does not match source uses")
print(f"PUBLIC_SOURCE_TREE_OK files={len(files)} resource_id_placeholders={len(keys)}")
