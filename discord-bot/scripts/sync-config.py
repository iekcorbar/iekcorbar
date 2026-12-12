#!/usr/bin/env python3
"""Read-only, redacted export of live server/plugin settings for STAFF only.

The bot never reads these files itself: this script copies the safe parts into
its staff knowledge folder. Secrets, webhooks, IPs and filesystem paths are
dropped line by line. Runs from the hourly refresh service on the VPS.
"""
import glob
import os
import re
import sys

HERE = os.path.dirname(os.path.abspath(__file__))
BOT = os.path.dirname(HERE)
SRC = os.environ.get(
    "CONFIG_SOURCE",
    "/var/lib/pterodactyl/volumes/06b962a3-cf1d-4606-a254-a62027f0983d",
)
OUT = os.environ.get("CONFIG_OUT", os.path.join(BOT, "knowledge", "staff", "config-live.md"))
CHUNK_CHARS = 4000

DROP = [
    re.compile(r"(?i)^\s*[a-z0-9_.-]*(password|passwd|token|secret|api[_-]?key|apikey|webhook|credential|oauth|license|authkey|privatekey|jdbcpassword)[a-z0-9_.-]*\s*[:=]"),
    re.compile(r"(?i)^\s*(email|host|username|user|auth)\s*[:=]"),
    re.compile(r"(?i)https?://(?:discord|hooks\.slack|api\.github)[^\s]*"),
    re.compile(r"\b\d{1,3}(\.\d{1,3}){3}\b"),
    re.compile(r"(?i)\b(rcon|site_command_queue|whitelist add)\b"),
    re.compile(r"(?i)\b(ssh|scp|rsync)\s+"),
    re.compile(r"(?:/root/|/opt/|/home/|/Users/|/var/lib/|[A-Za-z]:\\|~/)"),
    re.compile(r"(?i)begin (rsa|openssh|ec|dsa) private key"),
    re.compile(r"(?i)bot\s+token|api[_-]?key\s*=|password\s*="),
    re.compile(r"(?i)^\s*#.*(password|token|api[_-]?key|webhook|secret|credential)"),
]
REDACT_VALUE = re.compile(
    r"(?i)\b(passwords?|tokens?|api[_-]?keys?|secrets?|webhooks?)\s*[:=]\s*\S+"
)
LOCAL_PATHS = re.compile(r"(?:/home/[A-Za-z0-9_.-]+|/Users/[A-Za-z0-9_.-]+|[A-Za-z]:\\|~/)[^\s\"'`,;)]*")


def scrub(text):
    lines = []
    for line in text.splitlines():
        if not line.strip() or any(p.search(line) for p in DROP):
            continue
        line = REDACT_VALUE.sub(lambda m: f"{m.group(1)}: [redacted]", line)
        lines.append(LOCAL_PATHS.sub("[local path]", line))
    return "\n".join(lines)


def chunks(text):
    current, size = [], 0
    for line in text.splitlines():
        if size + len(line) > CHUNK_CHARS and current:
            yield "\n".join(current)
            current, size = [], 0
        current.append(line)
        size += len(line) + 1
    if current:
        yield "\n".join(current)


def main():
    if not os.path.isdir(SRC):
        print(f"[config] no source at {SRC}; keeping existing snapshot", file=sys.stderr)
        return 0

    files = [os.path.join(SRC, "server.properties")]
    for name in ("paper-global.yml", "paper-world-defaults.yml", "bukkit.yml", "spigot.yml"):
        path = os.path.join(SRC, name)
        if os.path.isfile(path):
            files.append(path)
    files.extend(sorted(glob.glob(os.path.join(SRC, "plugins", "*", "config.yml"))))
    # EliteMobs custom events (e.g. craftenmines) are settings too.
    files.extend(sorted(glob.glob(
        os.path.join(SRC, "plugins", "EliteMobs", "customevents", "**", "*.yml"), recursive=True
    )))
    files.extend(sorted(glob.glob(
        os.path.join(SRC, "plugins", "ResourcePackManager", "compatible_plugins", "*.yml")
    )))
    # Every YAML/YML file on the live server, not just plugin config.yml.
    files.extend(sorted(glob.glob(os.path.join(SRC, "**", "*.yml"), recursive=True)))
    files.extend(sorted(glob.glob(os.path.join(SRC, "**", "*.yaml"), recursive=True)))
    files = list(dict.fromkeys(files))

    sections = []
    boss_hp = []
    for path in files:
        if not os.path.isfile(path):
            continue
        try:
            with open(path, encoding="utf-8", errors="replace") as fh:
                raw = fh.read()
                body = scrub(raw)
        except OSError:
            continue
        rel = os.path.relpath(path, SRC)
        if "custombosses/events_craftenmine/" in rel.replace("\\", "/"):
            name = re.search(r"(?im)^\s*name:\s*(.+)$", raw)
            hp = re.search(r"(?im)^\s*healthMultiplier:\s*([0-9.]+)", raw)
            if name and hp:
                label = re.sub(r"\$eventBossLevel|&[0-9a-fk-or]", "", name.group(1)).strip().strip("\"'")
                boss_hp.append((float(hp.group(1)), label or os.path.basename(path)))
        for index, part in enumerate(chunks(body), 1):
            heading = f"## Server config: {rel}" + (f" (part {index})" if index > 1 else "")
            sections.append(f"{heading}\n{part}")

    os.makedirs(os.path.dirname(OUT), exist_ok=True)
    header = (
        "# Server and plugin settings (staff only)\n\n"
        "Read-only snapshot of server.properties and plugin config.yml files. "
        "Credentials, webhooks, IPs and local paths were removed. Values can be "
        "outdated by the time you read this — verify on the server before acting.\n\n"
    )
    with open(OUT, "w", encoding="utf-8") as fh:
        fh.write(header + "\n\n".join(sections) + "\n")

    summary_out = os.environ.get("CONFIG_SUMMARY_OUT", os.path.join(BOT, "knowledge", "staff", "config-summary-live.md"))
    lines = ["# Craftenmine boss HP (live config)", ""]
    for hp, label in sorted(boss_hp, reverse=True):
        lines.append(f"- {label} — healthMultiplier: {hp:g}")
    with open(summary_out, "w", encoding="utf-8") as fh:
        fh.write("\n".join(lines) + "\n")
    print(f"[config] exported {len(sections)} chunks from {len(files)} files to {OUT}; boss HP summary to {summary_out}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
