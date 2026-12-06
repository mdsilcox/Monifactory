import pickle, sys, json
sys.setrecursionlimit(10000)
m = pickle.load(open(sys.argv[1], "rb"))
first, via, recs, raw, prod = m["first"], m["via"], m["recs"], m["raw"], m["producible"]
TIERS = ["ulv", "lv", "mv", "hv", "ev", "iv", "luv", "zpm", "uv", "uhv", "uev", "uiv", "uxv", "opv", "max"]
by_out = {}
for r in recs.values():
    for o in r[4]:
        by_out.setdefault(o, []).append(r)


def why(item, depth=0, seen=None):
    """Explain why an unreached item is blocked: for its cheapest recipes, list missing inputs."""
    seen = seen if seen is not None else set()
    if item in seen or depth > int(sys.argv[3] if len(sys.argv) > 3 else 4):
        return
    seen.add(item)
    rs = sorted(by_out.get(item, []), key=lambda r: r[2])[:2]
    for r in rs:
        missing = [alt[:2] for alt in r[3] if not any(a in first for a in alt)]
        print("  " * depth + f"{item} via {r[0]} [{TIERS[r[2]]}] req={r[5]} missing={missing}")
        for alt in missing[:3]:
            why(alt[0], depth + 1, seen)


for it in sys.argv[2].split(","):
    it = it if it.startswith(("i:", "f:")) else "i:" + it
    if it in first:
        print(it, "reached at", TIERS[first[it]], "via", via.get(it))
    else:
        print(it, "NOT reached")
        why(it)
