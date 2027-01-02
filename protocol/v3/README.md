# Protocol v3

The wire between the mod and Hall for one person with several accounts, guests, a channel of our own, levels and the shop. [frames.json](frames.json) has one example of every frame. Both sides must read and write exactly those in their tests. v2 keeps working beside it until nobody uses it.

## Rules

- JSON text frames over `GET /api/v3/ws`, subprotocol `<slug>.v3`, with a Minecraft session as the bearer token. Start at `POST /api/v1/auth/minecraft/challenge` and send the usual proof to `POST /api/v3/auth/minecraft/complete`. Even an unlinked account gets a session, which can only wait for access.
- **Ignore what you don't know.** Unknown fields and frame types are skipped, never an error. New things need no capability list.
- **Every request has an `id`.** The answer is one `ack` with the same `id`. Sending it again returns the first answer and does nothing twice. Hall checks the current relay grant before returning a stored answer for a `line` or `event`.
- **The socket is for news.** Read lists over HTTPS while their screen is open. They answer with an `ETag`. Send the same session for private lists. The territory map is public.
- Client frames can be up to 8 KiB and server frames up to 64 KiB.
- The mod can send up to 400 characters in `say.text` or `line.text`. Hall sends at most 4,000 characters in `chat.text` for every source, including expanded emoji and resolved names. Count Unicode code points.
- Hall checks the final Discord post after expanding emoji and mentions. If a `say` would exceed 2,000 UTF-16 code units on Discord or 4,000 characters in the room, Hall refuses it with `too_long`. Neither side gets a partial line.
- The client never earns, pays or decides anything. It asks, the server answers.
- The mod may show a raid, war, world event or lootrun it just saw before Hall can read it from Wynncraft. That is only a picture: Hall’s count replaces it and alone decides the reward.

## Who may do what

A person is a Discord user. An account is a Minecraft account that belongs to one person. Being allowed in belongs to the person, passing on guild chat belongs to the account.

| `access.state` | Means |
|---|---|
| `member` | One of the person's accounts is in a home guild |
| `guest` | Has a pass until `until` or holds a guest role (no `until`) |
| `unlinked` | No Discord user yet. `link` opens the Discord server. Run `/link` there to sign in at Wynncraft and link all profiles on that login |
| `none` | No room access right now. Hall includes `person` and `accounts` when it can confirm who owns the account |

`access` comes first and again whenever a link, guild membership or pass changes. Nobody reconnects for that.

`access.guild` is the playing account’s guild UUID, matching `guilds[].id` in `GET /api/v3/territories`. Only that account receives it. Hall uses the home roster or an existing player profile check, including for guests. Each `access` replaces the previous value. If omitted, clear the map highlight. Only `relay` grants permission to report guild chat.

When the guild roster goes stale, Hall sends `{"type":"access","state":"none"}`. The missing `person` means Hall cannot confirm the owner right now. Keep the last known `person` for this account, but pause room access until Hall admits the player again. Only a `guest_ended` notice means a guest pass ended. The `stale_roster` sequence in [frames.json](frames.json) shows the three `access` frames as the roster expires and recovers.

**Guild chat is only passed on with a `relay` grant.** Only an account that is in a home guild right now gets one. Without it the mod has no reader for guild chat at all. When a grant ends or changes, discard queued `line` and `event` reports for the old grant. The server refuses a report with an old grant, another guild, or an author who isn't on that guild's roster, and neither stores nor logs its text.

**Guests see guild lines and their quoted text only when `guild_chat` in `access` is true.** A guest role uses its own sharing setting. Otherwise, a pass follows the server default unless the inviter chose a value for that pass. Hall always hides guild relay reports and players’ worlds from guests.

In `people.set[].accounts[]`, members can see `world`. Guests with `guild_chat` get only `online` (`true` or `false`) when the roster makes that status public. Other guests get neither field. A missing status means unknown. When sharing changes, discard the previous list at `access`. Hall follows with a fresh `people` list starting with `full: true`, as in `guest_presence` in [frames.json](frames.json).

Admitted players can see their own progress and history, shop, wear looks and swap a daily quest. Members and guests with `guild_chat` can see scheduled events, join, leave and receive notices. Guests must join before playing. Their progress is personal (`guild: false`, one out of one). Only home play advances a shared goal. A shared goal must succeed for anyone to earn its reward.

## From the mod

| Frame | When |
|---|---|
| `hello` | First. `after` is the last `seq` seen |
| `say` | A message in our own channel, or a reply |
| `line` | A line of guild chat this account saw |
| `event` | A guild event this account saw. The `event` object is exactly v2's, for all of its kinds (`../v2/client_guild_event_*.json`), and `actor` is v2's `actor_username` |
| `do` | One action: `wear`, `buy`, `gift`, `swap`, `join`, `leave`, `finish` |

