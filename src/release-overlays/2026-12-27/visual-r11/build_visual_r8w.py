"""Preserve R7A hand routing; full default and exact dual RGB chest variants.
No client launch; a visual comparison of all contexts is required before adoption."""
from build_visual_r7a import *
import math
R7 = OUT
OUT8 = Path(__file__).resolve().parents[1]/"out"/"visual-r8w"
RC = "controller.render.dogbackpacks.wear_r8."
GE = "geometry.dogbackpacks.wear_r8."
GEOJSON = "models/entity/dbp/wear_r8.geo.json"
RCJSON = "render_controllers/dbp/wear_r8.json"
FACES=("north","south","west","east","up","down")

def nth(z,name):
    return next(g for n in z.namelist() if n.startswith("models/entity/ce/")
        for g in j(z,n)["minecraft:geometry"] if g["description"]["identifier"]==name)

def geom(asset, cubes, k):
    own = copy.deepcopy(asset)
    own["description"].update(identifier=GE+k,visible_bounds_width=6.0,visible_bounds_height=6.0,visible_bounds_offset=[0,0,0])
    own["bones"]=[
        {"name":"root","pivot":[0,0,0]},
        {"name":"waist","parent":"root","pivot":[0,12,0]},
        {"name":"body","parent":"waist","pivot":[0,24,0]},
        {"name":"dbp_chest","parent":"body","pivot":[0,19.96,5.95],"cubes":cubes},
    ]
    return own

def transform(coords):
    return [round(coords[0]*.8,5),round(coords[1]*.8+19.96,5),round(coords[2]*.8+5.95,5)]

def shape(asset, original, alter):
    std=[]; lanes={k:[] for k in ("main","main_dyed","fixed","trim","trim_dyed")}
    ns=collections.Counter()
    for bc,a,b in zip(asset["bones"][-1]["cubes"], original["elements"],alter["elements"],strict=True):
        # Confirm no per-tier faces, rotations or positions silently remapped.
        ce_from=[8-a["to"][0],a["from"][1]-8,a["from"][2]-8]
        ce_size=[to-fr for to,fr in zip(a["to"],a["from"],strict=True)]
        assert all(math.isclose(x,y,abs_tol=1e-5) for x,y in zip(bc["origin"]+bc["size"],ce_from+ce_size,strict=True))
        assert a["from"]==b["from"] and a["to"]==b["to"] and a.get("rotation")==b.get("rotation")
        assert set(bc["uv"])==set(FACES)&set(a["faces"])==set(b["faces"])
        cube=copy.deepcopy(bc)
        cube["origin"]=transform(bc["origin"])
        cube["size"]=[round(v*.8,5) for v in bc["size"]]
        if "pivot" in bc: cube["pivot"]=transform(bc["pivot"])
        std.append(cube)
        new={k:{} for k in lanes}
        for f,wire in bc["uv"].items():
            orig=a["faces"][f]; dye=b["faces"][f]
            kind={None:"fixed",0:"main",1:"trim"}[dye.get("tintindex")]
            ns[kind]+=1
            new[kind][f]=copy.deepcopy(wire)
            if kind=="fixed":
                assert orig==dye
                continue
            assert orig["texture"]==dye["texture"] and orig.get("rotation")==dye.get("rotation")
            shift=[dye["uv"][i]-orig["uv"][i] for i in (0,1)]
            assert all(math.isclose(shift[i],dye["uv"][2+i]-orig["uv"][2+i],abs_tol=1e-6) for i in (0,1))
            shaded=copy.deepcopy(wire)
            shaded["uv"]=[u+delta for u,delta in zip(wire["uv"],shift,strict=True)]
            new[kind+"_dyed"][f]=shaded
        for k,v in new.items():
            if v:lanes[k].append({**cube,"uv":v})
    assert ns=={"main":59,"trim":27,"fixed":109}
    return [geom(asset,std,"full")]+[geom(asset,c,k) for k,c in lanes.items()]

def condition(k):
    return f"((v.dbp8_m {'>=' if k else '<'} 0) {'||' if k else '&&'} (v.dbp8_t {'>=' if k else '<'} 0))"

def color(v):
    return {
        "r":f"math.floor({v}/65536)/255",
        "g":f"math.floor(math.mod({v},65536)/256)/255",
        "b":f"math.mod({v},256)/255",
        "a":1,
    }

def controllers():
    robj={}
    for k in ("full","main","main_dyed","fixed","trim","trim_dyed"):
        ctrl={
          "geometry":f"Geometry.dbp8_{k}",
          "materials":[{"*":"Material.dbp8_tint" if k.endswith("_dyed") else "Material.dbp8_base"}],
          "textures":["Texture.dbp8_atlas"],
        }
        if k.endswith("_dyed"):
            ctrl["color"]=color("v.dbp8_m" if k.startswith("main") else "v.dbp8_t")
        robj[RC+k]=ctrl
    return robj

