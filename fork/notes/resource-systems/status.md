# Status: resource systems

Coordinator keeps this current so a fresh session can take over. Newest first in each section.

## Lanes

| Lane | State | Session | Branch | Last score |
|---|---|---|---|---|
| E0 foundation | submitted at 32238c31; coordinator gate review running | `local_6cd80b78-61e3-4465-b344-d45e9669d08b` (e0-foundation) | `fork-res/e0-foundation` in `../wt-e0` | none yet |
| E1 void miner | waiting on E0 merge | none | none | none |
| E2 space elevator | waiting on E0 merge | none | none | none |
| E3 star lifter | waiting on E0 merge | none | none | none |

## Machine schedule

One Minecraft client on this PC at a time, one user of `ssh dev` at a time. Executors ask the coordinator for a slot.

| Resource | Held by | Since |
|---|---|---|
| Minecraft client (this PC) | free (E0 released it after the forkres_colors fix) | 2026-12-07 |
| `ssh dev` | free | |

## Decisions (coordinator, within the spec)

- 2026-12-07: The app can't make worktrees here (session folder is the parent of the repo), so each executor makes its own: `git worktree add ../wt-eN -b fork-res/eN-<name> main`. Never edit in the main checkout.
- 2026-12-07: E0 runs alone first; E1 to E3 start only after E0 is merged into `main`.
- 2026-12-07: Executors may not edit shared files (`_packmode.js`, `config-overrides/*/gtceu.yaml`, kubejs lang, ftbquests chapter groups, companion mod shared code) without asking. E0 is the exception: its brief builds the flag, the yaml change and the mod skeleton.

## Resume heartbeat

The coordinator session runs an hourly heartbeat (session-only cron, job `815fa5d2`) that resumes the plan after a usage-limit reset and nudges stalled executors. It dies if the coordinator session exits; a fresh coordinator should start from this file.

## Blockers and questions for the owner

None.

## Log

- 2026-12-07: Coordinator started. Read handoff, spec, rubric, briefs. Started E0.
