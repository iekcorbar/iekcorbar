#!/usr/bin/env python3
"""STAFF-ONLY read-only export of SQLite/MySQL schema and sample rows.

Raw rows are included for plugin/player troubleshooting, but credential-like
columns and values (password hashes, tokens, sessions, emails, IPs, paths) are
redacted. The bot never connects to a database itself.
"""
import glob
import os
import re
import sqlite3
import subprocess
import sys

HERE = os.path.dirname(os.path.abspath(__file__))
BOT = os.path.dirname(HERE)
SERVER = os.environ.get(
    "CONFIG_SOURCE",
    "/var/lib/pterodactyl/volumes/06b962a3-cf1d-4606-a254-a62027f0983d",
)
OUT = os.environ.get("DB_OUT", os.path.join(BOT, "knowledge", "staff", "db-live.md"))
MYSQL_DBS = ["s30266_iekcorbar_player_data", "s30266_cmi", "s30266_backpackplus"]
ROW_LIMIT = 100
CHUNK_CHARS = 4000

SENSITIVE_COL = re.compile(r"(?i)(pass|token|secret|key|hash|salt|session|cookie|totp|recovery|api|webhook|auth|email|ip)")
EMAIL = re.compile(r"\b[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\.[A-Za-z]{2,}\b")
IPV4 = re.compile(r"\b\d{1,3}(\.\d{1,3}){3}\b")
LOCAL_PATHS = re.compile(r"(?:/home/[A-Za-z0-9_.-]+|/Users/[A-Za-z0-9_.-]+|[A-Za-z]:\\|~/)[^\s\"'`,;)]*")


def clean(value, column=""):
    text = str(value).replace("\n", " ").replace("\t", " ").replace("\r", " ")
    if SENSITIVE_COL.search(str(column)):
        return "[redacted]"
    text = EMAIL.sub("[email]", text)
    text = IPV4.sub("[ip]", text)
    text = LOCAL_PATHS.sub("[local path]", text)
    return text[:160]


def mysql(args):
    try:
        result = subprocess.run(
            ["mysql", "-uroot", "-N", "-B", "-e", args[0], *args[1:]],
            capture_output=True, text=True, encoding="utf-8", errors="replace", timeout=25,
        )
        if result.returncode != 0:
            return []
        return [line for line in result.stdout.splitlines() if line.strip()]
    except (OSError, subprocess.TimeoutExpired):
        return []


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


def sqlite_sections():
    sections = []
    paths = glob.glob(os.path.join(SERVER, "plugins", "**", "*.db"), recursive=True)
    paths += glob.glob(os.path.join(SERVER, "plugins", "**", "*.sqlite"), recursive=True)
    paths += glob.glob(os.path.join(SERVER, "plugins", "**", "*.sqlite3"), recursive=True)
    for path in sorted(set(paths)):
        if path.endswith(".mv.db"):
            continue
        try:
            con = sqlite3.connect(f"file:{path}?mode=ro", uri=True, timeout=2)
        except sqlite3.Error:
            continue
        try:
            tables = [row[0] for row in con.execute(
                "SELECT name FROM sqlite_master WHERE type='table'"
            )]
        except sqlite3.Error:
            con.close()
            continue
        rel = os.path.relpath(path, SERVER)
        for table in tables[:60]:
            try:
                cols = [row[1] for row in con.execute(f'PRAGMA table_info("{table}")')]
                rows = con.execute(f'SELECT * FROM "{table}" LIMIT {ROW_LIMIT}').fetchall()
            except sqlite3.Error:
                continue
            lines = [f", ".join(cols)]
            lines.extend(" | ".join(clean(v, c) for c, v in zip(cols, row)) for row in rows)
            for index, part in enumerate(chunks("\n".join(lines)), 1):
                heading = f"## DB: {rel} :: {table}" + (f" (part {index})" if index > 1 else "")
                sections.append(f"{heading}\n{part}")
        con.close()
    return sections


def mysql_sections():
    sections = []
    for db in MYSQL_DBS:
        tables = mysql(["SHOW TABLES", db])
        for table in tables[:80]:
            cols = [line.split("\t")[0] for line in mysql([f"SHOW COLUMNS FROM `{table}`", db])]
            rows = mysql([f"SELECT * FROM `{table}` LIMIT {ROW_LIMIT}", db])
            lines = [f", ".join(cols)]
            lines.extend(" | ".join(clean(v, c) for c, v in zip(cols, row.split("\t"))) for row in rows)
            for index, part in enumerate(chunks("\n".join(lines)), 1):
                heading = f"## DB: {db} :: {table}" + (f" (part {index})" if index > 1 else "")
                sections.append(f"{heading}\n{part}")
    return sections


def main():
    sections = sqlite_sections() + mysql_sections()
    os.makedirs(os.path.dirname(OUT), exist_ok=True)
    header = (
        "# Live database contents (staff only)\n\n"
        "Read-only snapshot of SQLite and MySQL tables (schema plus up to "
        f"{ROW_LIMIT} rows per table). Password hashes, tokens, sessions, emails, "
        "IPs and local paths are redacted. Time-sensitive: verify on the server "
        "before acting on any value.\n\n"
    )
    with open(OUT, "w", encoding="utf-8") as fh:
        fh.write(header + "\n\n".join(sections) + "\n")
    print(f"[db] exported {len(sections)} chunks to {OUT}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
