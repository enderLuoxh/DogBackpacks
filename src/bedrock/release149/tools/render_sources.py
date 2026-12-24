#!/usr/bin/env python3
"""Materialize audited resource-identifier templates, never generate runtime assets."""
import argparse
import json
import re
from pathlib import Path
from uuid import UUID

TOKEN = re.compile(r"@@(ASSET_\d{3})@@")
ROOT = Path(__file__).resolve().parents[1]

def main():
    p = argparse.ArgumentParser()
    p.add_argument("--ids", type=Path, required=True)
    p.add_argument("--out", type=Path, required=True)
    a = p.parse_args()
    out = a.out.resolve()
    if out.exists() or out.is_relative_to(ROOT):
        raise SystemExit("Choose a new output directory outside this source tree.")
    allowed = set(json.loads((ROOT / "artifact-ids.example.json").read_text(encoding="utf-8-sig")))
    raw = json.loads(a.ids.read_text(encoding="utf-8-sig"))
    if not isinstance(raw, dict) or set(raw) != allowed:
        raise SystemExit("ID file must have precisely the published keys; see artifact-id-usage.json.")
    try:
        values = {k: str(UUID(v)) for k, v in raw.items() if isinstance(v, str)}
    except (ValueError, AttributeError) as e:
        raise SystemExit("The private ID map contains an invalid UUID.") from e
    if set(values) != allowed or len(set(values.values())) != len(values):
        raise SystemExit("Fill each distinct asset ID before generating code.")
    planned = {}
    for directory in ("src", "tests"):
        for f in (ROOT / directory).rglob("*"):
            if not f.is_file() or not f.name.endswith((".java", ".java.in")):
                continue
            name = f.relative_to(ROOT)
            if name.suffix == ".in":
                name = name.with_suffix("")
            if name in planned:
                raise SystemExit("Duplicate materialized source name.")
            planned[name] = TOKEN.sub(lambda m: values[m.group(1)], f.read_text(encoding="utf-8-sig"))
    out.mkdir(parents=True, exist_ok=False)
    for name, text in planned.items():
        target = out / name
        target.parent.mkdir(parents=True, exist_ok=True)
        target.write_text(text, encoding="utf-8", newline="\n")
    print(f"Prepared {len(planned)} Java source files in the separate output directory.")

if __name__ == "__main__":
    main()