Keep text the player is still typing in the input box through disconnects and all access changes. Never send it to another channel.

On `none` with the same or missing `person`, return unconfirmed `say` messages to the player as drafts. Never resend them automatically, even when access returns. On `unlinked` or a different `person`, discard those messages and any drafts returned from them.

## From Hall

| Frame | Holds |
|---|---|
| `access` | State, own accounts, whether guild chat is visible, the relay grant with its roster |
| `people` | Everyone's public side: name, accounts, rank, level, look, guest, where they play. `full` replaces the list, otherwise `set` and `remove` |
| `chat` | One message. `seq` only grows. `source` is `channel`, `discord` or `guild`. `ping` is true when it should sound for you |
| `gone` | A message was deleted |
| `ack` | The answer to an `id`. `image` asks this one client for an item picture |
| `me` | Your private XP, coins, quests and equipped looks. Each frame replaces the last. A disabled section is null. A null wallet hides reward amounts. |
| `moment` | A private update for `level`, `coins`, `progress`, `card`, `event`, `gift` or `cheer`. `cheer` names someone else who reached a tenth level in `from`. Ignore unknown kinds. |
| `notice` | A code, a short text and maybe a link |

After `hello`, Hall sends `access`. If admitted, the player receives `people` with `full`, `me`, then up to 200 messages after `after` from the last ten minutes. Older ones are left out without a word. New guests get no old messages. For role guests each connection starts a fresh visit, since a role may have changed while offline.

`me.quests` holds daily, weekly and guild quests. Each has an `id`, `kind`, instruction in `text`, `icon`, exact 64-bit `done` and `goal`, UTC `ends_at` and `state`. Cap the drawn bar at the goal. The count can go higher. Each quest has its own `coins` reward when Wallet is on. A weekly quest can have `other` with its own `text`, `done` and `goal`. Either route earns the same single reward. Guild quests include a contributor count in `people`.

A quest starts `open`. A daily quest with `can_swap: true` can be replaced once per UTC day. Send its ID as `card` in a `do` frame with `action: "swap"`. The replacement gets a new ID in the same slot. A quest can be `settling` while Hall waits for a late reading. A `paid` quest earned its reward. A `finished` quest completed without payment. Quests need no claim.

Wynncraft publishes personal counts only after a player leaves the world. To be paid at once, the mod sends `action: "finish"` with the `kind` the player just finished: `raid`, `war`, `world` or `lootrun`. Hall raises its own count by one and settles quests, XP and events. Wynncraft's later number only pays what goes beyond that count, so nothing is paid twice. Each account can be 50 per kind ahead of Wynncraft. Send a report only on the connection that was open at that moment, never again after a reconnect: by then Wynncraft's number may have paid it. Without a report, play counts when Wynncraft publishes it.

A `progress` moment names a quest or event by `id`, `text` and `icon`. The player added `by` towards `goal`. The bar now shows `done`, capped at the goal. These are 64-bit counts in the same units as the bar. A shared event has `guild: true` and shows the guild total. Only contributors receive their own progress. An event with `individual: true` shows only your progress against your own goal. Other events without a shared goal show participation out of one. When `must_join` is true, members must join first too.

Hall sends changed `me` first, combines steps for the same bar over 200 ms and never replays them. A completed quest sends each recipient one `card` moment with its `id` and the instruction they finished. Without `coins` it shows a tick. Any moment with `preview: true` is a private demonstration. It changes no state and needs no refresh.

When a pass expires or an inviter ends it, Hall sends `access` with state `none` followed by one `guest_ended` notice. A temporary loss of Discord membership data can also suspend access, but does not send this notice.

Every new `chat` includes `author` with the in-game name for `guild` or the sender’s display name at send time for `channel` and `discord`, to use when `from` is missing from `people`. A `guild` line also has the guild’s `tag` and the sender’s in-game `rank`, and a quoted one its `author`.

Each client shows a `seq` once. A line from a home guild isn't sent to clients playing in that guild, because the game shows it already.

## Refusals

An `ack` with `ok: false` gives one `reason`. The mod can show its own wording. Use a generic refusal for an unfamiliar code.

| `reason` | Meaning |
|---|---|
| `no_access` | Hall cannot confirm access to the room for this account. |
| `invalid` | The request is malformed or its contents are invalid. |
| `invalid_id` | Another account already used this report ID. |
| `too_long` | The message exceeds the input, room or Discord limit. |
| `slow_down` | The person sent too many messages in quick succession. |
| `unknown_message` | The reply target is missing, expired, deleted or hidden. |
| `no_relay` | This account has no current relay grant for that guild. |
| `unknown_author` | Hall cannot find the line's author on the guild roster. |
| `unknown_actor` | Hall cannot confirm who performed the guild action. |
| `observer_inactive` | A reporting account stopped relaying before confirmation. |
| `capability_missing` | The reporter cannot relay this kind of event. |
| `membership_changed` | The author left the guild before confirmation. |
| `not_corroborated` | No second person confirmed the report in time. |
| `event_rate_limited` | This account reported too many guild events. |
| `internal_error` | Hall could not save the report. |
| `unavailable` | The action is unsupported, disabled or no longer available. |
| `not_owned` | The person does not own that look for this slot. |
| `already_owned` | The person already owns that look. |
| `offer_changed` | The item changed. Reload the shop and confirm again. |
| `too_expensive` | The person has too few coins for that look. |

