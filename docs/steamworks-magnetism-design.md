# Magnetisme & Riet — update-ontwerp (live 26.2)

**Status:** plan, nog niets gebouwd. Bron: deze repo/worktree, Paper 26.2 build.135, Steamworks 0.3.47.
**Doel:** magnetisme als eerste-class systeem in Steamworks, in vier lagen: (1) magnetiet-erts en materialen, (2) itemmagneten en een magnetische sorteerder, (3) contactloze kinetische koppeling en wervelstroom-rem, (4) maglev-treinen.

---

## Deel A — De update zoals Mojang die zou uitbrengen (leidend ontwerp)

Uitgangspunt: **geen plugin-hacks, geen note-block-trucs, geen PDC, geen FMM**. Dit is hoe de feature eruit zou zien als Mojang hem morgen in vanilla Minecraft zou droppen. Alles in Deel A is het *ontwerp*. Deel B hieronder is alleen de technische vertaling naar Paper 26.2 op iekcorbar — die vertaling mag nooit het ontwerp bepalen.

### A0. Waarom deze update het spel verbetert

Magnetisme en riet lossen alledaagse ergernissen op in plaats van nieuwe grind toe te voegen:

- Items blijven op de grond liggen na mijnen, hameren en mobgevechten → een magneet ruimt ze op.
- IJzer en erts verdwijnen in een keten van kisten → een magnetische sorteerder houdt ze gescheiden.
- Redstone kan niet door muren → een magnetische relay zendt signaalsterkte draadloos over.
- Minecarts zijn óf snel óf bruikbaar, maar moeilijk af te stemmen → maglev-rails en een rem-rail geven traploze controle.
- Het landschap mist een zachte, bruikbare plant naast suikerriet/bamboo → rietvelden bij water leveren papier, touw en dakdek.

Ontwerpregels als bij een Mojang-update: elke feature heeft een echt blok-id en blockstate, werkt met vanilla redstone (0-15, comparators, observers), heeft recepten in het gewone boek, advancements, geluiden, vertalingen en tags, en is in singleplayer én multiplayer bruikbaar zonder commando's of admin-rechten.

### A1. Nieuwe blokken en items

| Naam (id) | Soort | Rol |
|---|---|---|
| `magnetite_ore`, `deepslate_magnetite_ore` | ertsblok | Vervangt een deel van het ijzer; drop `raw_magnetite` |
| `raw_magnetite` | grondstof | Smelt/blast naar `magnetite_ingot` |
| `magnetite_ingot`, `magnetite_block` | metaal | Basis voor magneten en machines |
| `magnet` | gereedschap | Trekt items aan of stoot ze af; aan/uit met rechtsklik |
| `magnet_block` | roodsteenblok | Aantrekken/afstoten ingesteld via `powered`; comparator-uitvoer |
| `magnetic_separator` | hopper-achtig | Filtert ijzer/magnetiet uit een itemstroom |
| `magnetic_relay` | roodsteenblok | Zendt signaalsterkte 0-15 door muren, 16 kanaal-kleuren |
| `maglev_rail`, `magnetic_brake_rail` | rails | Zwevende, snellere minecarts / traploze rem |
| `reed` | item | Gewas uit rietvelden |
| `reed_block` | plant | Age 0-3, groeit omhoog bij water, oogstbaar |
| `reed_paper`, `reed_rope`, `reed_thatch` | producten | Papier, touw, dakdek |

Vanilla-detail: blokken krijgen echte blockstates (`mode`, `powered`, `facing`, `age`, `channel`), echte models/textures, loot tables, `mineable/pickaxe`-tags en vertalingen in alle talen.

### A2. Wereldgeneratie

- **Magnetiet:** aders in stone/andesite/diorite/granite en deepslate/tuff, Y -32..48, 4 aders per chunk, 2-4 erts per ader. Komt ook voor in mineshaft- en stronghold-loot (kleine hoeveelheid), zodat spelers het vroeg tegenkomen.
- **Rietvelden:** patches van 12-24 stengels in swamp, river, beach en mangrove swamp, op grass/dirt/mud/sand met water binnen 1-2 blokken. Hoogte 2-4 blokken; geen groei in woestijn of op bestrating.
- Beide zijn vanilla worldgen met biome-tags en een seed, dus identiek in singleplayer en op een server.

### A3. Recepten en progressie

| Fase | Recept | Betekenis |
|---|---|---|
| Vroeg | 8× `raw_magnetite` + 2× coal in oven → 2× `magnetite_ingot` | Eerste metaalupgrade |
| Vroeg | 4× `magnetite_ingot` + 1× redstone → `magnet` | Item-opruiming |
| Vroeg | `reed` → `reed_paper` (3 op 1 riet) | Papier zonder suikerriet |
| Midden | `magnetite_ingot` + copper_ingot + redstone → `magnet_block` | Redstone-gestuurde magneet |
| Midden | `magnet_block` + comparator + hopper → `magnetic_separator` | Automatische sortering |
| Midden | 2× `magnet_block` + 4× copper + redstone → `magnetic_relay` (per kleur) | Signaal door muren |
| Laat | `magnet_block` + 2× gold_ingot + rail → `maglev_rail` | Sneller reizen |
| Laat | `magnet_block` + iron_block + rail → `magnetic_brake_rail` | Veilig stoppen |

Voortgang voelt als vanilla: ijzer-tijd → koper/redstone-tijd → goud-tijd. Geen boss-drop of handel only.

### A4. Blokgedrag en redstone (vanilla-semantiek)

- **`magnet_block`** — blockstate `mode: off|attract|repel`, `powered: true/false`. Zonder signaal = uit. Met signaal trekt het item-entities binnen 6 blokken naar het blok (of duwt ze weg bij `repel`). Comparator aan de achterkant geeft 0-15 afhankelijk van hoeveel items in het veld zitten. Observerszien de mode-wissel. Andere spelers' items blijven onaangeraakt, net als bij hoppers.
- **`magnetic_separator`** — gedraagt zich als hopper met een filter-slot. Pakt alleen de gefilterde stacks, geeft ze door aan de uitvoerkant, comparator toont "vol" zoals bij een hopper. Roodsteen vergrendelt hem (net als een hopper).
- **`magnetic_relay`** — twee blokken op dezelfde `channel` (16 kleuren, net als concrete/bedkleuren) verbinden tot 16 blokken, ook door massief gesteente. Signaalsterkte 0-15 komt exact aan; meerdere ontvangers op één kanaal = zwakste wint; geen kanaal = geen verbinding. Comparator leest de ontvanger; observer ziet veranderingen.
- **`maglev_rail`** — als powerd: minecart zweeft 0,25 blok, maxsnelheid +35%,minder wrijving. Zonder power = gewone rail. `magnetic_brake_rail` remt evenredig met signaalsterkte (0 = vrij, 15 = bijna stop) en werkt ook op normale rails. Beide respecteren standaardrail-regels (bochten, hellingen, kruisingen).
- **`reed_block`** — `age` 0-3, groeit zoals suikerriet: alléén omhoog, alléén met water in de buurt, en alléén als erboven lucht is. Oogsten geeft `reed`; planten op natte grond geeft age 0.
- **`magnet` (item)** — rechtsklik wisselt `attract/off`; sneak+rechtsklik zet items direct in de inventaris. Werkt alleen op items die van de speler zijn of geen eigenaar hebben. Duurzaamheid 0 (geen slijtage), geen enchanting nodig.

