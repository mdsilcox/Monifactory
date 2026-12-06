import pickle, re
m = pickle.load(open("model.pkl", "rb"))
first, via, recs = m["first"], m["via"], m["recs"]
T = ["ulv","lv","mv","hv","ev","iv","luv","zpm","uv","uhv","uev","uiv","uxv","opv","max"]
FORM = re.compile(r"(_ore|crushed|_gem|_plate|_ingot|_dust|_rod|_bolt|_screw|_foil|_ring|_nugget|_block|_wire|_cable|_gear|_frame|_round|_spring|_lens|cocoa|_log|_planks)")
hit = []
for i, k in via.items():
    rid = recs[k][0]
    if not rid.startswith(("gtceu:arc_furnace/arc_", "gtceu:macerator/macerate_")): continue
    src = rid.split("/", 1)[1].split("_", 1)[1]
    if FORM.search(src): continue
    hit.append((first[i], i, rid))
print(len(hit), "items first reached by recycling a crafted item")
for t, i, r in sorted(hit): print(" ", T[t], i, "<-", r)
