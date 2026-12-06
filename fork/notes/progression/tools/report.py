import pickle, sys, re, collections, json, glob, os
m = pickle.load(open("model.pkl", "rb"))
first, via, recs = m["first"], m["via"], m["recs"]
T = ["ulv", "lv", "mv", "hv", "ev", "iv", "luv", "zpm", "uv", "uhv", "uev", "uiv", "uxv", "opv", "max"]
d = json.load(open("dump/recipe_dump.json", encoding="utf-8"))
TAGS = {k: v.split() for k, v in d["tags"].items()}


def f(item):
    item = item if item[:2] in ("i:", "f:") else "i:" + item
    return T[first[item]] if item in first else "--"


def ftag(tag):
    tiers = [first["i:" + i] for i in TAGS.get(tag, []) if "i:" + i in first]
    return T[min(tiers)] if tiers else "--"


print("Tier | hull | energy hatch | circuit (any of tier) | assembler | electric motor | robot arm | field gen")
for i, t in enumerate(T[1:], 1):
    print(f"{t:4} | {f('gtceu:%s_machine_hull' % t):4} | {f('gtceu:%s_energy_input_hatch' % t):4} | {ftag('gtceu:circuits/' + t):4} | "
          f"{f('gtceu:%s_assembler' % t):4} | {f('gtceu:%s_electric_motor' % t):4} | {f('gtceu:%s_robot_arm' % t):4} | {f('gtceu:%s_field_generator' % t):4}")

print("\nKey machines and gates (tier of power needed to obtain):")
for it in ["gtceu:electric_blast_furnace", "gtceu:cupronickel_coil_block", "gtceu:kanthal_coil_block", "gtceu:nichrome_coil_block",
           "gtceu:rtm_alloy_coil_block", "gtceu:hssg_coil_block", "gtceu:naquadah_coil_block", "gtceu:trinium_coil_block",
           "gtceu:tritanium_coil_block", "kubejs:omnic_matrix_coil_block", "gtceu:cleanroom", "gtceu:sterilizing_filter_casing",
           "gtceu:vacuum_freezer", "gtceu:large_chemical_reactor", "gtceu:distillation_tower", "gtceu:cracker",
           "telepastries:nether_cake", "telepastries:end_cake", "ad_astra:tier_1_rocket", "ad_astra:tier_2_rocket",
           "ad_astra:tier_3_rocket", "ad_astra:tier_4_rocket", "monilabs:basic_microverse_projector",
           "monilabs:advanced_microverse_projector", "monilabs:elite_microverse_projector", "monilabs:hyperbolic_microverse_projector",
           "gtceu:assembly_line", "gtceu:research_station", "gtceu:luv_fusion_reactor", "gtceu:zpm_fusion_reactor",
           "gtceu:uv_fusion_reactor", "gtceu:helical_fusion_reactor", "monilabs:sculk_vat", "gtceu:discharger",
           "gtceu:omnic_synthesizer", "gtceu:quintessence_infuser", "monilabs:prismatic_crucible", "gtceu:naquadah_refinery",
           "gtceu:antimatter_manipulator", "gtceu:dimensional_superassembler", "gtceu:creative_chest",
           "kubejs:microminer_t1", "kubejs:microminer_t2", "kubejs:microminer_t3", "kubejs:microminer_t4", "kubejs:microminer_t5",
           "kubejs:microminer_t6", "kubejs:microminer_t7", "kubejs:microminer_t8", "kubejs:microminer_t9", "kubejs:microminer_t10",
           "kubejs:microminer_t11", "kubejs:microminer_t12"]:
    print(f"  {f(it):4}  {it}")

# new items per tier (excluding derived material forms)
FORM = re.compile(r"(nugget|_plate|_rod|_bolt|_screw|_gear|_frame|_foil|_ring|_round|_spring|_wire|_cable|_pipe|_dust|_block|"
                  r"_ingot|_gem|_lens|_buzz_saw|_blade|_head|_tip|_crushed|purified|refined|_ore|_bucket|_slab|_stairs|_wall|"
                  r"_drill|_saw|_hammer|_wrench|_file|_knife|_axe|_pickaxe|_shovel|_hoe|_sword|_mortar|_screwdriver|_mallet|"
                  r"_butchery|_scythe|_crowbar|_plunger|_chainsaw|_wire_cutter|_mining_hammer|_spade|chipped|framed|_cover)")
c_all, c_core = collections.Counter(), collections.Counter()
for it, t in first.items():
    if it.startswith("i:"):
        c_all[t] += 1
        if not FORM.search(it):
            c_core[t] += 1
print("\nNewly obtainable items per tier (all / excluding material forms, tools, decor):")
for i, t in enumerate(T):
    print(f"  {t:4} {c_all[i]:6} {c_core[i]:6}")

# recipes unlocked per tier = max(first of outputs) ... use recipe EU tier among usable recipes
c_rec = collections.Counter()
for r in recs.values():
    if all(any(a in first for a in alt) for alt in r[3]) and all(o in first for o in r[4]) and r[1].startswith("gtceu:") and "gt" in r[5]:
        need = max([r[2]] + [min(first[a] for a in alt if a in first) for alt in r[3]])
        c_rec[need] += 1
print("\nGT machine recipes that become runnable per tier:")
for i, t in enumerate(T):
    print(f"  {t:4} {c_rec[i]:6}")
