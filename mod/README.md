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
| `src/main/java/odyssey/map` | The world map: movement, territories, labels, tiles and pins |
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

A page says what it shows, and `Node` decides where: rows, columns, `space`, `grow`, and one `scroll` area. `Parts.page` gives every page the same head, body and foot, and a window that fills the screen, from 432 × 240 dots up. Only what is near the visible part of a list gets drawn. A page has room for `Quads.MAX` records, and the last `SPARE` of them are never given to item icons, so words, buttons and the focus always fit. Lookup draws larger cells once more than 1,600 would show, which is also what the icon sheet holds. `HugeTest` checks both at 3440 × 1440 and 3840 × 2160. Arrow keys go to the nearest thing in their direction. Tests press things by name: `stage.press("Join")`. New pages don't use `at(x, y)`; it is for the map, the HUD and pages that haven't moved yet.

Everything stands still unless its view asks for motion. Two things move without being asked: `Kit.thin` grows to its new value, and the clouds behind the window drift. Whatever answers the mouse or the keyboard is there in the same frame, and nothing leaves a trace behind. `Paint.same` names what is the same thing on every page, like the window, the tabs and your mountain. Only when the page changes, it glides from its old place to its new one in about 180 ms, and the rest fades in where it belongs. The shader does the moving, so a moving screen sends 32 bytes per frame. `CalmTest` moves the pointer, types and clicks on every page and fails if the picture still changes in a later frame.

There is one look, the night of the level-ups, and `Kit` draws it: the window, the tabs, `block` for everything that can be pressed, `plate` and `framed` for cards, `card` for a row that is a card, `ground` for a chosen or touched row, `nook` for the slot around an icon or a face, `cell` for an item over the world and `meter` for bars. The colours are in `Theme`, all made from the guild's two. Only the window's background is see-through, and what lies over the world; cards, blocks, fields and the map picture are solid. A card has cut corners with a light mark in each, a lit top edge and a small shadow. Its slots glow from below in the colour of what they hold, `Thing.glow` or the role, and stay quieter than it. Nothing is underlined, and no lines divide a page. A block has a light top edge and a dark bottom one. Touching it lights the face in the same frame, and pressing sinks it by a dot. Bright blue is for a page's main action and the chosen tab, red only for what deletes or refuses. High contrast is the same drawing in black and white, without clouds, stars and slots.

The clouds are drawn once per frame at a quarter of the window's width and height, into the target the blur no longer needs (`BLUR 3` in `ui.fsh`). They never add more light than `Kit.HAZE`, so `Kit.bright` is the brightest ground text can meet; what stands on no card uses `Theme.bare` instead of `quiet`. `NightTest` compares that with twelve real pictures over snow. Without motion the clouds stand still. `Stars` sets each star when a page is painted, away from the tabs, from every card and from every letter.

Colour lives in the icons: `Icon` names one `Hue` for each, so a place is pink and a recipe lime on every page. Icons side by side share one surface, `Parts.bar`. An icon without a word beside it says its name the moment it is touched. A text field shows the words its `Edit` knows in blue: `edit.known(text -> spans)`.

Everything sits on whole dots of the game's font. `Screens.look` fails when a shape leaves that grid, and `Screens.read` when a text or an icon can hardly be read, in three themes, in high contrast and in the simple look.

Item icons come from our own sheet, `game/Cells.java`. Each icon is drawn once, up to eight per frame, and then moves, fades and scales like any other record. A view asks for one with `p.sprite(icon, x, y, tint)`.

Places and people in the world are `Thing`s: small pictures in full colour, one letter per dot, in `ui/Thing.java`. A new one is one line there. All of them are painted once, at the start, onto the same sheet as the players' heads, so each is a single record on the card. `p.thing(thing, x, y)` draws one on a page, `p.thing(thing, x, y, light, 2)` at twice the size, `chart.thing(…)` on the map with a light line around it. In high contrast and in the simple look a page shows the thing's one-colour `mark` instead. The preview `./ui.sh things` shows them all.

The map is a `Chart`: its records hold world coordinates and stay on the card. Moving it sends the same 32 bytes, because zoom and position are part of them.

If a hook is missing, the shader fails, or its first picture has no pixels, the same screen is drawn with plain boxes. The log says why.

## The HUD

An element is one class: a name, a size and a `paint` method, listed in `Hud`. `look` runs 20 times a second and says whether its content changed, and only then is the HUD painted again. Behind an open screen nothing of it shows. Beside a chest, elements that say `helps`, like the shopping list, stay. Chat keeps everything.

Text and icons that stand on the world without a surface go inside `p.outlined(() -> { … })`. The shader puts one black dot around them, in the same draw.

