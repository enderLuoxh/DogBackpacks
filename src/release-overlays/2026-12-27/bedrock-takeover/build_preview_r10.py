"""Integrate a strictly preview-flagged, body-only icon without touching held instances."""
from build_visual_r7a import *

PREVIEW = Path(__file__).resolve().parents[1]/"out"/"all-visual-r10"
R9 = PREVIEW.parent/"ground-r9"
KEY="craftengine/items.json"
CAT="textures/item_texture.json"
with zipfile.ZipFile(OLD) as original, zipfile.ZipFile(R5/"craftengine.cedata") as tint,\
     zipfile.ZipFile(R5/"DogBackpacks.mcpack") as assets,zipfile.ZipFile(R9/"DogBackpacks.mcpack") as baseline:
    orig=j(original,KEY); new=copy.deepcopy(orig); t=j(tint,KEY)
    assert original.read("client.mcpack")==tint.read("client.mcpack")
    assert all(HASH(original.read(n))==HASH(tint.read(n)) for n in original.namelist() if n!=KEY)
    tint_by_model={e["model"]:e for e in t["entries"] if e.get("model","").startswith("dogbackpacks:backpack/")}
    seen=set()
    for e in new["entries"]:
        model=e.get("model","")
        if not model.startswith("dogbackpacks:backpack/"):continue
        x=next(v for v in e["variants"] if "world_view" not in v)
        shaped=next(v for v in tint_by_model[model]["variants"] if "world_view" not in v)
        assert x.get("conditions") is None and shaped.get("conditions") is None
        s=copy.deepcopy(shaped)
        s["bedrock_identifier"]=x["bedrock_identifier"]+"_dye_preview"
        s["conditions"]=[{"property":"custom_model_data","index":7,"expected":True}]
        assert len(s["bedrock_identifier"])<80 and s["resources"]["tint_sources"]=={"gui":0}
        assert s["resources"]["display_block"]==x["resources"]["display_block"]
        # A conditional same-Java-model mapping, not a replacement for the physical item.
        e["variants"].insert(0,s)
        seen.add(model)
    assert len(seen)==6 and len(orig["entries"])==len(new["entries"])
    for a,b in zip(orig["entries"],new["entries"],strict=True):
        c=copy.deepcopy(b)
        if c.get("model","") in seen:c["variants"].pop(0)
        assert a==c
    PREVIEW.mkdir(parents=True,exist_ok=True)
    with zipfile.ZipFile(PREVIEW/"craftengine.cedata","w",compression=zipfile.ZIP_DEFLATED) as dst:
        for info in original.infolist():
            dst.writestr(copy.copy(info),JS(new) if info.filename==KEY else original.read(info))
    f={n:baseline.read(n) for n in baseline.namelist()}
    fmt=j(baseline,"manifest.json")
    for m in [fmt["header"],*fmt["modules"]]:m["version"]=[1,0,12]
    f["manifest.json"]=JS(fmt)
    add={n:assets.read(n) for n in assets.namelist() if n==CAT or n.startswith("textures/dbp_gui/")}
    assert len(add)==13 and not set(add)&set(f)
    f.update(add)
    with zipfile.ZipFile(PREVIEW/"DogBackpacks.mcpack","w") as fz:
        for n,data in sorted(f.items()):
            z=zipfile.ZipInfo(n,(2026,12,26,0,0,0));z.compress_type=zipfile.ZIP_DEFLATED;fz.writestr(z,data)
    (PREVIEW/"pack.sha256").write_text(HASH((PREVIEW/"DogBackpacks.mcpack").read_bytes()),encoding="ascii")
    print("PASS creates 6 ephemeral overlay variants, retains exact ordinary definitions, official base client and contents; preview routes only CMD.flags[7]=true, visual source color[0].")
