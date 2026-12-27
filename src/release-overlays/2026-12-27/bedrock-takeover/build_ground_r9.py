"""Proof pack for independent fixed ground model carrying two RGBs.
Uses only DogBackpacks identifiers, no CE definition/renderer overlays for ground."""
from build_visual_r8w import *

OUT9 = Path(__file__).resolve().parents[1]/"out"/"ground-r9"
GROUNDRC="controller.render.dogbackpacks.ground_r9."
GROUNDGE="geometry.dogbackpacks.ground_r9."
PROP_M="q.property('dogbackpacks:ground_main_r9')"
PROP_T="q.property('dogbackpacks:ground_trim_r9')"
PROP_TIER="q.property('dogbackpacks:ground_tier_r9')"
PROP_H="q.property('dogbackpacks:ground_heading_r9')"
PROP_YAW="q.property('dogbackpacks:ground_yaw_r9')"

def ground_geom(g,w,code):
    geo=copy.deepcopy(g)
    geo["description"].update(identifier=GROUNDGE+code,visible_bounds_width=3,visible_bounds_height=3,visible_bounds_offset=[0,0,0])
    cubes=copy.deepcopy(w["bones"][-1]["cubes"])
    for cu in cubes:
        cu["origin"]=[round(cu["origin"][0]/.8,5),round((cu["origin"][1]-19.96)/.8,5),round((cu["origin"][2]-5.95)/.8,5)]
        cu["size"]=[round(v/.8,5) for v in cu["size"]]
        if "pivot" in cu:
            p=cu["pivot"]
            cu["pivot"]=[round(p[0]/.8,5),round((p[1]-19.96)/.8,5),round((p[2]-5.95)/.8,5)]
    geo["bones"]=[{"name":"yaw","pivot":[0,0,0],"cubes":cubes}]
    return geo

def main():
    OUT9.mkdir(parents=True,exist_ok=True)
    with zipfile.ZipFile(OLD) as ce,zipfile.ZipFile(io.BytesIO(ce.read("client.mcpack"))) as base,\
         zipfile.ZipFile(JAVA) as java,zipfile.ZipFile(OUT8/"DogBackpacks.mcpack") as wear:
        out={n:wear.read(n) for n in wear.namelist()}
        meta=j(wear,"manifest.json")
        for m in [meta["header"],*meta["modules"]]:m["version"]=[1,0,11]
        out["manifest.json"]=JS(meta)
        geos=[]
        for angle,aid,suffix in (("straight","s86",""),("diagonal","s1347","_diagonal")):
            a=nth(base,"geometry.item_display."+aid+"l0")
            for t in T:
                src=f"assets/dogbackpacks/models/item/ground_original/{t}{suffix}"
                groups=shape(a,j(java,src+".json"),j(java,src+"_dye_3.json"))
                authored=[ground_geom(a,x,f"{angle}_{x['description']['identifier'].split('.')[-1]}") for x in groups]
                if t==T[0]:geos.extend(authored)
                else:assert geos[-6:]==authored
        assert len(geos)==12 and len({x["description"]["identifier"] for x in geos})==12
        rc={}
        tex={t:f"textures/dbp/wear_r8/{t}" for t in T}
        geometry={g["description"]["identifier"].rsplit(".",1)[-1]:g["description"]["identifier"] for g in geos}
        active=f"(({PROP_M} >= 0) || ({PROP_T} >= 0))"
        conds={"full":f"!{active}","fixed":active,
               "main":f"{active} && ({PROP_M} < 0)","main_dyed":f"({PROP_M} >= 0)",
               "trim":f"{active} && ({PROP_T} < 0)","trim_dyed":f"({PROP_T} >= 0)"}
        conditional=[]
        for lane,rule in conds.items():
            dyed=lane.endswith("_dyed")
            ch=GROUNDRC+lane
            geo=f"array.ground_mesh[math.floor({PROP_H}/4)]"
            const=["Geometry.straight_"+lane,"Geometry.diagonal_"+lane]
            rc[ch]={
                "arrays":{"geometries":{"array.ground_mesh":const},"textures":{"array.ground_tiers":["Texture."+t for t in T]}},
                "geometry":geo,"materials":[{"*":"Material.dye" if dyed else "Material.default"}],
                "textures":[f"array.ground_tiers[math.clamp({PROP_TIER}-1,0,5)]"],
            }
            if dyed:
                rc[ch]["color"]=color(PROP_M if lane.startswith("main") else PROP_T)
            conditional.append({ch:f"({PROP_TIER} > 0) && ({rule})"})
        out["models/entity/dbp/ground_r9.geo.json"]=JS({"format_version":"1.12.0","minecraft:geometry":geos})
        out["render_controllers/dbp/ground_r9.json"]=JS({"format_version":"1.10.0","render_controllers":rc})
        out["entity/dbp_ground_r9.entity.json"]=JS({"format_version":"1.10.0","minecraft:client_entity":{
            "description":{"identifier":"dogbackpacks:ground_r9","materials":{"default":"entity_alphatest","dye":"ce_hand_dyed"},
                           "textures":tex,"geometry":geometry,"render_controllers":conditional,
                           "animations":{"yaw":"animation.dogbackpacks.ground_r9.yaw"},"scripts":{"animate":["yaw"]}}}})
        out["animations/dbp/ground_r9.animation.json"]=JS({"format_version":"1.8.0","animations":{
            "animation.dogbackpacks.ground_r9.yaw":{"loop":True,"bones":{"yaw":{"rotation":[0,PROP_YAW,0]}}}}})
        assert set(base.namelist())&set(out)-{"manifest.json"}=={f"attachables/ce/dogbackpacks/bedrock_wear/{t}.attachable.json" for t in T}
        with zipfile.ZipFile(OUT9/"DogBackpacks.mcpack","w") as f:
            for n,data in sorted(out.items()):
                zz=zipfile.ZipInfo(n,(2026,12,26,0,0,0));zz.compress_type=zipfile.ZIP_DEFLATED
                f.writestr(zz,data)
        (OUT9/"pack.sha256").write_text(HASH((OUT9/"DogBackpacks.mcpack").read_bytes()),encoding="ascii")
        (OUT9/"craftengine.cedata").write_bytes(OLD.read_bytes())
        print("PASS twelve exact independent ground geometry lanes (straight/diagonal), body/trim RGB selectors, untouched vanilla/CE display entities and compiler output.")

if __name__=="__main__":main()