An element's place is a distance in dots from the nearest corner, edge or middle, so a layout fits every window. `Magnets` finds what a dragged element snaps to, `Room` moves the others out of its way, and `Layout` turns a layout into one line of text. The places are pixels, the distances dots.

`mise run play vulkan hud` plays through the editor with the mouse, `hudkeys` with the keyboard alone. `PLAY_MODS=folder` adds other mods, such as Wynntils.

## How the lookup stays fast

The first time someone opens it, a background thread reads the list from a file on disk, about 750 KB for 9,700 entries, and builds the search. After that it asks Wynncraft at most once an hour what changed. Nothing waits for it: the screen shows what is there and repaints when a new list is published.

A search goes through every entry on each letter, without allocating. The game resolves an icon once, and we keep it. A model too large for its cell is made smaller, and one larger than any item could be shows an item frame instead. That happens when Wynncraft renumbers its models before the player's pack is new.

None of Wynncraft's data is in this repository or in the jar. Tests and pictures use invented items.

## How faces and looks get on the screen

`Portraits` keeps every face as 64 colours in one small file. It takes the skin from the game's own folder, or from Mojang's texture host when the game doesn't have it. When the game has never met a player, it looks them up at Mojang by account, the way it does for player heads: only for faces on screen, one every half second, and after a failure not for 30 seconds or longer. Opening the screen again brings that back to 30 seconds. Until then there is a plain square. A face is kept for a week. All faces share one picture on the graphics card.

`Looks` holds the shop's list and leaves out every kind and art this version can't draw. `Worn` draws a name or a head in what someone wears, on every screen.

Home, Level and Quests always have their tab. Shop has one once there is something in it, or something you own. `Chat.standing()` says how the connection is doing, `Where` turns that into one short line with the one thing to do, and `Calm` hides a drop that is over within five seconds. `Memory` keeps what these pages last knew for a week: for one player, without worlds, and only while they have access. `./play.sh vulkan outside` plays a newcomer, a pass that ends, and a server that drops, returns and refuses.

`mise run play vulkan home` rehearses Home and Shop. It starts its own test server, `src/play/home.py`. Set `PLAY_PORT` to use one that is running already.

## When something is missing

`./play.sh vulkan fallback` breaks the shader, takes the hooks away and lets the graphics card refuse a draw, once and for two seconds. Each time the simple look has to come, work and go again.

## The night sky

`Sky.level(int)` is the only way in. Every tenth level waits, also across a world switch, until no screen is open and the player's health hasn't fallen for five seconds. Other levels wait there too, but only show a notice.

| Pass | Draws |
|---|---|
| Gas | The gas, at a quarter of the screen |
| Body | The mountain, one texel per dot |
| Sky | Both over the game, before the hand |

