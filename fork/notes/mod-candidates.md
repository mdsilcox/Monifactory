# Mod candidates for the fork

Researched 2026-12-05 for Minecraft 1.20.1, Forge 47.4.28, GregTech CEu Modern 7.5.3 (GTM), EMI, Embeddium 0.3.31, Oculus 1.8.0. Research only: nothing was installed and no game files changed.

Evidence: version, file ID, date, release type and client/server flags were checked against the CurseForge widget API and the Modrinth API on the research date. Compatibility claims come from reading mod and GTM source on GitHub and scanning issue trackers (titles and first lines of recent issues). Nobody ran these combinations in game, so treat every "works with GT" line as source-read, not play-tested, and run the test list in section 5 first. File IDs go stale as mods update, so re-check the newest 1.20.1 Forge file before editing `manifest.json`.

Rank key: TOP PICK, WORTH A LOOK, SKIP. Balance: none, low, medium, high (how much it can skip the pack's progression gates).

## 1. The best picks, in order

| # | Mod | What it gives you | Side | Balance | CF project / file |
|---|---|---|---|---|---|
| 1 | FTB Ultimine 2001.1.8 | The vein miner: hold a key, mine the whole ore vein, tree or shape. Needs FTB Library and Architectury, both already installed. | both | medium at defaults, low when tuned | 386134 / 7880472 |
| 2 | GregTech Terminals 6.9.6 (beta; release 6.8.5-fix is file 8315854) | Copy and paste a multiblock, bulk-upgrade coils and hatches, dismantle a whole multiblock in one click. Nothing installed does this. | both | low to medium | 1423461 / 9456839 |
| 3 | GregTech Calculator Board 2.4.4 | In-game node-graph planner for GT recipe chains: machine counts, ratios, bill of materials, EMI and AE2 hooks. | client (server only for shared boards) | none | 1656634 / 9395435 |
| 4 | Forgematica 0.1.13 + MaFgLib 0.1.14 | Litematica port: holographic schematic overlay and measuring for big builds. Client-only. Do not add its printer add-on (it auto-places blocks). | client | low | 912441 / 6438641, MaFgLib 910766 / 6763273 |
| 5 | spark 1.10.53 | Profiler for client and server: shows which machine or mod eats the tick. | both, optional | none | 361579 / 4738952 |
| 6 | More Overlays Updated 1.24.1 | Light-level and mob-spawn overlay plus chunk borders. | client | none | 391382 / 6945288 |
| 7 | Macaw's Lights and Lamps, Windows, Doors, Trapdoors | Lamps, windows, doors: shapes nothing installed offers. No dependencies. | both | none | see section 3 |
| 8 | AmbientSounds 6 (6.3.11) | Ambient audio for biomes and caves. Needs CreativeCore, already installed. | client | none | 254284 / 9254806 |

Why these: the owner loved a vein miner (1), the pack is multiblock heavy (2, 4), and it is long and ratio heavy (3). 5 and 6 are cheap and useful. 7 and 8 are low-risk polish. Section 3 and 4 hold the rest.

## 2. How to add a mod

1. Append an entry to `manifest.json` under `files`: `{ "fileID": <file>, "projectID": <project>, "required": true }`. Add any dependency the same way. The listed ones are not in the manifest yet.
2. Client: run `fork\make-import-zip.ps1`, import `dist\monifactory-fork.zip` in PolyMC as a new instance, then `fork\link-instance.ps1 -Instance <instance>\minecraft` (see `AGENTS.md`). A throwaway instance is the right place for first boots.
3. Server: copy the jar into the server's `mods` folder. `fork\dev-server\push.sh --mods` does this from a game folder and skips client-only mods, but it decides by name substrings in `clientMods` in `build/index.ts`. Add the substring for each client-only mod below (for example `forgematica`, `mafglib`, `moreoverlays`, `ambientsounds`) or the script sends it to the server. Mods marked "both" must be on the server too, or players get a mod mismatch.
4. Config that lives in the world (FTB Ultimine's `serverconfig/ftbultimine-server.snbt`) is copied only when a world is created. Edit the existing world's copy, or put defaults in `defaultconfigs/` for new worlds (`AGENTS.md`).
5. The pack mode matters. Hard and Expert modes disable things such as LaserIO and HNN, so a mod that overlaps those has a different balance story per mode.

## 3. Candidates by category

### 3.1 Vein mining and gathering

Why FTB Ultimine and not the rest: the Forge 1.20.1 field is thin. Veinminer (MiraculixxT) has only Paper builds for 1.20.1, "VeinMiner" by PortableJim stops at 1.12.2, and the quillphen vein miners are datapacks with no tool or drop handling.

**FTB Ultimine 2001.1.8** (TOP PICK)
- 1.20.1 Forge, release 2026-04-05, CF 386134 / 7880472. Not on Modrinth. Source FTBTeam/FTB-Ultimine, custom FTB license, fine to reference.
- Duplicates nothing. Needs FTB Library (installed 2001.2.13) and Architectury (installed 9.2.14). Another pack on GTCEu (Star Technology) ships it, and a Monifactory 1.13.1 player reported using it.
- Both sides: the client for the key, shape scrolling and outlines, the server holds the rules.
- GT behavior (source-read): GT ores are plain blocks tagged `forge:ores/<material>`, which matches Ultimine's default `forge:ores/*` merge tag, so all stone variants of one material count as one vein. Ultimine breaks each block through the normal path, so tool tier is respected and electric tools drain charge per block. Caveat: it skips blocks harder than the first one you hit, so aiming at a stone-variant ore will not pull deepslate-variant ore in the same cluster. Aim at the hardest variant first.
- GT AoE drills and hammers fire their own AoE on every ultimined block (worst case roughly the block cap times the drill's AoE size, a big lag and charge spike). Exclude them with `ftbultimine:excluded_tools` (tags `#forge:tools/drills`, `#forge:tools/mining_hammers`) or sneak while holding the key. GT already fixed the old "all drops voided with a magnetic tool" bug (GT PR #3288, included in 7.5.3).
- Balance: medium at defaults because bulk mining skips the point of GT's AoE drills. Tune in `ftbultimine-server.snbt`: `max_blocks` 32 to 64 (default 64), `exhaustion_per_block` 40 or more (default 20), `ultimine_cooldown` 20 to 60, `require_tool` true. Per-player scaling through attributes (`ftbultimine:max_blocks_modifier` and others) lets KubeJS tie reach to progression.
- Known issues to plan for:
  - Server-critical: 2001.1.8 has no try/finally, so an exception from another mod's break handler leaves it stuck and it deletes every item and XP orb server-wide until restart (FTB-Mods-Issues #2194). The fix (2001.1.9) is on the `1.20.1/dev` branch only, with no public release found. After each server restart, drop an item and kill a mob to confirm drops still spawn.
  - Open #2092: with Project Red multiparts it can duplicate blocks. Project Red and CBMultipart are installed here, so exclude them via `ftbultimine:excluded_blocks`.
  - Shaped modes (tunnel, square) match almost any block by default (`merge_tags_shaped = *`), so a tunnel can eat cables and pipes. Narrow that setting.
  - No Embeddium, Oculus or EMI issue found. Test the outline with your shader pack.
- Add-ons:
  - **Ultimine Rewind 2.0.0** (WORTH A LOOK): Ctrl+Z after an Ultimine, you must supply the blocks, so it is not free. CF 1377018 / 8701691, LGPL-3.0, both sides, low balance risk. A safety net for tunnel mistakes.
  - **FTB Ultimine Addition 8.1.0** (WORTH A LOOK): locks Ultimine behind earned progression (crafted record, per-tool mining challenges, shape certificates). Fits this pack's design. Needs CoolCatLib (new library), and its perks (Magnet, Fortune, Reach) can bypass other gates, so review them. GT tool support not confirmed. CF 733166 / 9655249.
  - **Ultimine Unchained 2.3.0** (SKIP unless the hardness mix annoys you): fixes the stone-versus-deepslate rule, but its default of about 1 durability per whole vein is a big discount (medium to high balance risk). CF 1540459 / 9533295, custom license, contacts alkeari.com for update checks.
  - **Create Ultimine 1.4.0**: only if the owner adds the optional Create. CF 1231381 / 9714643.

**Ore Excavation 1.13.174** (WORTH A LOOK, fallback only)
- CF 250898 / 5754631, last 1.20.1 file 2024-09-25, closed source, All Rights Reserved. Many knobs (per-tool and per-block lists, speed, cost, undo). Nobody has documented how it treats GT tool charge, so it is a guess. Ultimine has a visible GT track record, so use Ultimine.

**Tree felling:** GT axes and chainsaws already fell trees, and FastLeafDecay and Log-Begone are installed, so no tree mod is needed. FallingTree 4.3.6 (CF 349559 / 9396779) and Treeliable 1.4.3 (CF 1502764 / 9823490) are WORTH A LOOK only if you want trees felled with non-GT axes. Tree Harvester is SKIP (overlaps three installed things).

**Magnets and pickup:** GT ships tier-gated LV and HV Item Magnets (range 8 and 32), and Sophisticated Backpacks has a magnet upgrade. Simple Magnets (CF 394140) is SKIP: a cheap range-5 to 11 magnet sidesteps GT's. Simple AutoPickup 1.4.20 (CF 1309048 / 9263174, AGPL, server-side) is WORTH A LOOK if drop entities lag the server, but it may fight Ultimine's own drop capture, so test.

**Ore highlighting, X-ray, ore compasses:** SKIP. They bypass GT's prospector gate (high balance risk). GT's own prospector and vein overlays are the intended path (section 3.3).

### 3.2 Building, decoration, storage, automation

Installed baseline: Building Gadgets 2, ConstructionWand, Spatial Tools (AE2), Chipped (+Express, integration), Framed Blocks, AntiBlocksReChiseled, Xtones, Sophisticated Storage and Backpacks, Functional Storage, AE2 with ExtendedAE, MEGA Cells and wireless terminals, LaserIO, Pipez, EnderIO, Inventory Tweaks, Inventory Essentials, Mouse Tweaks, Quark.

**GregTech Terminals** and **Forgematica**: see section 1.
- Terminals notes: it has its own `gtceuterminals.yaml` with blacklists for the Dismantler and Schematic Interface. It never creates items, but its AE2 autocraft request is marked untested by the author. The Energy Analyzer has no recipe, so the pack needs a KubeJS recipe if you want one. Server crash on start (issue #5) was fixed. MIT. Pin the release file if beta bugs bite.
- Forgematica notes: open issue #138, tile-entity rendering is wrong with Embeddium (workaround: switch tile-entity rendering off in its config). Disable shaders while using the overlay. Client-only, LGPL-3.0. Pasting in-world needs creative or operator rights.

**Macaw's series** (TOP PICK for Lights and Lamps, Windows, Doors, Trapdoors; WORTH A LOOK for Fences and Walls and Paths and Pavings)
- Both sides, no library dependency, no issues found for GT, Embeddium, Oculus or EMI. Nothing installed makes these shapes (Chipped and Quark do generic variants).
- CF project / file: Lights and Lamps 502372 / 7304117, Windows 363569 / 7317714, Doors 378646 / 7618714, Trapdoors 400933 / 7256186, Fences and Walls 453925 / 7308423, Paths and Pavings 629153 / 7029554.
- Licenses are mixed (some All Rights Reserved, some MIT). The author allows modpacks with credit. A manifest reference is fine.

**Industrial look** (all WORTH A LOOK, all balance none):
- **Factory Blocks 1.4.0** (CC0): industrial plating, grates and hazard panels as Chipped variants. Its page says Chipped or Chisel is required, but Modrinth lists Chisel Reborn as required, so boot with Chipped only first. CF 640001 / 6267781.
- **IndustrialDeco 1.3.0** (CC-BY-NC-SA-4.0): street lamps, cage lamps, fixtures, wires, security cameras. Small, young. CF 1145644 / 9741497.
- **Artemis' Laboratory Blocks 1.1** (MIT): clean white lab panels for cleanrooms. Needs Fusion (CF 854949 / 10039996, not in the manifest). A day old at research time, so wait for a second release. CF 737135 / 10045574.
- **XKDeco 0.9.8**: 600+ themed blocks including sci-fi and factory sets. Needs Kiwi (CF 303657 / 8322142) and Forgified Fabric API (CF 889079 / 8641553). One old GTCEu crash (#34, fixed long ago). CF 497637 / 8975924.
- **Supplementaries 3.1.45** (+ Moonlight Lib 2.16.39): large set of decor and small utility blocks. Needs Moonlight (CF 499980 / 9493250). Check its Faucet against GT tanks before a server run. CF 412082 / 9635391. Every Compat (CF 628539 / 9704763) only matters if you add Macaw's and Supplementaries.
- **Dramatic Doors 1.20.1-3.3.3** (MIT): tall doors for big halls. CF 380617 / 7445417.
- Furniture: Handcrafted 3.0.6 (CF 538214 / 5118729) and MrCrayfish Refurbished Furniture 1.0.20 (+ Framework, CF 897116 / 7110922) are wood and home themed, not industrial. Optional.

**Effortless Building 3.11** (WORTH A LOOK): mirrors, arrays, undo. Overlaps ConstructionWand and Building Gadgets 2, and it can place or break large volumes of GT blocks, so check its reach limits. CF 302113 / 7944965.

**WorldEdit 7.2.15** (WORTH A LOOK, operators only): handy for server admin. High balance risk if players can use it. CF 225608 / 4586218.

**Tom's Simple Storage 1.7.1** (WORTH A LOOK, balance flag): a one-terminal chest hub early on undercuts AE2's gate (medium risk) and its EMI sync is incomplete. SKIP if AE2 progression matters. CF 378609 / 6418133.

SKIP, with reasons:
- Inventory Profiles Next: duplicates Inventory Tweaks, Inventory Essentials and Mouse Tweaks.
- Super Factory Manager: duplicates LaserIO.
- Storage Drawers: duplicates Functional Storage.
- Dank Storage: duplicates Sophisticated Storage.
- Rechiseled: duplicates Chipped.
- Industrial Foregoing: high balance risk, free item generation, runs on Forge Energy.
- LittleTiles: reported hard freeze with Embeddium + Oculus on 1.20.1 (issue #1131), and the author dropped that branch.
- Carry On: moves block entities such as GT machines, would need a blacklist.
- Rock'n Roller (Item Scroller): Mouse Tweaks and Inventory Essentials cover it.
- Building Wands, Simple Storage Network, Iron Chests, Traveler's Backpack, Ender Storage: duplicates of installed mods.

### 3.3 Information, maps, multiblock helpers, calculators

**Free first (no install):**
- GTM 7.5.3 already draws ore and fluid vein overlays on JourneyMap and Xaero's, and has an FTB Chunks layer that is off by default. FTB Chunks is installed, so setting `compat.minimap.toggle.ftbChunksIntegration: true` in the pack mode's `gtceu.yaml` (under `config-overrides/<mode>/`) gives vein overlays on FTB Chunks' map after a restart. Untested.
- GTM has an in-world ghost preview (shift + right-click an unformed controller) and the `gtceu:terminal` autobuild item. EMI already has GT ore vein, bedrock fluid, multiblock info and AE2 pattern-terminal pages, so "EMI ores" add-ons are redundant. EMI's own recipe tree and craftables list cover basic chain planning.
- Do not upgrade JourneyMap past 5.10.3: JourneyMap 6.x crashes GTM 7.5.3 (GT issues #5055 and #5258).
- EMI 1.1.24 (CF 580555 / 8081375) is a newer drop-in for the installed 1.1.22. Not tested here.

**GregTech Calculator Board 2.4.4** (TOP PICK): see section 1. MIT, source Amvermain/GregTechCalculatorBoard. The server flag on Modrinth says unsupported but its docs say shared boards live server-side, so treat as client required, server optional. No GT, Embeddium, Oculus issues in its 9 issues.

**EMI Patternizer 1.0.1** (WORTH A LOOK): one key encodes a whole expanded EMI recipe tree into AE2 patterns. Client-only, LGPL-3.0, author calls it beta. CF 1480670 / 7790260. The pack disabled `extra_ae2_recipe_transfers`, a similar mod, with no recorded reason, so test for button conflicts.

**GregTech Modern Quality of Life 0.0.7** (WORTH A LOOK): reads what drums, quantum tanks, data sticks and wafer lenses hold. Use the plain build, file 7772391 (the `-st` builds are for the Star Technology fork). Client-only, LGPL-3.0, CF 1481077.

**More Overlays Updated 1.24.1**: see section 1. It also has a JEI search overlay (irrelevant with EMI) and an optional ore detector overlay, which you should leave off. EMI console-spam issues were closed. MIT.

**Programmed Circuit Card 1.4.1** (WORTH A LOOK, test first): lets an AE2 pattern provider set a GT programmed circuit. It has an open issue (#50) titled "Monifactory incompatibility" (launch crash or an unopenable Pattern Provider, workaround `-Dpccard.disableSlot`, and the card cannot be inserted into the Extended Pattern Provider). Do a boot test first. CF 1150540 / 8819979, MIT.

**Xaero's Minimap and World Map** (WORTH A LOOK, only to replace JourneyMap): GT's integration was built against World Map 1.40.11 and Minimap 25.3.10 and breaks with older versions, so pin CF 317780 / 7598469 and 263420 / 7598586. Nobody reported on the newer 26.x builds. All Rights Reserved. Do not add XaeroPlus. Running both JourneyMap and Xaero's gives two minimaps.

SKIP: GT Recipe Editing Workshop (a recipe authoring tool, not for play), EMI Ores, JEI/REI/EMI WorldGen (GT's EMI categories cover it), MapFrontiers and JourneyMap Teams (not verified against JourneyMap 5.10.3), Lighty (More Overlays covers it), EMI Structures.

### 3.4 GregTech add-ons and "content" mods

Installed already: GTMutils, GTOpt, GT Exo Legs, Steam Additions, Moni Labs. GT add-on recipes register through GT's recipe system, not Monifactory's KubeJS, so anything that touches core GT items may bypass the pack's rebalanced recipes. Untested against MoniLabs.

- **GTM Extended Features 4.0.0** (WORTH A LOOK, medium to high risk): large machine variants. The Universal Disassembly Machine returns the components used to make an item and the Synthesys Vessel shortens the platline and naquadah lines, both of which bypass the pack's processing chains. If tried, disable those two by script. Both sides (Modrinth flag says server unsupported, but it is a content mod). LGPL-3.0, CF 1604172 / 9933258.
- **GregTech: True Age of Steam 0.3.3** (WORTH A LOOK, medium risk): early to mid game content: coating shrine, infernal boiler, cooling tower. The infernal and lava-coated boilers give x1.5 and x2 over HP boilers, which could trivialize steam and early power. It is a beta file, and the license shows as MIT on CF and LGPL on Modrinth. CF 1466426 / 8811741.
- **EU P2P Tunnel 2.0.4** (WORTH A LOOK, Normal mode only, medium risk): moves EU through AE2 P2P. May bypass cable amperage and loss, unverified. CF 1065433 / 7948962.
- **Phoenix's Fission** (WORTH A LOOK, high risk, test instance first): configurable fission reactors from the Omicron-Industries org (the pack's own maintainers). Which file is newest is unclear. CF 1443603 / 9703292 or 8861130.
- SKIP: GregTech: Nexus (parallel and overclock hatches bypass recipe chains), GT-- and Gregicality Rocketry (collide with the pack's Ad Astra route), Better GregTech and AE2 (infinite disks), MaterialReplicationModern (duplication path), GTMThings and GTMoreMachine (wireless power), GregTech Placeable Emitters (energy bypass, stale, redistribution forbidden), GregTech Storage Drawers. No mod called "GregTech Leisure" exists for 1.20.1.

### 3.5 Performance and diagnostics

Installed already: Embeddium, Oculus, ModernFix, FerriteCore, EntityCulling, ImmediatelyFast, BadOptimizations, Radium, FpsReducer2, Chloride 1.8.1 (it already does what Embeddium Extras did, and has a zoom key), Connectivity, Quark.

- **spark** (TOP PICK): see section 1. Note KNOWN-ISSUES.md mentions removing Spark on macOS and Linux, but it is not in this manifest.
- **Neruina 3.3.5** (WORTH A LOOK, server): suspends a ticking entity or block entity that throws instead of crashing the server. A broken GT machine would then stop silently, so watch the chat warnings. Beta flag. CF 851046 / 9220570, MIT.
- **Chunky 1.3.146** (WORTH A LOOK, server): pregenerate the world. Lost Cities worldgen is heavy. CF 485681 / 5320028, GPL-3.0.
- **ServerCore 1.5.2** (WORTH A LOOK, server only if spark shows non-GT lag): leave "dynamic performance" and entity activation range off so GT machines keep ticking. CF 550579 / 5929264.
- SKIP: Rubidium Extra, Sodium Extras and Embeddium++ (Chloride covers the first two, and the latest Chloride 2.0.1 marks Rubidium Extra incompatible; Embeddium++ is a bundle that embeds Sinytra Connector), Dynamic FPS (FpsReducer2), Packet Fixer (Connectivity), Saturn, Starlight, Noisiumed, Async Locator.
- Chloride 2.0.1 was released 2026-12-04, a day before this research. Treat any bump as untested.

### 3.6 Audio, visuals, cosmetics

**AmbientSounds 6.3.11** (TOP PICK): see section 1. LGPL-3.0, no GT issues in 333 scanned.

**Not Enough Animations 1.12.7** (WORTH A LOOK): better third-person animations. Client-only, custom license, CF 433760 / 9396176.

**Sound Physics Remastered 1.5.1** (WORTH A LOOK, alpha): reverb and occlusion. It ray-casts per sound source, so hundreds of looping GT machine sounds could cost CPU (expectation, not measured). Extreme Sound Muffler can silence machines. It has an old thread-safety history with Embeddium. CF 535489 / 7032235, GPL-3.0.

**Subtle Effects 1.15.3** (WORTH A LOOK): particles and effects polish. It is a day old, so wait. Needs fzzy-config 0.7.7 (installed, exact match). Do not run it with Visuality. CF 1023913 / 10026590.

**Immersive Melodies 0.8.6** (WORTH A LOOK, both sides): playable instruments. CF 904471 / 10061535, GPL-3.0.

**Sodium/Embeddium Dynamic Lights 1.0.10** (WORTH A LOOK, risky): handheld light in caves. It needs Sodium/Embeddium Options API (CF 1103431 / 6100812) and stacks another patch on Embeddium's video screen, which Oculus and Chloride also patch, so expect the "Embeddium instance tainted" warning. Test with shaders on and off. CF 551736 / 6044481.

Other WORTH A LOOK: Skin Layers 3D (turn on its Iris compat option with shaders; CF 521480 / 9243644), Falling Leaves (CF 463155 / 6241090), Better Biome Blend (CF 446253 / 7927884), Better Third Person (CF 435044 / 4596768), Figura (avatars with Lua, PolyForm Noncommercial; CF 901503 / 8283203), Wavey Capes (CF 521594 / 9229081), Chat Heads (CF 407206 / 8642487), Inventory HUD+ (CF 357540 / 5639966).

SKIP: Visuality (GT ores will not sparkle, Subtle Effects is better), Eating Animation (extra library), Emotecraft (old beta, Quark emotes cover it), Presence Footsteps (unofficial beta port), Better Advancements, Shulker Box Tooltip (Quark has it), zoom mods (Chloride has a zoom key and fights other zoom mods).

**Shader packs** (not mods, no manifest entry; Oculus 1.8.0 is Iris 1.7 era):
- Complementary Reimagined r5.10.1 is the best supported on Oculus 1.8.0 + Embeddium 0.3.31 (a Monifactory 0.13.3 player ran Complementary 5.8 with Euphoria Patches). Lower shadow distance for big factories.
- MakeUp Ultra Fast is the low-end pick.
- Avoid for now: Complementary Unbound (Oculus issue #868, sky renders wrong) and BSL (Oculus issue #765, crash on this exact combination).
- GTM turns its own bloom off when a shader pack is active. GTM issue #3866 (open): Mojang capes vanish with shaders on. A tiny fix mod exists (GTCEu Modern Cape Fix, CF 1724008 / 9046292, 89 downloads, unvetted: read the source first).
- Resource packs: GregTech Revival 32x with Faithful 32x, and GregTech: Outlined Ores [Modern] for ore readability. Nobody benchmarked shaders on GT-heavy bases, so the performance tiers are rough.

## 4. Quick reference: sides and servers

| Mod | Client | Server |
|---|---|---|
| FTB Ultimine (+Rewind, +Addition) | required | required |
| GregTech Terminals | required | required |
| GregTech Calculator Board | required | optional |
| Forgematica + MaFgLib, EMI Patternizer, GTM QoL, More Overlays | required | not needed |
| spark | optional | optional |
| Macaw's series, Supplementaries, Factory Blocks, IndustrialDeco | required | required |
| AmbientSounds, Not Enough Animations, Sound Physics, shaders | required | not needed |
| Neruina | optional | recommended |
| Chunky, ServerCore | not needed | server only |
| GT add-ons (GTM Extended Features, True Age of Steam, EU P2P) | required | required |

## 5. Test before committing

Do these on a throwaway copy of the instance (`AGENTS.md`), then on the dev server:
1. Boot with the new mods and read `logs\latest.log` for errors. Test both with and without a shader pack.
2. FTB Ultimine: mine a GT ore cluster that crosses stone and deepslate with a plain pickaxe and an electric drill. Check that charge drains per block, drops arrive, and the AoE drill is excluded. Break a Project Red part and a GT cable or machine with a tunnel shape, then confirm nothing duplicates or breaks unexpectedly. Check TPS with spark.
3. GregTech Terminals: copy and paste a small multiblock, upgrade coils, dismantle. Check the AE2 pull path with a throwaway network.
4. Calculator Board: plan one chain from EMI and bind it to an AE2 pattern.
5. Server: after each restart, drop an item and kill a mob (the Ultimine stuck-state check), and confirm clients with and without the optional server-side mods can connect.

## 6. Known gaps in this research

- Mod and GT behavior is from reading source and issue trackers, not from running the game.
- GitHub issue scans covered recent issues and keyword matches, so "none found" means a clean scan, not that no bug exists. Codeberg trackers (Inventory Profiles Next, Lighty) and closed-source mods (Xaero's, Better Third Person, Inventory HUD+) were not searchable.
- CurseForge file IDs were checked on 2026-12-05. Files marked beta or alpha above are not release builds.
- Pack-mode balance (Normal, Hard, Expert) was not tested for any candidate. The owner's play mode decides how much the medium-risk ones matter.
- Full per-mod notes, with the research agents' working files, are in the shared notes folder for this session group (`research\a-veinmining.md`, `b-building-storage-automation.md`, `c-info-gt.md`, `d-audio-visual-perf.md`).
