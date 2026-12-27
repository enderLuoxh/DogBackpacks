from PIL import Image
import zipfile,io,json,hashlib,functools
from pathlib import Path
def load(path):
 with zipfile.ZipFile(path) as z:
  assert len(set(z.namelist()))==len(z.namelist()) and z.testzip() is None
  return {n:z.read(n) for n in z.namelist()}
def pair(s):
 a,b=[load(Path(d,s)) for d in ('candidate','r12/candidate')]
 assert set(a)<=set(b)
 return a,b,{k for k in b if a.get(k)!=b[k]}
a,b,delta=pair('[精妙背包]DogBackpacks-1.0.jar')
assert all(k.split('/')[-1].split('.')[0].split('$')[0] in ['GroundHit12','OriginalGroundProjection57','BedrockGroundTintR9'] for k in delta)
a,b,delta=pair('[精妙背包]DogBackpacks-Geyser.jar')
assert all(k in ('pack.sha256','DogBackpacks.mcpack') or k.endswith('/GroundTint.class') or k.endswith('/GroundTint$Brush.class') for k in delta)
assert b['DogBackpacks.mcpack']==Path('r12/candidate/DogBackpacks.mcpack').read_bytes() and hashlib.sha256(b['DogBackpacks.mcpack']).hexdigest().upper()==b['pack.sha256'].decode().strip()
x,y,delta=pair('craftengine.cedata');assert delta=={'craftengine/items.json'}
s,t=[json.loads(i['craftengine/items.json']) for i in (x,y)]
n=0
for old,new in zip(s['entries'],t['entries'],strict=True):
 if old==new:continue
 assert old['model'].startswith(('dogbackpacks:backpack/','dogbackpacks:ground_original/'))
 assert new['components']['minecraft:item_name']['text'].endswith('背包')
 new['components']['minecraft:item_name']=old['components']['minecraft:item_name'];n+=1
assert s==t and n==18
a,b,delta=pair('DogBackpacks.mcpack')
K='entity/dbp_ground_r9.entity.json';R='render_controllers/dbp/ground_r9.json'
assert all(k in ['manifest.json',K,R] or k.startswith(('texts/','textures/dbp/ground12/')) for k in delta)
e=json.loads(b[K])['minecraft:client_entity']['description']
r=json.loads(b[R])['render_controllers']
g={x['description']['identifier']:x for x in json.loads(b['models/entity/dbp/ground_r9.geo.json'])['minecraft:geometry']}
@functools.lru_cache(None)
def image(key):return Image.open(io.BytesIO(b[e['textures'][key]+'.png'])).convert('RGBA')
@functools.lru_cache(None)
def points(geo):
 obj=g[geo];ps=[]
 for cube in obj['bones'][-1]['cubes']:
  for face in cube['uv'].values():
   ps.append(tuple(int((u+d/2)*16) for u,d in zip(face['uv'],face['uv_size'])))
 return ps
checks=0
for line in Path('r12/test/paint.txt').read_text().splitlines():
 tier,heading,yaw,main,trim,m,t=json.loads(line)
 for lane,index,rgb in [('main',m,main),('trim',t,trim)]:
  key='controller.render.dogbackpacks.ground12.'+lane
  ctl=r[key];assert ctl['materials']==[{'*':'Material.default'}] and 'color' not in ctl
  assert any(key in link and lane+'_index12' in link[key] for link in e['render_controllers'])
  assert lane+'_index12' in ctl['textures'][0]
  name=ctl['arrays']['textures']['array.painted12'][(tier-1)*16+index-1].split('.')[1]
  assert name.endswith(f'_{rgb:06x}')
  texture=image(name);base=image(name.split('_')[1])
  alias=ctl['arrays']['geometries']['array.ground_mesh'][heading//4].split('.')[1]
  uv=points(e['geometry'][alias]);assert len(uv)==(59 if lane=='main' else 27)
  seen=0
  for pt in uv:
   pixel=texture.getpixel(pt);source=base.getpixel(pt)
   if source[3]==0:continue
   assert pixel[:3]==tuple(round(source[i]*((rgb>>s)&255)/255) for i,s in enumerate((16,8,0)))
   seen+=1
  assert seen>0
  checks+=1
assert checks==1536
print('PASS 768 captured property sets to 1536 material/texture selections and surface UV samples; 6 tiers, 8 directions, 16 standard colors per channel')
print('PASS no worn/hand/stand/geometry/menu/journal/CE-client drift; 18 item-name fields only, 96 R11 previews preserved')
