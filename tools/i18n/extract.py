#!/usr/bin/env python3
"""
Finds every user-facing English string in the app and the core library, and checks that the
Arabic catalog covers it.

    python3 tools/i18n/extract.py            # coverage report, exit 1 if anything is missing
    python3 tools/i18n/extract.py --keys     # print the keys still missing a translation, as JSON
    python3 tools/i18n/extract.py --dump F   # write every key with the files it appears in to F

A key is the string as the screen shows it, with each Kotlin template expression replaced by a
numbered slot: "Last week: $days training days." becomes "Last week: {0} training days.". The app
matches what it is about to draw against these keys at run time (see Translator.kt), so the same
rule lives in both places.

Strings that are not text for people (routes, preference keys, SQL, animation labels, log tags,
file names) are left out by the rules below. When a string is wrongly left in, add it to
IGNORE in this file; when one is wrongly left out, the screen shows English, which the coverage
check cannot see, so the rules lean toward keeping.
"""
import json
import re
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
SOURCES = [ROOT / "app/src/main/java", ROOT / "core/src/commonMain/kotlin"]
CATALOG = ROOT / "app/src/main/assets/i18n/ar.json"

# Lines whose strings are never shown to people.
SKIP_LINE = re.compile(
    r"^\s*(import|package)\b|@Query|execSQL|Log\.[dewiv]\(|getSharedPreferences|"
    # An animation's name starts in lower case; a field's label starts with a capital.
    r"\blabel\s*=\s*\"[a-z]|const val [A-Z_]*(KEY|PREFS|ACTION|ROUTE|TAG|DIRECTORY|ALIAS|TRANSFORMATION|ID)\b|"
    r"\bKEY_[A-Z_]*\s*=|setAction\(|putExtra\(|getStringExtra|composable\(|navigate\(|"
    r"Regex\(|\.toRegex\(|contentType|mimeType|setType\(|\.task\"|SimpleDateFormat|ofPattern\(|"
    r"@Suppress|getIdentifier|createNotificationChannel|NotificationChannel\("
)

# Generated lookup tables whose strings are keys, never shown to people.
SKIP_FILES = {"DemoFrames.kt"}

# Single strings that look like words but are identifiers or data.
IGNORE = {
    "AndroidKeyStore", "AES/GCM/NoPadding", "SHA-256", "UTF-8", "Unknown", "NaN", "SkiErg", "EN",
}

def strings_in(line: str):
    """
    Each string literal on a line, with any ${...} inside it kept whole, quotes and all, so
    "${names.joinToString(", ")} done" is one literal and not three.
    """
    i, n = 0, len(line)
    while i < n:
        if line[i] != '"' or line.startswith('"""', i):
            i += 1
            continue
        j = i + 1
        while j < n and line[j] != '"':
            if line[j] == "\\":
                j += 2
            elif line.startswith("${", j):
                depth, j = 1, j + 2
                while j < n and depth:
                    if line[j] == '"':
                        # A string inside the expression: skip to its end.
                        j += 1
                        while j < n and line[j] != '"':
                            j += 2 if line[j] == "\\" else 1
                    elif line[j] == "{":
                        depth += 1
                    elif line[j] == "}":
                        depth -= 1
                    j += 1
            else:
                j += 1
        literal = line[i + 1:j]
        yield literal
        # Strings inside a ${...}, like the two sides of an if, are shown on their own.
        for m in re.finditer(r"\$\{", literal):
            depth, k = 1, m.end()
            while k < len(literal) and depth:
                depth += {"{": 1, "}": -1}.get(literal[k], 0)
                k += 1
            yield from strings_in(literal[m.end():k - 1])
        i = j + 1


