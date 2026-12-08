/**
 * Test tools for the void miner, only in a test instance (ForkRes.dev: kubejs/config/forkres_dev.json, which only
 * fork/test-instance and the check harness's test server make). Never in a real world.
 *
 *   /forkres_void probe <x> <z> [radius]   the deposit of each chunk around a block, as a map in chat and the log
 *   /forkres_void build <mk> <pos>         builds a void miner with its controller at pos, facing north, with
 *                                          hatches, and keeps it supplied (power, fluids, drill heads, circuit 1)
 *   /forkres_void feed <pos> <circuit>     sets a test miner's circuit (1 to 4); 0 takes it away, so it idles
 *   /forkres_void status                   every test miner: formed, working, runs and ores made so far
 *
 * Use "execute in <dimension> run forkres_void ..." for other dimensions. Supplies are topped up once a second and
 * the output bus is emptied into a tally, so a miner runs for as long as the test needs.
 */
// A function, not a bare block: Rhino reports a top-level block's const as a redeclaration (AGENTS.md).
if (global.forkResDev) (() => {
    const VoidMinerTest = {
        miners: {},
        HATCH_TIER: { 1: "hv", 2: "ev", 3: "luv", 4: "zpm" },
        BLOCKS: {
            1: { C: "kubejs:void_miner_casing_mk1", G: "kubejs:void_miner_glass_mk1", F: "gtceu:titanium_frame" },
            2: { C: "kubejs:void_miner_casing_mk2", G: "kubejs:void_miner_glass_mk2", F: "gtceu:tungsten_steel_frame" },
            3: { C: "kubejs:void_miner_casing_mk3", G: "kubejs:void_miner_glass_mk3", F: "gtceu:naquadah_alloy_frame" },
            4: { C: "kubejs:void_miner_casing_mk4", G: "kubejs:void_miner_glass_mk4", F: "gtceu:europium_frame",
                A: "kubejs:void_miner_accent_mk4" },
        },

        machineAt: (level, x, y, z) => {
            const be = level.getBlock(x, y, z).entity;
            return be != null && be.getMetaMachine ? be.getMetaMachine() : null;
        },

        build: (level, mk, x0, y0, z0) => {
            const S = global.VoidMinerShape;
            const size = S.SIZES[mk];
            const blocks = VoidMinerTest.BLOCKS[mk];
            const tier = VoidMinerTest.HATCH_TIER[mk];
            // Rhino: no const or let in nested blocks of a function that runs more than once (AGENTS.md).
            let x, y, z, c, b;
            for (y = 0; y < S.height(mk); y++) {
                for (z = 0; z <= 2 * size.R; z++) {
                    for (x = -size.R; x <= size.R; x++) {
                        c = S.at(mk, x, y, z);
                        b = level.getBlock(x0 + x, y0 + y, z0 + z);
                        if (c == "@") b.set(`gtceu:void_miner_mk${mk}`, { facing: "north" });
                        else if (blocks[c]) b.set(blocks[c]);
                        else b.set("minecraft:air");
                    }
                }
            }
            // Hatches on the floor: the front row either side of the controller, and the sides.
            const R = size.R;
            const put = (dx, dz, id) => level.getBlock(x0 + dx, y0, z0 + dz).set(id, { facing: dx == 0 || dz == 0 ? "north" : (dx < 0 ? "west" : "east") });
            put(-1, 0, `gtceu:${tier}_input_bus`);
            put(1, 0, `gtceu:${tier}_output_bus`);
            put(-2, 0, `gtceu:${tier}_input_hatch`);
            put(2, 0, `gtceu:${tier}_energy_input_hatch`);
            level.getBlock(x0 - R, y0, z0 + 1).set("gtceu:auto_maintenance_hatch", { facing: "west" });
            level.getBlock(x0 - R, y0, z0 + 2).set(`gtceu:${tier}_input_hatch`, { facing: "west" });
            if (mk >= 2) level.getBlock(x0 + R, y0, z0 + 1).set(`gtceu:${tier}_energy_input_hatch`, { facing: "east" });
            const key = `${level.getDimension()} ${x0} ${y0} ${z0}`;
            VoidMinerTest.miners[key] = { level: level, mk: mk, x: x0, y: y0, z: z0, circuit: 1, made: {}, runs: 0 };
            return key;
        },

        supply: m => {
            const at = (dx, dz) => VoidMinerTest.machineAt(m.level, m.x + dx, m.y, m.z + dz);
            let inv, any, i, s, id;
            const R = VoidMinerShape_R(m.mk);
            [at(2, 0), m.mk >= 2 ? at(R, 1) : null].forEach(h => {
                if (h != null && h.energyContainer) h.energyContainer.setEnergyStored(h.energyContainer.getEnergyCapacity());
            });
            // Tanks are topped up with a data command: in this script the hatch tank's fill, fillInternal and
            // setFluidInTank all leave it empty, and Rhino finds the FluidStack(Fluid, int) constructor ambiguous.
            const fill = (dx, dz, fluid) => {
                if (at(dx, dz) == null) return;
                m.level.getServer().runCommandSilent(`execute in ${m.level.getDimension()} run data modify block `
                    + `${m.x + dx} ${m.y} ${m.z + dz} tank.storages[0].p set value {FluidName:"${fluid}",Amount:64000}`);
            };
            fill(-2, 0, "gtceu:drilling_fluid");
            fill(-R, 2, "kubejs:molten_cryotheum");
            const bus = at(-1, 0);
            if (bus != null) {
                inv = bus.getInventory();
                inv.setStackInSlot(0, m.circuit > 0 ? Item.of("gtceu:programmed_circuit", `{Configuration:${m.circuit}}`) : Item.empty);
                inv.setStackInSlot(1, Item.of("kubejs:void_drill_head", 64));
            }
            const out = at(1, 0);
            if (out != null) {
                inv = out.getInventory();
                any = false;
                for (i = 0; i < inv.getSlots(); i++) {
                    s = inv.getStackInSlot(i);
                    if (s.isEmpty()) continue;
                    id = String(s.id);
                    m.made[id] = (m.made[id] || 0) + s.getCount();
                    inv.setStackInSlot(i, Item.empty);
                    any = true;
                }
                if (any) m.runs++;
            }
        },
    };
    const VoidMinerShape_R = mk => global.VoidMinerShape.SIZES[mk].R;

    ServerEvents.tick(event => {
        if (event.server.getTickCount() % 20 != 0) return;
        Object.keys(VoidMinerTest.miners).forEach(k => VoidMinerTest.supply(VoidMinerTest.miners[k]));
    });

    ServerEvents.commandRegistry(event => {
        const { commands: Commands, arguments: Arguments } = event;
        const say = (ctx, text) => {
            ctx.source.sendSystemMessage(Text.of(text));
            console.info(`[forkres_void] ${text}`);
        };
        const probe = (ctx, radius) => {
            const level = ctx.source.level;
            const x = Arguments.INTEGER.getResult(ctx, "x");
            const z = Arguments.INTEGER.getResult(ctx, "z");
            const BlockPos = Java.loadClass("net.minecraft.core.BlockPos");
            const names = {};
            let legend = 0;
            let dx, dz, row, here;
            for (dz = -radius; dz <= radius; dz++) {
                row = "";
                for (dx = -radius; dx <= radius; dx++) {
                    here = VoidMinerLogic.read(level, new BlockPos(x + dx * 16, 0, z + dz * 16));
                    if (here == null || here.def == null) { row += " ."; continue; }
                    if (!names[here.def.id]) names[here.def.id] = String.fromCharCode(65 + legend++);
                    row += ` ${names[here.def.id]}${here.yield == 100 ? "+" : ""}`.substring(0, 3);
                }
                say(ctx, `chunk z ${(z >> 4) + dz}:${row}`);
            }
            Object.keys(names).forEach(id => say(ctx, `${names[id]} = ${id} (Mk ${VoidMinerLogic.deposits[`kubejs:${id}`].mk}); + marks yield 100`));
            return 1;
        };
        event.register(Commands.literal("forkres_void")
            .requires(s => s.hasPermission(2))
            .then(Commands.literal("probe")
                .then(Commands.argument("x", Arguments.INTEGER.create(event))
                    .then(Commands.argument("z", Arguments.INTEGER.create(event))
                        .executes(ctx => probe(ctx, 4))
                        .then(Commands.argument("radius", Arguments.INTEGER.create(event))
                            .executes(ctx => probe(ctx, Arguments.INTEGER.getResult(ctx, "radius")))))))
            .then(Commands.literal("build")
                .then(Commands.argument("mk", Arguments.INTEGER.create(event))
                    .then(Commands.argument("pos", Arguments.BLOCK_POS.create(event))
                        .executes(ctx => {
                            const p = Arguments.BLOCK_POS.getResult(ctx, "pos");
                            const key = VoidMinerTest.build(ctx.source.level, Arguments.INTEGER.getResult(ctx, "mk"), p.x, p.y, p.z);
                            say(ctx, `built ${key}`);
                            return 1;
                        }))))
            .then(Commands.literal("feed")
                .then(Commands.argument("pos", Arguments.BLOCK_POS.create(event))
                    .then(Commands.argument("circuit", Arguments.INTEGER.create(event))
                        .executes(ctx => {
                            const p = Arguments.BLOCK_POS.getResult(ctx, "pos");
                            const m = VoidMinerTest.miners[`${ctx.source.level.getDimension()} ${p.x} ${p.y} ${p.z}`];
                            if (!m) { say(ctx, "no test miner there"); return 0; }
                            m.circuit = Arguments.INTEGER.getResult(ctx, "circuit");
                            VoidMinerTest.supply(m);
                            say(ctx, `circuit ${m.circuit}`);
                            return 1;
                        }))))
            .then(Commands.literal("status")
                .executes(ctx => {
                    Object.keys(VoidMinerTest.miners).forEach(k => {
                        const m = VoidMinerTest.miners[k];
                        const c = VoidMinerTest.machineAt(m.level, m.x, m.y, m.z);
                        const logic = c == null ? null : c.getRecipeLogic();
                        const why = [];
                        if (logic != null) logic.getFancyTooltip().forEach(t => why.push(String(t.getString())));
                        // Not formed: run the structure check once and say where it first fails.
                        const state = c != null && !c.isFormed() ? c.getMultiblockState() : null;
                        const err = state != null && !c.getPattern().checkPatternAt(state, false) ? state.error : null;
                        if (err != null) why.push(`pattern: ${err.getErrorInfo().getString()} at ${err.getPos()}`);
                        say(ctx, `${k} Mk ${m.mk}: formed ${c != null && c.isFormed()}, ${logic == null ? "?" : logic.getStatus()}`
                            + ` ${why.join("; ")}, circuit ${m.circuit}, runs ${m.runs}, made ${JSON.stringify(m.made)}`);
                    });
                    return 1;
                })));
    });
})();
