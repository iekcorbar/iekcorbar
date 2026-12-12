# Magnetism & Reed — update design (live 26.2)

**Status:** plan, nothing built yet. Source: this repo/worktree, Paper 26.2 build.135, Steamworks 0.3.47.
**Goal:** magnetism as a first-class system in Steamworks, in four layers: (1) magnetite ore and materials, (2) item magnets and a magnetic sorter, (3) contactless kinetic coupling and eddy-current brake, (4) maglev trains.

---

## Part A — The update as Mojang would release it (leading design)

Starting point: **no plugin hacks, no note-block tricks, no PDC, no FMM**. This is what the feature would look like if Mojang dropped it into vanilla Minecraft tomorrow. Everything in Part A is the *design*. Part B below is only the technical translation to Paper 26.2 on iekcorbar — that translation must never determine the design.

### A0. Why this update improves the game

Magnetism and reed solve everyday annoyances instead of adding new grind:

- Items stay on the ground after mining, hammering and mob fights → a magnet clears them up.
- Iron and ore disappear into a chain of chests → a magnetic sorter keeps them separated.
- Redstone cannot pass through walls → a magnetic relay transmits signal strength wirelessly.
- Minecarts are either fast or usable, but hard to tune → maglev rails and a brake rail give stepless control.
- The landscape lacks a soft, useful plant next to sugar cane/bamboo → reed fields near water provide paper, rope and thatch.

Design rules as with a Mojang update: every feature has a real block ID and blockstate, works with vanilla redstone (0-15, comparators, observers), has recipes in the ordinary book, advancements, sounds, translations and tags, and is usable in singleplayer as well as multiplayer without commands or admin rights.

### A1. New blocks and items

| Name (id) | Type | Role |
|---|---|---|
| `magnetite_ore`, `deepslate_magnetite_ore` | ore block | Replaces part of the iron; drops `raw_magnetite` |
| `raw_magnetite` | raw material | Smelt/blast into `magnetite_ingot` |
| `magnetite_ingot`, `magnetite_block` | metal | Base for magnets and machines |
| `magnet` | tool | Attracts or repels items; on/off with right-click |
| `magnet_block` | redstone block | Attract/repel set via `powered`; comparator output |
| `magnetic_separator` | hopper-like | Filters iron/magnetite out of an item stream |
| `magnetic_relay` | redstone block | Transmits signal strength 0-15 through walls, 16 channel colors |
| `maglev_rail`, `magnetic_brake_rail` | rails | Floating, faster minecarts / stepless brake |
| `reed` | item | Crop from reed fields |
| `reed_block` | plant | Age 0-3, grows upward near water, harvestable |
| `reed_paper`, `reed_rope`, `reed_thatch` | products | Paper, rope, thatch |

Vanilla detail: blocks get real blockstates (`mode`, `powered`, `facing`, `age`, `channel`), real models/textures, loot tables, `mineable/pickaxe` tags and translations in all languages.

### A2. World generation

- **Magnetite:** veins in stone/andesite/diorite/granite and deepslate/tuff, Y -32..48, 4 veins per chunk, 2-4 ore per vein. Also occurs in mineshaft and stronghold loot (small amounts), so players encounter it early.
- **Reed fields:** patches of 12-24 stems in swamp, river, beach and mangrove swamp, on grass/dirt/mud/sand with water within 1-2 blocks. Height 2-4 blocks; no growth in desert or on pavement.
- Both are vanilla worldgen with biome tags and a seed, so identical in singleplayer and on a server.

### A3. Recipes and progression

| Phase | Recipe | Meaning |
|---|---|---|
| Early | 8× `raw_magnetite` + 2× coal in furnace → 2× `magnetite_ingot` | First metal upgrade |
| Early | 4× `magnetite_ingot` + 1× redstone → `magnet` | Item cleanup |
| Early | `reed` → `reed_paper` (3 per 1 reed) | Paper without sugar cane |
| Mid | `magnetite_ingot` + copper_ingot + redstone → `magnet_block` | Redstone-controlled magnet |
| Mid | `magnet_block` + comparator + hopper → `magnetic_separator` | Automatic sorting |
| Mid | 2× `magnet_block` + 4× copper + redstone → `magnetic_relay` (per color) | Signal through walls |
| Late | `magnet_block` + 2× gold_ingot + rail → `maglev_rail` | Faster travel |
| Late | `magnet_block` + iron_block + rail → `magnetic_brake_rail` | Safe stopping |

Progression feels like vanilla: iron age → copper/redstone age → gold age. No boss drop or trade-only.

### A4. Block behavior and redstone (vanilla semantics)

- **`magnet_block`** — blockstate `mode: off|attract|repel`, `powered: true/false`. Without a signal = off. With a signal it pulls item entities within 6 blocks toward the block (or pushes them away with `repel`). A comparator at the back outputs 0-15 depending on how many items are in the field. Observers see the mode change. Other players' items remain untouched, just as with hoppers.
- **`magnetic_separator`** — behaves like a hopper with a filter slot. Only picks up the filtered stacks, passes them to the output side, comparator shows "full" as with a hopper. Redstone locks it (just like a hopper).
- **`magnetic_relay`** — two blocks on the same `channel` (16 colors, like concrete/bed colors) connect up to 16 blocks, even through solid stone. Signal strength 0-15 arrives exactly; multiple receivers on one channel = weakest wins; no channel = no connection. Comparator reads the receiver; observer sees changes.
- **`maglev_rail`** — when powered: minecart hovers 0.25 block, max speed +35%, less friction. Without power = normal rail. `magnetic_brake_rail` brakes proportionally to signal strength (0 = free, 15 = almost stop) and also works on normal rails. Both respect standard rail rules (curves, slopes, intersections).
- **`reed_block`** — `age` 0-3, grows like sugar cane: only upward, only with water nearby, and only if there is air above. Harvesting gives `reed`; planting on wet ground gives age 0.
- **`magnet` (item)** — right-click toggles `attract/off`; sneak+right-click puts items directly into the inventory. Only works on items that belong to the player or have no owner. Durability 0 (no wear), no enchanting needed.

