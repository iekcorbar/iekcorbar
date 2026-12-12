#!/usr/bin/env python3
"""Build the extended STAFF-ONLY knowledge snapshot from the internal repo docs.

Never gives the bot tools or live repo access: it reads a local copy of the
docs, scrubs secrets/VPS access details line by line, and writes one chunked
markdown file that only the staff scope loads. Safe to run anywhere; if the
source folder is missing it exits 0 and keeps the previous snapshot.
"""
import glob
import os
import re
import sys

HERE = os.path.dirname(os.path.abspath(__file__))
BOT = os.path.dirname(HERE)
SRC = os.environ.get("INTERNAL_SOURCE", os.path.join(BOT, "internal-source"))
OUT = os.environ.get("INTERNAL_OUT", os.path.join(BOT, "knowledge", "staff", "internal-live.md"))

FILES = [
    "AGENTS.md", "CLAUDE.md", "PROJECTBORD.md", "README.md",
    "GAMBLING-MECHANIC-RISK-NOTES.md", "GOUW-DEV-NOTES.md", "HIHOU-DEV-NOTES.md",
    "KITCHEN-DEV-NOTES.md", "MODEL-BUGS.md", "SAKAGURA-DEV-NOTES.md",
    "STEAMWORKS-DEV-NOTES.md", "WILDLIFE-DEV-NOTES.md", "relics-afmetingen.md",
    "deploy/TE-DEPLOYEN.txt",
]

# Lines that are operational secrets or VPS access details — never in a prompt.
DROP = [
    re.compile(r"(?i)begin (rsa|openssh|ec|dsa) private key"),
    re.compile(r"(?i)\b(db_password|cmi_db_password|fcm_private_key|staffhub_api_token|discord_token|opencode_server_password|ai_pass|bootstrap)\s*="),
    re.compile(r"(?i)\b(mysql://|jdbc:|mongodb://)"),
    re.compile(r"(?i)\bscrypt:[^:]+:[0-9a-f]+"),
    re.compile(r"\b\d{1,3}(\.\d{1,3}){3}\b"),
    re.compile(r"(?i)\b(ssh|scp|rsync)\s+"),
    re.compile(r"(?i)root@|/root/|/opt/|pterodactyl|/mixer/|systemctl|systemd|deploy-backup-"),
    re.compile(r"(?i)\brcon\b|\bsite_command_queue\b"),
]

REDACT_VALUE = re.compile(
    r"(?i)\b(passwords?|passwds?|tokens?|api[_-]?keys?|secrets?|authorization|bearer|private[_-]?keys?)\b"
    r"\s*[:=]\s*[\"']?([^\s\"',;]+)"
)

CHUNK_CHARS = 4000

# Local developer-machine paths must never appear in staff answers.
LOCAL_PATHS = re.compile(r"(?:/home/[A-Za-z0-9_.-]+|/Users/[A-Za-z0-9_.-]+|[A-Za-z]:\\|~/)[^\s\"'`,;)]*")


def scrub(text: str) -> str:
    lines = []
    for line in text.splitlines():
        if any(pattern.search(line) for pattern in DROP):
            continue
        line = REDACT_VALUE.sub(lambda m: f"{m.group(1)}: [redacted]", line)
        # Staff know the owner by their Discord name.
        line = re.sub(r"(?i)\bbaaye\b", "antimatter87", line)
        line = LOCAL_PATHS.sub("[local path]", line)
        lines.append(line)
    return "\n".join(lines)


def chunks(text: str):
    current = []
    size = 0
    for line in text.splitlines():
        if line.strip():
            if size + len(line) > CHUNK_CHARS and current:
                yield "\n".join(current)
                current, size = [], 0
            current.append(line)
            size += len(line) + 1
    if current:
        yield "\n".join(current)


def main() -> int:
    if not os.path.isdir(SRC):
        print(f"[internal] no source folder at {SRC}; keeping existing snapshot", file=sys.stderr)
        return 0

    paths = []
    for rel in FILES:
        full = os.path.join(SRC, rel)
        if os.path.isfile(full):
            paths.append((rel, full))
    for full in sorted(glob.glob(os.path.join(SRC, "docs", "**", "*.md"), recursive=True)):
        paths.append((os.path.relpath(full, SRC), full))

    sections = []
    skipped = 0
    for rel, full in paths:
        try:
            with open(full, encoding="utf-8", errors="replace") as fh:
                body = scrub(fh.read())
        except OSError:
            continue
        parts = list(chunks(body))
        if not parts:
            continue
        alias = {
            "PROJECTBORD.md": " — project board status",
            "CLAUDE.md": " — project knowledge",
            "deploy/TE-DEPLOYEN.txt": " — deploy list",
        }.get(rel, "")
        for index, part in enumerate(parts, 1):
            title = f"## {rel}{alias}" + (f" (part {index})" if len(parts) > 1 else "")
            sections.append(f"{title}\n{part}")
        if len(parts) > 40:
            skipped += 1

    os.makedirs(os.path.dirname(OUT), exist_ok=True)
    header = (
        "# Internal project knowledge (staff only)\n\n"
        "Read-only snapshot of the project board, technical notes and docs. "
        "Passwords, tokens, VPS access details and console/queue details have been removed. "
        "Use it for staff questions about what is being worked on and how plugins work. "
        "Never quote credentials or operational secrets.\n\n"
    )
    with open(OUT, "w", encoding="utf-8") as fh:
        fh.write(header + "\n\n".join(sections) + "\n")

    # Pinned staff context: the top of the project board is always included in
    # staff prompts, so "what is being worked on" never depends on retrieval.
    board = os.path.join(SRC, "PROJECTBORD.md")
    pinned = ""
    if os.path.isfile(board):
        with open(board, encoding="utf-8", errors="replace") as fh:
            lines = scrub(fh.read()).splitlines()
        # The board's status rows are the useful "what is happening" lines.
        status_rows = [line for line in lines if any(m in line for m in ("🟢", "🟡", "🔵", "⚪"))][-40:]
        legend = "Status: 🟢 live · 🟡 waiting-on-owner · 🔵 agent-working · ⚪ queue.\n"
        pinned = (
            "# Current project board (always-on staff context)\n\n" + legend + "\n" +
            "\n".join(status_rows)[:12000] + "\n"
        )
    pinned_out = os.environ.get("PINNED_OUT", os.path.join(BOT, "knowledge", "staff", "pinned-live.md"))
    with open(pinned_out, "w", encoding="utf-8") as fh:
        fh.write(pinned)
    print(f"[internal] exported {len(sections)} chunks from {len(paths)} files to {OUT}; pinned board to {pinned_out}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
