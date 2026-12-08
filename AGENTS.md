# Monifactory (personal fork)

The owner's fork (mdsilcox/Monifactory) of Omicron-Industries/Monifactory: Minecraft 1.20.1, Forge, GregTech CEu Modern, KubeJS. Changes here make the owner's own playthrough more fun: QoL, configs, convenience recipes. Pack-wide balance or content work belongs upstream, and the owner contributes that themself. Never open issues or PRs against Omicron-Industries/Monifactory: its contributor policy turns away AI-written work.

## Gotchas
- Reloading in game: `server_scripts` with `/reload`, `client_scripts` with F3+T. `startup_scripts` (anything registered: items, blocks, fluids, materials, multiblocks) need a game restart.
- Pack mode (Normal, Hard, Expert) is set in `config/packmode.json`. Mode-specific configs (`gtceu.yaml`, `monilabs.yaml`, `gtmutils.yaml`, `ae2`, `ftbquests`, `bountiful`, `difficultylock.json5`) live only in `config-overrides/<mode>/` and are copied over `config/` when the mode is switched, so edit them there. Scripts branch on the flags in `kubejs/startup_scripts/_packmode.js` (`doHNN`, `doMonicoins` and so on); a tweak must respect them.
- `defaultconfigs/` is copied into a world's `serverconfig/` only when the world is created. An existing world keeps its own copy in `saves/<world>/serverconfig/`.
- Never remove or rename a registered item, block or fluid: it vanishes from saved worlds. Use the deprecation helpers (`kubejs/startup_scripts/deprecation_pipeline.js`) instead.
- `.gitignore` ignores `config/*` with an allowlist: tracked config files are fine, but a new one needs `git add -f`.
- KubeJS runs on Rhino: no `const` or `let` inside nested blocks of a callback that runs more than once (Rhino reports a redeclaration on the second pass; declare at function level), `Math.SQRT2` and the other Math constants are undefined (use `Math.sqrt(2)`), and read a level's dimension with `level.getDimension()`, not `level.dimension()`.
- Lint before committing: `cd kubejs && npm install && npx eslint` (`--fix` repairs style). Files are LF; indent is 4 spaces (2 for json, yml and md; tabs for snbt).
- The `build/` tool (packaged client and server, gametest boot) needs Node 26 and a CurseForge API key. Neither is set up here; this machine has Node 24.
- Each game launch rewrites tracked configs with CRLF line endings, so `git status` lists them while `git diff` shows nothing. `git add -u config` clears them.
- Never delete a directory junction recursively (`Remove-Item -Recurse`, `rm -rf`): that deletes the repo folder behind it. Remove a junction with `(Get-Item <path>).Delete()` or `cmd /c rmdir <path>`.

## Updating from upstream
- Upstream `main` is the nightly; releases are tags. To update: `git fetch upstream --tags` (remote `upstream` = https://github.com/Omicron-Industries/Monifactory.git; add it if missing), then `git merge upstream/main` (merge, never rebase: `main` is pushed). On a conflict in `AGENTS.md`, keep ours.
- Then test what changed: if `manifest.json` changed, re-import the mods (below); a restart covers `startup_scripts` or config changes, `/reload` covers the rest. Boot once and check the logs for errors before the owner plays.
- Upstream's GitHub workflows are disabled on the fork (they fail without upstream's secrets). A merge that adds a new one leaves it enabled: `gh workflow list -R mdsilcox/Monifactory --all`, then `gh workflow disable <id>`.

## Playing it
- The owner plays in PolyMC, instance `monifactory-fork` (`%APPDATA%\PolyMC\instances\monifactory-fork\minecraft`). Its `config`, `defaultconfigs`, `config-overrides` and `kubejs` are junctions into this repo, so edits are live after the right reload. Logs: `logs\latest.log` and `logs\kubejs\` in that folder.
- Mods are not linked. When `manifest.json` changes, run `fork\make-import-zip.ps1`, import `dist\monifactory-fork.zip` in PolyMC (Add Instance > Import from zip) as a new instance, then `fork\link-instance.ps1 -Instance <instance>\minecraft [-Mode normal|hard|expert]`. It keeps any real folders it replaces as `*.pre-link-*`.
- The owner's own settings (`options.txt`, `servers.dat`, JourneyMap config) live in the instance, not the repo; a few client configs (`emi.css`, `ae2/client.json`, `ae2ct-client.toml`) are gitignored files in `config/`. The PolyMC instances `Monifactory` (0.13.3) and `Monifactory(1)` hold the owner's real worlds: never touch them. The CurseForge install is unused.
- Dev server: Docker on `ssh dev` in `~/monifactory-dev` (files in `fork/dev-server/`), join at `100.108.4.14:25565` (Tailscale only). `fork\dev-server\push.ps1` syncs edits (committed or not) and reloads or restarts as needed: about 1 s sync, 22 s reload, 80 s restart. `--mods` after a manifest change, `--logs` for errors, `--console` for RCON, `--mode` to switch pack mode (switch the client to match). Its world keeps its own `serverconfig/`. It uses most of dev's 8 GB, so run nothing heavy beside it.
