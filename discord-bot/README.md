# Iekcorbar Discord assistant

A small discord.js bot that answers questions about iekcorbar in one **public** channel and, for role-holding staff, in a separate **staff** channel. It uses the same model as the coding agent (`opencode-go/hy4-flash`) through OpenCode's **stateless generate API**: no tools, no shell, no file reads. A member cannot ask it to inspect the repo or run commands.

## Safety model

- The bot only ever loads `knowledge/public/**` plus a snapshot of the public wiki (`knowledge/wiki-seeds/`). Staff text lives in `knowledge/staff/**` and is loaded **only** for messages in the staff channel from a member with `DISCORD_STAFF_ROLE_ID`. There is no code path that mixes the two scopes.
- Discord permissions are the outer boundary: invite the bot with access to the two configured channels only. Do not give it Administrator and do not give it access to staff-only channels other than the one staff channel.
- Staff-only tool layer (`src/tools.js`): the model may request one JSON tool call per question; the bot executes it with a strict whitelist. Tools: `read_config {path}`, `grep_config {query}`, `db_select {db,table}` and `server_status {}`. There is no shell, no writes, no arbitrary paths, no raw SQL, and a second model call is explicitly told not to request another tool. `npm test` covers tool parsing and path traversal.
- Staff access comes from configured role ID(s) and/or explicit user IDs in `DISCORD_STAFF_USER_IDS`. If `DISCORD_STAFF_ROLE_ID` is left empty, the user-ID list is a strict allowlist: nobody else gets staff answers, including the guild owner. If roles are configured, cached roles are re-fetched once before denying. Denials are logged with the user's ID and cached roles.
- Member text is treated as untrusted data (delimited and sanitised), the system prompt forbids staff-topic answers and actions, and a regex output guard blocks known internal terms as a second line of defence.
- Bot token, OpenCode password and IDs live in `.env` (gitignored). Never put them in chat, code or this README.

## Setup

1. In the Discord Developer Portal: New Application → Bot → copy the token and **enable MESSAGE CONTENT INTENT** (required to read normal messages). Invite with `bot` scope and permissions **View Channel + Read Message History + Send Messages** (bitfield `35840`). Give the bot access to the public channel and the staff channel only.
2. Copy `.env.example` to `.env` and fill in the token, channel IDs and staff role ID(s). Several staff roles can be listed comma-separated. If `DISCORD_STAFF_CHANNEL_ID` is set, `DISCORD_STAFF_ROLE_ID` is required — the bot refuses to start without it.
3. The bot reads the OpenCode service password and URL from `~/.config/opencode/service.json` of the user that runs it. Set `OPENCODE_DIRECTORY` to a directory where the `opencode-go` provider is configured (normally that user's home directory). Override with `OPENCODE_API_URL` / `OPENCODE_PASSWORD` if needed.
4. `npm install`, then `npm start`. On startup the bot verifies the configured model exists before logging into Discord; a missing model or config produces a clear error instead of a silent failure.

### systemd example

```ini
[Unit]
Description=Iekcorbar Discord assistant
After=network-online.target

[Service]
Type=simple
User=baaye
WorkingDirectory=/path/to/discord-bot
EnvironmentFile=/path/to/discord-bot/.env
ExecStart=/usr/bin/node src/index.js
Restart=on-failure

[Install]
WantedBy=multi-user.target
```

## Keeping it current

- From the developer machine, `bash discord-bot/scripts/export-internal.sh` copies the current internal docs to the VPS, rebuilds the snapshot and restarts the bot. Use it after editing `PROJECTBORD.md` / `CLAUDE.md` / `docs/**`.
- On the VPS a hourly systemd timer (`iekcorbar-discord-refresh.timer`) runs four read-only sync scripts and restarts the bot: `sync-public.py` (public wiki from `https://iekcorbar.com/api/wiki`), `sync-staffhub.py` (staff pages from the local StaffHub DB), `sync-internal.py` (project board, CLAUDE.md, dev notes, docs and deploy list from `internal-source/`) `sync-config.py` (server.properties and every `.yml`/`.yaml` on the live server volume, 6,100+ files) and `sync-db.py` (SQLite + MySQL schemas and up to 100 sample rows per table; credential-like columns and values redacted). Check with `systemctl list-timers | grep discord`; run once with `systemctl start iekcorbar-discord-refresh.service`.
- The internal export scrubs passwords, tokens, IPs, VPS/SSH paths and console/queue details, renames `baaye` to `antimatter87`, and always pins the latest project-board status rows into staff prompts. The bundled `knowledge/wiki-seeds/` is only a local fallback — when `wiki-live.md` exists it is not loaded.
- After regenerating wiki seeds (`python -I scripts/build-wiki-seed.py` in the repo root), run `npm run sync-seeds` here to refresh the local fallback. On the VPS the public wiki comes from the live site instead.
- Add public facts to `knowledge/public/*.md` and staff-only procedures to `knowledge/staff/*.md`. Do **not** put credentials, tokens, database details, deployment notes or internal file names in either folder; the model can quote what it reads.
- Change the model with `OPENCODE_MODEL_PROVIDER` / `OPENCODE_MODEL_ID` in `.env` (default `opencode-go/hy4-flash`).
- On the VPS the OpenCode installation is V1 and its paid model credentials live in the existing `opencode-ai` container. Set `OPENCODE_BACKEND=cli`, `OPENCODE_CLI_BIN=docker` and `OPENCODE_CLI_ARGS=exec -e XDG_CONFIG_HOME=/tmp/botcfg opencode-ai opencode`, plus `OPENCODE_CLI_CONTAINER=opencode-ai`. Startup writes `opencode.json` (all tool permissions denied) into that container's `/tmp/botcfg`; the bot itself has no tools, it only runs this fixed command with the prompt as an argument.
- `npm test` checks scope isolation, the output guard and message splitting.
