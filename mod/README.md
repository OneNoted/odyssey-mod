# The mod

A Fabric mod for Minecraft 26.4 and 1.21.11: one source tree, two jars. It needs Fabric API and nothing else.

| Command | What it does |
|---|---|
| `mise run mod` | Builds both jars into `build/*/libs` and runs every test that needs no game |
| `mise run ui settings` | Draws a screen to `build/ui`, bright and dark, at GUI scales 1 to 4. Add a time in milliseconds to see a moment: `mise run ui settings-opening 120` |
| `mise run play vulkan tour` | Plays a script in the real game, without a window or sound. Also `opengl` and `1.21.11`. Pictures land in `build/play`. Many scripts need Wynncraft's resource pack: set `WYNN_PACK` to its zip |
| `./screens.sh` | Looks at every page in nine window sizes and two fonts, and lists what overlaps, sticks out or can't be reached or seen with the keyboard. It runs with the tests too. |

## Where things are

| Folder | What it holds |
|---|---|
| `src/main/java/odyssey/ui` | The interface engine. It knows nothing about Minecraft, and the build fails if it tries to |
| `src/main/java/odyssey/settings` | Every setting, described once in `Settings.java`. The screen, the command, the file and the checks follow from that |
| `src/main/java/odyssey/hud` | The HUD: elements, layouts, magnets, making room, and the editor |
| `src/main/java/odyssey/lookup` | Everything in Wynncraft's public lists: reading, searching, what belongs together, and the screen. It knows nothing about Minecraft either |
| `src/main/java/odyssey/level` | The Level screen, and the timeline of the night sky |
| `src/main/java/odyssey/map` | The world map: movement, labels, tiles, pins, and the land painted from chunks the player has loaded |
| `src/main/java/odyssey/sidebar` | The items beside every inventory and chest: the grid at the wall, bookmarks and the view. No Minecraft here either |
| `src/main/java/odyssey/net` | Session proof, v3 socket, ordered requests, snapshots, HTTPS lists and signed updates |
| `src/main/java/odyssey/chat` | Guild packet shapes, replies, role shortcuts, item cards, picture cache and the channel overlay |
| `src/main/java/odyssey/home`, `src/main/java/odyssey/shop` | Who is online and where, a picture from chat, and the looks. Neither knows anything about Minecraft |
| `src/main/java/odyssey/game` | Everything that uses names both versions share |
| `src/mc26`, `src/mc1_21_11` | What differs: buffers, passes, the screen class and our hooks |
| `src/main/resources/assets/brand/shaders` | The shader, used by both versions and by `ui` |
| `src/preview`, `src/play` | The picture tool and the script for the real game. Neither is in the jar |

## How drawing works

A screen is a function from its state to a tree of nodes. When something changes, the tree is built, laid out in whole dots and painted into 80-byte records, one per rectangle, letter or icon. The graphics card draws them all in one call.

A page says what it shows, and `Node` decides where: rows, columns, `space`, `grow`, and one `scroll` area. `Parts.page` gives every page the same head, body and foot, and a window that follows the screen between 432 × 240 and 640 × 400 dots. `Parts.split` is the usual body: something large on the left, a scrolling list on the right. Only what is near the visible part of a list gets drawn. Arrow keys go to the nearest thing in their direction. Tests press things by name: `stage.press("Join")`. New pages don't use `at(x, y)`; it is for the map, the HUD and pages that haven't moved yet.

Everything stands still unless its view asks for motion. Two things move on every page without being asked: `Parts.meter` grows to its new value, and the left side of a `split` fades over when it says something else. Whatever answers the mouse or the keyboard is there in the same frame, and nothing leaves a trace behind. `Paint.same` names what is the same thing on every page, like the window, the tabs and your planet. Only when the page changes, it glides from its old place to its new one in about 180 ms, and the rest fades in where it belongs. The shader does the moving, so a moving screen sends 32 bytes per frame. `CalmTest` moves the pointer, types and clicks on every page and fails if the picture still changes in a later frame.

