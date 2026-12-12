#!/usr/bin/env python3
"""Refresh the PUBLIC knowledge from the live website wiki API.

No credentials: /api/wiki is public. Anything that looks like a secret is
still dropped before the text reaches the bot.
"""
import json
import os
import re
import sys
import urllib.request

HERE = os.path.dirname(os.path.abspath(__file__))
BOT = os.path.dirname(HERE)
URL = os.environ.get("IEKCORBAR_WIKI_URL", "https://iekcorbar.com/api/wiki")
OUT = os.environ.get("PUBLIC_OUT", os.path.join(BOT, "knowledge", "public", "wiki-live.md"))
TIMEOUT = 30
CHUNK_CHARS = 4000

DROP = [
    re.compile(r"(?i)\b(password|token|api[_-]?key|private[_-]?key)\s*[:=]\s*\S+"),
    re.compile(r"(?i)begin (rsa|openssh|ec|dsa) private key"),
    re.compile(r"\b\d{1,3}(\.\d{1,3}){3}\b"),
]


LOCAL_PATHS = re.compile(r"(?:/home/[A-Za-z0-9_.-]+|/Users/[A-Za-z0-9_.-]+|[A-Za-z]:\\|~/)[^\s\"'`,;)]*")


def chunks(text):
    current, size = [], 0
    for line in text.splitlines():
        if any(p.search(line) for p in DROP):
            continue
        line = LOCAL_PATHS.sub("[local path]", line)
        if size + len(line) > CHUNK_CHARS and current:
            yield "\n".join(current)
            current, size = [], 0
        current.append(line)
        size += len(line) + 1
    if current:
        yield "\n".join(current)


def main() -> int:
    try:
        with urllib.request.urlopen(URL, timeout=TIMEOUT) as resp:
            data = json.load(resp)
    except Exception as exc:
        print(f"[public] could not fetch {URL}: {exc}; keeping existing snapshot", file=sys.stderr)
        return 0

    pages = data.get("pages") if isinstance(data, dict) else None
    if not isinstance(pages, list):
        print("[public] unexpected API response; keeping existing snapshot", file=sys.stderr)
        return 0

    sections = []
    for page in pages:
        title = str(page.get("title") or page.get("slug") or "Wiki page")
        category = str(page.get("category") or "")
        content = str(page.get("content") or "")
        if not content.strip():
            continue
        label = f"{category} — {title}" if category else title
        for index, part in enumerate(chunks(content), 1):
            heading = f"## Public wiki: {label}" + (f" (part {index})" if index > 1 else "")
            sections.append(f"{heading}\n{part}")

    os.makedirs(os.path.dirname(OUT), exist_ok=True)
    header = (
        "# Public wiki (live snapshot)\n\n"
        "Fetched from the public Iekcorbar wiki. Use it to answer public questions.\n\n"
    )
    with open(OUT, "w", encoding="utf-8") as fh:
        fh.write(header + "\n\n".join(sections) + "\n")
    print(f"[public] exported {len(sections)} chunks from {len(pages)} pages to {OUT}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
