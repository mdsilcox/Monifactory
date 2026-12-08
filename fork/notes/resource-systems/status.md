# Status: resource systems

Coordinator keeps this current so a fresh session can take over. Newest first in each section.

## Lanes

| Lane | State | Session | Branch | Last score |
|---|---|---|---|---|
| E0 foundation | in progress | E0 session (started 2026-12-07) | worktree branch, see session | none yet |
| E1 void miner | waiting on E0 merge | none | none | none |
| E2 space elevator | waiting on E0 merge | none | none | none |
| E3 star lifter | waiting on E0 merge | none | none | none |

## Machine schedule

One Minecraft client on this PC at a time, one user of `ssh dev` at a time. Executors ask the coordinator for a slot.

| Resource | Held by | Since |
|---|---|---|
| Minecraft client (this PC) | free | |
| `ssh dev` | free | |

## Decisions (coordinator, within the spec)

- 2026-12-07: E0 runs alone first; E1 to E3 start only after E0 is merged into `main`.
- 2026-12-07: Executors may not edit shared files (`_packmode.js`, `config-overrides/*/gtceu.yaml`, kubejs lang, ftbquests chapter groups, companion mod shared code) without asking. E0 is the exception: its brief builds the flag, the yaml change and the mod skeleton.

## Blockers and questions for the owner

None.

## Log

- 2026-12-07: Coordinator started. Read handoff, spec, rubric, briefs. Started E0.