### A5. Enchantments, advancements and "Mojang finishing touches"

- **Enchantment `Magnetic`** (pickaxe): fallen drops move toward the player instead of jumping away. Max level I, rare in librarian trades and end-city loot.
- **Advancement tree "Magnetism"**: "First Contact" (mine magnetite), "Pull" (make a magnet), "Clean Floor" (pick up 100 items with a magnet), "Through the Wall" (use a relay), "Full Speed" (maglev ride), "Green Thumb" (first reed harvest).
- **Sounds**: soft electromagnet hum at active blocks, metal click on mode change, rustling reed on harvest; all subtle and repeatable without irritation.
- **Tags**: `#magnetic`, `#reeds`, `#minecraft:mineable/pickaxe`, `#minecraft:mineable/axe`; loot tables, recipes and advancements use the same tags.
- **Data-driven**: all radii, speeds and growth times are in gamerules/datapack values, not hardcoded Java — just like `maxEntityCramming` or `spawnChunkRadius`.

### A6. Player loop (why it stays fun)

1. Player finds magnetite while looking for iron, smelts it, makes a magnet and immediately notices the floor stays clean.
2. Reed along the river becomes a paper source; rope and thatch give a reason to visit the quiet biome.
3. A magnet_block next to the mill + separator turns "looking for iron" into an automatic process.
4. The relay lets the player hide their factory behind a wall without the redstone stopping.
5. Maglev + brake rail make stations useful: fast between stations, controlled at the stop.

That is the standard Mojang loop: discover → make → automate → travel, with every step visible in the world.

### A7. Acceptance criteria as a vanilla update

- A new player can go from "no magnetite" to "working magnet + paper" within 15 minutes without a wiki.
- All features work in singleplayer, in LAN and on a server; no commands, no permissions, no plug-in dependency.
- Redstone rules are identical to vanilla: comparators, observers, repeaters and pistons react as expected.
- No ownership of other players' items, no free energy, no dupes, no chunk border that changes behavior.
- Old worlds load without blocks disappearing; new worlds generate identically with the same seed.

### A8. Smart Item Attraction — the hand magnet in detail

**Smart Item Attraction.** Once activated, the magnet continuously detects dropped items within a configurable radius around the player. Each item gently moves toward you, one step at a time — no harsh teleportation, just a satisfying pull effect that feels completely natural. By default the attraction radius is **10 blocks**, and it can be changed to any distance that fits the playstyle.

**Fully vanilla & server-friendly.** Magnetism runs through Minecraft's own systems (datapack functions, tags and scoreboard logic in the vanilla ideal): no external mod, no per-player entity that follows you around, and no scanning of the whole world. On a server every player activates their own magnet independently; one player's magnet never moves another player's items, so it works in co-op worlds and survival SMPs.

**Visual & audio feedback.** A small sparkle trail follows items as they slide toward you, with a subtle sound when attraction starts — "magical gravity" that stays satisfying but never overwhelming. Both effects can be turned off in the settings.

