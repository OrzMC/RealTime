#!/usr/bin/env python3
"""Single parser for docs/operations/platform-listings.md.

Both platform sync scripts, the platform audit and the offline distribution
check read the canonical summary/body through this helper so there is exactly
one interpretation of the source of truth.
"""
from __future__ import annotations

import json
import re
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
DEFAULT_DOC = ROOT / "docs" / "operations" / "platform-listings.md"

SUMMARY_RE = re.compile(
    r"<!--\s*platform-summary:start\s*-->\s*\n(.*?)\n\s*<!--\s*platform-summary:end\s*-->",
    re.S,
)
BODY_RE = re.compile(
    r"<!--\s*platform-body:start\s*-->\s*\n(.*?)\n\s*<!--\s*platform-body:end\s*-->",
    re.S,
)
VERB_RE = re.compile(
    r'const val (?:CREATE|BOARD|ON|OFF|PLACE|REMOVE|STATUS|CLEANUP|UPDATE|HELP|RELOAD)\b[^=]*=\s*"([^"]+)"'
)


def load(doc_path: Path) -> tuple[str, str]:
    text = doc_path.read_text(encoding="utf-8")
    summary_match = SUMMARY_RE.search(text)
    body_match = BODY_RE.search(text)
    if not summary_match or not body_match:
        raise SystemExit(
            f"{doc_path}: missing canonical markers "
            "(platform-summary:start/end and platform-body:start/end)"
        )
    summary = summary_match.group(1).strip()
    body = body_match.group(1).strip("\n")
    if not summary:
        raise SystemExit(f"{doc_path}: canonical summary is empty")
    if not body:
        raise SystemExit(f"{doc_path}: canonical body is empty")
    if "\n" in summary:
        raise SystemExit(f"{doc_path}: canonical summary must be a single line")
    return summary, body


def main(argv: list[str]) -> int:
    if len(argv) < 2:
        print(
            "usage: platform-listing.py summary|body|json [doc] | "
            "check-commands <CommandSyntax.kt> [doc]",
            file=sys.stderr,
        )
        return 2
    mode = argv[1]
    if mode == "check-commands":
        if len(argv) < 3:
            print("check-commands needs the CommandSyntax.kt path", file=sys.stderr)
            return 2
        source = Path(argv[2]).read_text(encoding="utf-8")
        doc = Path(argv[3]) if len(argv) > 3 else DEFAULT_DOC
        summary, body = load(doc)
        verbs = VERB_RE.findall(source)
        if not verbs:
            print("could not read any command verbs from CommandSyntax.kt", file=sys.stderr)
            return 1
        missing = [verb for verb in verbs if f"/rtime {verb}" not in body]
        if missing:
            print(
                "platform listing body is missing command reference(s): "
                + ", ".join(f"/rtime {v}" for v in missing),
                file=sys.stderr,
            )
            return 1
        print(
            f"platform listing ok: summary={len(summary)} chars, body={len(body)} chars, "
            f"commands={len(verbs)}"
        )
        return 0

    doc = Path(argv[2]) if len(argv) > 2 else DEFAULT_DOC
    summary, body = load(doc)
    if mode == "summary":
        print(summary)
    elif mode == "body":
        sys.stdout.write(body + "\n")
    elif mode == "json":
        print(json.dumps({"summary": summary, "body": body}))
    else:
        print(f"unknown mode: {mode}", file=sys.stderr)
        return 2
    return 0


if __name__ == "__main__":
    raise SystemExit(main(sys.argv))
