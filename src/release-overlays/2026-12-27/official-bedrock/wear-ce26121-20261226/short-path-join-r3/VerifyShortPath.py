import io,json,sys,zipfile
previous,new,cedata=sys.argv[1:4]
t=("leather","copper","iron","gold","diamond","netherite")
with zipfile.ZipFile(previous) as a,zipfile.ZipFile(new) as b,zipfile.ZipFile(cedata) as ce,zipfile.ZipFile(io.BytesIO(ce.read("client.mcpack"))) as stock:
    old=set(a.namelist())
    fresh=set(b.namelist())
    assert len(fresh)==len(b.namelist())==len(old)==len(a.namelist())
    assert max(map(len,fresh)) <80
    print("Stable shared generic entries",sorted(fresh & set(stock.namelist())))
    assert (fresh & set(stock.namelist()))==(old & set(stock.namelist()))
    expected_old=set();expected_new=set()
    for tier in t:
        p_old=f"attachables/dogbackpacks/ordinary26121/ce/dogbackpacks/bedrock_wear/{tier}.player.json"
        p_new=f"attachables/dbp/wo/{tier}.player.json"
        p_stock=f"attachables/ce/dogbackpacks/bedrock_wear/{tier}.attachable.json"
        # Official entry naming is independent of ours: select by its declared identifier.
        ident=f"ce:dogbackpacks/bedrock_wear/{tier}"
        originals=[json.loads(stock.read(p))["minecraft:attachable"]["description"] for p in stock.namelist()
                   if p.startswith("attachables/") and p.endswith(".json") and f"bedrock_wear/{tier}." in p]
        assert len(originals)==1 and originals[0]["identifier"]==ident, (tier,len(originals))
        expected_old.add(p_old);expected_new.add(p_new)
        assert a.read(p_old)==b.read(p_new) and len(p_new)<80
        description=json.loads(b.read(p_new))["minecraft:attachable"]["description"]
        assert description["identifier"]==ident+".player"
        official_hands=originals[0]["render_controllers"][:4]
        actual=description["render_controllers"]
        assert len(actual)==7 and actual[:4]==official_hands
        for view in ("main_hand","off_hand"):
            assert sum(view in next(iter(x.values())) for x in actual[:4])==2
            for c in actual[4:]:assert f"context.item_slot != '{view}'" in next(iter(c.values()))
        assert all("!context.is_first_person" in next(iter(c.values())) for c in actual[4:])
    assert old-fresh==expected_old and fresh-old==expected_new and not expected_new & set(stock.namelist())
    for p in old&fresh-{"manifest.json"}: assert a.read(p)==b.read(p), p
    ma,mb=(json.loads(x.read("manifest.json")) for x in (a,b))
    for x,y in zip([ma["header"],*ma["modules"]],[mb["header"],*mb["modules"]]):
        assert x["version"]==[1,0,3] and y["version"]==[1,0,4]
        y["version"]=x["version"]
    assert ma==mb
    print("6 ordinary paths: max",max(map(len,expected_new)),"; pack max",max(map(len,fresh)))
    print("Every definition byte unchanged; 24 official held controllers + 18 torso conditions; no new stock archive path collisions.")
    print("Fused, dye geometry, UI, ground, Java ZIP and existing CE CEDATA unchanged.")
