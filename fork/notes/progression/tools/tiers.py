"""Tier-reachability model of Monifactory's live recipe set.

For each voltage tier T (ULV..MAX), find every item/fluid obtainable when the player may run
recipes of EU/t <= V[T], on machines that are themselves obtainable by then.
Raw items (no producing recipe) are treated as obtainable from the start; they are reported.
"""
import json, re, sys, collections, pickle, os

TIERS = ["ulv", "lv", "mv", "hv", "ev", "iv", "luv", "zpm", "uv", "uhv", "uev", "uiv", "uxv", "opv", "max"]
V = [8 * 4 ** i for i in range(15)]
TIER_RE = re.compile(r"^gtceu:(" + "|".join(TIERS) + r")_(.+)$")

COILS = {
    "gtceu:cupronickel_coil_block": 1800, "gtceu:kanthal_coil_block": 2700, "gtceu:nichrome_coil_block": 3600,
    "gtceu:molybdenum_disilicide_coil_block": 3600, "gtceu:rtm_alloy_coil_block": 4500, "gtceu:hssg_coil_block": 5400,
    "gtceu:naquadah_coil_block": 7200, "gtceu:trinium_coil_block": 9001, "gtceu:tritanium_coil_block": 10800,
    "kubejs:omnic_matrix_coil_block": 12600,
}
FUSION = {"gtceu:luv_fusion_reactor": 160e6, "gtceu:zpm_fusion_reactor": 320e6, "gtceu:uv_fusion_reactor": 640e6,
          "gtceu:helical_fusion_reactor": 1280e6}
PROJECTORS = {1: "monilabs:basic_microverse_projector", 2: "monilabs:advanced_microverse_projector",
              3: "monilabs:elite_microverse_projector", 4: "monilabs:hyperbolic_microverse_projector"}
DIM_ROCKET = {"ad_astra:moon": "ad_astra:tier_1_rocket", "ad_astra:mars": "ad_astra:tier_2_rocket",
              "ad_astra:venus": "ad_astra:tier_3_rocket", "ad_astra:mercury": "ad_astra:tier_3_rocket",
              "ad_astra:mercury_orbit": "ad_astra:tier_3_rocket",  # same planet entry (planets/mercury.json, tier 3)
              "ad_astra:glacio": "ad_astra:tier_4_rocket"}
# Multiblock controllers per recipe type, beyond the controller whose id equals the type.
MULTI_EXTRA = {
    "gtceu:fusion_reactor": [],  # handled by FUSION
    "gtceu:simulation_supercomputer": ["gtceu:simulation_supercomputer", "gtceu:simulation_quantumcomputer"],
    "gtceu:loot_superfabricator": ["gtceu:loot_superfabricator", "gtceu:loot_quantumfabricator"],
    "gtceu:gas_collector": ["gtceu:atmospheric_accumulator"],
    "gtceu:atomic_reconstruction": ["gtceu:matter_alterator"],
    "gtceu:implosion_compressor": ["gtceu:implosion_compressor", "gtceu:implosion_collider"],
    "gtceu:assembly_line": ["gtceu:assembly_line", "gtceu:dimensional_superassembler"],
    "gtceu:alloy_blast_smelter": ["gtceu:alloy_blast_smelter", "gtceu:mega_alloy_blast_smelter"],
    "gtceu:omnic_synthesis": ["gtceu:omnic_synthesizer"],
    "gtceu:antimatter_manipulation": ["gtceu:antimatter_manipulator"],
    "gtceu:electric_blast_furnace": ["gtceu:electric_blast_furnace", "gtceu:mega_blast_furnace"],
    "gtceu:vacuum_freezer": ["gtceu:vacuum_freezer", "gtceu:mega_vacuum_freezer"],
    "gtceu:sculk_vat": ["monilabs:sculk_vat"],
    "gtceu:primitive_blast_furnace": ["gtceu:primitive_blast_furnace"],
    "gtceu:coke_oven": ["gtceu:coke_oven"],
}
GCYM = {"assembler": "large_assembler", "circuit_assembler": "large_circuit_assembler", "arc_furnace": "large_arc_smelter",
        "autoclave": "large_autoclave", "brewery": "large_brewer", "fermenter": "large_brewer", "centrifuge": "large_centrifuge",
        "chemical_bath": "large_chemical_bath", "ore_washer": "large_chemical_bath", "chemical_reactor": "large_chemical_reactor",
        "cutter": "large_cutter", "distillery": "large_distillery", "electrolyzer": "large_electrolyzer",
        "polarizer": "large_electromagnet", "electromagnetic_separator": "large_electromagnet",
        "laser_engraver": "large_engraving_laser", "extractor": "large_extractor", "canner": "large_extractor",
        "extruder": "large_extruder", "macerator": "large_maceration_tower", "bender": "large_material_press",
        "compressor": "large_material_press", "forge_hammer": "large_material_press", "forming_press": "large_material_press",
        "mixer": "large_mixer", "packer": "large_packer", "sifter": "large_sifting_funnel",
        "fluid_solidifier": "large_solidifier", "wiremill": "large_wiremill"}
