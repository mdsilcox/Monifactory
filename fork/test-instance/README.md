# Test instance and screenshots

A throwaway client and server for looking at the resource systems' renders without touching the owner's instances
(`Monifactory`, `Monifactory(1)`, `monifactory-fork`) or the dev server. Everything runs on this PC; ask the
coordinator for the machine slot first.

## Set up (once per lane)

1. Build the companion mod: `.\fork\mod\build.ps1` (Docker; the first build sets up Forge and takes about 15
   minutes, later ones about 1 minute).
2. Make the client: `.\fork\test-instance\new-instance.ps1 -Name forkres-test-<lane>`. It copies the mod list of
   `monifactory-fork` (read only), adds the companion mod, links the instance to this checkout and writes
   `kubejs\config\forkres_dev.json` (gitignored), which turns on the test pieces. It runs only in a git worktree
   that none of the owner's instances links to, so test blocks never appear in a world the owner plays.
3. Start the server: `.\fork\resource-checks\run.ps1 --serve [--mode normal|hard|expert]`. It boots a fresh
   world in local Docker on `127.0.0.1:25565` with the test pieces and runs `build-rig.txt` over RCON. Rig A
   (tier 1) runs on cobblestone at once; rig B (tier 4) stays idle until fed.
4. Launch: `& "E:\Backup Documents\PolyMC\polymc.exe" --launch forkres-test-<lane>` and wait for the title
   screen (about 3 minutes). Join with Multiplayer > Direct Connection > `127.0.0.1:25565`. Not `localhost`: it
   resolves to IPv6 first and the server listens on IPv4 only. PolyMC's `--server` flag does not join by itself in
   this pack. The first join after a server start can time out; join again.

Server console: `docker exec -it forkres-harness rcon-cli`. Stop: `docker stop forkres-harness`.

The game rewrites tracked configs in the checkout it is linked to (CRLF line endings, and a few values such as
`config/embeddium-options.json`), and makes `defaultconfigs/ftbultimine/`. Don't commit those: after quitting,
`git checkout -- config` and delete `defaultconfigs/ftbultimine/` in your own worktree.

## Screenshot procedure

Keep the window the same size for every shot you compare, hide the GUI (F1), render distance 12, time fixed at
noon (`build-rig.txt` sets it). From the console, `clear @a` (the quest book), `gamemode spectator @a`, then place
the camera with `tp` (yaw 0 faces south, toward the rigs; rig A is on the right):

| Shot | Command (console) |
| --- | --- |
| Near, rig A | `tp @a 2.5 153 4.5 0 5` |
| Near, rig B | `tp @a 10.5 153 4.5 0 5` |
| Near, both | `tp @a 6.5 153 4.5 0 5` |
| Far, both | `tp @a 6.5 165 -28 0 18` |

For each lane render, take near and far shots running and idle.

- Run: refill a rig's hopper, `item replace block 1 150 9 container.0 with minecraft:cobblestone 64` (rig A) or
  `item replace block 9 150 9 container.0 with minecraft:sand 64` (rig B; it is unfed after `build-rig.txt`).
- Idle: empty the hopper and swap in a fresh input bus, then wait for the running recipe to end:
  `item replace block 1 150 9 container.0 with air`, `setblock 1 150 10 air`,
  `setblock 1 150 10 gtceu:hv_input_bus[facing=north]` (rig A; x 9 for rig B), `kill @e[type=item]`. The cage
  re-forms within a second or two.
- Check a state: `data get block 2 150 10` (rig A; x 10 for rig B) shows `isFormed` and the recipe logic `status`.

Save shots (F2) and copy them to the shared notes folder as `<lane>-<rig>-<running|idle>-<near|far>.png` (or
`.jpg`).

## Measuring TPS and FPS

- TPS: `forge tps` in the console, with the rigs running, after one minute in the world. Report the overworld mean
  tick time and TPS.
