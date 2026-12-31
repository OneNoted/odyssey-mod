# Discord

One gateway per process, one REST client per bot. Each route bucket sends one request at a time. Unrelated buckets can proceed during a slow request. The transport uses Blood's HTTP and TLS packages. Both TLS and the crypto primitives are unaudited. The tests use synthetic certificates and fake credentials.

## Running

Pass a redacted bot token, guild and application snowflakes, and `Intents.for_bot(audit)` in `Config`. Enable **Server Members** and **Message Content** in the developer portal. Grant permissions only for features the guild enables, including Manage Webhooks, Manage Roles, Create Events and View Audit Log where needed.

Create `rest = Rest.new(config)` once and use `defer { rest.close() }` in its owning scope. Call `run(rest, stop, on)` with Blood's host services. Set the atomic stop flag to shut down. The callback runs on the socket loop. Hand off work immediately, retaining `Dispatch.arrived_ns`. A Ready or Resumed notification precedes the corresponding raw Dispatch. All event names pass through. Unknown events can be ignored. Treat event JSON, outgoing frames, webhook URLs and REST responses as sensitive.

A fresh login checks [Discord's session budget](https://docs.discord.com/developers/events/gateway#session-start-limit-object). Hall uses `run_guarded` to space fresh starts for its one shard across processes. Before Identify, Hall records only the application ID, time and spacing in `hall.gateway_starts`. Starts less than three minutes apart double the five-second gap up to two minutes. Once the final tenth of the daily budget remains, the client spreads starts across the time until reset and reserves the last one. A fatal close needs an operator or configuration change. Resume uses the URL from READY and consumes no starts.

## Sending

Provide `std.sys.Host`, `http.DnsLookup`, `http.ClientFetch(http.ClientFetchConfig {})` and `discord.Online`. Share the same client with the worker so discovery and API calls use one rate limiter. Send raw v10 paths such as `/guilds/123/emojis` and JSON with `Rest.call`. The client fixes the origin and uses no redirect or retry middleware. Pass the original webhook URL to `webhook_post` or `webhook_edit`. Interactive controls require an application-owned webhook.

- Messages default to no mentions. For selected users and roles, pass `"allowed_mentions":{"parse":[],"users":["123"],"roles":["456"]}`.
- Supply up to ten files, each at most 8 MiB. On edits, list existing attachments to keep using their string IDs. The client adds numeric IDs for new uploads.
- A refused 429 or a failure known to precede a write can be retried. After an uncertain write, only GET, PUT, DELETE and channel message creation with `repeat: .Nonce` plus a unique string nonce can retry. Reconcile a `sent: true` error before trying again. Error values omit response text and URLs.
- Hand an INTERACTION_CREATE dispatch to `parse_interaction(data, arrived_ns)`. Call `i.answer(rest, reply)` within three seconds. Defer before slow work and edit the original before sending followups. Use `components([...])` to serialize builders and set flag 32768 on V2 messages. Set it on the edit after a defer.
- Derive a `Cid` with a persistent 32-byte secret and a purpose. Include the actor ID in the purpose for a private form and derive it again from the submitting user. Version 1 authenticates the kind and payload. The handler must still enforce the actor, guild, expiry and single-use database checks.

For offline work provide `std.sys.Clock.Test`, `std.sys.Random.Fixed` and `discord.Offline`. Queue HTTP outcomes with `Fake.push` or `Fake.reply`. Feed text, close codes and monotonic nanoseconds directly to `Session.receive`, `closed` and `tick`.