for _k, _v in GCYM.items():
    MULTI_EXTRA.setdefault("gtceu:" + _k, ["gtceu:" + _k]).append("gtceu:" + _v)
# Non-GT machines (no EU tier; treat as tier-0 machines that must be crafted).
MODMACHINE = {
    "enderio:alloy_smelting": ["enderio:alloy_smelter", "enderio:primitive_alloy_smelter"],
    "enderio:sag_milling": ["enderio:sag_mill"], "enderio:slicing": ["enderio:slice_and_splice"],
    "enderio:soul_binding": ["enderio:soul_binder"], "enderio:enchanting": ["enderio:enchanter"],
    "ae2:inscriber": ["ae2:inscriber"], "ae2:charger": ["ae2:charger"],
    "extendedcrafting:combination": ["extendedcrafting:crafting_core"],
    "ad_astra:nasa_workbench": ["ad_astra:nasa_workbench"],
    "ad_astra:space_station_recipe": [],
}
for m in ["press", "insolator", "centrifuge", "pulverizer", "smelter", "crucible", "chiller", "bottler",
          "crystallizer", "refinery", "pyrolyzer", "sawmill", "furnace", "brewer"]:
    MODMACHINE["thermal:" + m] = ["thermal:machine_" + m]
XC_TABLE = {3: "extendedcrafting:basic_table", 5: "extendedcrafting:advanced_table", 7: "extendedcrafting:elite_table",
            9: "extendedcrafting:ultimate_table", 11: "extendedcrafting:epic_table"}
ALIAS = {"atomic_reconstruction": "atomic_reconstructor"}
CRAFTING_TYPES = ("minecraft:crafting", "kubejs:shaped", "kubejs:shapeless", "gtceu:crafting", "gtceu:shaped",
                  "minecraft:smelting", "minecraft:blasting", "minecraft:smoking", "minecraft:campfire",
                  "minecraft:stonecutting", "minecraft:smithing")

d = json.load(open(sys.argv[1], encoding="utf-8"))
RECIPES, TAGS = d["recipes"], {k: v.split() for k, v in d["tags"].items()}
ALL_FLUIDS = set()


def tier_of(eut):
    for i, v in enumerate(V):
        if eut <= v:
            return i
    return 14


def ing_alts(x):
    """Return list of alternative node ids for one ingredient, or None if it carries no item/tag."""
    out = []
    if isinstance(x, list):
        for y in x:
            a = ing_alts(y)
            if a:
                out += a
        return out or None
    if not isinstance(x, dict):
        if isinstance(x, str) and ":" in x:
            return ["i:" + x.lstrip("#")] if not x.startswith("#") else ["i:" + i for i in TAGS.get(x[1:], [])] or ["t:" + x[1:]]
        return None
    if x.get("type") == "gtceu:circuit":
        return None  # ghost circuit slot in the machine GUI: free
    if "ingredient" in x:
        return ing_alts(x["ingredient"])
    if "item" in x and isinstance(x["item"], str):
        return ["i:" + x["item"]]
    if "tag" in x:
        items = TAGS.get(x["tag"], [])
        return ["i:" + i for i in items] if items else ["t:" + x["tag"]]
    for k in ("items", "children", "value", "base"):
        if k in x:
            return ing_alts(x[k])
    return None


