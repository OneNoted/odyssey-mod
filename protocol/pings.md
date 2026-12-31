# In-game role shortcuts

Clients with an autocomplete menu can request `GET /api/v1/guilds/pings` over HTTPS with the mod session in `Authorization: Bearer <session>`. Send it only when the player opens the menu. Never put the session in a URL.

A successful response is a JSON array, possibly empty.

```json
[{"name":"Defense","aliases":["def","defend"]}]
```

Show the name and insert `@` followed by a selected alias into ordinary guild chat. Names are display text. Aliases are lowercase ASCII letters, numbers and underscores, up to 12 characters. Matching ignores case. The list includes only enabled shortcuts for the current home member. A configured shortcut takes priority over a player with the same name. When a role ping is blocked, leave its shortcut as plain text. The server checks permissions and pauses again when it accepts the line. A suggestion cannot authorize a ping.

An invalid session or missing membership returns 401. A stale roster, a disconnected Discord directory or a standby returns 503. Hide suggestions on failure. Responses carry `Cache-Control: no-store`.

The v2 socket and sign-in payloads stay unchanged. When a ping is blocked, the original text still travels. A connected author can receive an existing v2 `error` frame with `code` set to `ping_skipped`. Display its message privately. Never resend the chat line.
