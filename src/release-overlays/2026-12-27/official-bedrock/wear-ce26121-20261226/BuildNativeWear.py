import copy, io, json, re, sys, zipfile, struct, zlib
from pathlib import Path

TIERS=("leather","copper","iron","gold","diamond","netherite")
BASE=("leather","copper_ingot","iron_ingot","gold_ingot","diamond","netherite_ingot")
CHEST = "!context.is_first_person && context.item_slot != 'main_hand' && context.item_slot != 'off_hand' && context.item_slot != 'head' && context.item_slot != 'legs' && context.item_slot != 'feet'"
HAND_EXACT = re.compile(r"^\(?\s*context\.item_slot\s*==\s*'(main_hand|off_hand)'\s*\)?(?:\s*&&\s*[^|]+)?$")
OWN_CTRL='render_controllers/dbp/ordinary26121.json'

def data(z,p):
    return json.loads(z.read(p))

def attach(z):
    found={}
    for n in z.namelist():
        if n.startswith("attachables/") and n.endswith(".json"):
            d=data(z,n)["minecraft:attachable"]["description"]
            found.setdefault(d["identifier"],[]).append((n,d))
    return found

def transparent_png(blob):
    # Only true RGBA8, non-interlaced layers, no lossy substitutions.
    if blob[:8]!=b'\x89PNG\r\n\x1a\n':return False
    p=8;w=h=0;parts=[]
    while p+12<=len(blob):
        n=struct.unpack_from(">I",blob,p)[0]
        label=blob[p+4:p+8];chunk=blob[p+8:p+8+n]
        if len(chunk)!=n:return False
        if label==b"IHDR":
            w,h,bits,color,comp,flt,interlace=struct.unpack(">IIBBBBB",chunk)
            if not (0<w<=128 and 0<h<=128 and (bits,color,comp,flt,interlace)==(8,6,0,0,0)):return False
        if label==b"IDAT": parts.append(chunk)
        if label==b"IEND":break
        p+=12+n
    if not (w and h and parts):return False
    width=w*4
    raw=zlib.decompress(b"".join(parts))
    if len(raw)!=(width+1)*h:return False
    last=bytearray(width);p=0
    for y in range(h):
        ft=raw[p];p+=1
        if not (0<=ft<=4):return False
        row=bytearray(raw[p:p+width]);p+=width
        for i in range(width):
            left=row[i-4] if i>=4 else 0; up=last[i];diag=last[i-4] if i>=4 else 0
            if ft==1: row[i]=(row[i]+left)&255
            if ft==2: row[i]=(row[i]+up)&255
            if ft==3: row[i]=(row[i]+((left+up)//2))&255
            if ft==4:
                a=abs(up-diag);b=abs(left-diag);c=abs(left+up-2*diag)
                paeth=left if a<=b and a<=c else up if b<=c else diag
                row[i]=(row[i]+paeth)&255
        if any(row[3::4]):return False
        last=row
    return True

OFFICIAL_FIRST_SECOND={re.sub(r"[()\s]","",f"({'!' if third else ''}context.is_first_person && context.item_slot == '{hand}_hand') && (1)")
  for third in (False,True) for hand in ('main','off')}

def select_hands(base,d):
    selected=[]; accepted=set()
    for rule in d.get("render_controllers") or []:
        if not isinstance(rule,dict) or len(rule)!=1:return None
        name,condition=next(iter(rule.items()))
        norm=re.sub(r"[()\s]","",condition)
        if norm in OFFICIAL_FIRST_SECOND:
            selected.append(rule);accepted.add(norm)
        elif HAND_EXACT.fullmatch(condition):
            selected.append(rule)
        elif name.endswith(".ce_equipment_humanoid") and d.get("textures",{}).get("ce_equipment_humanoid")=="textures/ce/equipment/dogbackpacks/bedrock_wear_anchor/humanoid_undyed":
            # Official dummy chest layer must have no visible pixels. Only our player-specific clone
            # stops using it; the original CE generic attachment is never edited.
            try:
                if not transparent_png(base.read(d["textures"]["ce_equipment_humanoid"]+".png")):return None
            except (KeyError,ValueError,zlib.error,struct.error):return None
        else:return None
    if accepted and accepted!=OFFICIAL_FIRST_SECOND:return None
    return selected or None


def require(ok,msg):
    if not ok: raise SystemExit(msg)

ce_file, own_pack, out_file = map(Path,sys.argv[1:4])
fixture=(sys.argv[4:]==["--author-visual-fixture"] and ce_file.name.endswith(".fixture.cedata") and out_file.name.endswith(".fixture.mcpack"))
require(not sys.argv[4:] or fixture,"only a local fixture can omit whole-server resource assertions")
with zipfile.ZipFile(ce_file) as ce, zipfile.ZipFile(own_pack) as own, zipfile.ZipFile(io.BytesIO(ce.read("client.mcpack"))) as base:
    a=attach(base)
    mine=attach(own)
    items=data(ce,"craftengine/items.json")["entries"]
    if not fixture: blocks=data(ce,"craftengine/blocks.json")["entries"]
    if not fixture: require(sum(i.get("model","").startswith("dogbackpacks:ground_original/") for i in items)==12,"must preserve all official ground models")
    if not fixture: require(data(ce,"craftengine/fonts.json")["gui_images"].get("dogbackpacks:gui",{}).keys() and len(data(ce,"craftengine/fonts.json")["gui_images"]["dogbackpacks:gui"])==718,"warm UI missing")
    body=data(own,"models/entity/dbp/native138.geo.json")["minecraft:geometry"]
    body_by_name={x["description"]["identifier"]:x for x in body}
    fused=data(own,"render_controllers/dbp/fused142.json")["render_controllers"]
    fixtures, ctrls={}, {}
    for index,(tier,base_item) in enumerate(zip(TIERS,BASE),1):
        model="dogbackpacks:backpack/"+tier
        rows=[i for i in items if i.get("model")==model and i.get("item_type")=="minecraft:"+base_item]
        require(len(rows)==1,"ordinary registration must be unique: "+tier)
        row=rows[0]
        eq=row.get("components",{}).get("minecraft:equippable",{})
        require(eq.get("slot")=="chest" and row["components"].get("minecraft:max_stack_size")==1,"wearable generation failed: "+tier)
        variants=[v["bedrock_identifier"] for v in row.get("variants",[]) if not v.get("world_view")]
        require(variants and len(set(variants))==len(variants),"missing ordinary aliases: "+tier)
        # Current fusion is not changed. Verify the own item body closure to reuse, not a fresh guessed offset.
        mat="golden" if tier=="gold" else tier
        plate_id=f"minecraft:{mat}_chestplate.player"
        own_fusion=mine[plate_id][0][1]
        require(all(k in own_fusion for k in ("materials","textures","geometry")),"current fused definition is incomplete")
        for l in range(3):
            geom=f"geometry.dogbackpacks.native138_{tier}_{l}"
            bone=next(b for b in body_by_name[geom]["bones"] if b["name"]=="dbp_chest_"+str(l))
            require(bone["parent"]=="body" and abs(bone["pivot"][0])<0.001,"existing author model is not torso centered "+tier)
        for identifier in variants:
            # Only clone proven CE hand-only attachables. A display-block-only model cannot be patched
            # by silently changing its hand model: stop and ask for an additional representation.
            pool=a.get(identifier,[])+a.get(identifier+".player",[])
            require(len(pool)==1,"cannot prove unique hand attachable for "+identifier)
            path, original=pool[0]
            hands=select_hands(base,original)
            require(hands,"hand-only CE draw conditions not proven for "+identifier)
            if path in own.namelist(): raise SystemExit("reserved existing extension path "+path)
            desc=copy.deepcopy(original)
            desc["render_controllers"]=copy.deepcopy(hands)
            # A separate player attachable for the same actual item; no overriding generic CE entry.
            desc["identifier"]=identifier+".player"
            desc["item"]={identifier:"query.owner_identifier == 'minecraft:player'"}
            for group in ("materials","textures","geometry"):
                if group not in desc: desc[group]={}
                for key,value in own_fusion[group].items():
                    if key.startswith("dbp142_"): desc[group][key]=value
            mode="(context.owning_entity->query.has_property('dogbackpacks:native_worn140'))"
            mode+=" && ((context.owning_entity->query.property('dogbackpacks:native_worn140')) == "+str(index)+")"
            mode+=" && (context.owning_entity->query.has_property('dogbackpacks:main_rgb140')) && (context.owning_entity->query.has_property('dogbackpacks:trim_rgb140'))"
            for l in range(3):
                old=f"controller.render.dogbackpacks.fused142_{tier}_{l}"
                new=f"controller.render.dogbackpacks.ordinary26121_{tier}_{l}"
                rule=json.dumps(fused[old],ensure_ascii=False).replace("fused_main_rgb142","main_rgb140").replace("fused_trim_rgb142","trim_rgb140")
                ctrls[new]=json.loads(rule)
                desc["render_controllers"].append({new:"("+CHEST+") && "+mode})
            require(desc["render_controllers"][:len(hands)]==hands,"changed hands: "+identifier)
            candidate_path=path if original["identifier"]==identifier+".player" else "attachables/dogbackpacks/ordinary26121/"+identifier.replace(':','/')+".player.json"
            require(candidate_path not in fixtures,"duplicate item target "+identifier)
            # One active .player mapping only. An official existing .player stays same path with only native guarded additions.
            fixtures[candidate_path]={"format_version":"1.10.0","minecraft:attachable":{"description":desc}}
            print("native wear reviewed",tier,identifier,"target",candidate_path)
    manifest=data(own,"manifest.json")
    for key in [manifest["header"], *manifest["modules"]]: key["version"]=[1,0,3]
    require(OWN_CTRL not in base.namelist() and OWN_CTRL not in own.namelist(),"render controller path collision")
    fixtures[OWN_CTRL]={"format_version":"1.10.0","render_controllers":ctrls}
    fixtures["manifest.json"]=manifest
    with zipfile.ZipFile(out_file,"w",zipfile.ZIP_DEFLATED) as new:
      for info in own.infolist():
        if info.filename not in fixtures:
          new.writestr(info,own.read(info))
      for path,json_obj in fixtures.items():
        new.writestr(path,json.dumps(json_obj,ensure_ascii=False,separators=(',',':')))
    print("Review candidate graph only; live self/viewer orientation and fallback not proven.")
