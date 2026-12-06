import pickle, sys
m=pickle.load(open("model.pkl","rb")); first=m["first"]; recs=m["recs"]
by={}
for r in recs.values():
    for o in r[4]: by.setdefault(o,[]).append(r)
SKIP=("extract","solidify","nugget_","macerate","arc_furnace","packer","_splitting","_doubling","quadrupling","assembling","unpack")
def show(item):
    print("==",item, ("reached "+str(first[item])) if item in first else "NOT")
    for r in [r for r in by.get(item,[]) if not any(k in r[0] for k in SKIP)][:8]:
        miss=[alt[:2] for alt in r[3] if not any(a in first for a in alt)]
        print("  ",r[0],r[1],"eu-tier",r[2],r[5],"missing:",miss)
for it in sys.argv[1].split(","): show(it if it[:2] in ("i:","f:") else "i:"+it)
