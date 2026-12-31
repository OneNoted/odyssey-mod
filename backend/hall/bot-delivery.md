# Bot delivery

A worker with its own Postgres connection calls `deliver_bot(mut db,rest,bot_id)?` under a [BotQueue](bot_delivery.blood) layer. Use the same REST client as the gateway and the bot user ID from READY. The caller schedules another pass when there is more work. Keep calls off the socket loop. This does not start a worker or change ownership.

Each layer owns its SQL. [AuditQueue](audit_delivery.blood) uses the audit journal and [the tests](bot_delivery_tests.blood) include a second table.

* Claim only the oldest pending row in a lane. A busy or delayed head blocks later rows in that lane. Commit the lease before sending and advance a fencing counter on every claim.
* Keep a stable nonce of at most 25 bytes across retries. Set `since_ms` to zero on first send and the earliest possible send time in Unix milliseconds after a possible write, including a crash. Supply an exact embed footer or the first component ID with an optional identifying string. Use a unique marker across the bot's posts in that channel.
* Render the JSON object and any uploads. Only supply `without_files` if a post without its files still makes sense. Mention parsing defaults to off.
* Record the result only against the same lease generation. Retry and unknown carry a delay in seconds. Keep uncertain work for readback. A rejected payload needs correction. Permissions and transient failures can recover.

The worker reserves 120 seconds for each lease. It starts a request only if the REST client’s 30-second deadline fits before the final ten seconds. The bot needs View Channel, Send Messages and Read Message History for recovery, plus Embed Links and Attach Files for the audit log. History lookup checks up to 1,000 messages. An incomplete read holds the head for another pass. A complete negative read after five seconds permits a retry with the same nonce. Discord can forget a nonce and an edited or deleted message may lose its marker. There is no atomic commit across Discord and Postgres.
