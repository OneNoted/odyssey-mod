# Your guild’s first chat

Fork this repo and enable **Actions** on GitHub. You need Manage Server in Discord, a domain and a Linux x86-64 host with Git, Docker Compose and OpenSSL. GitHub builds both mods.

## Sign and name the mod

On your host, make a key once and back up the private file.

```sh
(umask 077; set -C; openssl genpkey -algorithm ED25519 > ~/guild-release.pem)
openssl pkey -in ~/guild-release.pem -pubout -outform DER | openssl base64
```

In GitHub **Settings → Environments**, create `mod-release`. Allow only branch `main`, then save the private file as environment secret `MOD_SIGNING_KEY`. Edit [branding.toml](../branding.toml) on GitHub.

- Pick a name, lowercase slug, command without `/`, HTTPS address without a path and two hex colours. Draw a 12×12 emblem with `#` and `.`.
- Keep one `[[home_guild]]` per exact name and 3–4 letter tag. Rename the currency. Replace or remove application tracks and emoji.
- In `[updates]` set `key` to the printed public line and `releases` to `https://github.com/OWNER/REPO/releases` for your public fork.

## Connect Discord and Wynncraft

Clone your fork on the host. Run `install -m 600 .env.example .env` inside it once. Fill in `.env` in order.

1. Generate the password with `openssl rand -hex 24`.
2. [Create a Discord app](https://discord.com/developers/applications). Copy the application ID. Under **Bot**, enable **Server Members** and **Message Content**, reset the token and copy it. Leave Interactions Endpoint URL blank.
3. Replace `APP_ID` and open this invite. Check the permissions in your private channel too.
   ```text
   https://discord.com/oauth2/authorize?client_id=APP_ID&scope=bot%20applications.commands&permissions=536988672
   ```
4. Enable **Advanced → Developer Mode**. Copy your server, chat channel and member role IDs. Give yourself the role.
5. [Create a private Wynncraft app](https://docs.wynncraft.com/oauth2/creating-an-application). Redirect to your HTTPS address plus `/auth/wynn/callback`. Select only `identify`. Copy the client ID, secret and full authorization URL.

## Start chat

Point your domain at the host. Use it in this Caddyfile. Keep URLs out of logs.

```caddyfile
chat.example.org {
    @private not path /api/* /auth/* /link/*
    respond @private 404
    reverse_proxy 127.0.0.1:8080
}
```

Compose builds Hall unless you set `HALL_IMAGE` in `.env` to the full `Deploy` image with digest from a successful CI summary.

```sh
docker compose run --rm hall check && docker compose up -d
```

Run `/link` in Discord. Change roles or channels in `/settings`. On GitHub, edit [the release note](../mod/RELEASE.md), then raise `version` in [gradle.properties](../mod/gradle.properties) on `main`. Install your Minecraft version’s JAR from **Releases** with Fabric Loader and Fabric API. Join Wynncraft, use `/p chat` if your command is `p`, send a line and reply from Discord.

## More than chat

Add `HALL_FEATURES=audit,progression` to `.env` with your [choices](../backend/hall/README.md), then repeat the start command.

- `applications` needs tracks and review channels. `prune` grants message cleanup through `/prune-access`.
- `audit` needs a private `DISCORD_AUDIT_LOG_CHANNEL_ID`. `territory` needs a separate `DISCORD_TERRITORY_CHANNEL_ID`.
- `progression` enables events and levels. Turn on **Record play**. For `guests`, the top-level HTTPS `download` URL in branding is optional.
- `panel` needs [your roles](../backend/hall/panel.example.toml) below the bot, `guild/panel.toml` and `HALL_PANEL=/srv/guild/panel.toml`.
- `automation` posts releases with [AUTOMATION_CONFIG](../backend/hall/automation.md) and GitHub variable `HALL_ANNOUNCE=true`.

For all features use this invite instead. Review server, role, thread, message, audit and event permissions.

```text
https://discord.com/oauth2/authorize?client_id=APP_ID&scope=bot%20applications.commands&permissions=17988128468128
```

## Back up and update

Save a private backup before updating.

```sh
(umask 077; docker compose exec -T postgres pg_dump -U hall -Fc hall > ~/hall.dump)
```

Run `git pull` and `docker compose build hall`, or update your pinned digest and run `docker compose pull hall`. Repeat the check and start command.

To replace current data, run `docker compose stop hall`, restore, then check and start again.

```sh
docker compose exec -T postgres pg_restore -U hall -d hall --clean --if-exists -1 < ~/hall.dump
```