- FPS: F3 (show the GUI first: F1 hides F3 too), read the `fps` figure a few times at the near and far camera
  positions with the rigs running, vsync off (`new-instance.ps1` sets `enableVsync:false` and `maxFps:260`, which
  is unlimited). Then the same with the rigs idle, so the render's own cost shows. Report the difference as frame
  time (1/idle minus 1/running): uncapped FPS figures exaggerate a small cost.

## Scripted capture (optional)

`dev_capture.js` drives the test client from a file, so a whole set of shots and FPS samples can run from a script
without clicking in the game. It is dev only: it sits here, outside `kubejs/`, and never loads in a normal instance.
Even when copied in, it does nothing unless `kubejs\config\forkres_dev.json` exists.

1. Copy it to `kubejs\startup_scripts\fork_resources\zz_dev_capture.js` in your own worktree, then start the client
   (startup scripts need a restart).
2. Write a command to `kubejs\config\forkres_capture.json`. The helper reads it every 10 ticks and acts once per new
   `seq`, then writes what it did to `kubejs\config\forkres_capture_out.json` (the same `seq`, the open screen,
   whether it is in a world, and any results). Keys, all optional except `seq`:

   | Key | Effect |
   | --- | --- |
   | `seq` | a number; raise it for every new command |
   | `connect: true` | join `127.0.0.1:25565` from the title screen (waits until the title screen is up) |
   | `closeScreen: true` | close the open screen |
   | `hideGui: true` or `false` | the same as F1 |
   | `windowSize: [w, h]` | resize the window, for example `[1600, 900]` |
   | `use: [x, y, z]` | right click the block there, for example a controller to open its screen |
   | `click: [x, y]` | left click the open screen at GUI coordinates (screenshot pixels / GUI scale), for example a tab |
   | `tooltip: "id"` | write the item's hover card lines to the out file as `tooltip` |
   | `shot: "name"`, `shotDelay: ticks` | save `screenshots\name.png` after `shotDelay` ticks (default 6) |
   | `fps: n` | sample the FPS counter once a second, `n` times; the out file gets `fps: [...]` |
   | `emiFind: "text"` | list up to 16 EMI recipe ids containing the text, with their categories, as `emiFound` |
   | `emiRecipe: "id"` | open that EMI recipe page (pair with `shot` and a `shotDelay` of about 20) |
   | `emiItem: "id"`, `emiMode: "uses"` | open the item's EMI recipes (or uses), for example a controller's preview |

   A shot from the console: `tp` the camera, wait a few seconds, then write
   `{"seq": 12, "closeScreen": true, "hideGui": true, "shot": "e3-mk2-running-near", "fps": 10}` and wait for
   `"seq": 12` with `"shot"` (and `"fps"`) in the out file.
3. Start the client only after the server prints `ready`: a `connect` sent while the server is still booting ends
   on the disconnect screen, which the helper cannot leave. Restart the client if that happens.

Before you commit, delete `zz_dev_capture.js`, `forkres_capture.json` and `forkres_capture_out.json` from
`kubejs\` in your worktree (they are not gitignored).

## Space elevator build

`build-elevator.txt` builds both space elevators (Mk I on x 38, Mk II on x 62, controllers on z 10 facing north),
powered and fed: Mk I hauls Mars freight, Mk II pumps noble gases. Run it from the console after `--serve`:
`grep -vE '^\s*(#|$)' fork/test-instance/build-elevator.txt | docker exec -i forkres-harness rcon-cli`. It is
generated from the pattern in `space_elevator/geometry.js`: after a structure change, rerun
`node fork/test-instance/build-elevator.mjs`.

## Clean up

Stop the server (`docker stop forkres-harness`), delete the instance in PolyMC, and delete
`kubejs\config\forkres_dev.json` from the checkout. The Docker volume `forkres-harness-data` can stay for the next
run; `docker volume rm forkres-harness-data` frees about 2 GB.
