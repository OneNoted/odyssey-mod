# Release jobs and link readers

Move all three paths together with the rest of the backend. Use the same `AUTOMATION_CONFIG` JSON and the same public HTTPS origin in `HALL_ORIGIN`. No new bot intent is needed. The bot needs View Channel, Read Message History and Send Messages on each destination, plus Attach Files for a build.

```json
{
  "destinations": {"builds": "80"},
  "clients": [{
    "id": "ridge-release",
    "destinations": ["builds"],
    "allow_files": true,
    "auth": {
      "type": "github_actions",
      "repository": "ridge/miner",
      "repository_id": "73",
      "owner_id": "42",
      "workflow": ".github/workflows/release.yml",
      "refs": ["refs/tags/v*"]
    }
  }]
}
```

The publishing job needs `id-token: write`. Request a [GitHub Actions ID token](https://docs.github.com/en/actions/reference/security/oidc) for the public origin followed by `/api/v1/automations`. Hall checks the signature against the fixed GitHub key set, the issuer, audience, times, push event, workflow, repository and owner IDs, ref and subject. A configured `environment` must match. `subjects` replaces the default standard and immutable subject formats with an exact list. Hall refuses overlapping policies at startup.

For a separate reader use `read_links: true`, no destinations and an `auth` object with `type` set to `token`, `sha256` set to the lowercase SHA-256 digest of a random token and `expires_at` set to an RFC 3339 timestamp. Use at least 32 random bytes encoded as base64url. Keep raw tokens in the caller's secret store. Send one Authorization header with the Bearer scheme. Each caller gets 30 requests per minute. Hall admits eight automation requests at a time.

* `GET /api/v1/links` returns the guild ID and the Discord user ID, Minecraft UUID and username for each main account, ordered by Discord ID.
* `GET /api/v1/version` returns the tested Git tree from `HALL_TREE`. This public probe needs no bearer token.
* `POST /api/v1/automations/{destination}/messages/{key}` takes plain JSON text or one coloured Components V2 release card. The card contains text, dividers and up to four files, 8 MiB together. Use the publisher's multipart layout with a JSON part named `payload_json` (64 KiB) followed by the files as `files[0]`, `files[1]` and so on, in the order the card shows them. Mention parsing is always disabled. General embeds and arbitrary interactive components are outside this API.
* Add `?dry_run=true` to check a post and receive the normalized payload and digest without claiming a key. Clients with `allow_send: false` can only run preflight checks.
* `GET` on the same message path reads the receipt and current message. Check the content as well as `verified_at` because messages can change.

Reuse the same key on retry. The first successful POST returns 201 after Hall reads the bot message and verifies the uploaded bytes. A repeat verifies again and returns 200. A changed channel or payload returns 409. A structured rejection releases the claim. An uncertain write without an ID stays claimed in `automation_messages` even after restart. Check the channel before reconciling such a receipt. Never use a fresh key to retry an uncertain release.