def route(mask,m,t):
    assert -1<=m<=0xffffff and -1<=t<=0xffffff
    if m<0 and t<0:return {"full"}
    return {"fixed","main" if m<0 else "main_dyed","trim" if t<0 else "trim_dyed"}

def add_to(obj, tier, fused):
    d=obj["minecraft:attachable"]["description"]
    for key in ("textures","geometry","materials"):
        d[key]={k:v for k,v in d[key].items() if k!="dbp_complete"}
    d["textures"]["dbp8_atlas"]=f"textures/dbp/wear_r8/{tier}"
    d["geometry"].update({f"dbp8_{k}":GE+k for k in ("full","main","main_dyed","fixed","trim","trim_dyed")})
    d["materials"].update(dbp8_base="entity_alphatest",dbp8_tint="ce_hand_dyed")
    prefix="fused_" if fused else ""
    names=[f"dogbackpacks:{prefix}{p}_rgb{142 if fused else 140}" for p in ("main","trim")]
    own="context.owning_entity"
    ds=d.setdefault("scripts",{})
    for short,p in zip(("m","t"),names,strict=True):
        ds.setdefault("pre_animation",[]).append(f"v.dbp8_{short} = ({own}->q.has_property('{p}')) ? ({own}->q.property('{p}')) : -1;")
    idx=next(i for i,rc in enumerate(d["render_controllers"]) if isinstance(rc,dict) and CH in rc)
    base=d["render_controllers"].pop(idx)[CH]
    expr={
        "full":condition(False),"fixed":condition(True),
        "main":condition(True)+" && v.dbp8_m < 0","main_dyed":"v.dbp8_m >= 0",
        "trim":condition(True)+" && v.dbp8_t < 0","trim_dyed":"v.dbp8_t >= 0",
    }
    for e,test in expr.items():
        d["render_controllers"].append({RC+e:f"({base}) && ({test})"})
    assert len(d["render_controllers"])==(7 if fused else 11)
    return obj

def build():
    OUT8.mkdir(parents=True,exist_ok=True)
    old=OLD.read_bytes()
    assert HASH(old)==OFFICIAL_CE
    with zipfile.ZipFile(OLD) as ce,zipfile.ZipFile(io.BytesIO(ce.read("client.mcpack"))) as base,\
         zipfile.ZipFile(R7/"DogBackpacks.mcpack") as wear,zipfile.ZipFile(JAVA) as java:
        asset=nth(base,"geometry.item_display.s86l0")
        out={}
        for n in wear.namelist():
            if n not in (FULL_GEOMETRY,FULL_CONTROLLER) and not n.startswith("textures/dbp/full_r7/"):
                out[n]=wear.read(n)
        geometry=None
        for tier in T:
            src=f"assets/dogbackpacks/models/item/ground_original/{tier}"
            full=j(java,src+".json"); both=j(java,src+"_dye_3.json")
            g=shape(asset,full,both)
            if geometry is None: geometry=g
            assert g==geometry
            path=f"assets/dogbackpacks/textures/ground_original/{tier}.png"
            assert java.read(path)==java.read(f"assets/dogbackpacks/textures/item/backpack/{tier}.png")
            out[f"textures/dbp/wear_r8/{tier}.png"]=java.read(path)
            cp=f"attachables/ce/dogbackpacks/bedrock_wear/{tier}.attachable.json"
            fp=f"attachables/{'golden' if tier=='gold' else tier}_chestplate.player.json"
            out[cp]=JS(add_to(j(wear,cp),tier,False))
            out[fp]=JS(add_to(j(wear,fp),tier,True))
        assert len(geometry)==6
        out[GEOJSON]=JS({"format_version":"1.12.0","minecraft:geometry":geometry})
        out[RCJSON]=JS({"format_version":"1.10.0","render_controllers":controllers()})
        meta=j(wear,"manifest.json")
        for m in [meta["header"],*meta["modules"]]:m["version"]=[1,0,10]
        out["manifest.json"]=JS(meta)
        assert route(None,-1,-1)=={"full"}
        assert route(None,0,-1)=={"fixed","main_dyed","trim"}
        assert route(None,-1,0x123456)=={"fixed","main","trim_dyed"}
        assert route(None,0xffffff,0x00ff00)=={"fixed","main_dyed","trim_dyed"}
        with zipfile.ZipFile(OUT8/"DogBackpacks.mcpack","w") as f:
            for n,data in sorted(out.items()):
                info=zipfile.ZipInfo(n,(2026,12,26,0,0,0));info.compress_type=zipfile.ZIP_DEFLATED
                f.writestr(info,data)
        (OUT8/"pack.sha256").write_text(HASH((OUT8/"DogBackpacks.mcpack").read_bytes()),encoding="ascii")
        (OUT8/"craftengine.cedata").write_bytes(old)
        print("PASS six tier exact ground/worn atlas match, 41 cubes, 195 exact source faces; full fallback and four RGB-route states. Not a client-pixel proof.")

if __name__=="__main__":build()