def strip_comments(src: str) -> str:
    """Blanks out comments, keeping string literals and line numbers intact."""
    out = []
    i, n = 0, len(src)
    while i < n:
        c = src[i]
        if src.startswith("//", i):
            j = src.find("\n", i)
            j = n if j < 0 else j
            i = j
        elif src.startswith("/*", i):
            j = src.find("*/", i + 2)
            j = n if j < 0 else j + 2
            out.append("\n" * src.count("\n", i, j))
            i = j
        elif src.startswith('"""', i):
            j = src.find('"""', i + 3)
            j = n if j < 0 else j + 3
            out.append(src[i:j])
            i = j
        elif c == '"':
            j = i + 1
            while j < n and src[j] != '"' and src[j] != "\n":
                j += 2 if src[j] == "\\" else 1
            out.append(src[i:j + 1])
            i = j + 1
        elif c == "'":
            # A char literal, which may hold a double quote.
            j = src.find("'", i + 1 if src[i + 1:i + 2] != "\\" else i + 3)
            j = i + 1 if j < 0 else j + 1
            out.append(src[i:j])
            i = j
        else:
            out.append(c)
            i += 1
    return "".join(out)


# A simple expression glued to a string with +: a name, a property chain or a no-argument call.
EXPR = r"[A-Za-z_][\w.]*(?:\(\))?(?:\.[A-Za-z_]\w*(?:\(\))?)*"


def join_concatenations(src: str) -> str:
    """
    Folds strings glued together with + into one literal, the way the screen shows them:
    "Backs up automatically · last backup " + date becomes "Backs up automatically · last backup ${date}",
    and a sentence split over two lines with + becomes one string.
    """
    prev = None
    while prev != src:
        prev = src
        # "a" + "b", on one line or across a line break.
        src = re.sub(r'(?<!\\)"[ \t]*\+[ \t]*\n?[ \t]*"', "", src)
        # "a" + name + "b"
        src = re.sub(r'(?<!\\)"[ \t]*\+[ \t]*(' + EXPR + r')[ \t]*\+[ \t]*\n?[ \t]*"', r"${\1}", src)
        # "a" + name, at the end of the expression.
        src = re.sub(r'(?<!\\)"[ \t]*\+[ \t]*(' + EXPR + r')(?=[ \t]*[,)\n}])', r'${\1}"', src)
        # name + "a", at the start of the expression.
        src = re.sub(r'(?<=[=(,\s])(' + EXPR + r')[ \t]*\+[ \t]*"', r'"${\1}', src)
    return src


# A printf conversion in a string passed to format(): "%.1f", "%,d", "%+.1f%%".
PRINTF = re.compile(r"%[-+,0#]*\d*(?:\.\d+)?[dfsxeg]")


def to_key(literal: str) -> str:
    """Kotlin template expressions and printf conversions become numbered slots."""
    parts, slot, i = [], 0, 0
    while i < len(literal):
        m = PRINTF.match(literal, i) if literal[i] == "%" else None
        if literal.startswith("%%", i):
            parts.append("%")
            i += 2
        elif m:
            parts.append("{%d}" % slot)
            slot += 1
            i = m.end()
        elif literal.startswith("${", i):
            depth, j = 1, i + 2
            while j < len(literal) and depth:
                depth += {"{": 1, "}": -1}.get(literal[j], 0)
                j += 1
            parts.append("{%d}" % slot)
            slot += 1
            i = j
        elif literal[i] == "$" and i + 1 < len(literal) and (literal[i + 1].isalpha() or literal[i + 1] == "_"):
            j = i + 1
            while j < len(literal) and (literal[j].isalnum() or literal[j] == "_"):
                j += 1
            parts.append("{%d}" % slot)
            slot += 1
            i = j
        elif literal[i] == "\\" and i + 1 < len(literal):
            parts.append({"n": "\n", "r": "\r", "t": "\t", '"': '"', "\\": "\\", "$": "$", "'": "'"}.get(literal[i + 1], literal[i + 1]))
            i += 2
        else:
            parts.append(literal[i])
            i += 1
    return "".join(parts)


