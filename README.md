<div align="center">

# ✦ EepyDisconnect

**Styled ban, kick and disconnect screens for the eepy Minecraft server.**

Clear, readable screens with the real reason, time left, expiry date and how to appeal – in the violet and blue look of [EepyTab](https://github.com/1870s/EepyTab), [EepyMOTD](https://github.com/1870s/EepyMOTD) and [EepyEssentials](https://github.com/1870s/EepyEssentials). It only changes how a disconnect **looks**: who is banned or kicked is decided exactly as before.

[![Build](https://github.com/1870s/EepyDisconnect/actions/workflows/build.yml/badge.svg)](https://github.com/1870s/EepyDisconnect/actions/workflows/build.yml)
[![Latest release](https://img.shields.io/github/v/release/1870s/EepyDisconnect?label=release)](https://github.com/1870s/EepyDisconnect/releases/latest)
[![Paper](https://img.shields.io/badge/Paper-26.1.2-2b7bb9)](https://papermc.io/)
[![Java](https://img.shields.io/badge/Java-25-e76f00)](https://adoptium.net/)
[![License: MIT](https://img.shields.io/badge/license-MIT-3da639)](LICENSE)

![Temporary ban screen](docs/screenshots/temporary-ban.png)

<sub>Real screenshot: Minecraft 26.1.2 client (launched as a Fabric dev client) trying to join a local Paper 26.1.2 test server where it is temporarily banned. The time left and end date come from the stored ban.</sub>

</div>

---

## ✨ Features

- 🎨 **Eleven screens:**
  - permanent ban, temporary ban, IP ban
  - kick, AFK, whitelist, maintenance
  - server full, restart, shutdown
  - a neutral one for technical disconnects
- 🕒 **Real ban data:** reason, who banned, ban date, end date and time left (`2d 5h 30m`), all read from Minecraft's ban list. Nothing is guessed: if a value is unknown, its line is hidden.
- 🛡️ **Never changes a decision:** a refused login stays refused and a kick stays a kick. Other plugins' messages are left alone.
- 🧩 **Fully configurable:** one file per screen, shared header, separator, footer and appeal line, colours, placeholders, time zone and date format.
- 🔒 **Safe text:** player names and ban reasons are inserted as plain text, so `<red>` in a reason stays `<red>`.
- 👀 **Preview without banning:** `/eepydisconnect preview <template>` shows a screen in chat. `/eepydisconnect test <template> confirm` disconnects only yourself, so you can see the real screen.
- ⚡ **Lightweight:** no tasks, no database, no files written. Templates are compiled once per reload, and ban lookups use the server's in-memory lists.

## 🖼️ Screens

![All screens](docs/screenshots/all-screens.png)

<sub>Real screenshots from the Minecraft 26.1.2 client, top left to bottom right: temporary ban, permanent ban, IP ban, kick, whitelist, shutdown. Each was caused for real on the test server (`banned-players.json` entry with an expiry, `/ban`, `/ban-ip`, `/kick`, whitelist on, `/stop`).</sub>

| Template | When it is shown | How it is recognised |
|---|---|---|
| `permanent-ban` | Banned player joins, or is banned while online | Vanilla ban refusal / kick cause `BANNED` + an active ban entry without expiry |
| `temporary-ban` | Same, but the ban has an end date | Ban entry with expiry (e.g. EssentialsX `/tempban`) |
| `ip-ban` | Banned address joins, or `/ban-ip` while online | Vanilla IP ban refusal / cause `IP_BANNED` + active IP ban entry |
| `kick` | `/kick <player> [reason]` | Kick cause `KICK_COMMAND` |
| `afk` | Idle too long (`player-idle-timeout`) | Kick cause `IDLING` |
| `whitelist` | Not whitelisted (join or `enforce-whitelist`) | Exact whitelist text from spigot.yml / cause `WHITELIST` |
| `maintenance` | Instead of `whitelist`, if `behaviour.whitelist-template: maintenance` | As above |
| `server-full` | Every slot taken | Exact server-full text from spigot.yml |
| `restart` | `/restart` | Kick cause `RESTART_COMMAND` |
| `shutdown` | `/stop` or console shutdown | Server is stopping (see notes) |
| `generic` | Timeouts, invalid packets, duplicate login, … | Technical kick causes; the original message is kept as `{reason}` |

**Technical disconnects are never shown as a moderation kick.** They use the neutral `generic` screen and keep the original text.

## 📦 Installation

1. Download `EepyDisconnect-x.y.z.jar` from [**Releases**](https://github.com/1870s/EepyDisconnect/releases/latest).
2. Put it into `plugins/` and restart the server.
3. Adjust `plugins/EepyDisconnect/` and run `/eepydisconnect reload`.

**Requirements:** [Paper](https://papermc.io/downloads/paper) 26.1.2 · Java 25

| Paper | Status |
|---|:---:|
| 26.1.2 | ✅ tested live with bots and the real 26.1.2 client, next to EepyTab, EepyMOTD and EepyEssentials |
| 26.2, 26.3 | ⚙️ compiles against the API (checked weekly by CI), not play-tested |

## ⚙️ Configuration

```
plugins/EepyDisconnect/
├── config.yml        branding, colours, header/separator/footer/appeal, time zone, behaviour
├── messages.yml      command messages
└── templates/
    ├── permanent-ban.yml    ├── afk.yml          ├── restart.yml
    ├── temporary-ban.yml    ├── whitelist.yml    ├── shutdown.yml
    ├── ip-ban.yml           ├── maintenance.yml  └── generic.yml
    ├── kick.yml             └── server-full.yml
```

Each template has `enabled` and `lines`:

```yaml
enabled: true
lines:
  - ""
  - "{header}"
  - ""
  - "<temp><bold>TEMPORARILY BANNED</bold></temp>"
  - "<text>You can't join the server right now.</text>"
  - ""
  - "<muted>Reason</muted>  <highlight>{reason}</highlight>"
  - "<muted>Time left</muted>  <temp>{remaining}</temp>"
  - "<muted>Ends</muted>  <text>{expires}</text>"
  - "[staff] <muted>Banned by</muted>  <text>{staff}</text>"   # only if a moderator is known
  - "[ban_id] <muted>Ban ID</muted>  <text>#{ban_id}</text>"   # only if an id exists
  - ""
  - "{appeal}"
  - ""
  - "{separator}"
  - "{footer}"
```

- **Lines and spacing:** the client centres every line, and `""` is an empty line.
- **Conditional lines:** a line starting with `[staff]`, `[ban_id]`, `[expires]`, … is only shown when that value is known.
- **Building blocks:** `{header}`, `{separator}`, `{footer}` and `{appeal}` come from `config.yml`, so one change there restyles every screen.
- **Colour tags:** `<primary>` `<deep>` `<secondary>` `<highlight>` `<text>` `<muted>` `<subtle>` `<line>`, plus the accents `<ban>` (soft red), `<temp>` (orange), `<warn>` (yellow) and `<neutral>`. All MiniMessage formatting works: gradients, bold, hex colours.
- **Disabling a screen:** `enabled: false` keeps Minecraft's original message for that case.
- **Your files are never overwritten.** Missing keys use the bundled defaults, invalid values are reported with their exact path, and a file with a YAML error keeps its previous version on reload.

**Behaviour options (`config.yml`):**

| Option | Default | Meaning |
|---|---|---|
| `whitelist-template` | `whitelist` | Use `maintenance` if the whitelist is how you close the server for maintenance |
| `restyle-technical` | `true` | Neutral screen for timeouts and other technical disconnects |
| `restyle-plugin-kicks` | `false` | Also restyle kicks by other plugins (off: they may be security relevant) |
| `restyle-confirmed-bans` | `true` | Restyle another plugin's login refusal only if Minecraft's ban list confirms an active ban |

## 🔣 Placeholders

| Placeholder | Value | Unknown → |
|---|---|---|
| `{player}` | Player name | – |
| `{reason}` | Ban reason or the original kick message | `placeholders.defaults.reason` |
| `{staff}` | Who banned (the ban's "source") | `placeholders.defaults.staff`; `[staff]` lines hidden. Console/RCON bans count as unknown (`hidden-staff-names`) |
| `{created}` | When the ban was made | empty, `[created]` lines hidden |
| `{expires}` | When a temporary ban ends | empty, `[expires]` lines hidden |
| `{remaining}` | Time left, calculated from the stored end date (`2d 5h 30m`) | empty |
| `{duration}` | Total ban length (end − start) | empty |
| `{date}` | Current date and time | – |
| `{ban_id}` | Ban id | Vanilla bans have no id, so `[ban_id]` lines are hidden |
| `{ip}` | Player's address | – |
| `{online}` `{max}` | Players online / slots | – |
| `{server}` `{website}` `{discord}` | From `branding` | – |

Dates use `placeholders.timezone` and `placeholders.date-format`.

## 🎮 Commands & permissions

Alias: `/edisconnect`. All permissions default to op; `eepydisconnect.admin` grants all of them.

| Command | Permission | Description |
|---|---|---|
| `/eepydisconnect` | – | Plugin info |
| `/eepydisconnect help` | – | Commands you can use |
| `/eepydisconnect reload` | `eepydisconnect.reload` | Reload config, messages and templates |
| `/eepydisconnect templates` | `eepydisconnect.preview` | List templates (● enabled, ○ disabled) |
| `/eepydisconnect preview <template>` | `eepydisconnect.preview` | Show a template in chat with example values |
| `/eepydisconnect test <template> [confirm]` | `eepydisconnect.test` | Disconnect **yourself** with that screen to see it for real. Asks for `confirm` first and never creates a ban |
| `/eepydisconnect debug` | `eepydisconnect.debug` | Versions, behaviour, how many disconnects were restyled or left original, ban list sizes |

## 🧩 Compatibility

| Plugin / feature | Status |
|---|---|
| Vanilla `/ban`, `/ban-ip`, `/kick`, `/pardon`, whitelist, `/stop`, `/restart` | ✅ Tested live |
| EssentialsX `/ban`, `/tempban`, `/ban-ip` | ✅ These store bans in Minecraft's own ban list, which EepyDisconnect reads, so temporary bans show their end date. Not tested with EssentialsX installed. |
| EssentialsX `/kick` | Kicks with cause `PLUGIN`, left as EssentialsX designed it unless `restyle-plugin-kicks: true` |
| LiteBans, AdvancedBan | Not integrated: they keep their own ban database and send their own, configurable screens. EepyDisconnect recognises those as foreign messages and does not touch them. Use their message settings to match the eepy look. |
| Anti-cheat, login and anti-VPN plugins | Not touched: their messages are not vanilla ones and plugin kicks are left alone by default |
| EepyTab, EepyMOTD, EepyEssentials | ✅ Run together on the test server. EepyMOTD's optional maintenance join block uses its own message and is not changed. |

**Detection is deliberately strict.** A message is only restyled when it is Minecraft's own refusal (recognised by its translation key or the exact spigot.yml text), when the kick cause says what happened, or when the vanilla ban list confirms an active ban. Everything else keeps its original text.

## ⚠️ Known limitations

- **The disconnect screen is plain text.** The client shows centred lines in the vanilla font with colours, gradients and bold. It doesn't support clicks, hovers, images or a custom layout, and links can't be clicked there. Very long lines wrap on small windows; the bundled lines stay under about 50 characters.
- **The title above the screen** ("Failed to connect to the server" / "Connection Lost") is drawn by the client and can't be changed.
- **The shutdown screen:** on `/stop`, Paper disables plugins before it disconnects players. So EepyDisconnect itself disconnects online players with the shutdown screen while it is being disabled (only when the server is really stopping, not on a plugin reload). Other plugins are still enabled then and see a normal quit.
- **`{staff}` for kicks:** vanilla `/kick` doesn't record who kicked, so kick screens have no moderator line.
- **`{ban_id}`:** vanilla has no ban ids, so the line stays hidden. Ban id plugins aren't integrated.
- **Whitelist and server-full detection** compare the refusal text with `messages.whitelist` / `messages.server-full` in `spigot.yml` (read on load). If another plugin sends exactly that text, it is styled as well.
- **Not tested in game:**
  - EssentialsX, LiteBans and AdvancedBan installed next to EepyDisconnect
  - online-mode accounts (the test server ran offline; the login flow is the same)
  - the `server-full`, `afk` and `generic` screens in the real client (they were verified with protocol bots, which receive the exact same text)

## 🔨 Building

```bash
./gradlew build
```

The jar is written to `build/libs/EepyDisconnect-<version>.jar`. Gradle downloads a Java 25 toolchain if needed. To target another Paper version, change `paperApiVersion` and `apiVersion` in `gradle.properties`.

## 📄 License

[MIT](LICENSE)
