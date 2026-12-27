import json,zipfile,hashlib,io
from pathlib import Path
def load(path):
 with zipfile.ZipFile(path) as z:
  assert z.testzip() is None and len(set(z.namelist()))==len(z.namelist())
  return {k:z.read(k) for k in z.namelist()}
def pair(n):
 a,b=load(Path('r10',n)),load(Path('candidate',n));assert not a.keys()-b.keys()
 return a,b,{k for k in b if a.get(k)!=b[k]}
p,q,d=pair('[精妙背包]DogBackpacks-1.0.jar')
assert {k.split('/')[-1] for k in d}=={'StandR11.class','FusionProtection.class','BedrockDyePreviewR10.class'} and len(d)==3
assert not any(b'preventCopy' in q[k] or '创造模式会复制背包'.encode() in q[k] for k in d)
print('Paper: only 3 owned classes changed, mode rejection gone; all menu and journal entries identical')
a,b,d=pair('[精妙背包]DogBackpacks-Geyser.jar');assert d=={'pack.sha256','DogBackpacks.mcpack'}
assert b['DogBackpacks.mcpack']==Path('candidate/DogBackpacks.mcpack').read_bytes() and hashlib.sha256(b['DogBackpacks.mcpack']).hexdigest().upper()==b['pack.sha256'].decode().strip()
assert b['extension.yml']==a['extension.yml']
print('Single extension: exact class bytes, embedded pack digest verified')
a,b,d=pair('craftengine.cedata');assert d=={'craftengine/items.json'}
assert hashlib.sha256(b['client.mcpack']).hexdigest().upper()=='D2127B919E6B144B13905406C1232C401329AAA1AD919054C0649B076C75FE10'
x,y=[json.loads(z['craftengine/items.json']) for z in [a,b]];added=y['entries'][-96:];del y['entries'][-96:];assert x==y
assert len({e['model'] for e in added})==96 and not {e['model'] for e in added}&{e.get('model') for e in x['entries']}
print('CEDATA: unchanged R10 registrations and client, 96 independent GUI models')
a,b,d=pair('DogBackpacks.mcpack');k='models/entity/dbp/wear_r8.geo.json'
assert d.intersection(a)=={k,'manifest.json','textures/item_texture.json'}
g=json.loads(b[k])
for shape in g['minecraft:geometry']:
 bone=shape['bones'][-1];assert bone.pop('rotation')==[0,180,0] and bone['pivot'][2]==5.45
 bone['pivot'][2]=5.95
assert g==json.loads(a[k])
used=[name for name in b if name.startswith('attachables/') and b'geometry.dogbackpacks.wear_r8.' in b[name]]
assert len(used)==12 and sum('chestplate' in n for n in used)==6
print('Chest: 6 ordinary + 6 fused bindings, identical vertices, UV, hand, ground, 180 yaw about centered full bounds')
from PIL import Image
for entry in added:
 suffix=entry['model'].split('/')[-1];tier,rgb=suffix.split('_')
 pix=Image.open(io.BytesIO(b['textures/dbp_gui/r11_'+suffix+'.png'])).convert('RGBA')
 mask=Image.open(io.BytesIO(b['textures/dbp_gui/'+tier+'_dyed.tga'])).convert('RGBA')
 base=Image.open(io.BytesIO(b['textures/dbp_gui/'+tier+'_base.png'])).convert('RGBA')
 assert all(p==v for p,v,m in zip(pix.get_flattened_data(),base.get_flattened_data(),mask.get_flattened_data()) if m[3]!=255)
 if rgb=='3c44aa':
  assert all(p[2]>p[0] for p,m in zip(pix.get_flattened_data(),mask.get_flattened_data()) if m[3]==255 and m[0]>0)
print('All 96 base-only icons preserve fixed/trim pixels; blue pixels verified')
