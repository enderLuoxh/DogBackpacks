"""Known-3D registry + one complete ordinary/fused chest model. Offline candidate only."""
import collections
import copy
import hashlib
import io
import json
from pathlib import Path
import zipfile
from PIL import Image

ROOT = Path(r"D:\project\DogBackpacks-OfficialOnly-Astra62-20261226")
R5 = ROOT / "wear-ce26121-20261226" / "wear-plus-gui-main-r5"
OLD = R5 / "before-local-r5-20261226161558517" / "old-craftengine.cedata"
JAVA = ROOT / "ground-ce26121-20261226" / "DogBackpacks-CE26121-GUI-plus-ground-Java-test.zip"
OUT = Path(__file__).resolve().parents[1] / "out" / "visual-r7"
T = ("leather","copper","iron","gold","diamond","netherite")
OFFICIAL_CE = "5A464C222C38423D723B1A8BB2CD2621DFB6BFEEA68D0F1EC87D6E2AC6310E31"
CLIENT = "D2127B919E6B144B13905406C1232C401329AAA1AD919054C0649B076C75FE10"
CH = "controller.render.dogbackpacks.full_chest_r7"
CHEST = "(!context.is_first_person && context.item_slot != 'main_hand' && context.item_slot != 'off_hand' && context.item_slot != 'head' && context.item_slot != 'legs' && context.item_slot != 'feet')"
RGB = ["r","g","b","a"]
ITEMS = "craftengine/items.json"
FULL_GEOMETRY = "models/entity/dbp/full_r7.geo.json"
FULL_CONTROLLER = "render_controllers/dbp/full_r7.json"
HASH = lambda b: hashlib.sha256(b).hexdigest().upper()
JS = lambda obj: json.dumps(obj, ensure_ascii=True,separators=(",",":")).encode()
def j(z, n):
    return json.loads(z.read(n))

def canonical_cube(c):
    return tuple(tuple(c.get(k, ())) for k in ("origin","size","pivot","rotation"))

def png(im):
    b = io.BytesIO()
    im.save(b, format="PNG")
    return b.getvalue()

def stitch_layer(atlas, img, x, y):
    # UV scale in authored geometry is 16 units, irrespective of PNG density.
    # Copy the six-cell sample authoring unchanged at the exact same normalized pixels.
    src = img.convert("RGBA").resize((256,256),Image.Resampling.NEAREST)
    atlas.paste(src,(x,y))
    # Bleed opaque border pixels into padding without changing any sampled area.
    for src_box,target_box in [
            ((0,0,1,256),(x-1,y)),
            ((255,0,256,256),(x+256,y)),
            ((0,0,256,1),(x,y-1)),
            ((0,255,256,256),(x,y+256))]:
        atlas.paste(src.crop(src_box),target_box)

def full_geo(z, src, tier, expected):
    tile_x=(16,352,688); tile_y=16
    texture=Image.new("RGBA",(1024,512))
    groups = ("layer0_default","layer1","layer2")
    old = [src[f"geometry.dogbackpacks.native138_{tier}_{i}"] for i in range(3)]
    assert all(o["description"]["texture_width"]==16 and o["description"]["texture_height"]==16 for o in old)
    orig = copy.deepcopy(old[0])
    orig["description"].update(identifier="geometry.dogbackpacks.full_r7_"+tier,texture_width=64,texture_height=32)
    bone=orig["bones"][-1]
    bone["name"]="dbp_chest_full"
    assert bone["parent"]=="body" and bone["pivot"][0]==0
    cubes={}
    masks=collections.Counter()
    for i,(o,group) in enumerate(zip(old,groups,strict=True)):
        original_bone=o["bones"][-1]
        assert original_bone["parent"]=="body" and original_bone["pivot"]==bone["pivot"]
        f=z.read(f"textures/dbp_body/{tier}/{group}.png")
        tile=Image.open(io.BytesIO(f)).convert("RGBA")
        assert tile.width in (32,256) and tile.height==tile.width
        stitch_layer(texture,tile,tile_x[i],tile_y)
        du,dv=tile_x[i]/16,tile_y/16
        for c in original_bone["cubes"]:
            key=canonical_cube(c)
            copy_c=cubes.setdefault(key,{**c,"uv":{}})
            for face,data in c["uv"].items():
                assert face not in copy_c["uv"], (tier,i,key,face)
                u,v=data["uv"]; w,h=data["uv_size"]
                assert -0.0001<=min(u,u+w) and max(u,u+w)<=16.0001
                assert -0.0001<=min(v,v+h) and max(v,v+h)<=16.0001
                copy_c["uv"][face]={**data, "uv":[u+du,v+dv]}
                masks[i]+=1
                # Check min/max axis and every center sample still fits the same source tile.
                sample_u=u+w/2;sample_v=v+h/2
                px=min(tile.width-1,max(0,int(tile.width*sample_u/16)))
                py=min(tile.height-1,max(0,int(tile.height*sample_v/16)))
                qx=tile_x[i]+min(255,max(0,int(16*sample_u)))
                qy=tile_y+min(255,max(0,int(16*sample_v)))
                assert tile.getpixel((px,py))==texture.getpixel((qx,qy)),(tier,i,key,face)
    bone["cubes"]=list(cubes.values())
    assert (len(cubes),sum(masks.values()))==expected==(41,195)
    assert all(masks[i] for i in range(3))
    print(tier,"41 united volumes, 195 tested face UVs, centered body bone, layers:",list(masks.values()))
    return orig,png(texture)

