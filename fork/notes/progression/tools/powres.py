import pickle, re
m = pickle.load(open("model.pkl", "rb")); first = m["first"]
T = ["ulv","lv","mv","hv","ev","iv","luv","zpm","uv","uhv","uev","uiv","uxv","opv","max"]
P = re.compile(r"(generator|turbine|boiler|reactor|solar|dynamo|combustion|naquadah_reactor|fusion|antimatter|stirling|rtg|energy_core|battery_buffer|substation|power_substation|lapotronic|_battery$|energy_cluster|energy_crystal|lapotron|energy_module|energy_cell|capacitor)")
rows = sorted((first[k], k) for k in first if k.startswith("i:") and P.search(k) and not re.search(r"(_plate|_dust|_ingot|_wire|_cable|_foil|_rod|casing$|_frame)", k))
for t, k in rows: print(T[t], k)
print("---materials")
for mat in ["steel","aluminium","stainless_steel","titanium","tungsten_steel","tungsten","platinum","iridium","osmium","rhodium_plated_palladium","naquadah","enriched_naquadah","naquadria","naquadah_alloy","trinium","europium","tritanium","duranium","neutronium","darmstadtium","americium","infinity","omnium","activated_netherite","crystal_matrix","sculk_superconductor","monium","transcendental_matrix","eltz","dragon_breath","red_steel","blue_steel","black_steel","vanadium_steel","hsss","hsse","hssg","electrum_flux","signalum","lumium","enderium","cryolobus","stellarium","ancient_runicalium","holmium","polyethylene","polytetrafluoroethylene","polybenzimidazole","silicon","silicon_wafer"]:
    for k in ("i:gtceu:%s_ingot"%mat,"i:gtceu:%s_dust"%mat,"i:gtceu:%s_gem"%mat,"i:gtceu:%s"%mat, "i:kubejs:%s_ingot"%mat):
        if k in first: print(T[first[k]], k); break
    else: print("--", mat)