## Over HTTPS

Examples are under `https` in frames.json.

| Path | Holds |
|---|---|
| `GET /api/v3/territories` | Public map of guild ownership and resources. No session required |
| `GET /api/v3/shop` | Sections in guild order. Each has a label, total and the first nine item IDs. The top-level `items` supplies each item once. Request `section=new`, `section=owned` or a kind for 20 at a time. Pass that section’s `next` as `after` until null. Each item has a `revision`, optional `ends_at` and optional `remaining`. Owners keep retired items with a null price. |
| `GET /api/v3/looks?ids=name-dawn,frame-ring` | Public styles for up to 20 IDs, including equipped looks outside the current shop page. No balance or ownership. |
| `GET /api/v3/history?before=` | Your own XP and coins, each with its reason |
| `GET /api/v3/events` | All coming and running events in start order. `icon` names a picture in lower case. Use `event` for unknown names. |
| `GET /api/v3/emoji` | The Discord server's emoji, for completion and for typing `:name:` |
| `GET /api/v1/guilds/pings` | Role shortcuts, unchanged from [pings.md](../pings.md). Members only |
| `PUT /api/v3/images/<id>` | An item picture as PNG, at most 1024 × 2048 and 64 KiB, only after an `ack` with `image` |
| `POST /api/v3/reports` | A bug report as `multipart/form-data`: first `payload_json` with `text` (1,500 characters), `name`, `mod`, `minecraft`, `system` and `mods`, then up to four files as `files[0]`, `files[1]` and so on, 8 MiB together. Any valid session can send one, also without a link. Hall answers 201 once Discord has it, 503 `reports_off` without a channel for reports and 429 after five in an hour. The mod removes chat, folder names and tokens first |

While the map is open, fetch `/api/v3/territories` every 10 seconds. Send the previous `ETag` in `If-None-Match`. A 304 keeps the list. A 404 means the feature is off. A 503 means Hall has no fresh scan. Use neutral outlines when no current list is available.

A 200 replaces the whole list. `territories[].name` matches Wynncraft exactly. `guild` is a zero-based index into this response’s `guilds`, or null for unclaimed land. Each guild has a UUID `id`, a `name`, a `prefix` and an integer `color` (24-bit RGB). `since` is the capture time in Unix seconds or null when unknown. `hq` is true for a known headquarters.

`treasury` and `defences` run from 0 (very low) to 4 (very high). `base`, `production` (both per hour), `stored` and `limit` are five numbers each, in the order emerald, ore, wood, fish, crop. `base` is the output without upgrades. A territory makes double when it is twice the usual: 18,000 emeralds or 7,200 of a resource. It says nothing about whether the territory makes that resource at all, `production` does. Hall leaves a field out when Wynncraft doesn't state it.

Send the `revision` and `price` displayed when Buy was pressed with `do.buy`. Dismiss confirmation if the offer changes. The top-level `revision` tracks settings changes. An empty shop has no sections. Hide the tab when the list is empty.

An item is `new` while on sale for the first 14 days after it first appeared. The `line` background takes colors or a picture.

A look's `kind` says where it goes and `style` how it is drawn: `name` and `accent` have one or two `colors` and maybe an `effect`, `frame` and `badge` carry a still picture in `art` (standard base64 of RGBA bytes in row order, four bytes per pixel, `width` and `height` each 1–32), `title` and `greeting` have a `text`, `sound` a `sound` the mod ships. A client skips a kind, art or effect it doesn't know.

## Text

- Discord emoji stay as Discord writes them, `<:name:id>` or `<a:name:id>`. The mod loads `https://cdn.discordapp.com/emojis/<id>.png`, or `.gif` when animated, and shows `:name:` until it's there or if it fails. In the other direction Hall turns a known `:name:` into the emoji.
- People and roles arrive as plain `@Name`, already resolved. `ping` says whether it's you.
- Pictures are in `files`. When the files are the whole message, `text` is the empty string (`""`). The mod only loads from `cdn.discordapp.com` and `media.discordapp.net`. PNG, JPEG and GIF are drawn, anything else opens in the browser.

## Names

The wire says `coins`, `level` and `look`. What a guild calls them, and every icon, is in `branding.toml`.
