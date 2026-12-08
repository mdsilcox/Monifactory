# Star lifter (startup)

Owned by lane E3. Registrations never depend on `doForkResources`: once shipped they stay, whatever the flag says.

- `constants.js`: every rate and cost (also read by the server scripts as `global.starLifter`).
- `geometry.js`: the structure, worked out from the ring radius; checked by `fork/resource-checks/star_lifter_pattern.test.mjs`.
- `registry.js`: tier casings and glass, the containment fluid and stellar plasmas, the recipe type, the Mercury orbit EMI marker.
- `machines.js`: the controllers `gtceu:star_lifter` (Mk I) and `gtceu:star_lifter_mk2` (Mk II), their Mercury orbit check, tier gate, parallels and render.

The render is `StarLifterRender` in the companion mod (`fork/mod`). Interfaces: `fork/notes/resource-systems/foundation.md`.
