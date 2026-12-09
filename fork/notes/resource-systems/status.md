# Status: resource systems

Coordinator keeps this current so a fresh session can take over. Newest first in each section.

## Lanes

| Lane | State | Session | Branch | Last score |
|---|---|---|---|---|
| E0 foundation | merged into `main` (4d2f3ef7) | `local_6cd80b78-61e3-4465-b344-d45e9669d08b` (e0-foundation) | deleted locally and on origin | V8 T8 R9 B8 P8 C9 Perf8 Code8, PASS |
| E0.1 harness follow-up | merged into `main` (0eed3309) | same as E0 | deleted locally and on origin (`../wt-e0` left detached) | Rules 9, Clarity 9, Perf 8, Code 9, PASS |
| E0.2 casing color and crash fix | merged into `main` (8ec53928) | same as E0 | deleted locally and on origin | Rules 9, Clarity 9, Perf 9, Code 8, PASS |
| E1 void miner | merged into `main` (af2934f4), polish merged (cdbb0cf2: arrival warmup on login, respawn and dimension change; owner notes; EMI wording; dev_capture fix) | `local_9f607105-734a-4aee-b3ea-2615a017be34` (e1-void-miner) | deleted locally and on origin (`../wt-e1` detached) | V8 T9 R10 B8 P8 C8 Perf9 Code9, PASS (2nd) |
| E2 space elevator | merged into `main` (90f01112); idle freeze and checks-only rerun verified by coordinator | `local_d380b77a-0506-4ad3-8191-e9beb1426181` (e2-space-elevator) | deleted locally and on origin (`../wt-e2` detached) | V8 T9 R9 B8 P9 C8 Perf8 Code9, PASS |
| E3 star lifter | merged into `main` (c1b3b324) after the reshoot on 46819620 (clean star body, brighter idle cage); Rhino gotchas added to AGENTS.md | `local_39de0aba-c4ac-41f7-8dfc-ee92d7e7acb9` (e3-star-lifter) | deleted locally and on origin (`../wt-e3` detached) | V8 T8 R10 B8 P8 C9 Perf8 Code9, PASS (2nd) |

E0.1 scope: "flint is grey" to "gray", a failing self-test case for check 5, and a harness baseline mode (`run.ps1 --baseline main`) so checks compare against `main`, not only flag off vs on on the same branch. Optional: `ad_astra:mercury_orbit` in `tiers.py`. Added 2026-12-07 (found by E2): rocket-gated worldgen seeds in `tiers.py` for planet stones, cobblestone, sands and Glacio permafrost, so check 2 can prove E2's planet sample gates instead of passing vacuously. Added 2026-12-07 (found by E3): `ForkRender` time precision (float game time freezes animations in old worlds); wrap game time and add `ctx.phase(periodTicks)`, documented in `foundation.md`.

## Machine schedule

