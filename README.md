# Clint Client 1.3.0 (Minecraft 1.21.11, Fabric)

A client-side base-finding client for singleplayer and private servers where you have permission.

**Status:** the detection scoring and grouping logic passes its tests. The full mod has not been
compiled against Minecraft or played yet. The GitHub build is its first real compile.

## Build and install
1. Upload `src`, `gradle.properties` and `README.md` to your repository and commit.
2. Actions tab: wait for the green tick, then download `clintclient-jar` and extract it.
3. In `mods`, delete older Clint jars and add `clintclient-1.3.0.jar`. Keep Fabric API.

## Using it
- **Right Shift** opens and closes the menu (change it in Options > Controls).
- Click the card at the top of a category to switch it on. Click **Keybind**, then press a key.
- Sliders drag. Choices cycle (right-click goes back). Colour squares cycle; click the text to type a hex code.
- The search box filters the current page. Right-click it to clear.
- Aim at a highlight to see its tooltip.

## Modules
| Category | What it does |
|---|---|
| Base Finder | Scores clusters of player-style blocks, with reasons and natural-structure penalties |
| Block ESP | Any block, five render modes, state filters such as `age=7` |
| Suspicious Chunks | Outlines only chunks at or above your chosen confidence; mark chunks by hand |
| Stash Finder | Groups storage blocks; shows fullness only for containers you have opened |
| Amethyst Finder | Each growth stage separately |
| Plant Finder | Plant types, fully grown and berry filters |
| Base Spots | Highlights chunks with little or no open space just above bedrock |
| Auto Eat | Eats from the hotbar when hunger is low |
| Auto Builder | Builds a `.litematic` bottom-up (see below) |
| Auto Digger | Digs out the space between two corners (see below) |
| Player Radar | Loaded players, distance, direction, height, friends |
| Freecam | Detached camera with speed, smoothing and distance limit |
| Discoveries | Search, filter, sort, notes, confirm or dismiss, export and import |
| Waypoints | Beams, categories, Nether/Overworld conversion |
| Performance | Low, Balanced, High and Custom limits |
| Settings | Accent colour, menu scale, notifications, profiles |

**Confidence:** scores only reach Unlikely, Possible or Likely. Definite appears only when you press
**Confirm player-built**. No result proves a base exists.

## Auto Builder
1. Put the `.litematic` file in `.minecraft/schematics`.
2. Open **Auto Builder**, click the file, stand on flat ground and press **Place here**.
3. Check the blue preview and nudge it if needed. Gather the listed materials.
4. Switch the module on and close the menu. Switch it off, or open the menu, to pause.

It skips blocks that need a facing direction (stairs, doors, chests, furnaces, torches on walls),
double slabs and fluids. It does not break wrong blocks, climb, scaffold, pathfind or buy.
When a layer is out of reach, it tells you where to stand. Use singleplayer or a server that allows bots.

## Auto Digger
1. Open **Auto Digger** and set both corners (type `x y z`, or use the buttons).
2. Put tools in your hotbar, switch the module on and close the menu. Keep the game window focused.

It digs top layer first, walks by itself and picks the tool. It leaves bedrock, chests, spawners and any
block touching water or lava. It stops on low health, a full inventory or no suitable tool. It walks in
straight lines, so deep or awkward shapes can leave blocks it can't reach. Limit: 100,000 blocks.

## Files
Everything is in `.minecraft/config/clintclient/`:
- `profiles/` holds settings (copy a `.json` here to import a profile)
- `worlds/` holds discoveries and waypoints for each world or server
- `export/` receives exports; `import.json` is read by the Import button

## Test world
Make a Creative superflat world with cheats on. Walk a few chunks between tests.

| Test | Commands | Expected |
|---|---|---|
| Storage group | `/fill ~3 ~ ~ ~3 ~ ~5 minecraft:barrel` | Stash Finder reports 6 |
| Built structure | the storage test, plus `/setblock ~4 ~ ~ minecraft:crafting_table`, `/setblock ~4 ~ ~2 minecraft:furnace`, `/setblock ~4 ~ ~4 minecraft:torch` | Base Finder: Possible or Likely |
| Fake dungeon | somewhere far away: `/setblock ~3 ~ ~ minecraft:spawner`, `/setblock ~4 ~ ~ minecraft:chest` | Not Likely |
| Amethyst | `/setblock ~2 ~ ~ minecraft:amethyst_cluster`, `/setblock ~3 ~ ~ minecraft:small_amethyst_bud` | Only the cluster shows by default |
| Plants | `/fill ~2 ~-1 ~ ~2 ~-1 ~8 minecraft:soul_sand`, `/fill ~2 ~ ~ ~2 ~ ~8 minecraft:nether_wart` | One group of 9 |
| Removal | break a highlighted block | Outline goes at once |
| Placement | place a chest | Outline within a few seconds |
| No duplicates | fly away and back | No second record |
| Dismiss | press False positive on a record | No more alerts for it |
| Dimensions | go to the Nether and back | No leftover boxes |
| Persistence | restart the game | Settings, waypoints and discoveries remain |
| Freecam | move, then turn it off | Player has not moved; view restored |

## Compatibility and performance
Not yet tested with Sodium, Lithium or Lunar Client, and no frame-rate measurements exist.
Start on **Balanced**; use **Low** if the game stutters.

## Not included
- Floating text labels in the world (the crosshair tooltip shows names and distances).
- Custom detection patterns (you can ignore block types and change sensitivity).
- Clickable pop-ups (open the menu and go to Discoveries).
- Outlines for entity storage such as chest minecarts.
- A HUD, anti-cheat bypasses or packet tricks, by design.

## Known limits
- Only chunks your client has loaded can be scanned.
- New blocks appear at the next rescan.
- Deleting a discovery that is still there records it again. Use False positive instead.
- In Freecam you can still mine, place and attack from where your player stands.
- A double chest counts as two storage blocks.
