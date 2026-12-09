# Space elevator (startup)

Owned by lane E2. Registrations: tier casings (`ForkRes.tierCasing`), items, fluids, materials, recipe types and the multiblocks. Registrations never depend on `doForkResources`: once shipped they stay, whatever the flag says.

Shared helpers and the interfaces between systems: `fork/notes/resource-systems/foundation.md`.

The structure (both tiers) is built from `geometry.js`, plain JS that `fork/resource-checks/space_elevator_pattern.test.mjs` and `fork/test-instance/build-elevator.mjs` also load, so the tests and the test build always match the pattern. The controller runs `SpaceElevatorMachine` from the companion mod (`fork/mod`, package `machine.elevator`), which draws the controller screen.