**Rules that keep it fair:** only items without an owner or thrown by the activating player are attracted (configurable, default `false` for other players' items); the pull is a gentle velocity change, never a teleport; items stop being pulled the moment the magnet is switched off or the player goes creative/spectator.

---

## Part B — Realization on iekcorbar (technical translation, not leading)

Everything below is the translation of Part A to Paper 26.2. Where Mojang would use a real block or a real blockstate, we use on 26.2 a note-block state, a display overlay or chunk-PDC — these are **only implementation details**. If a technical limitation conflicts with Part A, the implementation follows the design, not the other way around.

### 0. Gameplay goal — this must genuinely make the game better

Magnetism is not a technical novelty and not an extra collection game. It exists only if it solves everyday annoyances in the existing Steamworks loop:

| Annoyance now | Magnetic solution | Player value |
|---|---|---|
| After hammering/mining/decorating, items lie all over the floor and disappear/lag | Hand magnet sweeps up own item entities | Less cleanup, no clutter in the world |
| Hoppers/chests full of iron, magnetite and waste; sorting by hand | Magnetic sorter extracts iron/ore | Less clicking, tidy storage |
| An axle through a wall needs an ugly hole or a detour | Magnetic coupling rotates through the wall | Building freedom without new grind |
| Trains and mills are hard to tune; braking is "full throttle or stop" | Eddy-current brake gives stepless, analog control | Predictability and crafting that pays off |
| Train rides are slow and feel like transport, not adventure | Maglev sections with visible hover and higher speed | Travel becomes more fun, stations gain meaning |

**Design rules that ensure this**

1. **No extra grind for the basics.** Magnetite is a common ore (4 veins/chunk, 2-4 drop), no rare boss item. A player can have a working magnet and sorter within ~10 minutes of the first magnetite.
2. **No theft.** The magnet only attracts items without a `thrower` or items thrown by the player themselves (`magnetism.magnet.pull-other-players-items: false`). The sorter only reads containers whose `KNode.owner` is the player or for which a `ProbeBreakEvent`/protection check agrees.
3. **No free energy.** The coupling only conducts existing rotation (factor 1/-1); the brake destroys energy instead of creating it; maglev uses the same fuel as a normal train.
4. **Everything can be turned off.** Without a red signal/without a module, every component behaves like the existing vanilla/Steamworks version — never a surprise for a player who has not deployed it.
5. **Clear feedback.** Every setting has a model or casing change, a click sound and a line in `/sw` inspect; the manual (`Manual.java`) and `/sw help` get a magnetism page. No "invisible" mechanics.
6. **Progression that makes sense.** Early: magnet + sorter (iron age). Mid: coupling + brake (`magnet_core`, brass/copper). Late: maglev (multiple cores + rails). Each layer builds on the previous one.
7. **Solo and server.** No commands or admin rights needed; no callback to the website; works in empty chunks and on chunk unload without a player.

**Concrete success criteria (player value, not just code)**

- After 5 minutes of hammering, no loose items remain near the player carrying a magnet.
- A chest with 64 mixed iron/magnetite/waste stacks is sorted in <1 minute without manual work.
- A mill behind a 2-block wall rotates at the same rpm as before, visible via the gauge.
- A train with a brake slows down within a station without stopping before it; with maglev the same ride is noticeably shorter.
- A new player understands from `/sw help` + the manual what each component does, without asking staff.

---

### 1. Starting points and hard constraints

These come from the existing code and may not simply be circumvented:

1. **Note-block states are scarce.** `instrument=custom_head`; key = `note + (powered ? 0 : 25)`. Ores use key 0-6 (powered, note 0-6), decor key 7-38. Free: **key 39-49 = unpowered, note 14-24**. Magnetite therefore gets `powered=false, note=14` (stone) and `note=15` (deepslate). `OreType` must get a `powered` field; `Ores.data()/of()` and `make_blocks_pack.py:ORES` (including the `assert` on unique keys) must carry that field.
2. **Worldgen marker is version-bound.** `ores_v1` in chunk-PDC means "all ore veins already generated". A new ore requires **`ores_v2`** (or explicit migration), otherwise magnetite will never appear in existing chunks. `generate-in-existing-chunks` remains the config switch.
3. **26.2 item resolution:** every new block item needs an `assets/steamworks/items/<id>.json` (otherwise magenta cube). `scripts/audit-pack.py` check 6 deliberately does not check Steamworks IDs — so own check in the test plan.
4. **Recipes:** only vanilla `MaterialChoice`/`ExactChoice`; a custom `RecipeChoice` implementation crashes on 26.2. PAPER items with PDC are stripped on the wire, so `PartListener.PrepareItemCraftEvent` + `validCraft()` remains the source of truth; do not use `discoverRecipes()`.
5. **FMM models:** new models **at the end** in `tools/make_models.py` (UUID counter is deterministic; inserting earlier changes all existing .bbmodel files). Bounds -16..32 on every axis, rotations only ±45°/22.5° on one axis. Model folder to the server + FMM reload/server restart.
6. **Machine sections in two places:** `SteamworksPlugin.onEnable()` and `reload()` (the latter already misses `sieve`). Include new sections in both. `saveResource` never overwrites the server copy of `machines.yml`.
7. **Chunk-PDC:** large strings via `PdcText` (≤16 KB each) — especially with many maglev rails/couplers per chunk.
8. **New part = BARRIER + non-persistent ItemDisplay(s)** via `Visuals`/`DisplayPart.Role`; state in `KNode` + `NodeStorage`. Ports via `Kinetics.ports()`; non-kinetic = empty port list. Block-breaking machines respect `KNode.owner` + `ProbeBreakEvent`.
9. **Pack conflict:** Steamworks-blocks.zip overwrites `note_block.json`, so never place it next to CreatePaper's pack.
10. **Deploy discipline:** artifacts in `deploy/`; increase `BUILD`; `python -I scripts/merge-packs.py && python -I scripts/audit-pack.py`; pack-only = RPM reload + client restart; plugin change = consultation + restart, never on a busy server.
11. **Do not copy 26.2 code to the 26.4 branch** without taking along `Fluid.FLOWING_WATER` and the PDC write differences. Port to 26.4 is a separate, later task.
12. **Redstone must never force direct block updates.** Steamworks polls barrier parts every 2 ticks (`SteamworksPlugin.checkRedstone()`); new magnetic parts follow that pattern. See §2.

---

### 2. Redstone architecture (across all four phases)

Redstone is not a separate "on/off" switch, but the way players integrate the magnetic systems into their existing factories/storage/train network. The starting points come from the current code:

- Barrier parts get **no** `BlockPhysicsEvent`; `SteamworksPlugin.checkRedstone()` polls every 2 ticks (`kinetics.tick % 2 == 0`) via `hasSignal(n)` = `isBlockPowered() || isBlockIndirectlyPowered()`.
- `PartType.isSwitch()` is now only `CLUTCH`/`GEARSHIFT` and those go via `kinetics.setPowered()` (changes ports). New magnetic parts must **not** use that path, otherwise their axle ports disappear unintentionally.
- `SIGNAL` parts already have red/green behavior for train sections and red signals from the world; `Trains.scan()` reads `hasSignal()` and tells the driver "RED SIGNAL AHEAD".
- `ArmProgram` already knows `WAIT REDSTONE`, `IF REDSTONE`, `LEVER` via `hasSignal()`.

### Input (redstone → magnetism)

1. **`PartType.isRedstoneInput()`** (new) for `MAGNET`, `MAGNETIC_SORTER`, `MAGNETIC_COUPLER`, `EDDY_BRAKE`, `MAGLEV_RAIL`, `MAGNETIC_DETECTOR`. `isSwitch()` remains strictly for clutch/gearshift.
2. **`Kinetics.redstoneInputs`** (new set) alongside `switches`. `checkRedstone()` loops over both:
   - switches: existing `setPowered()` path (changes ports);
   - inputs: `n.powered = p`, `visuals.updateCasing(n)`, click sound, and `markDirty(n)` only on a real change. **No** port change.
3. **`loadChunk()`** initializes `n.powered` for both sets, so a part has the correct setting immediately after restart/chunk unload. `n.powered` remains volatile (as now); latched settings (e.g. "magnet permanently on") go to `KNode.ext` via `saveState/loadState`.
4. **Analog strength**: `Block.getBlockPower()` (0-15) scales where meaningful:
   - magnet: `radius = clamp(2 + strength/2, 2, config.radius)`;
   - sorter: `interval = base - strength` ticks (faster with stronger signal);
   - brake: `drag = config.drag * strength/15`;
   - maglev: `speedBonus = config.speed-bonus * strength/15`.
   `hasSignal()` remains the boolean for pure toggles.
5. **Rising/falling edge**: `checkRedstone()` stores the previous setting (volatile) and passes an edge through to the handlers. Use: pulse = toggle magnet on/off, pulse = coupling latch/unlatch, pulse = sorter filter reset (optional).
6. **Poll limit**: `magnetism.redstone.poll-ticks` (default 2, same as now); maximum number of inputs per chunk via config so a large factory does not read hundreds of blocks every tick.

### Output (magnetism → redstone)

Barrier parts cannot emit redstone themselves. Hence two paths:

1. **Comparator via vanilla container (simplest option).** The sorter stands next to a chest/hopper; a vanilla comparator reads the contents. Document as the standard way to see "full"/"busy", without a custom block.
2. **`MAGNETIC_DETECTOR` (new part, for continuous signals).** The part stands next to a real **composter**; the plugin sets level 0-8 via Bukkit block data, which a comparator reads as 0-15. Meaning per context:
   - next to sorter: level = how full the output is;
   - next to coupling: 0 = no partner, 8 = connected;
   - next to brake: 0-8 = current brake strength;
   - next to maglev rail: 0/8 = cart with module on the section.
   The plugin only writes on change (debounce 2 ticks) to prevent redstone oscillation. If the composter is missing, one warning per part, no crash.
3. **Existing `SIGNAL` parts remain authoritative** for train traffic. Maglev sections are included in `Trains.indexRails()`/`sectionTaken()`; `magnetism.maglev.respect-signals: true` (default) ensures "RED SIGNAL AHEAD" also applies on maglev. An eddy brake next to a red signal can engage automatically via the detector.
4. **`ArmProgram`**: `WAIT REDSTONE`/`IF REDSTONE` work directly with the detector composter. Optionally (behind a config flag) `WAIT MAGNET`/`IF MAGNET` querying `Kinetics.magneticFieldAt(pos)` — new, but only if phase 2 already computes that field.

### Redstone per component

| Component | Input | Output | Edge cases |
|---|---|---|---|
| Magnet | on = attract; pulse = toggle attract/off; strength = radius | detector level = number of items in range | no items from other players; off = no effect; cooldown prevents lag |
| Sorter | on = run; strength = interval; pulse = filter reset | comparator on chest, detector = "output full" | output full → move nothing; redstone off → finish current stack or stop immediately (config) |
| Coupling | on = connected, off = free (like clutch) | detector = partner found | no partner → jam-free, simply disconnected; multiple candidates → jam |
| Eddy brake | on = braking; strength = drag | detector = brake strength | brake never > `max-drop`; no jamming |
| Maglev rail | on = boost active; off = normal rail | detector = cart present | without module no boost; red signal always takes priority |

### Player value of the redstone layer

A player does not need to use commands: a lever, pressure plate, daylight sensor or existing comparator suffices. This makes magnetism part of existing factories ("when the chest is full, the magnet turns off") instead of a separate system with its own controls.

---

### 3. Naming and IDs (fix before coding)

| Type | ID / key | Note |
|---|---|---|
| Ore blocks | `magnetite_ore`, `deepslate_magnetite_ore` | note 14/15, `powered=false`, key 39/40 |
| PDC item | `steamworks:ore = magnetite_ore` | existing key, new value |
| Raw material | `sw:magnetite` | raw ore, PAPER + FMM model `sw_magnetite` |
| Ingot | `sw:magnetite_ingot` | smelting result |
| Core | `sw:magnet_core` | magnetite + copper + redstone (mixer) |
| Hand item | `sw:magnet` | on/off, PDC `steamworks:magnet_mode` |
| Part | `MAGNETIC_SORTER`, `MAGNETIC_COUPLER`, `EDDY_BRAKE` | enum + model `sw_magnetic_sorter` etc. |
| Rail | `sw:maglev_rail` | display overlay on real rail, PDC `steamworks:maglev_rails` |
| Config | `magnetism:` section in `config.yml` | see §9 |
| Recipes | `magnetic_sorter`, `eddy_brake` in `machines.yml` | see §10 |
| Wiki | `docs/wiki-steamworks/10-magnetism.md` etc. | via `build-wiki-seed.py` |

All IDs are **append-only**: never change an ID once it is stored in a world.

---

### 4. Phase 1 — Magnetite ore and materials (base)

**Goal:** the raw ore exists, is mineable, yields usable materials, and the pack is clean. No mechanics yet.

**Player value:** magnetite is the "iron-plus" of the steampunk world: it makes the step from a simple mill to a real factory visible. Without this layer, the later tools are only a promise; with this layer, the player already has something usable in hand.

### Java
- `OreType.java`: two new enum values with `noteId 14/15`, `powered=false`, `host=STONE/DEEPSLATE`, `drop=MaterialType.MAGNETITE`, `minDrop 2 / maxDrop 4`, `tier 2` (iron pickaxe), `xp 3-5`, `hardness 3.0 / 4.5`. `byNote()` must match on `(powered, note)`, not just on note.
- `Ores.java`: `load()` adds a vein (`min-y -32`, `max-y 48`, `veins-per-chunk 4`, `vein-size 5`), with a separate `ores.magnetite.*` config section. `genKey` becomes `ores_v2`; `data()/of()` respect `t.powered`. `reserved()` remains sufficient (Decor.key also gives a valid key for magnetite).
- `MaterialType.java`: add `MAGNETITE`, `MAGNETITE_INGOT`, `MAGNET_CORE` (`model()` = `sw_<id>`).
- `PartItems.java`: `createMaterial()` works automatically; `registerRecipes()` gets a smelting/blasting recipe (`magnetite → magnetite_ingot`) and a mixer recipe (`magnet_core`); `missingModels()` includes the new materials via the enum.
- `Ores.onBreak()`: Fortune/Silk Touch works as with the other ores; no new drop logic needed.

### Pack
- `tools/make_blocks_pack.py`: `ORES` gets two rows with `powered=false`; the `multipart` generator must write a unique when-condition `instrument=custom_head, powered=false, note=14|15`; add `assets/steamworks/items/magnetite_ore.json` + `deepslate_magnetite_ore.json`; textures via `ore_textures.py` (gray-black with blue sheen) and labPBR `_n/_s`.
- `Steamworks/tools/make_models.py`: three new FMM models **at the end** (`sw_magnetite`, `sw_magnetite_ingot`, `sw_magnet_core`), 16×16 pixel style, true scale, bounds check.
- `python -I scripts/merge-packs.py` (BUILD++) and `python -I scripts/audit-pack.py` (exit 0), plus manual check of the new item definitions.

### Wiki
- `docs/wiki-steamworks/06-ores.md`: magnetite table row, tool tier, Fortune, Silk Touch, Y range.
- `docs/wiki-steamworks/08-recipes.md`: smelting and core recipe.
- `scripts/build-wiki-seed.py` → staff "Refresh Steamworks pages".

### Acceptance Phase 1
- In an empty test world: magnetite veins in stone and deepslate, no magenta blocks, correct drop, wooden pickaxe yields nothing, iron works, Silk Touch gives the block, Fortune increases count.
- Existing chunks with `ores_v1` do get magnetite after reloading (marker migration).
- `audit-pack.py` clean; no collisions with decor states.

---

### 5. Phase 2 — Magnet and magnetic sorter

**Player value:** this is the layer that noticeably improves everyday play. No more manual work after hammering, no "where did I put my iron again" in a chain of ten chests. At the same time it is an introduction to redstone: a lever next to the sorter is enough to turn it on or off, and a comparator on the chest tells when it is full.

### Hand magnet
- New `MaterialType.MAGNET` + `sw_magnet` model; recipe: `magnet_core` + 2 `iron_plate` + 1 stick (shaped).
- `Items`/listener: right-click toggles PDC `steamworks:magnet_mode` between `attract`/`off` (display name/lore shows setting). Periodic task (every 10 ticks) pulls item entities within `magnetism.magnet.radius` (default 6) toward the player, max `magnetism.magnet.max-items` (16) per tick, with speed `magnetism.magnet.pull-speed`. No players/mobs, no blocks, no distant containers. Sneak + right-click = pick up directly into inventory (or back to the ground if full).
- Cooldown via PDC timestamp `steamworks:magnet_next` to limit server load.

### Magnetic sorter
- New `PartType.MAGNETIC_SORTER`: BARRIER + ItemDisplay; **non-kinetic** (empty port list in `Kinetics.ports()`); visual `STATIC` with a rotating `SPIN` ring when active.
- Behavior: every 20 ticks, look at the adjacent container (input) and output side (facing). Pick up item stacks whose `sw:` ID or vanilla ID is in `magnetism.sorter.filter` (default `sw:magnetite, sw:magnetite_ingot, sw:magnet_core, iron_ingot, iron_ore, deepslate_iron_ore`), place in output (or leave them if it is full). Redstone control via `checkRedstone()`; PDC state via `KNode.ext` + `NodeStorage` (`ext.saveState/loadState`).
- Recipe in `PartItems.registerRecipes()`: magnet_core + iron_plate + comparator + cogwheel.
- `machines.yml`: section `magnetic_sorter` with `filter:` list as override (shown in `/sw` help), and include in `onEnable()` **and** `reload()`.
- Sound via `SteamworksPlugin.machineSounds()` (`steamworks:magnetic_sorter` → existing copper click).

### Acceptance Phase 2
- Magnet only attracts items, not mobs; radius and max-items adjustable via config; off setting = no effect.
- Sorter takes iron/magnetite from a chest and puts it in the output chest, leaves other items, stops when output is full, reacts to redstone.
- After `/sw reload` the filter stays loaded; after a server restart the part remains with setting/facing.

---

### 6. Phase 3 — Magnetic coupling and eddy-current brake

### Magnetic coupling
- New `PartType.MAGNETIC_COUPLER`, kinetic with normal axle ports. Two coupled units stand on the same axle, 2-`magnetism.coupler.max-distance` (default 6) blocks apart, even through solid blocks.
- Implementation following the `chain` pattern in `KNode`: new field `coupling` with offset to the partner; `Kinetics.links` adds a virtual link with factor 1 (or -1 for opposite facing, like gearshift). `Kinetics.relink()` rebuilds on placing/breaking. More than one candidate within range = **jam** (like overstress), no random choice.
- Visually: two half-disks (`SPIN` and `SPIN_B`) with an air gap; animation follows `rebuilt()/spin()`.
- Recipe: magnet_core + 2 brass_plate + cogwheel.

### Eddy-current brake
- New `PartType.EDDY_BRAKE`, one kinetic port (like faced parts). Slows the network proportionally to speed: `factor = 1 - clamp(speed * drag, 0, maxDrop)`, config `magnetism.brake.drag` (0.08) and `magnetism.brake.max-drop` (0.6). No damage/jam. Redstone on = brake active.
- State `KNode.brake` (boolean) via `checkRedstone()` + `NodeStorage`; visual `CASING` + `SPIN` with copper fins and a magnetic slider (`translate`, like the hammer head).
- Recipe: magnet_core + copper_plate + iron_plate + stick.
- `machines.yml` section `eddy_brake` with `drag`/`max-drop` so server overrides are possible; in `onEnable()` and `reload()`.

### Offline tests
- Extend `tools/test/KineticsTest.java`: coupling follows 1:-1 on facing, jam with double partner, brake reduces rpm monotonically and never below 0.
- Test the `ProbeBreakEvent` path: partner removed → coupling broken, network rearranged.

### Acceptance Phase 3
- Couple two axles through a wall: both rotate, opposite facing rotates in reverse, third part in range = jam.
- Brake visibly slower at high speed, barely at low speed; redstone switches; after reload the brake remains.

---

### 7. Phase 4 — Maglev trains

**Choice:** no new note-block state (those are used up). Use the `DecorShapes` pattern: a **real vanilla rail** with an ItemDisplay overlay at 1.004× and positions in chunk-PDC `steamworks:maglev_rails`. This also prevents colliding state rules.

- `sw:maglev_rail` item + model (`sw_maglev_rail`, append-only in `make_models.py`), placed on rail via a `DecorShapes`-like listener; PDC list per chunk via `PdcText`.
- Magnet module: right-click a locomotive/cart with `sw:magnet`; module stored in `KNode.ext` (or `CarType` flag in the cart PDC). Remove with an empty hand + sneak.
- `Trains.RailWalker`: if the block under the walker is a maglev rail and the cart has a module: `speedBonus` (+ config `magnetism.maglev.speed-bonus`, default 0.35), lower `friction`, hover offset of the ItemDisplay 0.75 → `0.75 + magnetism.maglev.hover` (0.25), brake effect of `EDDY_BRAKE` stronger (`magnetism.maglev.brake-boost`). Without module = normal rail.
- Extend `RailTest.java`: maglev section recognized, curves/slopes same as vanilla, module requirement, speed never above `max-rpm`.
- Fuel consumption: same as a normal train (no free energy); whether maglev costs extra fuel is an open decision (§12).

### Acceptance Phase 4
- Maglev rail + module: cart hovers higher, accelerates faster, brakes sharper, still follows curves/slopes/intersections; without module behaves like a normal rail.
- Reload chunk: rails and modules remain present; no duplicate displays; `audit-pack.py` clean.

---

### 8. Reed and reed fields (parallel track, can already be included in phase 1/2)

**Player value:** reed provides a soft, sakura-like counterpart to heavy copper/metal. It grows by itself near water, yields paper/rope/thatch without the player having to build a farm, and feeds the same sorter as the ore stream. It makes both the landscape and storage feel alive, even if you are only busy with trains.

### World generation
- New `Reeds.java` + `ReedType`-like enum (or simple `stage` int). Biomes: `SWAMP`, `RIVER`, `BEACH`, `MANGROVE_SWAMP`; ground: `GRASS_BLOCK`, `DIRT`, `MUD`, `SAND`; requires water within `reeds.water-range` (default 2).
- Chunk-PDC marker **`steamworks:reeds_v1`** (separate from `ores_v2`), so old chunks also get reed fields. Config: `reeds.patches-per-chunk: 2`, `reeds.stems-per-patch: 18`, `reeds.max-stage: 3`, `reeds.grow-seconds: 20`.
- Patches are random-walk like ore veins, but limited to 2-4 blocks high and never in a village/road (WorldGuard compatibility: only generate where no other plugin already claims the block).

### Plant display and cultivation
- No new note-block state (those are scarce and reed is not a block). Use the Kitchen crop pattern: **structure void** on the ground + non-persistent ItemDisplay of `steamworks:block/reed_stage<N>` (`make_blocks_pack.py` delivers the item definitions; model via FMM or the pack). PDC list in chunk `steamworks:reeds` via `PdcText`, line `x,y,z,stage`.
- Growth: one roll per loaded chunk every `grow-seconds`, only stage < max; no growth in unloaded chunks (no tick cost).
- Harvest: right-click with shears or hand → `sw:reed × (stage+1)`; sneak + right-click → replant at stage 0. Wrong tool = nothing (no grief).
- Planting: right-click on wet ground with `sw:reed` → new node; no connection to the ore PDC.
- Redstone: a detector composter next to a reed field shows `stage/max-stage` as level; a lever can pause growth (`reeds.grow-enabled`) so a player can "save" the field for later.

### Processing
| Result | Recipe | Where |
|---|---|---|
| `sw:reed_fibre` | mill: `sw:reed` | `machines.yml:millstone` |
| `sw:reed_paper` | mixer: reed_fibre + water (or 2 fibre) | `machines.yml:mixer` |
| `sw:reed_rope` | 2× reed_fibre (shaped) | `PartItems.registerRecipes()` |
| `sw:reed_thatch` | 4× reed (decor block, key 41) | `PartItems.registerRecipes()` + `decor_textures.py` |

`sw:reed_paper` can be used in the magnetic core as an alternative to ordinary paper (config `magnetism.coupler.paper-source`), so reed and magnetism touch each other.

### Acceptance reed
- Reed fields appear in the right biomes near water, also in already existing chunks after reloading (`reeds_v1`).
- Growth, harvest, replanting and chunk reload work; no duplicate displays; structure void cannot be placed/broken directly by players.
- Sorter filter can include `sw:reed`; detector composter shows ripeness; pack audit clean (incl. `assets/steamworks/items/reed_stage*.json`).

---

### 9. Config keys (proposal)

```yaml
magnetism:
  magnet:
    radius: 6
    max-items: 16
    pull-speed: 0.35
    cooldown-ticks: 10
  sorter:
    filter: [sw:magnetite, sw:magnetite_ingot, sw:magnet_core, iron_ingot, iron_ore, deepslate_iron_ore]
    interval-ticks: 20
  coupler:
    max-distance: 6
  brake:
    drag: 0.08
    max-drop: 0.6
  maglev:
    speed-bonus: 0.35
    hover: 0.25
    brake-boost: 1.5
  ores:
    magnetite:
      min-y: -32
      max-y: 48
      veins-per-chunk: 4
      vein-size: 5
reeds:
  patches-per-chunk: 2
  stems-per-patch: 18
  max-stage: 3
  grow-seconds: 20
  water-range: 2
  grow-enabled: true
```

Old server configs keep working: every key has a jar default via `getInt/getDouble/getStringList`.

---

### 10. Recipes (proposal)

| Result | Recipe | Where |
|---|---|---|
| `sw:magnetite_ingot` | smelting/blasting of `sw:magnetite` | `PartItems.registerRecipes()` |
| `sw:magnet_core` | mixer: magnetite_ingot + copper_plate + redstone | `machines.yml:mixer` |
| `sw:magnet` | magnet_core + 2× iron_plate + stick (shaped) | `PartItems.registerRecipes()` |
| `sw:magnetic_sorter` | magnet_core + iron_plate + comparator + cogwheel | `PartItems.registerRecipes()` |
| `sw:magnetic_coupler` | magnet_core + 2× brass_plate + cogwheel | `PartItems.registerRecipes()` |
| `sw:eddy_brake` | magnet_core + copper_plate + iron_plate + stick | `PartItems.registerRecipes()` |
| `sw:maglev_rail` | 2× magnet_core + 4× copper_plate + rail | `PartItems.registerRecipes()` |
| `sw:reed_fibre` | mill: `sw:reed` | `machines.yml:millstone` |
| `sw:reed_paper` | mixer: reed_fibre + water | `machines.yml:mixer` |
| `sw:reed_rope` | 2× reed_fibre | `PartItems.registerRecipes()` |
| `sw:reed_thatch` | 4× reed | `PartItems.registerRecipes()` + decor key 41 |

No custom `RecipeChoice`; always enforce PDC identity in `PrepareItemCraftEvent`.

---

### 11. Wiki and commands

- New pages in `docs/wiki-steamworks/`: `10-magnetism.md` (overview), `11-magnetite.md`, `12-magnet-tools.md`, `13-magnetic-kinetics.md`, `14-maglev.md`, `15-reeds.md` — same frontmatter (`slug`, `title`, `category`, `parent`).
- `Manual.java` (in-game manual) gets two sections: "Magnetism" and "Reed fields", with the standard redstone recipes (lever + comparator). `/sw help` refers to the same pages; no staff knowledge or website dependency.
- Supplement existing pages `06-ores.md` and `08-recipes.md`; one line in `00-intro.md`.
- `/sw help` already refers to `docs-url`; no new commands needed (all items via `/sw give` and the existing list).
- After generation: `python -I scripts/build-wiki-seed.py steamworks` + staff "Refresh Steamworks pages".

---

### 12. Open decisions (confirm before phase 2)

1. Does the magnet also attract iron **blocks/entities** or only items? (plan: only items)
2. May the magnet store via a container instead of in the inventory? (plan: no, keep it simple)
3. Maglev: extra fuel consumption yes/no? (plan: no, only higher speed)
4. Sorter: filter via config-only or also via a GUI with ampoule? (plan: config-only)
5. Coupling: jam with multiple partners or automatically the nearest partner? (plan: jam, predictable)
6. Also put the iron coupling in the existing `CustomPart` add-on route instead of in the core? (plan: core, because it touches `Kinetics.links` directly)

---

### 13. Test and rollout plan

**Per phase:** `mvn -o package` green → offline tests → local test server (empty, own DB) → pack build + audit → only then discuss deploy.

**Deploy order:** first pack-only (BUILD++, mixer, `/rspm reload`, client restart), then plugin jar (with agreement, server restart). Never both at once on a busy server.

**Rollback:** old jar + old pack in `deploy/backup-<date>/`; chunk-PDC of `ores_v2`/`maglev_rails` remains harmless when the feature is off (unknown PDC is skipped by `NodeStorage` with a warning).

**Definition of done:** all above acceptance criteria per phase, `audit-pack.py` exit 0, no `ERROR`/`SEVERE` in the boot log, wiki seed refreshed, PROJECTBORD updated.

---

### 14. Balance and performance

| Affects | Default | Why |
|---|---|---|
| Magnet radius | 6 blocks | Large enough to help after hammering, small enough not to suck up other players' loot |
| Magnet max-items | 16/tick | Prevents lag with a hammer with 200 items on the ground |
| Sorter interval | 20 ticks (1 stack/sec) | matches hopper speed (2.5 items/sec) |
| Coupling distance | 6 blocks | Wall bridging, no "teleport axle" through the whole base |
| Brake max-drop | 0.6 | Never a full stop from the brake alone; the driver stays in control |
| Maglev speed bonus | +35% | Noticeable in a 200-block ride, not game-breaking for existing lines |
| Reed growth | 20 sec/stage | ~1 minute until harvest; no "wait 10 minutes" feeling |
| Reed per patch | 18 stems | One patch = ~3-4 paper, enough for a handful of recipes |

**Performance budget:** all periodic actions (magnet, sorter, brake, growth, redstone poll) run in one of the existing tick hooks of `SteamworksPlugin`; no new repeated `getChunk` scan per part. Maximum active nodes per chunk via config (`magnetism.max-nodes-per-chunk`, default 64); above that a warning instead of silently failing. No `BlockRedstoneEvent` handler, no chunk tickets for reed (only loaded chunks grow).

**Anti-duping:** every movement of items goes via `ItemStack` moves from the source container immediately followed by `setItem` in the target container; when the output is full nothing is removed. Sorter and magnet never share an item entity at the same time (sorter works on container contents, magnet on ground items).

---

### 15. Diagnostics and controls

- `/sw give <speler> <id>` works automatically for all new `PartType`/`MaterialType`/`DecorType` enum values; `/sw list` shows them.
- `/sw inspect` (existing pattern in `SteamworksPlugin.inspect()`) shows per magnetic component: setting (on/off), strength, partner/coupling, filter, reed stage. No commands that modify the world.
- **Feature flags**: `magnetism.enabled: true`, `reeds.enabled: true` in `config.yml`; when `false`, no listeners/handlers are registered and existing PDC data is ignored — direct rollback without a jar swap.
- **Error messages**: missing FMM models → existing `waitForModels()` warning; unknown config line → "machines.yml: skipping …"; missing composter at detector → one warning per part; no partner at coupling → status line "uncoupled", no log spam.
- **Clean-log boot**: after rollout `Done (…)`, 0 `ERROR`/`SEVERE` from Steamworks, "Loaded N … recipe(s)" including the new sections.

---

### 16. Extended test matrix

| Layer | Offline (`tools/test/`) | In-game (empty test server) |
|---|---|---|
| ore | `OreType.byNote()` incl. unpowered 14/15, unique keys | stack/mining tiers, Fortune, Silk Touch, `ores_v2` in old chunks |
| magnet | radius clamp, item filter (own vs foreign), cooldown | 200 items after hammering, lever on/off, analog strength |
| sorter | filter parser, full-output limit | 64 mixed stacks, comparator out, redstone pulse |
| coupling | `KineticsTest`: factor 1/-1, jam with 3 partners, break recovery | through wall, gearshift direction, gauge sync |
| brake | monotonic rpm decrease, never < 0, clamp | high/low speed, redstone strength 1/7/15 |
| maglev | `RailTest`: curves/slopes/intersections, module requirement | 200-block ride with/without module, red signal priority |
| reed | growth stages, PdcText round-trip, patch limits | harvest/replant, chunk reload, water check, detector level |
| pack | `audit-pack.py` exit 0, own check on `assets/steamworks/items/*` | no magenta blocks/no missing models |
| wiki | `build-wiki-seed.py` without collision assert | staff "Refresh Steamworks pages", `/sw help` |
| redstone | edge detection, debounce, `getBlockPower()` scale | lever/pressure plate/daylight sensor/comparator per feature |

**Performance check:** 10,000 items on the ground + 50 sorter parts + 20 couplings in one chunk, running for 2 minutes; no tick spike > 50 ms; memory stable after 5 chunk reloads.

---

### 17. Compatibility

- **Kitchen**: reed is deliberately a Steamworks plant on `GRASS_BLOCK/DIRT/MUD/SAND`; Kitchen crops stand on farmland/Rich Soil — no PDC or block conflict. `sw:reed_paper` is its own, but may also be used as `kitchen:` input via the existing bridge.
- **FMM**: models and item definitions are added in the same pass; `waitForModels()` warns once, no startup crash.
- **EliteMobs/MMOItems/CMI**: magnet only touches items, no mobs and no MMOItems data; claims/protection via `KNode.owner` + `ProbeBreakEvent`.
- **WorldGuard**: reed generation and sorter access respect existing region flags (no bypass).
- **Other packs**: Steamworks-blocks.zip only; never next to CreatePaper. Reed uses the same pack rules (multipart + item definitions).
- **26.4 port**: separate task after live confirmation; take along `Fluid.FLOWING_WATER` and PDC write differences, do not blindly copy 26.2 files.

---

### 18. Out of scope (deliberately not in this plan)

- Compass/remembering spawn via magnetite (too much vanilla behavior).
- Attracting players/mobs or a magnetic "grab" arm at a distance (grief risk).
- Induction furnace, wireless power, magnetic field that damages machines.
- GUI screens for filters (config-only, possibly later).
- Graphical redstone output via extra block types; only the composter detector and comparator-on-container.

---

### 19. Additional open decisions (reed + redstone)

7. Reed in Steamworks or as a Kitchen crop? **Plan: Steamworks** (own PDC, no conflict with Kitchen farmland).
8. Paper via own `sw:reed_paper` or as Kitchen paper? **Plan: own item**, with bridge option.
9. Thatch as decor key 41 or as an FMM prop? **Plan: decor key 41** (scarce states: 41-49 remain free).
10. Detector per part or per chunk? **Plan: per part**, next to a composter, max 8 displays per chunk.
11. Pause reed growth with redstone yes/no? **Plan: yes**, `reeds.grow-enabled` via `isRedstoneInput()`.
