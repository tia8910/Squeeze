#!/usr/bin/env python3
"""
Rewords app text in English and Arabic together.

    python3 tools/i18n/reword.py BATCH.tsv

Each line of the batch is: old English <TAB> new English <TAB> new Arabic.
The old English must appear as a whole string literal ("...") in the Kotlin sources; every
such literal is replaced, the new English gets the new Arabic in assets/i18n/ar.json, and the
old key is dropped once no source uses it. A new English of "-" removes nothing and only
retranslates the old key. Run tools/i18n/extract.py afterwards to confirm coverage.
"""
import json
import pathlib
import re
import sys

ROOT = pathlib.Path(__file__).resolve().parents[2]
CATALOG = ROOT / "app/src/main/assets/i18n/ar.json"
SOURCES = [p for d in ("app/src/main/java", "core/src/commonMain") for p in (ROOT / d).rglob("*.kt")]


def kotlin_literal(text: str) -> str:
    return '"' + text.replace("\\", "\\\\").replace('"', '\\"').replace("$", "\\$").replace("\n", "\\n") + '"'


def split_literal(text: str) -> re.Pattern:
    """The literal as code may write it: one string, or several joined with +."""
    body = kotlin_literal(text)[1:-1]
    # Escape sequences stay whole; a join may fall between any two of them.
    units = re.findall(r"\\.|.", body, re.S)
    joint = r'(?:"\s*\+\s*")?'
    return re.compile('"' + joint.join(re.escape(u) for u in units) + '"')


def main(batch: str) -> None:
    catalog = json.loads(CATALOG.read_text(encoding="utf-8"))
    texts = {p: p.read_text(encoding="utf-8") for p in SOURCES}
    missing = []
    for line in pathlib.Path(batch).read_text(encoding="utf-8").splitlines():
        if not line.strip() or line.startswith("#"):
            continue
        old, new, arabic = line.split("\t")
        if new == "-":
            catalog[old] = arabic
            continue
        old_lit, new_lit = kotlin_literal(old), kotlin_literal(new)
        hit = False
        for p, t in texts.items():
            if old_lit in t:
                texts[p] = t.replace(old_lit, new_lit)
                hit = True
        if not hit:
            pattern = split_literal(old)
            for p, t in texts.items():
                t2, n = pattern.subn(lambda _: new_lit, t)
                if n:
                    texts[p] = t2
                    hit = True
        if not hit:
            missing.append(old)
            continue
        catalog[new] = arabic
        if not any(old_lit in t or split_literal(old).search(t) for t in texts.values()):
            catalog.pop(old, None)
    for p, t in texts.items():
        if t != p.read_text(encoding="utf-8"):
            p.write_text(t, encoding="utf-8")
    CATALOG.write_text(json.dumps(catalog, ensure_ascii=False, indent=1) + "\n", encoding="utf-8")
    for m in missing:
        print("not found as a literal:", m)


if __name__ == "__main__":
    main(sys.argv[1])
