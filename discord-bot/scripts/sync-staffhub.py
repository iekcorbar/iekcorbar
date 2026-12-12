#!/usr/bin/env python3
"""Read-only export of StaffHub pages into the bot's STAFF knowledge folder.

This is deliberately a snapshot, not a live API connection: the bot never gets
StaffHub credentials and can never write to StaffHub. Secrets are filtered out
line by line, and the bot's staff output guard blocks internal terms as well.

Run on the VPS (ExecStartPre of the bot service); safe to run anywhere: if the
database is absent the script exits 0 with a warning.
"""
import html
import os
import re
import sqlite3
import sys

DB = os.environ.get("STAFFHUB_DB", "/opt/staffhub/data/staffhub.db")
HERE = os.path.dirname(os.path.abspath(__file__))
OUT = os.environ.get("STAFFHUB_OUT", os.path.join(HERE, "..", "knowledge", "staff", "staffhub-live.md"))

# Operational pages that are mostly credentials/deployment internals.
SKIP_PATTERNS = [
    re.compile(r"(?i)^(databases|server setup|oops|maintenance|deploy )"),
    re.compile(r"(?i)staffhub.{0,40}(usage|bacheca|how staff use)"),
    re.compile(r"(?i)^(gen-san|guida git)"),
]

REDACT = re.compile(
    r"\b(passwords?|tokens?|api[_-]?keys?|\.env|mysql|rcon|credentials?|claude\.md|"
    r"projectbord|te-deployen|site_command_queue|ssh|root@|bearer)\b",
    re.I,
)


LOCAL_PATHS = re.compile(r"(?:/home/[A-Za-z0-9_.-]+|/Users/[A-Za-z0-9_.-]+|[A-Za-z]:\\|~/)[^\s\"'`,;)]*")


def html_to_text(raw: str) -> str:
    text = re.sub(r"<(h[1-6])[^>]*>", "\n## ", raw, flags=re.I)
    text = re.sub(r"</(h[1-6]|p|div|li|tr)>", "\n", text, flags=re.I)
    text = re.sub(r"<li[^>]*>", "- ", text, flags=re.I)
    text = re.sub(r"<br\s*/?>", "\n", text, flags=re.I)
    text = re.sub(r"<[^>]+>", " ", text)
    text = html.unescape(text).replace("\xa0", " ")
    lines = []
    for line in text.splitlines():
        line = re.sub(r"[ \t]+", " ", line).strip()
        if not line or REDACT.search(line):
            continue
        lines.append(LOCAL_PATHS.sub("[local path]", line))
    return "\n".join(lines)


def main() -> int:
    if not os.path.exists(DB):
        print(f"[staffhub] no database at {DB}; keeping existing snapshot", file=sys.stderr)
        return 0
    try:
        con = sqlite3.connect(f"file:{DB}?mode=ro", uri=True, timeout=5)
    except sqlite3.Error as exc:
        print(f"[staffhub] cannot open database: {exc}", file=sys.stderr)
        return 0

    sections = []
    skipped = 0
    try:
        rows = con.execute(
            "SELECT n.name, p.html FROM pages p JOIN nodes n ON n.id = p.node "
            "WHERE n.type = 'page' ORDER BY n.name"
        ).fetchall()
    except sqlite3.Error as exc:
        print(f"[staffhub] cannot read pages: {exc}", file=sys.stderr)
        return 0
    finally:
        con.close()

    for name, raw in rows:
        if any(pattern.search(name or "") for pattern in SKIP_PATTERNS):
            skipped += 1
            continue
        if len(REDACT.findall(raw or "")) > 2:
            # Page is mostly operational secrets; don't put it in any prompt.
            skipped += 1
            continue
        body = html_to_text(raw or "")
        if not body:
            continue
        sections.append(f"## StaffHub: {name}\n{body[:5000]}")

    os.makedirs(os.path.dirname(OUT), exist_ok=True)
    header = (
        "# StaffHub pages (staff only)\n\n"
        "Read-only snapshot of the staff knowledge base. Use it for staff questions "
        "about procedures and plugins. Never quote credentials or operational secrets.\n\n"
    )
    with open(OUT, "w", encoding="utf-8") as fh:
        fh.write(header + "\n\n".join(sections) + "\n")
    print(f"[staffhub] exported {len(sections)} pages ({skipped} skipped) to {OUT}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
