# Star lifter (server)

Owned by lane E3. `recipes.js`: lifting (one recipe per depth, Mercury orbit only), separation in a centrifuge (two fractions per plasma, picked by circuit), the containment fluid, casings, glass and controllers. Everything sits behind `doForkResources`; rates come from `startup_scripts/fork_resources/star_lifter/constants.js`.

Lane check on the harness dumps: `fork/resource-checks/star_lifter_yield_check.py`. Interfaces: `fork/notes/resource-systems/foundation.md`.