### A5. Enchantments, advancements en "Mojang-afwerking"

- **Enchantment `Magnetic`** (pickaxe): gevallen drops bewegen naar de speler in plaats van weg te springen. Max niveau I, zeldzaam in librarian-trades en end-city loot.
- **Advancement-tree "Magnetism"**: "First Contact" (magnetite minen), "Pull" (magnet maken), "Clean Floor" (100 items met magneet oppikken), "Through the Wall" (relay gebruiken), "Full Speed" (maglev-rit), "Green Thumb" (eerste rietoogst).
- **Geluiden**: zachte electromagnet-hum bij actieve blokken, metaal-klik bij mode-wissel, ritselend riet bij oogst; allemaal subtiel en herhaalbaar zonder irritatie.
- **Tags**: `#magnetic`, `#reeds`, `#minecraft:mineable/pickaxe`, `#minecraft:mineable/axe`;Loot tables, recipes en advancements gebruiken dezelfde tags.
- **Data-driven**: alle radii, snelheden en groeitijden staan in gamerules/datapack-waarden, niet in hardcoded Java — net als `maxEntityCramming` of `spawnChunkRadius`.

### A6. Spelersloop (waarom het leuk blijft)

1. Speler vindt magnetiet bij het ijzerzoeken, smelt het, maakt een magneet en merkt direct dat de vloer schoon blijft.
2. Riet langs de rivier wordt een papierbron; touw en thatch geven een reden om de rustige biome te bezoeken.
3. Een magnet_block naast de molen + separator maakt van "ijzer zoeken" een automatisch proces.
4. De relay laat de speler zijn fabriek achter een muur verbergen zonder dat de redstone stopt.
5. Maglev + rem-rail maken stations nuttig: snel tussen stations, gecontroleerd in de halte.

Dat is de standaard Mojang-loop: ontdekken → maken → automatiseren → reizen, met elke stap zichtbaar in de wereld.

### A7. Acceptatiecriteria als vanilla-update

- Een nieuwe speler kan zonder wiki binnen 15 minuten van "geen magnetiet" naar "werkende magneet + papier" komen.
- Alle features werken in singleplayer, in LAN en op een server; geen commands, geen permissions, geen plug-in-afhankelijkheid.
- Redstone-regels zijn identiek aan vanilla: comparators, observers, repeaters en pistons reageren zoals verwacht.
- Geen eigendom van andermans items, geen gratis energie, geen dupes, geen chunk-grens die gedrag verandert.
- Oude werelden laden zonder dat blokken verdwijnen; nieuwe werelden genereren identiek met dezelfde seed.

### A8. Smart Item Attraction — de handmagneet in detail

**Smart Item Attraction.** Once activated, the magnet continuously detects dropped items within a configurable radius around the player. Each item gently moves toward you, one step at a time — no harsh teleportation, just a satisfying pull effect that feels completely natural. By default the attraction radius is **10 blocks**, and it can be changed to any distance that fits the playstyle.

**Fully vanilla & server-friendly.** Magnetism runs through Minecraft's own systems (datapack functions, tags and scoreboard logic in the vanilla ideal): no external mod, no per-player entity that follows you around, and no scanning of the whole world. On a server every player activates their own magnet independently; one player's magnet never moves another player's items, so it works in co-op worlds and survival SMPs.

**Visual & audio feedback.** A small sparkle trail follows items as they slide toward you, with a subtle sound when attraction starts — "magical gravity" that stays satisfying but never overwhelming. Both effects can be turned off in the settings.

