"""Find leaf root causes for unreached items: items with no producing recipe at all,
or recipes whose inputs are all reachable but whose machine/condition is not."""
import pickle, sys, collections
m = pickle.load(open("model.pkl", "rb"))
first, recs = m["first"], m["recs"]
by = {}
for r in recs.values():
    for o in r[4]:
        by.setdefault(o, []).append(r)
roots = collections.Counter()
memo = {}


def leaves(item, stack=()):
    if item in first:
        return set()
    if item in memo:
        return memo[item]
    if item in stack:
        return {("cycle", item)}
    rs = by.get(item, [])
    if not rs:
        memo[item] = {("no-recipe", item)}
        return memo[item]
    best = None
    for r in rs:
        miss = [alt for alt in r[3] if not any(a in first for a in alt)]
        if not miss:
            cand = {("machine", r[1] + " " + str({k: v for k, v in r[5].items() if k != "gt"}) + " for " + r[0])}
        else:
            cand = set()
            for alt in miss:
                sub = None
                for a in alt[:4]:
                    s = leaves(a, stack + (item,))
                    if sub is None or len(s) < len(sub):
                        sub = s
                cand |= sub or set()
        cand = {c for c in cand if c[0] != "cycle"} or cand
        if best is None or len(cand) < len(best) or (best and all(c[0] == "cycle" for c in best)):
            best = cand
    memo[item] = best
    return best


for it in sys.argv[1].split(","):
    it = it if it[:2] in ("i:", "f:") else "i:" + it
    print("==", it, "reached" if it in first else "NOT reached")
    for kind, what in sorted(leaves(it)):
        print("    ", kind, what)