One Minecraft client on this PC at a time (the harness's local Docker server counts as part of it), one user of `ssh dev` at a time. Executors ask the coordinator for a slot.

| Resource | Held by | Since |
|---|---|---|
| Minecraft client (this PC) | free | |
| `ssh dev` | free | |

Queue for the slot: empty.

## Decisions (coordinator, within the spec)

- 2026-12-08: Baseline for every lane run and the final run is `--baseline 8ec53928` (last main before any lane merged), not `main`: once a lane is on main, the "before" boot already names its items and check 3's fork-own exemption breaks. Any main commit up to d6dcdc7d is equivalent (only `status.md` changed).

- 2026-12-07: E1 may fix `zz_forkres_dump.js` (bedrock ore deposit dimension loop: Rhino cannot `forEach` the `dimensionFilter` field; use the getter and an iterator) in its own branch as a separate harness-fix commit, since only E1 has deposits to prove it with.

- 2026-12-07: E2 plunger recipes: the Zenithium rod joining `#forge:rods` (6 plunger recipes in check 1) is acceptable, since it only adds a late alternative ingredient. Lanes list such tag expansions and do not edit the harness to hide them.
- 2026-12-07: Embeddium++ culls block entities past 64 blocks (32 vertical). The coordinator adds every resource system controller id to `config/embeddium++.toml` `tileEntities` whitelist on main in one edit; lanes do not touch it.
- 2026-12-07: E0.2 assigned: `checks.py:338` crashes when a casing color arrives as an int; normalize, add a self-test case, and make any crash end as FAIL.

- 2026-12-07: Lanes merge `origin/main` (with E0.1) and submit with `run.ps1 --baseline` output. Every "not gated by the flag" note in that run must be listed and justified: only recipes GT generates for a new registration (for example Zenithium) are acceptable; lane-written recipes must be behind `doForkResources`. Java registrations in `fork/mod` are in both baseline dumps, so reviewers diff them by hand.
- 2026-12-07: E0.1 approved and merged (0eed3309).

- 2026-12-07: E1 deposits: vein size 15 at `bedrockOreDistance` 16 (one-chunk seam, no `gtceu.yaml` change), `yield(75,100)`, no depletion. Quest and controller text must say a region shares one deposit and the next is about 256 blocks away.
- 2026-12-08: The "next is about 256 blocks away" line above is retired (owner feedback round 1, item 6: it was false where the neighbors hold the same deposit or none). The controller now reads the regions and names the nearest deposit of another kind with its distance and direction (`void_miner/regions.js`, `fork/resource-checks/void_miner_regions.test.mjs`). Don't bring back a fixed distance.
- 2026-12-07: `fork/mod/build.ps1` (Gradle in Docker) does not need the slot; lanes share the `forkres-gradle` volume and retry on a lock timeout.

- 2026-12-07: Lane conventions for all lanes. Lang: own file `kubejs/assets/forkres_<system>/lang/en_us.json`. Quests: one new chapter file each in `config/ftbquests/quests/chapters/` (shared by all modes; `config-overrides` only holds `genesis.snbt`), Main Progression group `18F0ED1F9A002C08`, `order_index` void miner 8, space elevator 9, star lifter 10, gated by a `doForkResources` gamestage quest inside each lane's own chapter (own ids, no cross-lane references), fresh unique ids, no edit to `chapter_groups.snbt` (the owner has uncommitted changes to it in the main checkout, so a merge touching it would fail). Fluids and items in the lane's own folder. Appends to `fork/tools/casings.json` and `fork_ids.txt` are fine. E3 may add a default-off composite option to `make_casing_textures.py` if existing outputs stay byte-identical.

- 2026-12-07: Coordinator session id is `local_e819504a-b3fd-4cd3-96e2-2d876742eb07` (the E1 to E3 briefs named its parent by mistake; corrected by message). Executors send everything there.
- 2026-12-07: E2 tether material approved: GT material Zenithium (`gtceu:zenithium`) in `space_elevator/materials.js`, registered unconditionally, recipes flag-gated, decomposition off, no edits to existing materials; trinium and osmium as casings; planetary sample stones and sands checked with `tiers.py`. Proposal: `side-session-notes\local_e819504a-...\e2-tether-material-proposal.md`.
- 2026-12-07: Lanes merge only after E0.1's baseline mode is on `main`, and submit with its output. Reason: the E0 gate found that checks 1, 2, 3 and 5 compare flag off vs on on one branch, so anything registered at startup (new GT materials and their generated recipes, flags on existing materials, recycling changes) lands in both dumps and is never caught.
- 2026-12-07: E0 approved and merged (merge commit, remote branch deleted).
- 2026-12-07: Executors write evidence where their own sandbox puts it (E0's went to `side-session-notes\local_e819504a-...`), so every submission must give absolute paths.
- 2026-12-07: The app can't make worktrees here, so each executor makes its own: `git worktree add ../wt-eN -b fork-res/eN-<name> origin/main`. Never edit in the main checkout.
- 2026-12-07: E0 runs alone first; E1 to E3 start only after E0 is merged into `main`.
- 2026-12-07: Executors may not edit shared files (`_packmode.js`, `config-overrides/*/gtceu.yaml`, kubejs lang, ftbquests chapter groups, companion mod shared code, `_fork_resources.js`) without asking. E0 is the exception: its brief builds the flag, the yaml change and the mod skeleton.

## Resume heartbeat

The coordinator session runs an hourly heartbeat (session-only cron, job `815fa5d2`) that resumes the plan after a usage-limit reset and nudges stalled executors. It dies if the coordinator session exits; a fresh coordinator should start from this file.

## Blockers and questions for the owner

- None open. (The app refuses to start sessions from automated turns; the owner started E1 to E3 from cards on 2026-12-07.)

## Final verification plan

After all lanes merge: one full `run.ps1 --baseline 8ec53928` on `main` (see the baseline decision) (pre-lane main, so all three systems together are compared with the pack before them; lane dumps were booted separately, so this catches interactions), then one boot per pack mode with clean logs, then the report to the owner.

## Notes for the owner at the end

- Optional harness polish (non-blocking, from the E0.2 review): print "all checks ran: stopped after <check>" at the three early returns; assert no warning in the numeric-color self-test; check exit codes in the self-test; delete `report.txt` before the `--baseline` guards in `run.sh`; pin `--checks-only` to the tree that produced the dumps. Note in `foundation.md` that `--selftest` needs dumps from a clean `main` boot (on a lane's dumps its check 3 cases go BAD from the same `fork_ids.txt` mismatch).

- Rhino gotchas from E3: added to `AGENTS.md` (41491171).
- Void miner balance notes (E1 gate 1): power follows the deposit's tier, not the Mk, so high Mks on low deposits are cheap; drill head wear ignores parallels, so mode 3 makes mode 2 close to useless.
- Owner balance pass in play: each system's `constants.js`.

- The companion mod jar is not in the import zip. After the first lane ships, run `fork\mod\build.ps1 -Install "$env:APPDATA\PolyMC\instances\monifactory-fork\minecraft"` (owner's instance: the owner runs it).

## Log

- 2026-12-08: Done. Report to the owner published (private artifact "Fork resource systems report", https://claude.ai/artifact/BLG9bj3fPmY2na23hioMQv) with scores, final checks, screenshots and owner steps. Left for the owner: install the mod jar, balance pass, delete test instances forkres-test-e0 to e3. `../wt-final` removed.
- 2026-12-08: Final verification on `main` cdbb0cf2 (`--baseline 8ec53928`, all modes, 864 s, from a clean worktree): 0 KubeJS errors in 9 boots (startup 58/58, server 170/170); checks 0, 1a, 1b, 2, 3, 4, 5, casings pass in every mode; check 1 fails only on E2's 6 accepted plunger recipes; ungated recipes 72/72/68, all zenithium; 51 deposits; 0 items earlier; 0 only from the fork; fluid veins 26 = 26. Extra `ClientLevel` dist lines in normal/on are pack-wide Rhino reflection noise (also in hard and expert base boots). Report in the evidence folder `final/`.
- 2026-12-08: E1 polish merged as cdbb0cf2 (coordinator read the diff; E1 ran eslint and a normal-mode baseline boot: 0 KubeJS errors, only the accepted plunger recipes in check 1). Final verification started from `../wt-final`.
- 2026-12-08: E1 gate 2 PASS at 01ab0194 (Clarity 8: prospector warmup verified against GTM bytecode). Merged as af2934f4; all four lanes are on `main`. Polish round requested from E1, then final verification.
- 2026-12-08: E1 gate 1 FAIL (Clarity 7). Required: GT prospector reads empty until a region center is read. Also asked: Mercury text, EMI base, narrow fork_ids regex, flag-later note. Details in the evidence folder `e1-gate1.md`.
- 2026-12-08: E1 submitted at 5489cf07; gate started. E1 findings for follow-up: E3's `fork/test-instance/dev_capture.js:105` `EmiStack.of` is ambiguous in Rhino (crashes on `emiItem`); reboot `--serve` after a merge or the client crashes on new registry entries; PolyMC skips an `instance.cfg` with CRLF.
- 2026-12-08: E3 merged as c1b3b324 (second gate PASS at 93e98b47; reshoot at 46819620 checked by coordinator: no dark flecks in 4x zooms, idle ember disc and cage visible; eslint clean). E1 told to merge main.
- 2026-12-08: E2 merged as 90f01112 (checks-only rerun on 8ec53928 dumps: all PASS except the 6 accepted plunger recipes; 0 KubeJS errors in 9 boots).
- 2026-12-08: E0.2 gate PASS; merged as 8ec53928; lanes told to merge main.
- 2026-12-07: E0.1 gate PASS; merged as 0eed3309; lanes told to merge main.
- 2026-12-07: Owner started E1, E2, E3.
- 2026-12-07: E0 gate PASS; merged as 4d2f3ef7. E0.1 assigned. E1 to E3 proposed as cards.
- 2026-12-07: Coordinator started. Read handoff, spec, rubric, briefs. Started E0.
