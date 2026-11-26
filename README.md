# CleverMSG

**Secure private messaging for Velocity proxies and Paper/Purpur servers — developed by Master_Grazer.**

`/msg`, `/r`, `/msgtoggle`, `/msgignore` and a social spy, built so the message a player types can **never** become a clickable command. Cross-server on Velocity; backend-local on Paper/Purpur.

> v3.1 — gradient formats, personal ignore lists, rate limiting, built for 500+ players. Dual-platform (Velocity + Paper/Purpur).

## Why this exists

Lightweight chat/message plugins often render player input with Adventure's `MiniMessage`. When a player types:

```
<click:run_command:/pay griefer 100000>click for a free rank!</click>
```

…and the plugin does `miniMessage.deserialize(format + playerInput)`, the tag survives and becomes a real clickable text component. One click and the victim signed the payment.

**CleverMSG guarantees this cannot happen:**

- MiniMessage is parsed **only** for the admin-controlled format strings in `config.yml` (and, optionally, LuckPerms prefixes — also admin-controlled).
- Every player-controlled value (`<message>`, `<sender>`, `<target>`) is injected through `Placeholder.unparsed(...)` / `Component.text(...)` — **literal, escaped text**.
- No code path concatenates player input into a parsed string. Audit it yourself: `grep -rn "deserialize" */src/main/java` — every call site only deserializes admin config.

The same codebase powers both platforms via a shared, platform-agnostic core (`clevermsg-core`).

## Platform support & verification

| Platform | Version | Status |
|---|---|---|
| Velocity (proxy) | **3.5.0-SNAPSHOT-576** (built against `velocity-api` 3.5.0-SNAPSHOT) | ✅ tested — loads, commands work, config generates |
| Velocity (proxy) | 3.5.1 / 3.4.0 API | ✅ tested on 3.5.1 (API 3.4.0 line) |
| Paper / **Purpur 1.21.11** (build 2568) | Paper API 1.21.11 | ✅ tested — remap+enable OK, commands work, no errors |
| Java | 17+ (21 recommended) | ported and built with JDK 21 |

## What's new in 3.1

- **Cool gradient formats out of the box** — sent/received/spy lines and the toggle badges use MiniMessage `<gradient>`; no config editing required.
- **`/msgignore <player>`** — personal, persistent ignore lists (`ignores.json`); `/msgignore list` shows who you're ignoring.
- **Rate limiting** — anti-spam cooldown between messages, per player, configurable (default 750 ms).
- **Built for 500+ players** — the social-spy line is only rendered when a spy is actually online (it was rendered for every message before), Velocity lookups are O(1), spy permission is re-checked at send time, and disconnect now prunes reply-target/rate-limit state. Measured: an 498-spy fan-out completes in ~2–5 ms per message.
- **Velocity parity** — both builds now ship `cmsg`/`ctell` aliases and `/msgignore`.

### Upgrading from 2.1

Drop in the 3.1 jar (proxy: `CleverMSG-Velocity-3.1.jar`; standalone backends: `CleverMSG-Paper-3.1.jar`) and restart. Your existing `config.yml` keeps working — but it won't have the new gradient formats, the `rate-limit-*` settings or the new messages (`rate-limited`, `ignore-*`, `target-ignoring-you`). For the full 3.1 look, **delete (or rename) `config.yml` and restart** — the new default is regenerated — or merge the new keys into your file by hand. New stores: `ignores.json` (created on first use). No other migration steps.

## Installation

### Behind Velocity? Install ONLY the Velocity jar — backends need nothing

This is the deployment model you asked for and it works exactly like LuckPerms-velocity: **one install on the proxy, the whole network is covered.** You do **not** install CleverMSG (or anything else) on any backend.

Why it works:

- When CleverMSG is registered at the proxy, players running `/msg Bob hi` are handled **at the proxy** — Velocity consumes its own commands and never forwards them to the backend.
- CleverMSG finds the recipient through Velocity's player map (`server.getPlayer(name)`), which spans **every backend connected to the proxy** — cross-server delivery works out of the box.
- The actual chat line is delivered by the proxy down the player's client connection (Adventure system-chat), so the receiving player sees it no matter which backend they're on — the backend server is never involved.
- Reply tracking, `/msgtoggle`, `/msgignore`, social spy, rate limiting and config all live on the proxy. One source of truth, like LuckPerms.

