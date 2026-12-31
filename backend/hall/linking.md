# Account linking

The released mod retries after `identity_not_linked`. The next proof sees the committed UUID and creates a session. The browser never gets the mod's bearer token.

## Setup

Set `WYNN_OAUTH_AUTHORIZATION_URL` to the URL generated for a private app with only the `identify` scope. Set `WYNN_OAUTH_CLIENT_ID` and `WYNN_OAUTH_CLIENT_SECRET` together with it. The redirect must be the public Hall origin followed by `/auth/wynn/callback`. If supplied, `WYNN_OAUTH_REDIRECT_URI` must match it exactly. Leave all three app settings unset to disable linking. The local play server disables linking.

Keep the existing Discord application, guild and role settings. The bot needs the `applications.commands` scope and access to Get Guild Member in that guild. Linking adds no gateway intents or bot permissions. Never run two servers with the same bot. They would race to answer an interaction.

Use HTTPS outside loopback. Keep full request URLs, headers and bodies out of access logs, including proxy logs. The private link contains a token and the callback query contains a one-time code and state. Configure trusted proxy IPs or CIDR ranges with `HALL_TRUSTED_PROXIES`.

## Boundaries

[commands.blood](commands.blood) lists each slash command once and routes by its owner. The synchronizer replaces the guild command list. New private controls use a versioned `discord.Cid` scoped to the guild and actor. Public item buttons require the original channel and message.

A dedicated link worker handles the [Wynncraft exchange](https://docs.wynncraft.com/modules/o-auth-2/exchange-oauth-token) and Discord lookups. The picker names the recipient by their Discord username, with a fresh lookup if it is missing. The final membership check supplies the name on the success page. If the lookup stalls, reopening the picker invalidates the first submission. Minecraft sign-ins have their own queue and two workers. The event loop claims each step before queuing work and checks expiry again on completion. It never holds a transaction across a network request. [S256](https://docs.wynncraft.com/oauth2/authorizing-an-application) binds the code to a verifier derived from the app secret, random browser cookie and state. Only the challenge leaves Hall before the exchange. No verifier goes into the database.

Pending unlink confirmations expire on restart. The minute sweep deletes attempts a day after expiry.

## Accounts

Run `/link` once per Wynncraft login. Choose a main account on the confirmation page. Hall adds every profile returned by that login and keeps the profiles from earlier sign-ins. Choosing a main changes which account appears in the mod. `/unlink` removes all accounts and their sessions.

Hall writes `hall.accounts` and the main row in `identity_links` together. Moving an account ends its sessions, promotes the oldest remaining account if necessary and queues a DM to the previous owner in `hall.account_moves`. The worker makes up to four attempts with the same nonce. A closed inbox can prevent delivery. A sign-in started before a conflicting change must start over.

The v3 completion endpoint issues a twelve-hour session after Minecraft proof, including for an unlinked account. Only the digest is stored in `hall.room_sessions`. An unlinked player can wait on the socket and open the Discord server to run `/link`. Each access refresh looks up the current owner by UUID.

## Delete my data

Run `/unlink`, choose **Unlink and delete my data**, then confirm again. Ordinary unlink keeps your progress. Deletion signs out all accounts and removes your progress, purchases, event sign-ups, guest access, chat credit and application answers. Withdraw open applications first. Hall can close an accepted application or invitation if the player is already on the guild roster or has left the server.

For someone who has left Discord, an operator can run `hall forget <discord id>` with Hall’s `DATABASE_URL` and `WYNN_OAUTH_CLIENT_SECRET`. This also withdraws any open applications. It needs no bot token. If the person unlinked earlier, list their verified Minecraft UUIDs after the Discord ID, separated by spaces. Hall refuses the whole request if another person has linked one of those accounts. Both paths use one transaction. Repeating the request during the pause leaves its deadline unchanged.

You can link again after 24 hours and start from zero. Hall keeps a keyed digest of the Discord ID and the deadline until the next minute sweep after expiry. Changing the OAuth secret during that day ends the restriction early.

### What stays

- Nothing is deleted from Discord. Staff notes and other people’s messages may still name you. Deletion does not recall deliveries already sent or in flight.
- Moderation records stay. Hall sweeps message snapshots after 30 days and completed audit events after 90 days. Pending deliveries can last longer. Copies in the moderators’ Discord channel stay until someone deletes them.
- Anonymous guild activity has no expiry. Application decisions and closed vote totals stay. Open reviews lose your vote. Other people keep their own records. The guild audit records the deletion without your name.
- Hall can only match game history to accounts it can still identify. A previous unlink can leave history under a UUID with no remaining link to a Discord ID. Shared bridge metadata expires after 30 days. Sign-in challenges with IP addresses have no person ID and expire from storage a day after their deadline.
- Guild roster updates and new Discord activity can create new records even without a link. Deleting live data does not rewrite existing backups or external logs.
