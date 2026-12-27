import copy,io,json,re,sys,zipfile,hashlib
from pathlib import Path
T=("leather","copper","iron","gold","diamond","netherite")
CTRL="render_controllers/dbp/ordinary26121.json"
own_path,ce_path,out=map(Path,sys.argv[1:4])
with zipfile.ZipFile(ce_path) as ce, zipfile.ZipFile(io.BytesIO(ce.read("client.mcpack"))) as base,zipfile.ZipFile(own_path) as own:
    def read(z,n):return json.loads(z.read(n))
    aliases={f"attachables/dbp/wo/{t}.player.json" for t in T}
    original_files=set(own.namelist())
    assert aliases <= original_files and CTRL in original_files
    asset_path=next(n for n in base.namelist() if n.endswith("dogbackpacks/bedrock_wear_anchor/humanoid_undyed.png"))
    assert base.read(asset_path).startswith(b"\x89PNG\r\n\x1a\n")
    manifests={k:read(own,"manifest.json") for k in ("known-visible-fallback","canonical-native")}
    stable_removals=aliases|{CTRL}
    overlays={}
    old_ctrl=read(own,CTRL)["render_controllers"];controllers={}
    found=set()
    for tier in T:
        identifier=f"ce:dogbackpacks/bedrock_wear/{tier}"
        old_path=f"attachables/dbp/wo/{tier}.player.json"
        canonical=f"attachables/ce/dogbackpacks/bedrock_wear/{tier}.attachable.json"
        recipe=read(base,canonical)
        official=recipe["minecraft:attachable"]["description"]
        borrowed=read(own,old_path)["minecraft:attachable"]["description"]
        assert official["identifier"]==identifier and borrowed["identifier"]==identifier+".player"
        assert canonical not in original_files and len(canonical)<80
        assert not "item" in official
        assert len(official["render_controllers"])==5
        hand=official["render_controllers"][:4]
        assert hand==borrowed["render_controllers"][:4]
        chest_key,stock_chest=next(iter(official["render_controllers"][4].items()))
        assert chest_key.endswith(".ce_equipment_humanoid")
        assert stock_chest=="!(context.item_slot == 'main_hand' || context.item_slot == 'off_hand') && !query.is_owner_identifier_any('geyser:item_display', 'geyser:block_display')"
        assert official["textures"]["ce_equipment_humanoid"]+".png"==asset_path
        x=copy.deepcopy(official)
        # Direct canonical item attachment with the real CEDATA identifier. No .player fallback resolution.
        for group in ("materials","textures","geometry"):
            ext={k:v for k,v in borrowed[group].items() if k.startswith("dbp142_")}
            assert ext and not ext.keys() & official[group].keys()
            x[group].update(ext)
        chest="!context.is_first_person && query.is_owner_identifier_any('minecraft:player') && ("+stock_chest+")"
        chest+=" && context.item_slot != 'head' && context.item_slot != 'legs' && context.item_slot != 'feet'"
        assert "property(" not in chest and "owning_entity" not in chest
        # Preserve original safe transparent stock branch for nonplayers so no new renderer can appear there.
        x["render_controllers"]=copy.deepcopy(hand)+[{chest_key:stock_chest+" && !query.is_owner_identifier_any('minecraft:player')"}]
        for layer in range(3):
            name=f"controller.render.dogbackpacks.ordinary26121_{tier}_{layer}"
            x["render_controllers"].append({name:chest})
            c=copy.deepcopy(old_ctrl[name])
            prop="main_rgb140" if layer==0 else "trim_rgb140"
            original=f"(context.owning_entity->query.property('dogbackpacks:{prop}'))"
            # Missing properties selects authored untinted texture, default material and white multiplier, never invisible.
            safe=f"((context.owning_entity->query.has_property('dogbackpacks:{prop}')) ? {original} : -1.0)"
            controllers[name]=json.loads(json.dumps(c).replace(original,safe))
            if layer in (0,2):
                assert " : -1.0)" in controllers[name]["textures"][0] and "query.has_property" in controllers[name]["textures"][0]
            else:
                assert c==controllers[name]
        assert x["render_controllers"][:4]==hand
        assert x["scripts"]==official["scripts"] and x["animations"]==official["animations"]
        for key in ("materials","textures","geometry"):
            for name,value in official[key].items():assert x[key][name]==value
        overlays[canonical]={**recipe,"minecraft:attachable":{**recipe["minecraft:attachable"],"description":x}}
        found.add(identifier)
    assert len(found)==6
    assert len(controllers)==18
    overlays[CTRL]={"format_version":"1.10.0","render_controllers":controllers}
    ce_items=read(ce,"craftengine/items.json")["entries"]
    for tier in T:
        item=next(x for x in ce_items if x.get("model")=="dogbackpacks:backpack/"+tier)
        assert item["bedrock_identifier"] in found and item["components"]["minecraft:equippable"]["slot"]=="chest"
        variant=next(x for x in item["variants"] if "world_view" not in x)
        assert variant["resources"]["display_block"]=="ce/dogbackpacks/bedrock_wear/"+tier
    for mode in manifests:
        dest=out/mode
        dest.mkdir(parents=True,exist_ok=True)
        m=manifests[mode]
        # Monotonic release versions avoid silently loading a previous pack with the same UUID.
        version=5 if mode=="canonical-native" else 6
        for meta in [m["header"],*m["modules"]]:meta["version"]=[1,0,version]
        assert not (set(overlays)&set(base.namelist()))-{k for k in overlays if k.startswith("attachables/ce/dogbackpacks/bedrock_wear/")}
        with zipfile.ZipFile(dest/"DogBackpacks.mcpack","w",zipfile.ZIP_DEFLATED) as dst:
            immutable=original_files-stable_removals-{"manifest.json"}
            for n in sorted(immutable):dst.writestr(copy.copy(own.getinfo(n)),own.read(n))
            dst.writestr("manifest.json",json.dumps(m,ensure_ascii=True,separators=(",",":")))
            if mode=="canonical-native":
                for n,o in sorted(overlays.items()):dst.writestr(n,json.dumps(o,ensure_ascii=True,separators=(",",":")))
        with zipfile.ZipFile(dest/"DogBackpacks.mcpack") as after:
            assert all(own.read(n)==after.read(n) for n in immutable)
            assert not aliases & set(after.namelist())
            collisions=(set(after.namelist())&set(base.namelist()))-{"manifest.json"}
            assert collisions==({k for k in overlays if k.startswith("attachables/")} if mode=="canonical-native" else set())
        (dest/"pack.sha256").write_text(hashlib.sha256((dest/"DogBackpacks.mcpack").read_bytes()).hexdigest().upper(),encoding="ascii")
        print(mode,"property-independent chest" if mode=="canonical-native" else "existing Paper ItemDisplay only", "resource version",version,"base hands, ground, GUI and fused assets unchanged")
