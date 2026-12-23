"""Select only the explicit screenshots attached by StoreScreens."""
from pathlib import Path
import json
import re
import shutil
import struct
import sys

source = Path(sys.argv[1])
destination = Path(sys.argv[2])
destination.mkdir(parents=True, exist_ok=True)
manifest = json.loads((source / "manifest.json").read_text())
exported = set()
for test in manifest:
    for item in test.get("attachments", []):
        label = item.get("suggestedHumanReadableName", "")
        match = re.search(r"Daybreak-(\d\d-[a-z]+)", label)
        if not match:
            continue
        name = match.group(1)
        file = source / item["exportedFileName"]
        with file.open("rb") as handle:
            header = handle.read(26)
        if header[:8] != b"\x89PNG\r\n\x1a\n" or struct.unpack(">II", header[16:24]) != (1320, 2868):
            raise ValueError(f"Expected 1320 x 2868 PNG for {name}")
        shutil.copyfile(file, destination / f"{name}.png")
        exported.add(name)
        print(name, "PNG color type", header[25])
expected = {"01-missions","02-math","03-color","04-memory","05-sleep","06-routine","07-alarms"}
if expected != exported:
    print("Missing captures", expected - exported)
    print(json.dumps(manifest, indent=2)[:2500])
    sys.exit(1)
