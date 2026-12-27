import json,sys,zipfile
from pathlib import Path
old,cand=map(Path,sys.argv[1:3])
allowed={"assets/dogbackpacks/equipment/bedrock_wear_anchor.json","assets/dogbackpacks/textures/entity/equipment/humanoid/bedrock_wear_anchor.png"}
with zipfile.ZipFile(old) as a, zipfile.ZipFile(cand) as b:
    oldn={p.filename for p in a.infolist() if not p.is_dir()}; newn={p.filename for p in b.infolist() if not p.is_dir()}
    assert oldn-newn==set(), sorted(oldn-newn)[:10]
    assert newn-oldn==allowed, sorted(newn-oldn)[:10]
    changed=[]; diff=[]
    for k in sorted(oldn):
        v1=a.read(k);v2=b.read(k)
        if v1==v2: continue
        changed.append(k)
        if k.endswith(".json"):
            try:
                if json.loads(v1)==json.loads(v2): continue
            except (ValueError,UnicodeError): pass
        diff.append(k)
    assert not diff, f"{len(diff)} semantic/binary Java changes outside allowed isolated inputs: {diff[:8]}"
    print(f"PASS all {len(oldn)} existing Java resource entries semantically unchanged; {len(changed)} JSON serialization-only; 2 extra Bedrock generation inputs. Serve the original ZIP.")