def fluid_alts(f):
    out = []
    for v in f.get("value", []) if isinstance(f.get("value"), list) else [f]:
        if "fluid" in v:
            out.append("f:" + v["fluid"])
        elif "tag" in v:
            out.append("ft:" + v["tag"])
    return out


def gt_io(j):
    ins, outs = [], []
    for kind in ("item", "fluid"):
        for e in (j.get("inputs") or {}).get(kind, []):
            c = e.get("content")
            a = ing_alts(c) if kind == "item" else fluid_alts(c)
            if a:
                ins.append(a)
        for e in (j.get("tickInputs") or {}).get(kind, []):
            c = e.get("content")
            a = ing_alts(c) if kind == "item" else fluid_alts(c)
            if a:
                ins.append(a)
        for e in (j.get("outputs") or {}).get(kind, []):
            if e.get("chance", 10000) == 0:
                continue
            c = e.get("content")
            a = ing_alts(c) if kind == "item" else fluid_alts(c)
            for n in a or []:
                if not n.startswith(("t:", "ft:")):
                    outs.append(n)
    eut = 0
    for e in (j.get("tickInputs") or {}).get("eu", []):
        eut = max(eut, e.get("content", 0) if isinstance(e.get("content"), (int, float)) else 0)
    for e in (j.get("inputs") or {}).get("eu", []):
        eut = max(eut, (e.get("content", 0) if isinstance(e.get("content"), (int, float)) else 0) / max(1, j.get("duration", 1)))
    return ins, outs, eut


def generic_io(j):
    ins, outs = [], []
    res = None
    for k in ("result", "results", "output", "outputs"):
        if k in j:
            res = j[k]
            break

    def collect_out(x):
        if isinstance(x, list):
            for y in x:
                collect_out(y)
        elif isinstance(x, dict):
            if "item" in x and isinstance(x["item"], str):
                outs.append("i:" + x["item"])
            elif "id" in x and isinstance(x["id"], str):
                outs.append("i:" + x["id"])
            elif "fluid" in x and isinstance(x["fluid"], str):
                outs.append("f:" + x["fluid"])
            else:
                for v in x.values():
                    collect_out(v)
        elif isinstance(x, str) and ":" in x:
            outs.append("i:" + x)
    if res is not None:
        collect_out(res)
    if "key" in j and isinstance(j["key"], dict):
        pat = "".join(j.get("pattern", []))
        for sym, ing in j["key"].items():
            if sym in pat:
                a = ing_alts(ing)
                if a:
                    ins.append(a)
    for k in ("ingredients", "ingredient", "input", "inputs", "base", "addition", "template", "input_items"):
        if k in j:
            v = j[k]
            lst = v if isinstance(v, list) else [v]
            for ing in lst:
                if isinstance(ing, dict) and "count" in ing and "ingredient" in ing:
                    ing = ing["ingredient"]
                a = ing_alts(ing)
                if a:
                    ins.append(a)
    return ins, outs


recs = []  # (id, type, eut_tier, inputs[list of alt lists], outputs, requirement dict)
unmapped = collections.Counter()
tiered = collections.defaultdict(dict)  # machine suffix -> {tier: item}
producible = set()
for rid, r in RECIPES.items():
    j = r["json"]
    for o in re.findall(r'"item": "([a-z0-9_]+:[a-z0-9_/.]+)"', json.dumps(j)):
        m = TIER_RE.match(o)
        if m:
            tiered[m.group(2)][TIERS.index(m.group(1))] = "i:" + o

