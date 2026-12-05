# Monifactory (personal fork)

The owner's fork (mdsilcox/Monifactory) of Omicron-Industries/Monifactory: Minecraft 1.20.1, Forge, GregTech CEu Modern, KubeJS. Changes here make the owner's own playthrough more fun: QoL, configs, convenience recipes. Pack-wide balance or content work belongs upstream, and the owner contributes that themself. Never open issues or PRs against Omicron-Industries/Monifactory: its contributor policy turns away AI-written work.

## Gotchas
- Reloading in game: `server_scripts` with `/reload`, `client_scripts` with F3+T. `startup_scripts` (anything registered: items, blocks, fluids, materials, multiblocks) need a game restart.
- Pack mode (Normal, Hard, Expert) is set in `config/packmode.json`. Mode-specific configs (`gtceu.yaml`, `monilabs.yaml`, `gtmutils.yaml`, `ae2`, `ftbquests`, `bountiful`, `difficultylock.json5`) live only in `config-overrides/<mode>/` and are copied over `config/` when the mode is switched, so edit them there. Scripts branch on the flags in `kubejs/startup_scripts/_packmode.js` (`doHNN`, `doMonicoins` and so on); a tweak must respect them.
- `defaultconfigs/` is copied into a world's `serverconfig/` only when the world is created. An existing world keeps its own copy in `saves/<world>/serverconfig/`.
- Never remove or rename a registered item, block or fluid: it vanishes from saved worlds. Use the deprecation helpers (`kubejs/startup_scripts/deprecation_pipeline.js`) instead.
- `.gitignore` ignores `config/*` with an allowlist: tracked config files are fine, but a new one needs `git add -f`.
- Lint before committing: `cd kubejs && npm install && npx eslint` (`--fix` repairs style). Files are LF; indent is 4 spaces (2 for json, yml and md; tabs for snbt).
- The `build/` tool (packaged client and server, gametest boot) needs Node 26 and a CurseForge API key. Neither is set up here; this machine has Node 24.
- The CurseForge instance at `C:\Users\mikha\curseforge\minecraft\Instances\Monifactory` is an untouched 0.8.0 install, not this repo. Don't copy changes into it.
