#!/usr/bin/env python3
"""
Merges translation batches into the Arabic catalog.

    python3 tools/i18n/merge.py ORDER.json BATCH.tsv [BATCH.tsv ...]

ORDER.json is the list of keys written by `extract.py --dump`, in the order they were handed out
for translation. Each batch line is `index<TAB>translation`, where the index points into that
list, `\\n` stands for a line break, and a translation of `=` keeps the English (for names and
codes that read the same in both languages). Spaces at either end of the English key are copied
onto the translation, since they are what glues the pieces of a sentence together.
"""
import json
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
CATALOG = ROOT / "app/src/main/assets/i18n/ar.json"


def main():
    order = json.loads(Path(sys.argv[1]).read_text(encoding="utf-8"))
    catalog = json.loads(CATALOG.read_text(encoding="utf-8")) if CATALOG.exists() else {}
    added = 0
    for batch in sys.argv[2:]:
        for n, line in enumerate(Path(batch).read_text(encoding="utf-8").splitlines(), 1):
            if not line.strip():
                continue
            index, _, value = line.partition("\t")
            key = order[int(index)]
            value = key if value.strip() == "=" else value.replace("\\n", "\n").strip(" ")
            lead = key[: len(key) - len(key.lstrip(" "))]
            trail = key[len(key.rstrip(" ")):]
            catalog[key] = lead + value + trail
            added += 1
    CATALOG.parent.mkdir(parents=True, exist_ok=True)
    CATALOG.write_text(json.dumps(dict(sorted(catalog.items())), ensure_ascii=False, indent=1) + "\n", encoding="utf-8")
    print(f"{added} lines merged, {len(catalog)} in the catalog")


if __name__ == "__main__":
    main()
