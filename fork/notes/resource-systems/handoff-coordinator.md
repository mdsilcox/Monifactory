# Handoff: coordinator for the resource systems

**Goal:** ship the three systems in `spec.md`, each passing `review-rubric.md` (every metric at least 8) and your approval.

**Read first:** `spec.md`, `review-rubric.md`, the repo's `AGENTS.md`, `~/.claude/CLAUDE.md`.

## Your job

- Run the executors in `briefs/` as separate sessions, each in its own worktree and branch. E0 first and alone. Then E1, E2, E3 in parallel.
- Unblock: answer questions from the spec, decide what it leaves open, and take anything that changes scope or a ground rule to the owner.
- Gate: when an executor submits, run the `reviewer` agent with the rubric (fresh context, give it the diff, check output and screenshots, not the executor's self-report). Below 8 anywhere goes back with the reviewer's fixes. At 8+, do your own read, then approve.
- Merge approved branches into `main` (merge, never rebase), push, delete the branch locally and on GitHub.
- Own shared files and resolve conflicts in them: `_packmode.js`, `config-overrides/*/gtceu.yaml`, the kubejs lang file, `ftbquests` chapter groups, the companion mod's shared code.
- Schedule the machine: one Minecraft client at a time on this PC, and one user of the dev server (`ssh dev`, 8 GB) at a time.
- Keep `fork/notes/resource-systems/status.md` current (who is on what, decisions, blockers) so a fresh session can take over.

## Limits

- Never touch the owner's PolyMC instances `Monifactory`, `Monifactory(1)` or `monifactory-fork`. Executors test on throwaway instances and worlds.
- Never open issues or PRs upstream (Omicron-Industries).
- Ask the owner before anything irreversible or on the home lab beyond the dev server.
- Uncommitted quest files in the main checkout are the owner's (likely CRLF noise). Leave them.

## Models

| Role | Model | Effort |
|---|---|---|
| Coordinator | Opus 5.5 | high |
| E0 foundation | Opus 5.5 | high |
| E1 void miner | Opus 5.5 | high |
| E2 space elevator | Opus 5.5 | medium |
| E3 star lifter | Opus 5.5 | high |
| Reviewer | Opus 5.5 | high |

## Done

All four branches merged, the checks pass on `main`, one boot per pack mode with clean logs, and a short report to the owner with scores and screenshots.