PART_FORM = re.compile(r"(_ore|crushed|_gem|_plate|_ingot|_dust|_rod|_bolt|_screw|_foil|_ring|_nugget|_block|_wire|_cable|_gear|_frame|_round|_spring|_lens|_crystal)")
for rid, r in RECIPES.items():
    t, j = r["type"], r["json"]
    if rid in os.environ.get("EXCLUDE", "").split(","):
        continue
    if os.environ.get("NORECYCLE") and "recycling" in str(j.get("category", "")):
        continue
    # The event-time dump holds GTM's default recycling outputs; GTM regenerates them after the KubeJS event,
    # so recycling of crafted items (not plain material forms) is untrustworthy here. Skip it.
    if os.environ.get("NOPARTRECYCLE") and "recycling" in str(j.get("category", "")) and \
            rid.startswith(("gtceu:arc_furnace/arc_", "gtceu:macerator/macerate_")) and \
            not PART_FORM.search(rid.split("/", 1)[1].split("_", 1)[1]) and             not str(((j.get("inputs") or {}).get("item") or [{}])[0].get("content", {}).get("ingredient", {}).get("item", "")).startswith("minecraft:"):
        continue
    req = {}
    if t.startswith("gtceu:") and ("inputs" in j or "outputs" in j or "tickInputs" in j):
        ins, outs, eut = gt_io(j)
        if not outs:
            continue
        et = tier_of(eut) if eut > 0 else 0
        req["gt"] = t
        data = j.get("data") or {}
        if "ebf_temp" in data:
            req["temp"] = data["ebf_temp"]
        if "eu_to_start" in data:
            req["fusion"] = data["eu_to_start"]
        if "projector_tier" in data:
            req["projector"] = int(data["projector_tier"])
        for c in j.get("recipeConditions") or []:
            if c.get("type") == "cleanroom":
                req["cleanroom"] = c.get("cleanroom")
            elif c.get("type") == "dimension" and c.get("dimension") in DIM_ROCKET:
                req["rocket"] = DIM_ROCKET[c["dimension"]]
            elif c.get("type") == "research":
                req["research"] = True
    else:
        ins, outs = generic_io(j)
        if not outs:
            continue
        et = 0
        if t in MODMACHINE:
            req["mod"] = MODMACHINE[t]
        elif t == "extendedcrafting:shaped_table":
            size = max(len(j.get("pattern", [""])), max((len(p) for p in j.get("pattern", [""])), default=0))
            req["mod"] = [XC_TABLE[s] for s in sorted(XC_TABLE) if s >= size]
        elif not t.startswith(CRAFTING_TYPES):
            unmapped[t] += 1
    for o in outs:
        producible.add(o)
    recs.append((rid, t, et, ins, outs, req))

# Fluids referenced by tag: resolve by path.
fluid_nodes = {o for r in recs for o in r[4] if o.startswith("f:")}
by_path = collections.defaultdict(list)
for f in fluid_nodes:
    by_path[f.split(":", 2)[2]].append(f)


def resolve(alt):
    out = []
    for a in alt:
        if a.startswith("ft:"):
            out += by_path.get(a.split(":", 2)[2].split("/")[-1], []) or [a]
        else:
            out.append(a)
    return out


recs = [(rid, t, et, [resolve(a) for a in ins], outs, req) for rid, t, et, ins, outs, req in recs]

gt_types = {r[5]["gt"] for r in recs if "gt" in r[5]}
machine_unmapped = collections.Counter()


def machine_ok(req, et, T, have):
    """Can a machine for this recipe be run at tier T (recipe tier et <= T)?"""
    gt = req.get("gt")
    if gt:
        name = gt.split(":", 1)[1]
        ok = False
        if gt in ("gtceu:fusion_reactor",):
            for c, cap in FUSION.items():
                if "i:" + c in have and cap >= req.get("fusion", 0):
                    ok = True
            ok = ok and hatch(et, have)
        elif gt == "gtceu:microverse":
            ok = any("i:" + PROJECTORS[p] in have for p in PROJECTORS if p >= req.get("projector", 1)) and hatch(et, have)
        else:
            # tiered single-block
            for mt, item in tiered.get(ALIAS.get(name, name), {}).items():
                if mt >= et and item in have:
                    ok = True
                    break
            if not ok and et <= 1:
                for pre in ("lp_steam_", "hp_steam_"):
                    if "i:gtceu:" + pre + name in have:
                        ok = True
            if not ok:
                ctrls = MULTI_EXTRA.get(gt, ["gtceu:" + name])
                if any("i:" + c in have for c in ctrls) and (hatch(et, have) or gt in ("gtceu:primitive_blast_furnace", "gtceu:coke_oven")):
                    ok = True
            if not ok and not tiered.get(name) and not any("i:" + c in producible for c in MULTI_EXTRA.get(gt, ["gtceu:" + name])):
                machine_unmapped[gt] += 1
                ok = True  # unknown machine: do not block
        if not ok:
            return False
        if "temp" in req:
            best = max((COILS[c] for c in COILS if "i:" + c in have), default=0)
            if best == 0 or best + 100 * max(0, T - 2) < req["temp"]:
                return False
        if req.get("cleanroom") and "i:gtceu:cleanroom" not in have:
            return False
        if req.get("cleanroom") == "sterile_cleanroom" and "i:gtceu:sterilizing_filter_casing" not in have:
            return False
        if "rocket" in req and "i:" + req["rocket"] not in have:
            return False
        return True
    if "mod" in req:
        return any("i:" + m in have for m in req["mod"]) if req["mod"] else True
    return True


