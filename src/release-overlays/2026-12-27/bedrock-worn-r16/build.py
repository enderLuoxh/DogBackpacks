from pathlib import Path
from zipfile import ZipFile,ZipInfo,ZIP_DEFLATED
from PIL import Image
import hashlib,copy,io,re,json,functools
this=Path(__file__).resolve().parents[1]
R=Path(r'D:\project\DogBackpacks-Bedrock-HandColor-R13-20261227\candidate')
original=next(R.glob('*-Geyser.jar'))
expected_outer='8E6F716B1519E9A49F1A918F8DC6BDD41291B861A45E35DFB0C30F53AD74F08C'
expected_inner='6FD79C04888261842A0D277EE090A3CCF9BEE1306CAE04BE2A340550D494116C'
def sha(b):return hashlib.sha256(b).hexdigest().upper()
def jsonbytes(obj):return json.dumps(obj,ensure_ascii=False,separators=(',',':')).encode()
def read(path):
 with ZipFile(path) as z:
  assert len(set(z.namelist()))==len(z.namelist()) and z.testzip() is None
  return {n:z.read(n) for n in z.namelist()}
def write(path,d):
 with ZipFile(path,'w') as z:
  for n,b in d.items():z.writestr(ZipInfo(n,(2026,12,27,0,0,0)),b,compress_type=ZIP_DEFLATED)
 print(sha(path.read_bytes()),path.name)
assert sha(original.read_bytes())==expected_outer
outer=read(original)
assert sha(outer['DogBackpacks.mcpack'])==expected_inner==outer['pack.sha256'].decode()
old=read(io.BytesIO(outer['DogBackpacks.mcpack']))
new=dict(old)
assert old==(lambda p:read(p))(R/'DogBackpacks.mcpack')
palette=[16383998,16351261,13061821,3847130,16701501,8439583,15961002,4673362,10329495,1481884,8991416,3949738,8606770,6192150,11546150,1908001]
assert palette[3]==0x3ab3da and len(set(palette))==16
wear='controller.render.dogbackpacks.wear_r8.'
prefix='controller.render.dogbackpacks.worn16.'
new_path='render_controllers/dbp/worn16.json'
base=json.loads(old['render_controllers/dbp/wear_r8.json'])['render_controllers']
def numeric_expression(v):
 expression="0"
 for i,rgb in reversed(list(enumerate(palette,1))):
  expression=f'({v} == {rgb} ? {i} : {expression})'
 return expression
ctrl={}
for lane,k in [('main','m'),('trim','t')]:
 c=copy.deepcopy(base[wear+lane+'_dyed'])
 assert c['materials']==[{'*':'Material.dbp8_tint'}]
 del c['color']
 c['materials']=[{'*':'Material.dbp8_base'}]
 c['arrays']={'textures':{'array.dbpw16_painted':['Texture.dbpw16_'+str(i) for i in range(16)]}}
 c['textures']=[f'array.dbpw16_painted[math.clamp(v.dbpw16_{k}-1,0,15)]']
 ctrl[prefix+lane]=c
new[new_path]=jsonbytes({'format_version':'1.10.0','render_controllers':ctrl})
tiers='leather copper iron gold diamond netherite'.split()
paths=set(); boxes={}
for tier in tiers:
 p=f'attachables/ce/dogbackpacks/bedrock_wear/{tier}.attachable.json'
 paths.add(p)
 o=json.loads(old[p]); d=o['minecraft:attachable']['description']; boxes[tier]=(p,o)
 assert d['textures']['dbp8_atlas']==f'textures/dbp/wear_r8/{tier}'
 for i,rgb in enumerate(palette):
  key=f'textures/dbp/ground12/dbp12_{tier}_{rgb:06x}'
  assert key+'.png' in old
  d['textures']['dbpw16_'+str(i)]=key
 for lane,k in [('main','m'),('trim','t')]:
  d['scripts']['pre_animation'].append(f'v.dbpw16_{k} = {numeric_expression("v.dbp8_"+k)};')
  existing=next(x for x in d['render_controllers'] if wear+lane+'_dyed' in x)
  cond=existing[wear+lane+'_dyed']
  existing[wear+lane+'_dyed']=f'({cond}) && (v.dbpw16_{k} == 0)'
  d['render_controllers'].append({prefix+lane:f'({cond}) && (v.dbpw16_{k} > 0)'})
 new[p]=jsonbytes(o)
