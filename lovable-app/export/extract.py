#!/usr/bin/env python3
"""Reconstruct the exported Lovable text-source snapshot into ./lovable-app."""
from pathlib import Path
import json

root = Path(__file__).resolve().parents[2]
export_dir = root / "lovable-app" / "export"
destination = root / "lovable-app"
total = 0
for bundle_path in sorted(export_dir.glob("bundle-*.json")):
    data = json.loads(bundle_path.read_text(encoding="utf-8"))
    for rel, content in data["files"].items():
        target = destination / rel
        target.parent.mkdir(parents=True, exist_ok=True)
        target.write_text(content, encoding="utf-8")
        total += 1
print(f"Extracted {total} source files to {destination}")
print("Missing binary images/favicon and .env are intentionally not reconstructed.")
