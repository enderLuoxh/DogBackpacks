import copy,hashlib,io,json,re,sys,zipfile
from pathlib import Path
oldce,oldpack,probe,out=map(Path,sys.argv[1:5])
def digest(b):return hashlib.sha256(b).hexdigest().upper()
def js(o):return json.dumps(o,separators=(',',':'),ensure_ascii=False).encode("utf8")
def put(z,n,data):z.writestr(n,data)
def get(z,n):return json.loads(z.read(n))
fixed={"leather","copper","iron","gold","diamond","netherite"}
key="craftengine/items.json"
files={}
for line in (probe/"mask-shape-fixture.log").read_text(encoding="utf-8-sig").splitlines():
    if m:=re.fullmatch(r"PASS (\w+) exact current outline 2575; original fixed trim pixels 877; dyeable body pixels 1698(?:; stock body default multiplication mismatch \d+)? -> ([0-9a-f]+\.png) / ([0-9a-f]+\.tga)",line):
        files[m[1]]=(m[2],m[3])
assert set(files)==fixed,files.keys()
assert digest(oldce.read_bytes())=="5A464C222C38423D723B1A8BB2CD2621DFB6BFEEA68D0F1EC87D6E2AC6310E31"
with zipfile.ZipFile(oldce) as ce,zipfile.ZipFile(oldpack) as own,zipfile.ZipFile(io.BytesIO(ce.read("client.mcpack"))) as base:
    assert digest(ce.read("client.mcpack"))=="D2127B919E6B144B13905406C1232C401329AAA1AD919054C0649B076C75FE10"
    original=get(ce,key); new=copy.deepcopy(original)
    authored_icons={}
    icon_files={}
    for tier in sorted(fixed):
        icon=f"dbp:bag_main_{tier}"
        mask=f"dbp:bag_main_{tier}_dyed"
        png,tga=(probe/"rendered-fixture"/"textures"/"ce"/"shared"/f for f in files[tier])
        pp=f"textures/dbp_gui/{tier}_base.png"
        tp=f"textures/dbp_gui/{tier}_dyed.tga"
        icon_files[pp]=png.read_bytes();icon_files[tp]=tga.read_bytes()
        authored_icons[icon]={"textures":pp.removesuffix(".png")}
        authored_icons[mask]={"textures":tp}
        wanted=[x for x in new["entries"] if x.get("model")==f"dogbackpacks:backpack/{tier}"]
        assert len(wanted)==1
        e=wanted[0]
        vs=[v for v in e["variants"] if "world_view" not in v]
        assert len(vs)==1
        v=vs[0]
        r=v["resources"]
        assert r=={"display_block":f"ce/dogbackpacks/bedrock_wear/{tier}","generated":True}
        assert e["components"]["minecraft:equippable"]["slot"]=="chest" and e["components"]["minecraft:max_stack_size"]==1
        r.update(icon=icon,dyed_icon=mask,dye_color=13394234,tint_sources={"gui":0})
    changes=0
    for x,y in zip(original["entries"],new["entries"],strict=True):
        if x==y:continue
        y=copy.deepcopy(y)
        v=next(v for v in y["variants"] if "world_view" not in v)
        assert y["model"].split("/")[-1] in fixed and y["model"].startswith("dogbackpacks:backpack/")
        for k in ["icon","dyed_icon","dye_color","tint_sources"]:del v["resources"][k]
        assert x==y,"all gameplay, 3D, held, shelf and ItemData identity fields must remain unmodified"
        changes+=1
    assert changes==6
    with zipfile.ZipFile(out/"craftengine.cedata","w",zipfile.ZIP_DEFLATED) as dest:
        for info in ce.infolist():
            put(dest,copy.copy(info),js(new) if info.filename==key else ce.read(info))
    with zipfile.ZipFile(out/"craftengine.cedata") as proof:
        assert set(proof.namelist())==set(ce.namelist())
        assert all(proof.read(n)==ce.read(n) for n in ce.namelist() if n!=key)
        assert get(proof,key)==new
    ownm=get(own,"manifest.json")
    for m in [ownm["header"],*ownm["modules"]]:
        assert m["version"]==[1,0,5]
        m["version"]=[1,0,7]
    catalog="textures/item_texture.json"
    assert catalog not in own.namelist()
    assert not (authored_icons.keys() & get(base,catalog)["texture_data"].keys())
    assert not (icon_files.keys() & (set(own.namelist())|set(base.namelist())))
    with zipfile.ZipFile(out/"DogBackpacks.mcpack","w",zipfile.ZIP_DEFLATED) as dest:
        for info in own.infolist():
            put(dest,copy.copy(info),js(ownm) if info.filename=="manifest.json" else own.read(info))
        put(dest,catalog,js({"resource_pack_name":"dogbackpacks","texture_name":"atlas.items","texture_data":authored_icons}))
        for n,b in icon_files.items():put(dest,n,b)
    with zipfile.ZipFile(out/"DogBackpacks.mcpack") as proof:
        assert set(proof.namelist())-set(own.namelist())==set(icon_files)|{catalog}
        assert all(proof.read(n)==own.read(n) for n in own.namelist() if n!="manifest.json")
        assert get(proof,catalog)["texture_data"]==authored_icons
        assert max(map(len,proof.namelist()))<80
    (out/"pack.sha256").write_text(digest((out/"DogBackpacks.mcpack").read_bytes()),encoding="ascii")
    print("READY FOR LOCAL VISUAL ACCEPTANCE ONLY: 6 scoped GUI selectors use actual CMD[0] and genuine protected-edge masks")
    print("CEDATA only payload changed: craftengine/items.json (six ordinary visual resources only), SHA",digest((out/"craftengine.cedata").read_bytes()))
    print("Original client.mcpack unchanged D2127B91..., original geometry/models/held/ground/display_block variants unchanged; two files form the candidate.")