Every button, switch and knob is drawn by `Parts`. A button has a black face, an edge of one dot, a soft light inside its top and a dim step below in the edge's colour. Touching it lights the face and the edge in the same frame, pressing sinks it onto the step. The edge is grey; blue is only for a page's main action and red only for what deletes or refuses. What is chosen in a list gets a see-through ground and a thin line. Colour lives in the icons: `Icon` names one `Hue` for each, so a place is pink and a recipe lime on every page. Icons side by side share one surface, `Parts.bar`. An icon without a word beside it says its name the moment it is touched. A text field shows the words its `Edit` knows in blue: `edit.known(text -> spans)`.

Everything sits on whole dots of the game's font. `Screens.look` fails when a shape leaves that grid, and `Screens.read` when a text or an icon can hardly be read, in three themes, in high contrast and in the simple look.

Item icons come from our own sheet, `game/Cells.java`. Each icon is drawn once, up to eight per frame, and then moves, fades and scales like any other record. A view asks for one with `p.sprite(icon, x, y, tint)`.

Places and people in the world are `Thing`s: small pictures in full colour, one letter per dot, in `ui/Thing.java`. A new one is one line there. All of them are painted once, at the start, onto the same sheet as the players' heads, so each is a single record on the card. `p.thing(thing, x, y)` draws one on a page, `p.thing(thing, x, y, light, 2)` at twice the size, `chart.thing(…)` on the map with a light line around it. In high contrast and in the simple look a page shows the thing's one-colour `mark` instead. The preview `./ui.sh things` shows them all.

The map is a `Chart`: its records hold world coordinates and stay on the card. Moving it sends the same 32 bytes, because zoom and position are part of them.

If a hook is missing, the shader fails, or its first picture has no pixels, the same screen is drawn with plain boxes. The log says why.

## The HUD

An element is one class: a name, a size and a `paint` method, listed in `Hud`. `look` runs 20 times a second and says whether its content changed, and only then is the HUD painted again.

Text and icons that stand on the world without a surface go inside `p.outlined(() -> { … })`. The shader puts one black dot around them, in the same draw.

An element's place is a distance in dots from the nearest corner, edge or middle, so a layout fits every window. `Magnets` finds what a dragged element snaps to, `Room` moves the others out of its way, and `Layout` turns a layout into one line of text. The places are pixels, the distances dots.

`mise run play vulkan hud` plays through the editor. `PLAY_MODS=folder` adds other mods, such as Wynntils.

## How the lookup stays fast

The first time someone opens it, a background thread reads the list from a file on disk, about 750 KB for 9,700 entries, and builds the search. After that it asks Wynncraft at most once an hour what changed. Nothing waits for it: the screen shows what is there and repaints when a new list is published.

A search goes through every entry on each letter, without allocating. The game resolves an icon once, and we keep it. A model too large for its cell is made smaller, and one larger than any item could be shows an item frame instead. That happens when Wynncraft renumbers its models before the player's pack is new.

None of Wynncraft's data is in this repository or in the jar. Tests and pictures use invented items.

## How faces and looks get on the screen

`Portraits` keeps every face as 64 colours in one small file. It takes the skin from the game's own folder, or from Mojang's texture host when the game doesn't have it. When the game has never met a player, it looks them up at Mojang by account, the way it does for player heads: only for faces on screen, one every half second, and after a failure not for 30 seconds or longer. Opening the screen again brings that back to 30 seconds. Until then there is a plain square. A face is kept for a week. All faces share one picture on the graphics card.

`Looks` holds the shop's list and leaves out every kind and art this version can't draw. `Worn` draws a name or a head in what someone wears, on every screen.