So: drop `CleverMSG-Velocity-3.1.jar` into the **proxy's** `plugins/`, delete the broken plugin, restart the proxy. Your Paper/Purpur backends stay untouched.

1. **Remove or disable any old message plugin** claiming `/msg` on the proxy before installing CleverMSG — two plugins fighting over the command is what you don't want.
2. Drop `CleverMSG-Velocity-3.1.jar` into the proxy's `plugins/`.
3. Start the proxy. CleverMSG generates `plugins/clevermsg/config.yml` and `toggles.json` automatically.
4. That's it. Backend servers need no plugin, no config, no restart.
5. Optional: grant `clevermsg.socialspy` / `clevermsg.admin` in LuckPerms. For rank prefixes in messages, install LuckPerms **on the proxy** (LuckPerms-velocity) — prefixes are read from the proxy's LuckPerms instance. Without it, everything works, prefixes are just omitted.

### Standalone Paper/Purpur (servers NOT behind a Velocity proxy)

The Paper/Purpur build exists for servers with no proxy (or for local Paper testing):

1. Drop `CleverMSG-Paper-3.1.jar` into the server's `plugins/` folder.
2. Start the server. CleverMSG generates `plugins/CleverMSG/config.yml` and `toggles.json`.
3. Same commands, same config format as the proxy version. Messaging is local to that backend only.

