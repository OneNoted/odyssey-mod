# Odyssey

One mod, one server and one Discord bot for a [Wynncraft](https://wynncraft.com) guild.

**In the game**
- Guild chat and Discord in one place, with replies, pictures and role pings
- A world map with territories, places and search
- Lookup for every item, ingredient and recipe, also beside your inventory
- Levels, quests and events for the whole guild
- A HUD you arrange yourself

**In Discord**
- Chat bridge, account linking through Wynncraft, guest passes
- Applications, audit log, territory alerts and events
- Everything is set up with `/settings`

The mod runs on Minecraft 26.4 and 1.21.11 with Fabric. [Download the latest version](https://github.com/OneNoted/odyssey-mod/releases/latest). It keeps itself up to date.

## Use it for your guild

Nothing here is tied to one guild. Fork the repository, change [branding.toml](branding.toml) and follow [the setup guide](docs/setup.md).

## Work on it

| Folder | What it holds |
|---|---|
| [mod](mod/README.md) | The Fabric mod, one source tree for both Minecraft versions |
| [backend](backend/hall/README.md) | The server and the Discord bot, called Hall, in [Blood](https://github.com/anomalyco/blood) |
| [protocol](protocol/v3/README.md) | What the two say to each other, with examples both must pass |

With [mise](https://mise.jdx.dev) installed, `mise run mod` builds and tests the mod, and `mise run backend` checks the server. The server's tests need [a Postgres database](backend/hall/README.md#tests).

Never commit files or pictures from Minecraft or Wynncraft.

## Release the mod

Raise `version` in [mod/gradle.properties](mod/gradle.properties), replace [mod/RELEASE.md](mod/RELEASE.md) with a short note for players and merge. GitHub publishes the files that were already tested. [The setup guide](docs/setup.md#sign-and-name-the-mod) explains the signing key.

## License

[MIT](LICENSE)