def is_text(key: str) -> bool:
    if key in IGNORE:
        return False
    bare = re.sub(r"\{\d+\}", "", key)
    words = re.findall(r"[A-Za-z]{2,}", bare)
    if not words:
        return False
    if re.fullmatch(r"[a-z0-9_.\-/:]+", bare):          # routes, keys, file names
        return False
    if re.fullmatch(r"[a-z]+[A-Z][A-Za-z]*", bare):  # camelCase identifiers
        return False
    if re.fullmatch(r"[A-Z0-9_]+", bare) and "_" in bare:  # CONSTANT_NAMES
        return False
    if bare.startswith(("http", "com.", "android.", "content:", "market:", "mailto:")):
        return False
    if re.search(r"\b(CREATE|INTEGER|TEXT NOT NULL|PRIMARY KEY|INDEX|SELECT|NOT NULL)\b", bare):  # SQL
        return False
    if re.search(r"Content-Type|multipart/|uploadType|alt=media|appDataFolder|X-HTTP|^Bearer |^Authorization$|^name = '", bare):
        return False
    return True


# Words is_text() takes for code (a unit, a lone lower case word) that the app does show. They are
# listed here so a rewritten catalog that loses one is caught.
SHORT_WORDS = (
    "g", "kg", "KG", "cm", "km", "kcal", "min", "{0} g", "{0} kg", "{0} cm", "{0} s", "{0} h", "{0} kcal", "reps", "sets", "seconds", "SECONDS",
    "days", "weeks", "degrees", "to", "then", "last", "protein", "check-ins", "symmetry", "posture", "shoulder/hip", "exercise", "exercises", "L", "µg", "{0} µg", "{0} days",
    # Joined in code: what a food brings (PickGuide.kt), and what a stretch goes with (Flexibility.kt).
    "{0} g of protein in 100 g, with {1}.", "Protein, with {0}.", "Keeps you full, with {0}.", "Energy for training, with {0}.", "Healthy fat, with {0}.",
    "lifting", "yoga", "run", "ride", "swim", "game", "climb", "match", "boxing or martial arts",
    # Who a deep stretch is for (Flexibility.kt).
    "lifters", "yogis", "runners", "riders", "swimmers", "fighters", "players", "climbers",
)


def extract():
    keys = {k: {"tools/i18n/extract.py:SHORT_WORDS"} for k in SHORT_WORDS}
    for base in SOURCES:
        for path in sorted(base.rglob("*.kt")):
            if path.name in SKIP_FILES:
                continue
            src = join_concatenations(strip_comments(path.read_text(encoding="utf-8")))
            for lineno, line in enumerate(src.splitlines(), 1):
                if SKIP_LINE.search(line):
                    continue
                for literal in strings_in(line):
                    key = to_key(literal)
                    # One word in capitals is a heading on a screen, and a code anywhere else.
                    if re.fullmatch(r"[A-Z]+", key) and "/ui/" not in str(path):
                        continue
                    if is_text(key):
                        keys.setdefault(key, set()).add(f"{path.relative_to(ROOT)}:{lineno}")
    return keys


def main():
    keys = extract()
    catalog = json.loads(CATALOG.read_text(encoding="utf-8")) if CATALOG.exists() else {}
    missing = sorted(k for k in keys if k not in catalog)
    if "--dump" in sys.argv:
        out = Path(sys.argv[sys.argv.index("--dump") + 1])
        out.write_text(json.dumps({k: sorted(v) for k, v in sorted(keys.items())}, ensure_ascii=False, indent=1), encoding="utf-8")
    if "--keys" in sys.argv:
        print(json.dumps(missing, ensure_ascii=False, indent=1))
        return
    # Slots must match: a translation may reorder {0} and {1}, never drop or invent one.
    bad = [k for k, v in catalog.items() if sorted(re.findall(r"\{\d+\}", k)) != sorted(re.findall(r"\{\d+\}", v))]
    print(f"{len(keys)} strings, {len(keys) - len(missing)} translated, {len(missing)} missing, {len(bad)} with mismatched slots")
    for k in bad[:20]:
        print("  slots differ:", k)
    for k in missing[:20]:
        print("  missing:", k, "  ", sorted(keys[k])[0])
    # CI runs --strict: the app ships in Arabic, so a missing line fails there. Here it is a warning.
    if missing and "--strict" not in sys.argv:
        print(f"::warning::{len(missing)} strings have no Arabic yet")
    sys.exit(1 if bad or (missing and "--strict" in sys.argv) else 0)


if __name__ == "__main__":
    main()