Home, Level and Quests always have their tab. Shop has one once there is something in it, or something you own. `Chat.standing()` says how the connection is doing, `Where` turns that into one short line with the one thing to do, and `Calm` hides a drop that is over within five seconds. `Memory` keeps what these pages last knew for a week: for one player, without worlds, and only while they have access. `./play.sh vulkan homestanding` plays an evening with a server that refuses, returns and drops.

To rehearse Home and Shop in the game, start `uv run --with aiohttp python src/play/home.py` first, then `mise run play vulkan home`. Set `PLAY_PORT` for both when someone else is using port 58483.

## The night sky

`Sky.level(int)` and `Sky.shards(int)` are the only ways in. Every tenth level and every payment of shards waits, also across a world switch, until no screen is open and the player's health hasn't fallen for five seconds. Other levels wait there too, but only show a notice.

| Pass | Draws |
|---|---|
| Gas | The gas, at a quarter of the screen |
| Body or shards | One texel per dot |
| Sky | Both over the game, before the hand |

All passes are in `sky.fsh`, and `Show` holds every time and place. Each frame sends 32 bytes. Terrain stays in front because only pixels the game left empty count as sky. On 1.21.11 the depth is copied before the clouds are drawn. On 26.4 the clouds are drawn a second time, for their depth alone. With a shader pack from Iris, the sky is drawn after the pack has finished its picture, over the top of the screen. If fewer than five of nine rays reach the sky, night falls over the top of the screen instead.

The card is timed during the first 0.8 seconds. If a frame takes more than 4.5 ms, the light version is used until the game closes.

The shaders never compile while you play. On Vulkan they compile beside the game. With OpenGL they can't, so that happens behind the loading screen when you join. Each pass is drawn once there too, because some drivers only finish a shader when it is first used. The planets' shader compiles for everybody, so the Level page is right the first time somebody opens it. The rest of the sky waits until a small file, `.<slug>-cache/level`, says that you have a level. With the night sky switched off, nothing compiles without that file, and only the planets with it. If the driver takes longer than two seconds, the rest waits for another loading screen, and the log says so. On 1.21.11 a reload of resource packs throws the shaders away, so they compile again at its end, while the game's own picture still covers everything. The very first moment is a notice there. If anything fails, the sky stays off and a notice appears. Where the planets' shader can't run, as beside VulkanMod, their small signs are drawn larger instead.

`Progress` has the fields of `me` in the protocol. Without a level there is no Level tab.

Waiting shards are added together, only the highest waiting level counts, and at most five notices wait.

## What it stores

`Folders` names every file, and nothing else asks the loader for the config folder. Settings and pins are the player's, so they are in `config`. Everything that can be fetched again is in `.<slug>-cache` in the game folder, and the painted map, which can't be, is in `.<slug>-map`. Launchers can export `config`, so no cache may live there: `FoldersTest` and `JarTest` check it.

Several games may run from one folder. Changes to the painted map and the pins wait for a lock between processes (`Shared`), and an open map looks for the other game's changes every two seconds.

## Where the map's land comes from