All passes are in `sky.fsh`, and `Show` holds every time and place. Each frame sends 32 bytes. The night hangs from the top edge of the screen like a HUD: it lies over the world, stays where it is when you look around, and lets a little of the world through everywhere. Its width, height, density and soft edge are the four constants at the top of `sky.fsh`. The six mountains are one picture, `peaks.png`: red is the light on the rock, green how solid it is, blue the glow behind the ridge. They were rendered from [swissALTI3D](https://www.swisstopo.admin.ch/en/height-model-swissalti3d), ©swisstopo. Naming that source is a condition of the data, so [the notice](NOTICE-swisstopo) ships in the JAR.

The card is timed during the first 0.8 seconds. If a frame takes more than 4.5 ms, the light version is used until the game closes.

The shaders never compile while you play. On Vulkan they compile beside the game. With OpenGL they can't, so that happens behind the loading screen when you join. Each pass is drawn once there too, because some drivers only finish a shader when it is first used. The mountains' shader compiles for everybody, so the Level page is right the first time somebody opens it. The rest of the sky waits until a small file, `.<slug>-cache/level`, says that you have a level. The pop-ups' passes always compile, because anyone can get a pop-up. If the driver takes longer than two seconds, the rest waits for another loading screen, and the log says so. On 1.21.11 a reload of resource packs throws the shaders away, so they compile again at its end, while the game's own picture still covers everything. The very first moment is a notice there. If anything fails, the sky stays off and a notice appears. Where the mountains' shader can't run, as beside VulkanMod, their small signs are drawn larger instead.

`Progress` has the fields of `me` in the protocol. Without a level there is no Level tab.

Only the highest waiting level counts.

## Pop-ups

`Rewards` tells `Corner` what happened: progress, payments and quiet notices. `Corner` queues them, joins what belongs together, and says for every moment where everything is. At most three are there at once and twelve wait. `Fall` holds the night behind them, which hangs from the nearest corner or edge and grows with what is in it, and the comets and crystals in flight.

`sky.fsh` draws it in three passes, all limited to the area the night and its comets need: the clouds at a quarter of the screen, the sparks with one texel per dot, and both together with stars, comets, hits and bars. The result is a picture in the HUD, above the darkening of the corners at night and below hotbar and chat. Text, icons and crystals are drawn over it with the rest of the HUD. Behind the words the clouds are calm and never thinner than the text needs, and `FallTest` measures that contrast on a white world. The count and the bar only change when the comet or crystal lands.

With "Motion" off everything is simply there. With "Comets in pop-ups" off the night still fades in, but nothing flies. Where the shaders can't run, the words, icons and bars are drawn without the night.

Our own HUD elements step out of the way: those inside a level-up's dome fade out while it is open, and so does one under a pop-up that found no free place. `HudViewTest` checks that none lies on the words of a level-up.

## What it stores

`Folders` names every file, and nothing else asks the loader for the config folder. Settings and pins are the player's, so they are in `config`. Everything that can be fetched again is in `.<slug>-cache` in the game folder. Launchers can export `config`, so no cache may live there: `FoldersTest` and `JarTest` check it.

Several games may run from one folder. Changes to the pins wait for a lock between processes (`Shared`), and an open map looks for the other game's changes every two seconds.

## How the map is built

| Part | Classes |
| --- | --- |
| Data | `World` (territories and places from Lookup), `Claims` and `Owners` (who holds what, from our server), `Pins`, `Terrain` (the land pictures) |
| Drawing | `Sketch` writes everything into one `Chart` on a second thread, from the shapes in `Areas` and the labels in `Layout`. `Tiles` brings the land to the graphics card, `View` moves |
| Page | `WorldMap` holds the state, `MapView` is the page with its panel, cards and keys |

All geometry stays on the graphics card. Moving the map only changes a uniform, so nothing is drawn again until the data, a layer or the picked guild changes.

- `Areas` uses the exact borders. Only gaps of up to 24 blocks inside one guild's land are closed.
- `Layout` places labels per half zoom step, so nothing overlaps while zooming within one. It also works out how far a label may slide in its territory. The shader slides it that far to keep it in view, and fades it where it would be cut.
- From afar each guild is named once per region, under the crown if its headquarters is there. Lands of one guild less than 40 dots apart are one region, so islands share a name when they are small on the screen.
- A resource stands twice on a territory whose `base` is double: 18,000 emeralds or 7,200 of the rest per hour. Upgrades don't count, and without `base` nothing is double.
- `Paint.solid()` says that a page covers its window. The clouds are left out there, and the map draws its own stars below the land.
- A captured or transferred territory can't be attacked for [10 minutes](https://wynncraft.wiki.gg/wiki/Guild_War).

### Measuring it beside Wynntils

`./play.sh vulkan duel` with `PLAY_MODS` (the Wynntils JAR), `PLAY_LOOKUP`, `PLAY_LAND` and `-Dplay.owners` opens our map and Wynntils' two maps in one game: same window, spot and zoom, three rounds in turn, and an empty screen for comparison. `wynncraft-territories.json` must lie beside the owners. The game has no network, so Wynntils needs its own files: put `wynntils/cache` of a normal installation in the folder `PLAY_RUN` points to, serve its `dataStaticUrls` on 127.0.0.1 and pass the address as `-Dwynntils.url.override.link`. Without them its maps stay black and look faster than they are.

### Land

The land is 19 pictures from [Wynntils Static-Storage](https://github.com/Wynntils/Static-Storage/tree/8845235674b130b099f336b2c28bd423e05bfe2e/Reference/maps), under the [MIT licence](LICENSE-Wynntils). They are not in this repository or the JAR.

- `Terrain` gets them once, in the background, the first time the player is on Wynncraft: from the folder Wynntils keeps them in, or 9 MB from GitHub at one fixed commit. Each must match its checksum. Pictures that arrived are kept until all are there.
- They become one file of 72 MB in the cache folder, with four smaller levels, so nothing stays in memory but what is on screen. The file gets its name only when it is complete.
- "Show the land" in Settings turns this off, and then nothing is loaded.
- For newer pictures, change the commit and the checksums in `Terrain`.

### Owners

`Claims` asks our server for `/api/v3/territories` every 10 seconds while the map is open and territories are shown, with the `ETag` it got last time. It sends no account and no session. After five minutes without an answer the map goes back to neutral lines. `src/play/territories.py` turns Wynncraft's public list into this format for tests.

### Layers

`World.Layer` lists what can be switched, with the zoom from which each kind appears. What is open, off and used for the colours is kept in the setting `map.list`, which has no row in Settings.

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