def hatch(et, have):
    # Two energy hatches of tier t let a multiblock run recipes of tier t+1.
    for mt in range(max(et - 1, 1), 15):
        if "i:gtceu:%s_energy_input_hatch" % TIERS[mt] in have:
            return True
    return et == 0 and "i:gtceu:ulv_energy_input_hatch" in have


all_inputs = set(a for r in recs for alt in r[3] for a in alt)
ORE_LIKE = re.compile(r"(_ore$|^i:gtceu:raw_|^i:minecraft:raw_(iron|gold|copper)$)")
raw = {n for n in all_inputs if n not in producible}
# World-gen ores: available once their dimension is reachable (pseudo-recipes).
veins = json.load(open(sys.argv[1].replace("recipe_dump", "vein_dump"), encoding="utf-8"))["veins"]
DIM_GATE = {"minecraft:overworld": [], "minecraft:the_nether": [["i:telepastries:nether_cake"]],
            "minecraft:the_end": [["i:telepastries:end_cake"]]}
for dim, rocket in DIM_ROCKET.items():
    DIM_GATE[dim] = [["i:" + rocket]]
known_items = all_inputs | producible
ore_seeded = set()
for line in veins:
    vid, w, dims, mats = line.split("\t")
    for dim in re.findall(r"dimension / ([a-z_:]+)\]", dims):
        gate = DIM_GATE.get(dim, [])
        for mat in re.findall(r"Right\[gtceu:([a-z_]+)\]", mats):
            pat = re.compile(r"^i:(gtceu|minecraft):([a-z_]+_)?" + re.escape(mat) + r"_ore$")
            outs = [n for n in known_items if pat.match(n)]
            outs += [n for n in ("i:gtceu:raw_" + mat, "i:minecraft:raw_" + mat) if n in known_items]
            if outs:
                recs.append(("worldgen:" + dim + "/" + mat, "worldgen", 0, gate, outs, {}))
                ore_seeded.update(outs)
# Planet surface blocks (stone, cobblestone, sand; Glacio's permafrost): world items once the planet is reachable,
# gated like the ore veins above. Recipes make them from each other, so they are not raw, and without a seed
# nothing built from them was ever reached (check 2 of fork/resource-checks then passed on them vacuously).
for dim, gate in DIM_GATE.items():
    if not dim.startswith("ad_astra:") or dim.endswith("_orbit"):
        continue
    planet = dim.split(":", 1)[1]
    blocks = ["i:ad_astra:%s_%s" % (planet, b) for b in ("stone", "cobblestone", "sand")]
    blocks += ["i:ad_astra:permafrost"] if planet == "glacio" else []
    outs = [n for n in blocks if n in known_items]
    if outs:
        recs.append(("worldgen:" + dim + "/surface", "worldgen", 0, gate, outs, {}))
FLUID_GATE = {"javd:void": [], "ad_astra:moon": "ad_astra:moon", "ad_astra:mars": "ad_astra:mars"}
WORLD = ["minecraft:" + x for x in (
    "sugar_cane cactus bamboo kelp vine pumpkin melon_slice wheat_seeds wheat carrot potato beetroot beetroot_seeds "
    "brown_mushroom red_mushroom sweet_berries cocoa_beans dirt grass_block sand red_sand gravel clay_ball clay flint "
    "cobblestone stone deepslate cobbled_deepslate granite diorite andesite tuff calcite netherrack soul_sand end_stone "
    "snowball ice snow_block water_bucket lava_bucket bucket string bone feather leather egg rotten_flesh spider_eye "
    "gunpowder slime_ball ender_pearl ink_sac glow_ink_sac blaze_rod ghast_tear apple oak_log spruce_log birch_log "
    "jungle_log acacia_log dark_oak_log mangrove_log cherry_log oak_sapling lily_pad seagrass dandelion poppy "
    "sculk_catalyst sculk_sensor sculk_shrieker sculk_vein echo_shard "
    "wither_skeleton_skull wither_rose honeycomb sculk obsidian magma_block glowstone_dust nether_wart amethyst_shard prismarine_shard").split()]