def main():
    OUT.mkdir(parents=True,exist_ok=True)
    old=OLD.read_bytes()
    assert HASH(old)==OFFICIAL_CE
    with zipfile.ZipFile(io.BytesIO(old)) as ce,zipfile.ZipFile(R5/"craftengine.cedata") as current,\
         zipfile.ZipFile(R5/"DogBackpacks.mcpack") as own,zipfile.ZipFile(JAVA) as java:
        official_client=ce.read("client.mcpack")
        assert HASH(official_client)==CLIENT==ce.read("craftengine/client.sha256").decode().strip().upper()
        assert ce.namelist()==current.namelist()
        assert all(ce.read(n)==current.read(n) for n in ce.namelist() if n!=ITEMS)
        original=j(ce,ITEMS); changed=j(current,ITEMS); diff=0
        for x,y in zip(original["entries"],changed["entries"],strict=True):
            if x==y: continue
            t=x["model"].split("/")[-1]
            assert t in T and x["model"]==f"dogbackpacks:backpack/{t}"
            assert x["components"]["minecraft:equippable"]["slot"]=="chest"
            assert x["components"]["minecraft:max_stack_size"]==1
            rebound=copy.deepcopy(y)
            res=next(v for v in rebound["variants"] if "world_view" not in v)["resources"]
            assert res.pop("dye_color")==13394234
            for k in ("icon","dyed_icon","tint_sources"):del res[k]
            assert rebound==x and res=={"display_block":f"ce/dogbackpacks/bedrock_wear/{t}","generated":True}
            diff+=1
        assert diff==6
        (OUT/"craftengine.cedata").write_bytes(old)
        print("Restored exact real-3D CEDATA",HASH(old),"six fixed model paths, no dye icon override.")
        base=zipfile.ZipFile(io.BytesIO(official_client))
        src={d["description"]["identifier"]:d for d in j(own,"models/entity/dbp/native138.geo.json")["minecraft:geometry"]}
        f={
          n:own.read(n) for n in own.namelist()
          if not n.startswith(("textures/dbp_body/","textures/dbp_gui/","textures/dbp/native140_"))
          and n not in ("render_controllers/dbp/ordinary26121.json","render_controllers/dbp/fused142.json",
                        "models/entity/dbp/native138.geo.json","textures/item_texture.json")
        }
        manifest=j(own,"manifest.json")
        for m in [manifest["header"],*manifest["modules"]]:m["version"]=[1,0,8]
        f["manifest.json"]=JS(manifest)
        new_geos=[]
        for t in T:
            java_model=j(java,f"assets/dogbackpacks/models/item/backpack/{t}.json")
            expected=(len(java_model["elements"]),sum(len(e["faces"]) for e in java_model["elements"]))
            g,tex=full_geo(own,src,t,expected)
            f[f"textures/dbp/full_r7/{t}.png"]=tex
            new_geos.append(g)
            cp=f"attachables/ce/dogbackpacks/bedrock_wear/{t}.attachable.json"
            def fill(d):
                for j in ("textures","geometry","materials"):
                    d[j]={k:v for k,v in d[j].items() if not k.startswith("dbp142_")}
                d["textures"]["dbp_complete"]="textures/dbp/full_r7/"+t
                d["geometry"]["dbp_complete"]="geometry.dogbackpacks.full_r7_"+t
                d["materials"]["dbp_complete"]="entity_alphatest"
            obj=j(own,cp)
            d=obj["minecraft:attachable"]["description"]
            stock=j(base,cp)["minecraft:attachable"]["description"]
            assert d["render_controllers"][:4]==stock["render_controllers"][:4]
            fill(d)
            allowed_owners="query.is_owner_identifier_any('minecraft:player', 'minecraft:armor_stand')"
            chest=stock["render_controllers"][4]
            d["render_controllers"]=stock["render_controllers"][:4]+[
                {k:v+" && !"+allowed_owners for k,v in chest.items()},
                {CH:CHEST+" && "+allowed_owners},
            ]
            assert d["animations"]==stock["animations"] and d["scripts"]==stock["scripts"]
            f[cp]=JS(obj)
            fp=f"attachables/{'golden' if t=='gold' else t}_chestplate.player.json"
            obj=j(own,fp)
            d=obj["minecraft:attachable"]["description"]
            fill(d)
            tier=T.index(t)+1
            prop="context.owning_entity->query.property('dogbackpacks:fused_tier142')"
            old_armor=d["render_controllers"][0]
            assert old_armor=="controller.render.armor.player"
            d["render_controllers"]=[old_armor,{CH:f"{CHEST} && (({prop}) == {tier})"}]
            f[fp]=JS(obj)
        f[FULL_GEOMETRY]=JS({"format_version":"1.12.0","minecraft:geometry":new_geos})
        f[FULL_CONTROLLER]=JS({"format_version":"1.10.0","render_controllers":{CH:{
            "geometry":"Geometry.dbp_complete","materials":[{"*":"Material.dbp_complete"}],
            "textures":["Texture.dbp_complete"]}}})
        with zipfile.ZipFile(OUT/"DogBackpacks.mcpack","w",compression=zipfile.ZIP_DEFLATED) as final:
            for n,data in sorted(f.items()):
                info=zipfile.ZipInfo(n,(2026,12,26,0,0,0))
                info.compress_type=zipfile.ZIP_DEFLATED
                final.writestr(info,data)
        with zipfile.ZipFile(OUT/"DogBackpacks.mcpack") as final:
            assert final.testzip() is None and set(final.namelist())==set(f)
            conflicts=set(base.namelist())&set(f)-{"manifest.json"}
            assert conflicts=={f"attachables/ce/dogbackpacks/bedrock_wear/{t}.attachable.json" for t in T}
        (OUT/"pack.sha256").write_text(HASH((OUT/"DogBackpacks.mcpack").read_bytes()),encoding='ascii')
        print("PASS: complete static default-color chest model (not an RGB or client-pixel proof); official four hand bindings and Java package untouched.")

if __name__=="__main__":main()