The land is 19 pictures from [Wynntils Static-Storage](https://github.com/Wynntils/Static-Storage/tree/8845235674b130b099f336b2c28bd423e05bfe2e/Reference/maps), under the [MIT licence](LICENSE-Wynntils). They are not in this repository or the JAR.

- `Terrain` gets them once, in the background, the first time the player is on Wynncraft: from the folder Wynntils keeps them in, or 9 MB from GitHub at one fixed commit. Each must match its size and checksum. A cut download goes on where it stopped.
- They are cut into one file of 70 MB in the cache folder, with four smaller levels, so nothing stays in memory but what is on screen. `Ground` puts our own painted land where the pictures are empty.
- "Show the land" in Settings turns this off, and then nothing is loaded.
- For newer pictures, change the commit and the list in `Terrain`; the old file is deleted once the new one is complete.

## Layers

`World.Layer` lists what can be switched on the map, with the zoom from which each kind appears. `MapView` draws them as one folding list under the search field. What is open and off is kept in the setting `map.list`, which has no row in Settings.

## Who owns the land

`Claims` asks our server for `/api/v3/territories` while the map is open and territories are shown: every 30 seconds, with the `ETag` it got last time. It sends no account and no session. After five minutes without an answer the map goes back to neutral lines. `Areas` joins neighbouring territories of one guild into one area, so only its outside has a strong edge.

## When land is painted

Wrong land can't be taken back, so land is only painted when three things hold.

- The player list names a numbered world, as `Global [XX12]`, and has for five seconds. Housing shows the island's name there.
- Since the last jump of more than 24 blocks, the player has passed three places from Wynncraft's public list: within 16 blocks, 8 in height, and 32 apart. Until then new land is only held in memory, and the next jump throws it away. Three held chunks that match painted land in height and colour count too.
- The chunk is inside the main area and outside the one listed interior that reaches into it.

Read in public sources: the player list entry, and that interior. Assumed, because only the live server can show it: that raids and dungeons are entered by a jump, and that wars happen in the open world. `Footing`, `Held` and `Places` hold the rules.

### Previews from Discord

`previews` opens `/settings` in the fake Discord, picks every entry under Progression → Preview… and waits until each one shows in the game. Build the server with `bash ci/build-play` and start the [disposable Postgres database](../backend/hall/README.md). Then run `.build/play-env/bin/python -B ci/play.py` from the repository root with `HALL_FEATURES=progression`, `LAB_BIND=127.0.0.1:56482`, `LAB_MOJANG_BIND=127.0.0.1:56483`, `LAB_PUBLIC_ORIGIN=http://127.0.0.1:56482` and `DATABASE_URL`. In `mod`, run `PLAY_JVM="-Dplay.lab=56482 -Dplay.mojang=56483" ./play.sh vulkan previews`.

## Rules

- A guild changes `branding.toml` and nothing else.
- Hooks are optional, never cancel anything, and there is one class per Minecraft class. `JarTest` checks the built jars.
- Pictures in `src/test/goldens` use our own alphabet. Never commit anything from Minecraft's or Wynncraft's files, or a picture that shows them.
- A picture is approved by copying it from `build/goldens` to `src/test/goldens`.
- `./tests.sh` runs every test in about a minute, without Gradle and without the game. `./tests.sh Quests Screens` runs the classes whose names contain one of the words. Only `JarTest` needs Gradle, because it reads the built jars.
- The job "Other systems" runs the tests that need no Minecraft and no pictures on Windows and macOS, by hand or when the version changes. `./gradlew plainTests` collects them in `build/plain-tests`, and `plain-tests.sh` in there runs them anywhere. Such a test can't assume Linux: an open or mapped file can't be replaced or deleted on Windows.

### Sign-in through a proxy

After `bash ci/build-play`, run `.build/play-env/bin/python -B ci/test_live.py --login` from the repository root with the [disposable Postgres database](../backend/hall/README.md) running. This needs Java 21 or later, Node 20 or later, OpenSSL and curl. The test fetches the same pinned Gson jar the mod uses and checks its digest. It builds the mod's network classes directly, without Minecraft.

The test signs in a local player twice over TLS and HTTP/2. It repeats 0.3.21's empty POST and v1 completion, then uses the current mod's sign-in and checks room access over WSS. The HTTP/1.1 hop to Hall must carry the first challenge as chunks and the second as two bytes. Every pull request runs this check.

Use `--proxy` to include room chat, a picture delivered to the fake Discord webhook, a reconnect and conditional list requests. Events are off in the lab, so that endpoint should return 404. The regular live test runs this before the longer rehearsal. To use the same proxy with another loopback harness, run `node ci/edge.mjs CERT KEY TLS_PORT HALL_PORT` with a test certificate for 127.0.0.1. Use that TLS origin for Hall's sign-in audience and trust the certificate only in the test client.