for t in ("minecraft:logs", "minecraft:saplings", "minecraft:leaves", "minecraft:flowers", "minecraft:small_flowers",
          "forge:seeds", "forge:cobblestone", "forge:stone", "forge:sand", "forge:gravel", "minecraft:wool"):
    WORLD += TAGS.get(t, [])
WORLD += ["enderio:grains_of_infinity"]  # EnderIO fire crafting (loot-table output)
world = {"i:" + w for w in WORLD}
fluid_raw = {n for n in raw if n.startswith("f:")}
raw = {n for n in raw if not ORE_LIKE.search(n) and not n.startswith("f:")} | world | {
    "i:kubejs:moni_penny", "i:kubejs:moni_nickel", "i:kubejs:moni_quarter", "i:kubejs:moni_dollar"}
for f in fluid_raw:  # fluids no recipe makes: need a fluid drilling rig somewhere
    recs.append(("fluidrig:" + f, "fluidrig", 0, [["i:gtceu:mv_fluid_drilling_rig", "i:gtceu:hv_fluid_drilling_rig",
                                                   "i:gtceu:ev_fluid_drilling_rig"]], [f], {}))
DOUBT = re.compile(r"(gtceu:(cryolobus|enderium|lumium|signalum)_[a-z_]*wire|magnetic_terbium_block|black_iron_ingot|conduit_binder|infinity_rod|ender_resonator|compressed_clay)")
raw = {n for n in raw if not DOUBT.search(n) and not n.startswith(("i:chipped:", "i:chisel_chipped_integration:"))}
if os.environ.get("NOCOINS"):
    raw = {n for n in raw if "moni_" not in n}
have = set(raw) | {"f:minecraft:water", "f:minecraft:lava"}
first = {n: 0 for n in have}
via = {}
for T in range(15):
    changed = True
    while changed:
        changed = False
        for rec in recs:
            rid, t, et, ins, outs, req = rec
            if et > T or all(o in have for o in outs):
                continue
            if not all(any(a in have for a in alt) for alt in ins):
                continue
            if not machine_ok(req, et, T, have):
                continue
            for o in outs:
                if o not in have:
                    have.add(o)
                    first[o] = T
                    via[o] = rid
                    changed = True

pickle.dump({"first": first, "via": via, "recs": {r[0]: r for r in recs}, "raw": raw, "producible": producible,
             "unmapped": unmapped, "machine_unmapped": machine_unmapped}, open(sys.argv[2], "wb"))
print("recipes modeled", len(recs), "raw inputs", len(raw), "reached", len(have), "producible never reached",
      len([p for p in producible if p not in have]))
print("unmapped non-GT types (treated as no machine):", unmapped.most_common(25))
print("GT types with no machine found (not blocking):", machine_unmapped.most_common(25))

# ---- diagnostics ----
blocked = collections.Counter()
examples = {}
for rec in recs:
    rid, t, et, ins, outs, req = rec
    if all(o in have for o in outs):
        continue
    if all(any(a in have for a in alt) for alt in ins) and not machine_ok(req, et, 14, have):
        key = (req.get("gt") or str(req.get("mod")), "temp" in req, req.get("cleanroom"), req.get("rocket"), req.get("projector"), "fusion" in req)
        blocked[key] += 1
        examples.setdefault(key, rid)
print("\nRecipes with all inputs reachable but no machine, by machine:")
for k, n in blocked.most_common(40):
    print(" ", n, k, "e.g.", examples[k])
unreached_ore = sorted(n for n in all_inputs if ORE_LIKE.search(n) and n not in have)
print("\nore-like inputs never obtainable:", len(unreached_ore), unreached_ore[:60])
