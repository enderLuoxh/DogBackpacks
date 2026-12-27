import sys, pathlib, zipfile, json
base, jar, live, before, pkg = map(pathlib.Path, sys.argv[1:6])
r=pkg/'ce-input'/'plugins'/'CraftEngine'/'resources'/'dogbackpacks'/'resourcepack'
paths={p.relative_to(r).as_posix():p for p in r.rglob('*') if p.is_file()}
assert len(paths)==66, len(paths)
added=pkg/'DogBackpacks-CE26121-GUI-plus-ground-Java-test.zip'
with zipfile.ZipFile(base) as old, zipfile.ZipFile(added,'w',compression=zipfile.ZIP_DEFLATED,compresslevel=5) as new:
  assert not set(paths).intersection(old.namelist())
  assert len(old.namelist())==len(set(old.namelist()))
  for f in old.infolist(): new.writestr(f,old.read(f))
  for name,p in sorted(paths.items()): new.writestr(name,p.read_bytes())
with zipfile.ZipFile(base) as old,zipfile.ZipFile(added) as z:
  assert all(z.getinfo(e.filename).CRC==e.CRC for e in old.infolist())
  for name,p in paths.items():
    if '/items/' not in name: continue
    data=json.loads(p.read_bytes())
    def check(node):
      if isinstance(node,dict):
        for k,v in node.items():
          if k=='model' and isinstance(v,str):
            ns,tar=v.split(':',1)
            model=f'assets/{ns}/models/{tar}.json'
            entry=json.loads(z.read(model))
            for texture in entry.get('textures',{}).values():
              if texture.startswith('#'): continue
              ns,tar=texture.split(':',1)
              assert f'assets/{ns}/textures/{tar}.png' in z.namelist(),texture
          elif isinstance(v,dict): check(v)
    check(data)
with zipfile.ZipFile(jar) as after,zipfile.ZipFile(before) as old:
  oldm={x.filename:x.CRC for x in old.infolist()}; afterm={x.filename:x.CRC for x in after.infolist()}
  assert not oldm.keys()-afterm.keys()
  assert afterm.keys()-oldm.keys()=={'cn/bigblackdog/backpacks/integration/GroundAssetContract26121.class'}
  assert [k for k,v in oldm.items() if afterm[k]!=v]==['cn/bigblackdog/backpacks/integration/OriginalGroundEntry57.class']
  print('Paper member CRC comparison: 1 self-owned replacement + 1 self-owned addition; unchanged:',len(oldm)-1)
with zipfile.ZipFile(live) as z:
   model_entries=json.loads(z.read('craftengine/items.json'))['entries']
   assert not any(e.get('model','').startswith('dogbackpacks:ground_original/') for e in model_entries)
print('Verified 66 non-colliding Java resource paths and all model/texture references; current CE CEDATA has zero ground item projections')