m=json.loads(old['manifest.json'])
assert m['header']['version']==[1,0,15]
for x in [m['header'],*m['modules']]:x['version']=[1,0,16]
new['manifest.json']=jsonbytes(m)
assert set(old)<=set(new) and {n for n in new if old.get(n)!=new[n]}==paths|{'manifest.json',new_path}
g={x['description']['identifier']:x for x in json.loads(old['models/entity/dbp/wear_r8.geo.json'])['minecraft:geometry']}
def sequence(x):
 return x['minecraft:attachable']['description']['render_controllers']
def state(v):
 return palette.index(v)+1 if v in palette else 0
@functools.lru_cache(None)
def read_image(p):return Image.open(io.BytesIO(old[p+'.png'])).convert('RGBA')
colors=0;selectors=0
for tier,(p,d) in boxes.items():
 prior=json.loads(old[p])['minecraft:attachable']['description']; now=d['minecraft:attachable']['description']
 assert prior['geometry']==now['geometry'] and prior['animations']==now['animations'] and prior['materials']==now['materials']
 assert prior['scripts']['animate']==now['scripts']['animate'] and prior['scripts']['parent_setup']==now['scripts']['parent_setup']
 assert all(x==y for x,y in zip(prior['render_controllers'], now['render_controllers'],strict=False) if not any(wear+t+'_dyed' in x for t in ('main','trim')))
 assert now['scripts']['pre_animation'][:-2]==prior['scripts']['pre_animation']
 for lane,k,faces in [('main','m',59),('trim','t',27)]:
  exp=now['scripts']['pre_animation'][-2+int(lane=='trim')].split(' = ')[1].split(';')[0]
  assert re.findall(r'== (\d+) \? (\d+) :',exp)==[(str(rgb),str(i)) for i,rgb in enumerate(palette,1)]
  png=read_image(prior['textures']['dbp8_atlas'])
  geom=g[prior['geometry'][ctrl[prefix+lane]['geometry'].split('.')[1]]]
  for idx,rgb in enumerate(palette):
   image=read_image(now['textures']['dbpw16_'+str(idx)])
   n=0;nontransparent=0
   for cube in geom['bones'][-1]['cubes']:
    for face in cube['uv'].values():
     pt=tuple(int((u+du/2)*16) for u,du in zip(face['uv'],face['uv_size'],strict=True))
     s=png.getpixel(pt);out=image.getpixel(pt);n+=1
     if s[3]>0:
      nontransparent+=1
      assert out[:3]==tuple(round(s[j]*((rgb>>offset)&255)/255) for j,offset in enumerate((16,8,0))) and out[3]==s[3]
   assert n==faces and nontransparent>0
   colors+=1
 for m0 in [-1,*palette,0x1357af]:
  for t0 in [-1,*palette,0x2468be]:
   for chest in (False,True):
    actual=[]
    for link in now['render_controllers']:
     [name]=link
     if not name.startswith((wear,prefix)):continue
     cond=link[name].replace('query.is_owner_identifier_any(\'minecraft:player\')','True').replace('!context.is_first_person','True')
     cond=cond.replace('context.item_slot',repr('chest' if chest else 'main_hand')).replace('&&',' and ').replace('||',' or ')
     for field,value in [('dbp8_m',m0),('dbp8_t',t0),('dbpw16_m',state(m0)),('dbpw16_t',state(t0))]:
      cond=cond.replace('v.'+field,str(value))
     if eval(cond):actual.append(name)
    if not chest:expected=[]
    elif m0<0 and t0<0:expected=[wear+'full']
    else:
     expected=[wear+'fixed']
     for name,value in [('main',m0),('trim',t0)]:
      expected.append((prefix+name) if state(value)>0 else (wear+name+('_dyed' if value>=0 else '')))
    assert set(actual)==set(expected) and len(actual)==len(expected),(actual,expected)
    selectors+=1
print('PASS',colors,'channel/tier/color texture checks compare exact atlas RGB and all 59 main / 27 trim geometry faces')
print('PASS',selectors,'actual ordinary render-selector evaluations, including mixed/standard independent lanes and untouched non-chest routes')
print('PASS only six ordinary attachables, one new controller, manifest. All other art, hand, fused chest, ground, preview, titles, Paper, CEDATA, and third-party jars untouched')
out=this/'candidate'
write(out/'DogBackpacks.mcpack',new)
outer['DogBackpacks.mcpack']=(out/'DogBackpacks.mcpack').read_bytes()
outer['pack.sha256']=sha(outer['DogBackpacks.mcpack']).encode()
write(out/original.name,outer)
