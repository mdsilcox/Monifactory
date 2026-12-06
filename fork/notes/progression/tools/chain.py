"""Explain why an item is reached at its tier: follow the binding (latest) input of the recipe that first produced it."""
import pickle, sys
m = pickle.load(open("model.pkl", "rb"))
first, via, recs = m["first"], m["via"], m["recs"]
T = ["ulv", "lv", "mv", "hv", "ev", "iv", "luv", "zpm", "uv", "uhv", "uev", "uiv", "uxv", "opv", "max"]
depth = int(sys.argv[2]) if len(sys.argv) > 2 else 6
for it in sys.argv[1].split(","):
    it = it if it[:2] in ("i:", "f:") else "i:" + it
    print("==", it, T[first[it]] if it in first else "NOT")
    cur, seen = it, set()
    for _ in range(depth):
        if cur not in via or cur in seen:
            break
        seen.add(cur)
        r = recs[via[cur]]
        ins = []
        for alt in r[3]:
            got = [a for a in alt if a in first]
            if got:
                b = min(got, key=lambda a: first[a])
                ins.append((first[b], b))
        ins.sort(reverse=True)
        print(f"   {cur} [{T[first[cur]]}] <- {r[0]} (eu {T[r[2]]}, {r[5]}) inputs: {[(T[t], n) for t, n in ins[:4]]}")
        if not ins or ins[0][0] < first[cur] and r[2] >= first[cur]:
            break
        cur = ins[0][1]
