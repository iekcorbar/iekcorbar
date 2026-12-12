#!/usr/bin/env bash
# Run from the developer machine: copy the current internal docs to the VPS,
# rebuild the staff knowledge snapshot there and restart the bot.
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
VPS="${IEKCORBAR_VPS:-iekcorbar-vps}"
DEST="${IEKCORBAR_BOT_DIR:-/root/iekcorbar-discord-bot}"
TMP="$(mktemp /tmp/opencode/internal-source.XXXXXX.tgz)"

(
  cd "$ROOT"
  tar -czf "$TMP" \
    AGENTS.md CLAUDE.md PROJECTBORD.md README.md \
    *-DEV-NOTES.md MODEL-BUGS.md relics-afmetingen.md GAMBLING-MECHANIC-RISK-NOTES.md \
    docs deploy/TE-DEPLOYEN.txt
)

scp -q "$TMP" "$VPS:/root/internal-source.tgz"
ssh "$VPS" "rm -rf $DEST/internal-source && mkdir -p $DEST/internal-source && tar -xzf /root/internal-source.tgz -C $DEST/internal-source && cd $DEST && python3 scripts/sync-internal.py && systemctl restart iekcorbar-discord"
rm -f "$TMP"
echo "Internal sources refreshed on $VPS"
