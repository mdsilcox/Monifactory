# Review rubric

A fresh-context reviewer (the `reviewer` agent) scores every submission. It gets: the brief, `spec.md`, the diff, the check output and the screenshots. It doesn't get the executor's own assessment.

Score each metric 1 to 10 with one line of evidence. **Pass = every metric at 8 or higher.** Anything lower comes back with the fixes needed to reach 8.

| Metric | 8 means |
|---|---|
| Visuals | Running render is a spectacle from 10 and 40 blocks away, tells you what the machine does, and grows with tier. Idle state still looks finished. |
| Tier fit | Casings, frames and glass are made of that tier's materials and look like them. Recipes use that tier's parts. |
| Rules | All checks in spec section 8 pass (attach output). Nothing existing changed, nothing earlier, no progression items. Hard fail below 10 if any check fails. |
| Balance | Costs and rates are sane for the tier and live in the constants file. The reviewer states what would feel overtuned or useless. |
| Pack fit | Names, lang, tooltips, EMI pages and the quest chapter read like Monifactory. Works in all three modes behind the flag. |
| Clarity | A player can learn from the prospector, tooltips and quest what to build, where, and why it isn't running. |
| Performance | No log errors. Render culls and stops when idle. TPS and FPS impact measured on the throwaway instance and reported. |
| Code | Lints clean, new files only, no registry removals, readable, matches the pack's script style. |

Screenshots required: running and idle, near and far, each tier, plus the prospector readout (void miner).