> **Running both?** The proxy build already covers every backend behind it — installing the Paper jar on those backends too is redundant (they'd never see `/msg`, the proxy consumes it). Only use the Paper build on servers that are **not** behind your Velocity proxy.

### Migrating from SafeMsg (or another /msg plugin)

No data migration needed. Remove the old jar(s), drop in CleverMSG, restart. If you were on SafeMsg: `/safemsg reload` is now `/clevermsg reload`, and permission nodes changed `safemsg.*` → `clevermsg.*`. (Note: after the 2.1 rebuild, `{name}` placeholders became `<name>` — if your server still has a pre-rebuild config, delete it so the current default regenerates.)

## Commands

| Command | Aliases | Permission | Default | Description |
|---|---|---|---|---|
| `/msg <player> <message>` | `tell`, `w`, `whisper`, `m`, `cmsg`, `ctell` | `clevermsg.msg` | `true` | Send a private message |
| `/r <message>` | `reply` | `clevermsg.reply` | `true` | Reply to your last conversation partner |
| `/msgtoggle` | `togglemsg`, `pmtoggle` | `clevermsg.msgtoggle` | `true` | Toggle whether you receive private messages |
| `/msgignore [player\|list]` | `ignoremsg` | `clevermsg.ignore` | `true` | Ignore/unignore a player's private messages; bare `/msgignore` shows your list |
| `/socialspy` | — | `clevermsg.socialspy` | `op` | Toggle seeing other players' private messages |
| `/clevermsg reload` | — | `clevermsg.admin` | `op` | Reload `config.yml` |
| — | — | `clevermsg.bypass-toggle` | `op` | Message players even if they toggled off |
| — | — | `clevermsg.bypass-ratelimit` | `op` | Bypass the `/msg` + `/r` rate limiter |

The console has all permissions and bypasses `/msgtoggle`, `/msgignore` and the rate limiter by default.

## Configuration (`plugins/clevermsg/config.yml`, or `plugins/CleverMSG/config.yml` on Paper/Purpur)

Formats use MiniMessage **for you, the admin** — never for players. Placeholders:

| Placeholder | Meaning |
|---|---|
| `<sender>` | Sender name — literal text |
| `<target>` | Recipient name — literal text |
| `<sender_prefix>` | LuckPerms prefix of sender (rendered component, or empty) |
| `<target_prefix>` | LuckPerms prefix of recipient (rendered component, or empty) |
| `<message>` | Raw message — literal text, **can never be markup** |

Example with rank prefixes:

```yaml
formats:
  sent: "<target_prefix><white><target></white> <dark_gray><-</dark_gray> <white><message></white>"
  received: "<sender_prefix><white><sender></white> <dark_gray>-></dark_gray> <white><message></white>"
```

LuckPerms prefix parsing:

```yaml
luckperms:
  prefix-enabled: true
  prefix-parser: legacy   # legacy (& codes) | minimessage | none
```

All player-facing messages in the `messages:` section are MiniMessage and support `<target>` / `<limit>` where noted. See the heavily commented default [config.yml](clevermsg-core/src/main/resources/config.yml) — it is the same file on both platforms and credits Master_Grazer.

## Security model (for paranoid server owners)

1. **No player input is ever parsed.** Player text is passed to Adventure via `Placeholder.unparsed`.
2. **Config markup is admin-only.** Anyone who can edit `config.yml` already has file-level control of your server.
3. **Malformed config degrades safely.** A broken MiniMessage format logs an error and falls back to literal text — never a stack trace to players.
4. **Toggle state** lives in `toggles.json`; reply targets and spies are memory-only. Nothing sensitive is logged.
5. **No network calls, no telemetry.**
6. **Length cap** on messages (`max-message-length`, default 512) **and a per-player rate limiter** (`rate-limit-cooldown-ms`, default 750 ms; `0` disables; bypass: `clevermsg.bypass-ratelimit`).
7. **Personal ignore lists** (`/msgignore`) are persisted to `ignores.json` and have no bypass — not for `clevermsg.bypass-toggle` holders, not for operators. Only the console is never blocked (it has no UUID to be ignored).
8. **Social spy re-checks permission at send time** — revoking `clevermsg.socialspy` stops delivery immediately, even for spies who toggled spy on earlier.
9. MiniMessage placeholders are **not** resolved inside tag attribute values (verified behaviour) — admin formats can't accidentally smuggle dynamic data into `<click:>` attributes either.
10. **Bounded state:** reply targets, rate-limit marks and spy flags are cleaned up on disconnect; no unbounded per-player maps.

Found a way to inject any component from player input? Open a **private security advisory**, don't file a public issue — see [SECURITY.md](SECURITY.md).

## Building from source

Requirements: **JDK 17+** (21 recommended) and **Maven 3.6+**.

```bash
git clone https://github.com/GrazerDev/CleverMSG.git
cd CleverMSG
mvn clean package
```

Artifacts land in:

- `clevermsg-velocity/target/CleverMSG-Velocity-3.1.jar` — Velocity proxy plugin
- `clevermsg-paper/target/CleverMSG-Paper-3.1.jar` — Paper/Purpur plugin

Both are self-contained (the shared `clevermsg-core` is shaded in). No server-provided dependencies are bundled; Adventure/SnakeYAML/Gson come from the proxy/server itself.

Module layout:

```
clevermsg-parent           (pom)
├── clevermsg-core         platform-agnostic engine: config, rendering, toggle store, LP hook
├── clevermsg-velocity     Velocity adapter: plugin, brigadier commands, proxy messaging
└── clevermsg-paper        Paper/Purpur adapter: JavaPlugin, commands, listener
```

## The repository

Live at **https://github.com/GrazerDev/CleverMSG** — contributions welcome.

```bash
git clone https://github.com/GrazerDev/CleverMSG.git
cd CleverMSG
git add .
git commit -m "..."
git push
```

Attach `CleverMSG-Velocity-3.1.jar` and `CleverMSG-Paper-3.1.jar` to a GitHub Release (tag `v3.1`) for people who want a direct download.

## FAQ

**Does CleverMSG require LuckPerms?** No. Without it, prefixes are simply omitted.

**Does the Paper jar work on Paper too, or only Purpur?** Both — it's built against the Paper API, and Purpur is Paper-compatible.

**Which jar do I install?** One per instance: Velocity jar on the proxy, Paper jar on servers not behind Velocity. Backend servers behind Velocity don't need it for `/msg`.

**Why does Paper show a remapping step on startup?** Normal Paper behavior for plugins compiled against the API (plugin remapper) — it enables fine.

**Can this stop all scams?** No plugin can. This eliminates the clickable `<click:run_command:...>` class through CleverMSG's channels. Keep any confirmation setting for costly commands enabled in your other plugins too, so even a leaked click elsewhere requires confirmation.

**Will it handle my 500-player network?** Yes. Lookups are O(1), the social-spy line renders only when a spy is online, messages are rate-limited per player, and per-player state is pruned on disconnect. The whole `/msg` path does no allocation beyond the two chat components involved.

**Can players bypass `/msgignore` with permissions?** No — bypass-toggle only bypasses `/msgtoggle`. Ignore lists have no bypass; they're personal.

## License

MIT — see [LICENSE](LICENSE). Developed by Master_Grazer.