**Rules that keep it fair:** only items without an owner or thrown by the activating player are attracted (configurable, default `false` for other players' items); the pull is a gentle velocity change, never a teleport; items stop being pulled the moment the magnet is switched off or the player goes creative/spectator.

---

## Deel B — Realisatie op iekcorbar (technische vertaling, niet leidend)

Alles hieronder is de vertaling van Deel A naar Paper 26.2. Waar Mojang een echt blok of een echte blockstate zou gebruiken, gebruiken wij op 26.2 een note-block-state, een display-overlay of chunk-PDC — dat zijn **alleen implementatiedetails**. Als een technische beperking botst met Deel A, volgt de implementatie het ontwerp, niet andersom.

### 0. Gameplay-doelstelling — dit moet het spel écht beter maken

Magnetisme is geen technische novelty en geen extra verzamelspel. Het bestaat alléén als het alledaagse ergernissen in de bestaande Steamworks-loop oplost:

| Ergernis nu | Magnetische oplossing | Spelerswaarde |
|---|---|---|
| Na hameren/mijnen/sieren liggen items over de vloer en verdwijnen/laggen | Handmagneet veegt eigen item-entities op | Minder opruimen, geen rommel in de wereld |
| Hoppers/chests vol met ijzer, magnetiet en restafval; sorteren met de hand | Magnetische sorteerder haalt ijzer/erts eruit | Minder klikwerk, overzichtelijke opslag |
| As door een muur moet een lelijk gat of een omweg | Magnetische koppeling draait door de muur heen | Bouwvrijheid zonder nieuwe grind |
| Treinen en molens zijn lastig af te stemmen; remmen is "vol gas of stop" | Wervelstroom-rem geeft traploze, analoge controle | Voorspelbaarheid en maakwerk dat loont |
| Treinritten zijn traag en voelen als transport, niet als avontuur | Maglev-secties met zichtbare hover en hogere snelheid | Reizen wordt leuker, stations krijgen betekenis |

**Ontwerpregels die dit waarborgen**

1. **Geen extra grind voor de basis.** Magnetiet is een gewoon erts (4 aders/chunk, 2-4 drop), geen zeldzaam boss-item. Een speler kan binnen ~10 minuten na het eerste magnetiet een werkende magneet én sorter hebben.
2. **Geen diefstal.** De magneet trekt alléén items zonder `thrower` of items die door de speler zelf zijn gegooid (`magnetism.magnet.pull-other-players-items: false`). De sorter leest alléén containers waarvan `KNode.owner` de speler is of waarvoor een `ProbeBreakEvent`/protection-check akkoord is.
3. **Geen gratis energie.** De koppeling geleidt alleen bestaande rotatie (factor 1/-1); de rem vernietigt energie in plaats van ze te maken; maglev gebruikt dezelfde brandstof als een normale trein.
4. **Alles is uit te zetten.** Zonder roodsein/zonder module gedraagt elk onderdeel zich als de bestaande vanilla/Steamworks-versie — nooit een verrassing voor een speler die het niet heeft ingezet.
5. **Duidelijke terugkoppeling.** Elke stand heeft een model- of casing-wissel, een klikgeluid en een regel in `/sw` inspect; de handleiding (`Manual.java`) en `/sw help` krijgen een magnetisme-pagina. Geen "onsichtbare" mechanieken.
6. **Progressie die klopt.** Vroeg: magneet + sorter (ijzer-tijd). Midden: koppeling + rem (magnet_core, messing/koper). Laat: maglev (meerdere cores + rails). Elke laag bouwt op de vorige voort.
7. **Solo én server.** Geen commando's of admin-rechten nodig; geen callback naar de website; werkt in lege chunks en bij chunk-unload zonder speler.

**Concrete succescriteria (spelerswaarde, niet alleen code)**

- Na 5 minuten hameren liggen er geen losse items meer in de buurt van de speler die een magneet draagt.
- Een kist met 64 gemixte ijzer-/magnetiet-/afvalstacks is in <1 minuut gesorteerd zonder handwerk.
- Een molen achter een 2-blokkige muur draait op dezelfde rpm als ervoor, zichtbaar via de gauge.
- Een trein met rem remt binnen een station af zonder te stoppen vóór het station; met maglev is dezelfde rit merkbaar korter.
- Een nieuwe speler begrijpt uit `/sw help` + de handleiding wat elk onderdeel doet, zonder staff te vragen.

---

### 1. Uitgangspunten en harde beperkingen

Deze komen uit de bestaande code en mogen niet "even" worden omzeild:

1. **Note-block-staten zijn schaars.** `instrument=custom_head`; key = `note + (powered ? 0 : 25)`. Ores gebruiken key 0-6 (powered, note 0-6), decor key 7-38. Vrij: **key 39-49 = unpowered, note 14-24**. Magnetiet krijgt dus `powered=false, note=14` (steen) en `note=15` (deepslate). `OreType` moet een `powered`-veld krijgen; `Ores.data()/of()` en `make_blocks_pack.py:ORES` (incl. de `assert` op unieke keys) moeten dat veld meenemen.
2. **Worldgen-marker is versie-gebonden.** `ores_v1` in chunk-PDC betekent "alle erts-aders al gegenereerd". Een nieuw erts vereist **`ores_v2`** (of expliciete migratie), anders verschijnt magnetiet nooit in bestaande chunks. `generate-in-existing-chunks` blijft de config-schakelaar.
3. **26.2 item-resolutie:** elk nieuw blok-item heeft een `assets/steamworks/items/<id>.json` nodig (anders magenta kubus). `scripts/audit-pack.py` check 6 controleert Steamworks-id's bewust níet — dus eigen check in het testplan.
4. **Recepten:** alléén vanilla `MaterialChoice`/`ExactChoice`; een eigen `RecipeChoice`-implementatie crasht op 26.2. PAPER-items met PDC worden op de wire gestript, dus `PartListener.PrepareItemCraftEvent` + `validCraft()` blijft de bron van waarheid; `discoverRecipes()` niet gebruiken.
5. **FMM-modellen:** nieuwe modellen **achteraan** in `tools/make_models.py` (UUID-counter is deterministisch; eerder invoegen verandert alle bestaande .bbmodel-bestanden). Bounds -16..32 op elke as, rotaties alléén ±45°/22,5° op één as. Modelmap naar de server + FMM-reload/server-restart.
6. **Machinesecties op twee plekken:** `SteamworksPlugin.onEnable()` én `reload()` (die mist nu al `sieve`). Nieuwe secties in beide opnemen. `saveResource` overschrijft de server-copy van `machines.yml` nooit.
7. **Chunk-PDC:** grote strings via `PdcText` (≤16 KB per stuk) — zeker bij veel maglev-rails/couplers per chunk.
8. **Nieuwe part = BARRIER + niet-persistente ItemDisplay(s)** via `Visuals`/`DisplayPart.Role`; state in `KNode` + `NodeStorage`. Poorten via `Kinetics.ports()`; niet-kinetisch = lege poortenlijst. Blokbrekende machines respecteren `KNode.owner` + `ProbeBreakEvent`.
9. **Pack-conflict:** Steamworks-blocks.zip overschrijft `note_block.json`, dus nooit naast CreatePaper's pack zetten.
10. **Deploy-discipline:** artefacten in `deploy/`; `BUILD` verhogen; `python -I scripts/merge-packs.py && python -I scripts/audit-pack.py`; pack-only = RPM-reload + client-herstart; plugin-wijziging = overleg + restart, nooit bij bezette server.
11. **Geen 26.2-code naar de 26.4-tak kopiëren** zonder `Fluid.FLOWING_WATER` en de PDC-write-verschillen mee te nemen. Port naar 26.4 is een aparte, latere klus.
12. **Redstone mag nooit directe blok-updates afdwingen.** Steamworks pollt barrier-parts elke 2 ticks (`SteamworksPlugin.checkRedstone()`); nieuwe magnetische parts volgen dat patroon. Zie §2.

---

### 2. Redstone-architectuur (dwars door alle vier fases)

Redstone is geen losse "aan/uit"-trap, maar de manier waarop spelers de magnetische systemen in hun bestaande fabrieken/opslag/treinnetwerk invoegen. De uitgangspunten komen uit de huidige code:

- Barrier-parts krijgen **geen** `BlockPhysicsEvent`; `SteamworksPlugin.checkRedstone()` pollt elke 2 ticks (`kinetics.tick % 2 == 0`) via `hasSignal(n)` = `isBlockPowered() || isBlockIndirectlyPowered()`.
- `PartType.isSwitch()` is nu alléén `CLUTCH`/`GEARSHIFT` en die gaan via `kinetics.setPowered()` (wijzigt poorten). Nieuwe magnetische parts mogen die weg **niet** gebruiken, anders verdwijnen hun aspoorten onbedoeld.
- `SIGNAL`-parts hebben al rood/groen gedrag voor treinsecties én roodsein vanuit de wereld; `Trains.scan()` leest `hasSignal()` en geeft de machinist "RED SIGNAL AHEAD".
- `ArmProgram` kent al `WAIT REDSTONE`, `IF REDSTONE`, `LEVER` via `hasSignal()`.

### Invoer (redstone → magnetisme)

1. **`PartType.isRedstoneInput()`** (nieuw) voor `MAGNET`, `MAGNETIC_SORTER`, `MAGNETIC_COUPLER`, `EDDY_BRAKE`, `MAGLEV_RAIL`, `MAGNETIC_DETECTOR`. `isSwitch()` blijft strikt voor clutch/gearshift.
2. **`Kinetics.redstoneInputs`** (nieuwe set) naast `switches`. `checkRedstone()` loopt beide:
   - switches: bestaand `setPowered()`-pad (poorten wijzigen);
   - inputs: `n.powered = p`, `visuals.updateCasing(n)`, klikgeluid, en `markDirty(n)` alléén bij een echte verandering. **Geen** poortwijziging.
3. **`loadChunk()`** initialiseert `n.powered` voor beide sets, zodat een part na herstart/Chunk-unload direct de juiste stand heeft. `n.powered` blijft vluchtig (zoals nu); latched standen (bijv. "magneet vast aan") gaan naar `KNode.ext` via `saveState/loadState`.
4. **Analoge sterkte**: `Block.getBlockPower()` (0-15) schaalt waar het zinvol is:
   - magneet: `radius = clamp(2 + strength/2, 2, config.radius)`;
   - sorter: `interval = base - strength` ticks (sneller bij sterker sein);
   - rem: `drag = config.drag * strength/15`;
   - maglev: `speedBonus = config.speed-bonus * strength/15`.
   `hasSignal()` blijft de boolean voor pure toggles.
5. **Rising/falling edge**: `checkRedstone()` bewaart de vorige stand (vluchtig) en geeft een edge-door naar de handlers. Gebruik: puls = magneet aan/uit wisselen, puls = koppeling latch/unlatch, puls = sorter-filter reset (optioneel).
6. **Poll-limiet**: `magnetism.redstone.poll-ticks` (default 2, gelijk aan nu); maximum aantal inputs per chunk via config zodat een grote fabriek niet elke tick honderden blokken leest.

### Uitvoer (magnetisme → redstone)

Barrier-parts kunnen zelf geen redstone uitzenden. Daarom twee paden:

1. **Comparator via vanilla container (simpelste optie).** De sorter staat naast een kist/hopper; een vanilla comparator leest de inhoud. Documenteren als de standaard manier om "vol"/"bezig" te zien, zonder custom blok.
2. **`MAGNETIC_DETECTOR` (nieuw part, voor continue signalen).** Het part staat naast een echte **composter**; de plugin zet via Bukkit block-data het level 0-8, wat een comparator als 0-15 leest. Betekenis per context:
   - naast sorter: level = hoe vol de output is;
   - naast koppeling: 0 = geen partner, 8 = verbonden;
   - naast rem: 0-8 = huidige remsterkte;
   - naast maglev-rail: 0/8 = wagon met module op de sectie.
   De plugin schrijft alléén bij verandering (debounce 2 ticks) om redstone-oscillatie te voorkomen. Ontbreekt de composter, dan één waarschuwing per part, geen crash.
3. **Bestaande `SIGNAL`-parts blijven autoriteit** voor treinverkeer. Maglev-secties worden in `Trains.indexRails()`/`sectionTaken()` meegenomen; `magnetism.maglev.respect-signals: true` (default) zorgt dat "RED SIGNAL AHEAD" ook op maglev geldt. Een eddy-brake naast een rood sein kan via de detector automatisch aangrijpen.
4. **`ArmProgram`**: `WAIT REDSTONE`/`IF REDSTONE` werken direct met de detector-composter. Optioneel (achter config-flag) `WAIT MAGNET`/`IF MAGNET` die `Kinetics.magneticFieldAt(pos)` raadpleegt — nieuw, maar alleen als fase 2 dat veld al berekent.

### Redstone per onderdeel

| Onderdeel | Invoer | Uitvoer | Edge cases |
|---|---|---|---|
| Magneet | aan = trekken; puls = attract/off wisselen; sterkte = radius | detector-level = aantal items in bereik | geen items van andere spelers; uit = geen effect; cooldown voorkomt lag |
| Sorteerder | aan = draaien; sterkte = interval; puls = filter reset | comparator op kist, detector = "output vol" | output vol → niets verplaatsen; redstone uit → huidige stack afmaken of direct stoppen (config) |
| Koppeling | aan = verbonden, uit = vrij (net als clutch) | detector = partner gevonden | geen partner → jam-vrij, gewoon los; meerdere kandidaten → jam |
| Wervelrem | aan = remmen; sterkte = drag | detector = remsterkte | rem nooit > `max-drop`; geen jamming |
| Maglev-rail | aan = boost actief; uit = gewone rail | detector = wagon aanwezig | zonder module geen boost; rode sein altijd voorrang |

### Spelerswaarde van de redstone-laag

Een speler hoeft geen commando's te gebruiken: een hendel, drukplaat, daylight sensor of bestaande comparator volstaat. Zo wordt magnetisme onderdeel van bestaande fabrieken ("als de kist vol is, gaat de magneet uit") in plaats van een apart systeem met eigen bediening.

---

### 3. Naamgeving en ID's (fixeer vóór het coderen)

| Soort | ID / sleutel | Opmerking |
|---|---|---|
| Ertblokken | `magnetite_ore`, `deepslate_magnetite_ore` | note 14/15, `powered=false`, key 39/40 |
| PDC item | `steamworks:ore = magnetite_ore` | bestaande sleutel, nieuwe waarde |
| Grondstof | `sw:magnetite` | ruw erts, PAPER + FMM-model `sw_magnetite` |
| Ingot | `sw:magnetite_ingot` | smeltresultaat |
| Kern | `sw:magnet_core` | magnetiet + koper + redstone (mixer) |
| Handitem | `sw:magnet` | aan/uit, PDC `steamworks:magnet_mode` |
| Part | `MAGNETIC_SORTER`, `MAGNETIC_COUPLER`, `EDDY_BRAKE` | enum + model `sw_magnetic_sorter` enz. |
| Rail | `sw:maglev_rail` | display-overlay op echte rail, PDC `steamworks:maglev_rails` |
| Config | `magnetism:` sectie in `config.yml` | zie §9 |
| Recepten | `magnetic_sorter`, `eddy_brake` in `machines.yml` | zie §10 |
| Wiki | `docs/wiki-steamworks/10-magnetism.md` e.v. | via `build-wiki-seed.py` |

Alle ID's zijn **append-only**: eenmaal in een wereld opgeslagen ID nooit wijzigen.

---

### 4. Fase 1 — Magnetiet-erts en materialen (basis)

**Doel:** het rauwe erts bestaat, is minebaar, levert bruikbare materialen, en de pack is schoon. Nog geen mechaniek.

**Spelerwaarde:** magnetiet is de "ijzer-plus" van de steampunk-wereld: het maakt de stap van een simpele molen naar een echte fabriek zichtbaar. Zonder deze laag zijn de latere tools alleen een belofte; met deze laag heeft de speler al iets bruikbaars in handen.

### Java
- `OreType.java`: twee nieuwe enumwaarden met `noteId 14/15`, `powered=false`, `host=STONE/DEEPSLATE`, `drop=MaterialType.MAGNETITE`, `minDrop 2 / maxDrop 4`, `tier 2` (ijzeren pikhouweel), `xp 3-5`, `hardness 3.0 / 4.5`. `byNote()` moet op `(powered, note)` matchen, niet alleen op note.
- `Ores.java`: `load()` voegt een ader toe (`min-y -32`, `max-y 48`, `veins-per-chunk 4`, `vein-size 5`), met een aparte `ores.magnetite.*`-configsectie. `genKey` wordt `ores_v2`; `data()/of()` respecteren `t.powered`. `reserved()` blijft afdoende (Decor.key geeft ook voor magnetiet een geldige key).
- `MaterialType.java`: `MAGNETITE`, `MAGNETITE_INGOT`, `MAGNET_CORE` toevoegen (`model()` = `sw_<id>`).
- `PartItems.java`: `createMaterial()` werkt automatisch; `registerRecipes()` krijgt smelt-/blastingrecept (`magnetite → magnetite_ingot`) en een mixerrecept (`magnet_core`); `missingModels()` pakt de nieuwe materialen mee via de enum.
- `Ores.onBreak()`: Fortune/Silk Touch werkt zoals bij de andere ertsen; geen nieuwe dropslogica nodig.

### Pack
- `tools/make_blocks_pack.py`: `ORES` krijgt twee regels met `powered=false`; de `multipart`-generator moet een unieke when-regel `instrument=custom_head, powered=false, note=14|15` schrijven; `assets/steamworks/items/magnetite_ore.json` + `deepslate_magnetite_ore.json` toevoegen; textures via `ore_textures.py` (grijs-zwart met blauwe glans) en labPBR `_n/_s`.
- `Steamworks/tools/make_models.py`: drie nieuwe FMM-modellen **achteraan** (`sw_magnetite`, `sw_magnetite_ingot`, `sw_magnet_core`), 16×16 pixelstijl, true scale, bounds-check.
- `python -I scripts/merge-packs.py` (BUILD++) en `python -I scripts/audit-pack.py` (exit 0), plus handmatige check van de nieuwe item-definities.

### Wiki
- `docs/wiki-steamworks/06-ores.md`: magnetiet-tabelregel, tool-tier, Fortune, Silk Touch, Y-bereik.
- `docs/wiki-steamworks/08-recipes.md`: smelt- en kernrecept.
- `scripts/build-wiki-seed.py` → staff "Refresh Steamworks pages".

### Acceptatie Fase 1
- In een lege testwereld: magnetietaders in steen én deepslate, geen magenta blokken, correcte drop, houten pikhouweel geeft niets, ijzeren werkt, Silk Touch geeft het blok, Fortune verhoogt count.
- Bestaande chunks met `ores_v1` krijgen wél magnetiet na herladen (marker-migratie).
- `audit-pack.py` schoon; geen botsingen met decor-staten.

---

### 5. Fase 2 — Magneet en magnetische sorteerder

**Spelerwaarde:** dit is de laag die het dagelijks spel merkbaar verbetert. Geen handwerk meer na het hameren, geen "waar staat mijn ijzer alweer" in een keten van tien kisten. Tegelijk is het een introductie in redstone: een hendel naast de sorter is genoeg om hem in of uit te zetten, en een comparator op de kist vertelt wanneer hij vol is.

### Handmagneet
- Nieuw `MaterialType.MAGNET` + `sw_magnet`-model; recept: `magnet_core` + 2 `iron_plate` + 1 stick (shaped).
- `Items`/listener: rechtsklik toggelt PDC `steamworks:magnet_mode` tussen `attract`/`off` (displaynaam/lore toont stand). Periodieke taak (elke 10 ticks) trekt item-entities binnen `magnetism.magnet.radius` (default 6) richting de speler, max `magnetism.magnet.max-items` (16) per tick, met snelheid `magnetism.magnet.pull-speed`. Geen spelers/mobs, geen blokken, geen verre containers. Sneak + rechtsklik = direct oppakken in inventaris (of terug naar grond als vol).
- Cooldown via PDC-timestamp `steamworks:magnet_next` om server-load te beperken.

### Magnetische sorteerder
- Nieuwe `PartType.MAGNETIC_SORTER`: BARRIER + ItemDisplay; **niet-kinetisch** (lege poortenlijst in `Kinetics.ports()`); visual `STATIC` met een roterende `SPIN`-ring als actief.
- Gedrag: elke 20 ticks, kijk naar aangrenzende container (input) en output-kant (facing). Pak item-stacks waarvan `sw:`-id of vanilla id in `magnetism.sorter.filter` staat (default `sw:magnetite, sw:magnetite_ingot, sw:magnet_core, iron_ingot, iron_ore, deepslate_iron_ore`), stop in output (of laat liggen als die vol is). Rode-stoneaansturing via `checkRedstone()`; PDC-state via `KNode.ext` + `NodeStorage` (`ext.saveState/loadState`).
- Recept in `PartItems.registerRecipes()`: magnet_core + iron_plate + comparator + cogwheel.
- `machines.yml`: sectie `magnetic_sorter` met `filter:`-lijst als override (weergave in `/sw` help), én in `onEnable()` **en** `reload()` opnemen.
- Geluid via `SteamworksPlugin.machineSounds()` (`steamworks:magnetic_sorter` → bestaande koperklik).

### Acceptatie Fase 2
- Magneet trekt alléén items, niet mobs; radius en max-items via config aanpasbaar; uit stand = geen effect.
- Sorteerder pakt ijzer/magnetiet uit een kist en zet het in de uitvoerkist, laat andere items liggen, stopt bij volle output, reageert op redstone.
- Na `/sw reload` blijft de filter geladen; na server-restart blijft de part staan met stand/facing.

---

### 6. Fase 3 — Magnetische koppeling en wervelstroom-rem

### Magnetische koppeling
- Nieuw `PartType.MAGNETIC_COUPLER`, kinetisch met normale aspoorten. Twee gekoppelde eenheden staan op dezelfde as, 2-`magnetism.coupler.max-distance` (default 6) blokken uit elkaar, ook door massieve blokken heen.
- Implementatie naar het `chain`-patroon in `KNode`: nieuw veld `coupling` met offset naar de partner; `Kinetics.links` voegt een virtuele link toe met factor 1 (of -1 bij tegengestelde facing, zoals gearshift). `Kinetics.relink()` herbouwt bij plaatsen/breken. Meer dan één kandidaat binnen bereik = **jam** (net als overstress), geen willekeurige keuze.
- Visueel: twee halve schijven (`SPIN` en `SPIN_B`) met een luchtgap; animatie volgt `rebuilt()/spin()`.
- Recept: magnet_core + 2 brass_plate + cogwheel.

### Wervelstroom-rem
- Nieuw `PartType.EDDY_BRAKE`, één kinetische poort (zoals faced parts). Vertraagt het netwerk evenredig met snelheid: `factor = 1 - clamp(speed * drag, 0, maxDrop)`, config `magnetism.brake.drag` (0.08) en `magnetism.brake.max-drop` (0.6). Geen schade/jam. Redstone aan = rem actief.
- State `KNode.brake` (boolean) via `checkRedstone()` + `NodeStorage`; visual `CASING` + `SPIN` met koperen vinnen en een magneetschuif (`translate`, net als de hamerkop).
- Recept: magnet_core + copper_plate + iron_plate + stick.
- `machines.yml`-sectie `eddy_brake` met `drag`/`max-drop` zodat server-overrides mogelijk zijn; in `onEnable()` én `reload()`.

### Offline tests
- `tools/test/KineticsTest.java` uitbreiden: koppeling volgt 1:-1 bij facing, jam bij dubbele partner, rem vermindert rpm monotone en nooit onder 0.
- `ProbeBreakEvent`-pad testen: partner verwijderd → koppeling verbroken, netwerk herschikt.

### Acceptatie Fase 3
- Koppel twee assen door een muur: beide draaien, tegenovergestelde facing draait omgekeerd, derde part in bereik = jam.
- Rem bij hoge snelheid zichtbaar langzamer, bij lage snelheid nauwelijks; redstone schakelt; na reload blijft de rem staan.

---

### 7. Fase 4 — Maglev-treinen

**Keuze:** geen nieuwe note-block-staat (die zijn op). Gebruik het `DecorShapes`-patroon: een **echte vanilla rail** met een ItemDisplay-overlay op 1.004× en posities in chunk-PDC `steamworks:maglev_rails`. Dat voorkomt ook botste state-rules.

- `sw:maglev_rail` item + model (`sw_maglev_rail`,append-only in `make_models.py`), geplaatst op rail via `DecorShapes`-achtige listener; PDC-lijst per chunk via `PdcText`.
- Magneetmodule: rechtsklik een locomotief/wagon met `sw:magnet`; module opgeslagen in `KNode.ext` (of `CarType`-vlag in de wagon-PDC). Verwijderen met een lege hand + sneak.
- `Trains.RailWalker`: als het blok onder de walker een maglev-rail is én de wagon een module heeft: `speedBonus` (+ config `magnetism.maglev.speed-bonus`, default 0.35), `friction` lager, hover-offset van de ItemDisplay 0.75 → `0.75 + magnetism.maglev.hover` (0.25), rem-effect van `EDDY_BRAKE` sterker (`magnetism.maglev.brake-boost`). Zonder module = gewone rail.
- `RailTest.java` uitbreiden: maglev-sectie herkend, bochten/slopes hetzelfde als vanilla, module-vereiste, snelheid nooit boven `max-rpm`.
- Fuelverbruik: idem als gewone trein (geen gratis energie); config of maglev extra fuel kost is een open beslissing (§12).

### Acceptatie Fase 4
- Maglev-rail + module: wagon zweeft hoger, accelereert sneller, remt scherper, volgt nog steeds bochten/slopes/kruisingen; zonder module gedraagt zich als normale rail.
- Chunk herladen: rails en modules blijven aanwezig; geen dubbele displays; `audit-pack.py` schoon.

---

### 8. Riet en rietvelden (parallelle track, mag al in fase 1/2 mee)

**Spelerwaarde:** riet geeft een zachte, sakura-achtige tegenhanger van het zware koper/metaal. Het groeit vanzelf bij water, levert papier/touw/thatch zonder dat de speler een boerderij hoeft te bouwen, en voedt dezelfde sorteerder als de ertsstroom. Het maakt dat het landschap én de opslag leeft, ook als je alleen met treinen bezig bent.

### Wereldgeneratie
- Nieuwe `Reeds.java` + `ReedType`-achtige enum (of simpele `stage` int). Biomes: `SWAMP`, `RIVER`, `BEACH`, `MANGROVE_SWAMP`; grond: `GRASS_BLOCK`, `DIRT`, `MUD`, `SAND`; vereist water binnen `reeds.water-range` (default 2).
- Chunk-PDC-marker **`steamworks:reeds_v1`** (los van `ores_v2`), zodat oude chunks ook rietvelden krijgen. Config: `reeds.patches-per-chunk: 2`, `reeds.stems-per-patch: 18`, `reeds.max-stage: 3`, `reeds.grow-seconds: 20`.
- Patches zijn random-walk net als ertsaders, maar beperkt tot 2-4 blokken hoog en nooit in een dorp/weg (WorldGuard-compatibiliteit: alleen genereren waar geen andere plugin het blok al claimt).

### Plantweergave en teelt
- Geen nieuwe note-block-staat (die zijn schaars en riet is geen blok). Gebruik het Kitchen-crop-patroon: **structure void** op de grond + niet-persistente ItemDisplay van `steamworks:block/reed_stage<N>` (`make_blocks_pack.py` levert de item-definities; model via FMM of de pack). PDC-lijst in chunk `steamworks:reeds` via `PdcText`, regel `x,y,z,stage`.
- Groei: één rol per geladen chunk elke `grow-seconds`, alléén stage < max; geen groei in ongeladen chunks (geen tick-kosten).
- Oogst: rechtsklik met schaar of hand → `sw:reed × (stage+1)`; sneak + rechtsklik → opnieuw planten op stage 0. Verkeerde tool = niets (geen grief).
- Planten: rechtsklik op natte grond met `sw:reed` → nieuwe node; geen verbinding met de erts-PDC.
- Redstone: een detector-composter naast een rietveld toont `stage/max-stage` als level; een hendel kan groei pauzeren (`reeds.grow-enabled`) zodat een speler het veld kan "bewaren" voor later.

### Verwerking
| Resultaat | Recept | Waar |
|---|---|---|
| `sw:reed_fibre` | molen: `sw:reed` | `machines.yml:millstone` |
| `sw:reed_paper` | mixer: reed_fibre + water (of 2 fibre) | `machines.yml:mixer` |
| `sw:reed_rope` | 2× reed_fibre (shaped) | `PartItems.registerRecipes()` |
| `sw:reed_thatch` | 4× reed (decor-block, key 41) | `PartItems.registerRecipes()` + `decor_textures.py` |

`sw:reed_paper` kan in de magnetische kern als alternatief voor gewone paper (config `magnetism.coupler.paper-source`), zodat riet en magnetisme elkaar raken.

### Acceptatie riet
- Rietvelden verschijnen in de juiste biomes bij water, ook in reeds bestaande chunks na herladen (`reeds_v1`).
- Groei, oogst, herplanten en chunk-reload werken; geen dubbele displays; structure void is niet direct te plaatsen/breken door spelers.
- Sorteerder filter kan `sw:reed` meenemen; detector-composter toont rijpheid; pack-audit schoon (incl. `assets/steamworks/items/reed_stage*.json`).

---

### 9. Config-sleutels (voorstel)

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

Oude server-configs blijven werken: elke sleutel heeft een jar-default via `getInt/getDouble/getStringList`.

---

### 10. Recepten (voorstel)

| Resultaat | Recept | Waar |
|---|---|---|
| `sw:magnetite_ingot` | smelten/blasten van `sw:magnetite` | `PartItems.registerRecipes()` |
| `sw:magnet_core` | mixer: magnetite_ingot + copper_plate + redstone | `machines.yml:mixer` |
| `sw:magnet` | magnet_core + 2× iron_plate + stick (shaped) | `PartItems.registerRecipes()` |
| `sw:magnetic_sorter` | magnet_core + iron_plate + comparator + cogwheel | `PartItems.registerRecipes()` |
| `sw:magnetic_coupler` | magnet_core + 2× brass_plate + cogwheel | `PartItems.registerRecipes()` |
| `sw:eddy_brake` | magnet_core + copper_plate + iron_plate + stick | `PartItems.registerRecipes()` |
| `sw:maglev_rail` | 2× magnet_core + 4× copper_plate + rail | `PartItems.registerRecipes()` |
| `sw:reed_fibre` | molen: `sw:reed` | `machines.yml:millstone` |
| `sw:reed_paper` | mixer: reed_fibre + water | `machines.yml:mixer` |
| `sw:reed_rope` | 2× reed_fibre | `PartItems.registerRecipes()` |
| `sw:reed_thatch` | 4× reed | `PartItems.registerRecipes()` + decor key 41 |

Geen eigen `RecipeChoice`; PDC-identiteit altijd in `PrepareItemCraftEvent` afdwingen.

---

### 11. Wiki en commands

- Nieuwe pagina's in `docs/wiki-steamworks/`: `10-magnetism.md` (overzicht), `11-magnetite.md`, `12-magnet-tools.md`, `13-magnetic-kinetics.md`, `14-maglev.md`, `15-reeds.md` — zelfde frontmatter (`slug`, `title`, `category`, `parent`).
- `Manual.java` (in-game handleiding) krijgt twee blokken: "Magnetism" en "Reed fields", met de standaard redstone-recepten (hendel + comparator). `/sw help` verwijst naar dezelfde pagina's; geen staff-kennis of website-afhankelijkheid.
- Bestaande pagina's `06-ores.md` en `08-recipes.md` aanvullen; `00-intro.md` één regel.
- `/sw help` verwijst al naar `docs-url`; geen nieuwe commando's nodig (alle items via `/sw give` en de bestaande lijst).
- Na generatie: `python -I scripts/build-wiki-seed.py steamworks` + staff "Refresh Steamworks pages".

---

### 12. Open beslissingen (bevestigen vóór fase 2)

1. Trekt de magneet ook ijzeren **blokken/entities** of alleen items? (plan: alleen items)
2. Mag de magneet via een container opslaan in plaats van in het inventaris? (plan: nee, simpel houden)
3. Maglev: extra brandstofverbruik ja/nee? (plan: nee, alleen hogere snelheid)
4. Sorteerder: filter via config-only of ook via een GUI met ampoule? (plan: config-only)
5. Koppeling: jam bij meerdere partners of automatisch dichtste partner? (plan: jam, voorspelbaar)
6. Zet de ijzeren-koppeling ook in de bestaande `CustomPart`-add-on-route in plaats van in de core? (plan: core, want het raakt `Kinetics.links` direct)

---

### 13. Test- en rollout-plan

**Per fase:** `mvn -o package` groen → offline tests → lokale testserver (leeg, eigen DB) → pack build + audit → pas daarna deploy overleg.

**Deploy-volgorde:** eerst pack-only (BUILD++, mixer, `/rspm reload`, client-herstart), dan plugin-jar (met akkoord, server-restart). Nooit beide tegelijk met een bezette server.

**Rollback:** oude jar + oude pack in `deploy/backup-<datum>/`; chunk-PDC van `ores_v2`/`maglev_rails` blijft onschadelijk als de feature uit staat (onbekende PDC wordt door `NodeStorage` overgeslagen met een waarschuwing).

**Definition of done:** alle bovenstaande acceptatiecriteria per fase, `audit-pack.py` exit 0, geen `ERROR`/`SEVERE` in de bootlog, wiki-seed ververst, PROJECTBORD bijgewerkt.

---

### 14. Balans en prestaties

| Heeft invloed op | Default | Waarom |
|---|---|---|
| Magneet-radius | 6 blokken | Groot genoeg om na hameren te helpen, klein genoeg om geen andermans loot te zuigen |
| Magneet-max-items | 16/tick | Voorkomt lag bij een hammer met 200 items op de grond |
| Sorteer-interval | 20 ticks (1 stack/sec) | past bij hopper-snelheid (2,5 items/sec) |
| Koppelingsafstand | 6 blokken | Muur-overbrugging, geen "teleport-as" door de hele basis |
| Rem-max-drop | 0,6 | Nooit volledige stop door rem alleen; machinist houdt controle |
| Maglev-snelheidsbonus | +35% | Merkbaar in een rit van 200 blokken, niet-breaking voor bestaande banen |
| Rietgroei | 20 sec/stage | ~1 minuut tot oogst; geen "wacht 10 minuten"-gevoel |
| Riet per patch | 18 stengels | Eén patch = ~3-4 papier, genoeg voor een handvol recepten |

**Prestatiebudget:** alle periodieke acties (magneet, sorter, rem, groei, redstone-poll) draaien in één van de bestaande tick-hooks van `SteamworksPlugin`; geen nieuwe herhaalde `getChunk`-scan per part. Maximum actieve nodes per chunk via config (`magnetism.max-nodes-per-chunk`, default 64); daarboven waarschuwing in plaats van stil uitvallen. Geen `BlockRedstoneEvent`-handler, geen chunk-tickets voor riet (alleen geladen chunks groeien).

**Anti-duping:** elke verplaatsing van items gaat via `ItemStack` moves uit de bron-container meteen gevolgd door `setItem` in de doel-container; bij een volle output wordt niets verwijderd. Sorter en magneet delen geen item-entity tegelijk (sorter werkt op container-inhoud, magneet op grond-items).

---

### 15. Diagnostiek en bediening

- `/sw give <speler> <id>` werkt automatisch voor alle nieuwe `PartType`/`MaterialType`/`DecorType`-enumwaarden; `/sw list` toont ze.
- `/sw inspect` (bestaand patroon in `SteamworksPlugin.inspect()`) toont per magnetisch onderdeel: stand (aan/uit), sterkte, partner/koppeling, filter, rietstadium. Geen commando's die de wereld wijzigen.
- **Feature flags**: `magnetism.enabled: true`, `reeds.enabled: true` in `config.yml`; bij `false` worden geen listeners/handlers geregistreerd en bestaande PDC-data genegeerd — directe rollback zonder jar-wissel.
- **Foutmeldingen**: ontbrekende FMM-modellen → bestaande `waitForModels()`-waarschuwing; onbekende config-regel → "machines.yml: skipping …"; ontbrekende composter bij detector → één waarschuwing per part; geen partner bij koppeling → statusregel "uncoupled", geen log-spam.
- **Log-schone boot**: na uitrol `Done (…)`, 0 `ERROR`/`SEVERE` van Steamworks, "Loaded N … recipe(s)" inclusief de nieuwe secties.

---

### 16. Uitgebreide testmatrix

| Laag | Offline (`tools/test/`) | In-game (lege testserver) |
|---|---|---|
| erts | `OreType.byNote()` incl. unpowered 14/15, unieke keys | stack/mining tiers, Fortune, Silk Touch, `ores_v2` in oude chunks |
| magneet | radius clamp, item-filter (eigen vs vreemd), cooldown | 200 items na hameren, hendel aan/uit, analoge sterkte |
| sorter | filter-parser, volle-output-grens | 64 gemixte stacks, comparator-uit, redstone-puls |
| koppeling | `KineticsTest`: factor 1/-1, jam bij 3 partners, break-herstel | door muur, gearshift-richting, gauge-syncroniteit |
| rem | monotone rpm-daling, nooit < 0, clamp | hoge/lage snelheid, redstone-sterkte 1/7/15 |
| maglev | `RailTest`: bochten/slopes/kruisingen, module-vereiste | 200-blokken rit met/zonder module, rode sein voorrang |
| riet | groei-stages, PdcText-rondrit, patch-grenzen | oogst/herplant, chunk-reload, water-check, detector-level |
| pack | `audit-pack.py` exit 0, eigen check op `assets/steamworks/items/*` | geen magenta blokken/geen ontbrekende modellen |
| wiki | `build-wiki-seed.py` zonder collision-assert | staff "Refresh Steamworks pages", `/sw help` |
| redstone | edge-detectie, debounce, `getBlockPower()`-schaal | hendel/drukplaat/daylight sensor/comparator per feature |

**Performance-check:** 10.000 items op de grond + 50 sorter parts + 20 koppelingen in één chunk, 2 minuten draaien; geen tick-piek > 50 ms; geheugen stabiel na 5 chunk-reloads.

---

### 17. Compatibiliteit

- **Kitchen**: riet is bewust een Steamworks-plant op `GRASS_BLOCK/DIRT/MUD/SAND`; Kitchen-crops staan op farmland/Rich Soil — geen PDC- of blokconflict. `sw:reed_paper` is eigen, maar mag via de bestaande bridge ook als `kitchen:`-input gebruikt worden.
- **FMM**: modellen en item-definities worden in dezelfde doorloop toegevoegd; `waitForModels()` waarschuwt eenmalig, geen startcrash.
- **EliteMobs/MMOItems/CMI**: magneet raakt alléén items, geen mobs en geen MMOItems-gegevens; claims/protection via `KNode.owner` + `ProbeBreakEvent`.
- **WorldGuard**: rietgeneratie en sorter-toegang respecteren bestaande region-flags (geen bypass).
- **Andere packs**: Steamworks-blocks.zip alleen; nooit naast CreatePaper. Rietgebruikt dezelfde pack-regels (multipart + item-definities).
- **26.4-port**: aparte taak na live-bevestiging; `Fluid.FLOWING_WATER` en PDC-write-verschillen meenemen, geen 26.2-bestanden blind overzetten.

---

### 18. Buiten scope (bewust niet in dit plan)

- Kompas/herdenken van spawn via magnetiet (te veel vanilla-gedrag).
- Spelers/mobs aantrekken of magnetische "grab"-arm op afstand (grief-risico).
- Inductieoven, draadloze stroom, magneetveld dat machines beschadigt.
- GUI-schermen voor filters (config-only, later eventueel).
- Grafische redstone-uitvoer via extra bloktypen; alleen de composter-detector en comparator-op-container.

---

### 19. Extra open beslissingen (riet + redstone)

7. Riet in Steamworks of als Kitchen-crop? **Plan: Steamworks** (eigen PDC, geen conflict met Kitchen-farmland).
8. Papier via eigen `sw:reed_paper` of als Kitchen-paper? **Plan: eigen item**, met bridge-optie.
9. Thatch als decor-key 41 of als FMM-prop? **Plan: decor-key 41** (schaarse states: 41-49 blijven vrij).
10. Detector per part of per chunk? **Plan: per part**, naast een composter, maximaal 8 shows per chunk.
11. Rietgroei pauzeren met redstone ja/nee? **Plan: ja**, `reeds.grow-enabled` via `isRedstoneInput()`.
