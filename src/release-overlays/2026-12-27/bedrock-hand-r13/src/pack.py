from pathlib import Path
from zipfile import ZipFile,ZIP_DEFLATED
import json,io,copy,hashlib,math,sys
r=Path(r'D:\project\DogBackpacks-Visual-R11-20261226\r12\candidate')
jpack=Path(r'D:\project\DogBackpacks-OfficialOnly-Astra62-20261226\ground-ce26121-20261226\DogBackpacks-CE26121-GUI-plus-ground-Java-test.zip')
w=Path(__file__).resolve().parents[1]; out=w/'candidate'
def sha(x):return hashlib.sha256(x).hexdigest().upper()
def read(p):
 with ZipFile(p) as z:
  assert z.testzip() is None and len(set(z.namelist()))==len(z.namelist())
  return {n:z.read(n) for n in z.namelist()}
def js(v):return json.dumps(v,ensure_ascii=False,separators=(',',':')).encode()
def write(p,entries):
 with ZipFile(p,'w',ZIP_DEFLATED) as z:
  for n,b in entries.items():z.writestr(n,b)
 print(sha(p.read_bytes()),p.name)
def close(a,b):return len(a)==len(b) and all(math.isclose(i,j,abs_tol=1e-6) for i,j in zip(a,b))
pold=next(r.glob('*-1.0.jar'));gold=next(r.glob('*-Geyser.jar'))
fname='DogBackpacks.mcpack'
p=read(pold);g=read(gold);f=read(r/fname)
ce=read(r/'craftengine.cedata');c=read(io.BytesIO(ce['client.mcpack']))
assert sha(ce['client.mcpack'])=='D2127B919E6B144B13905406C1232C401329AAA1AD919054C0649B076C75FE10'
j=read(jpack)
geom={}
external={}
for n,b in c.items():
 if n.startswith('models/entity/ce/'):
  for obj in json.loads(b)['minecraft:geometry']:geom[obj['description']['identifier']]=obj
 elif n.startswith('render_controllers/') and n.endswith('.json'):
  external.update(json.loads(b)['render_controllers'])
tiers='leather copper iron gold diamond netherite'.split()
gg={};ctrl={}
prefix='controller.render.dogbackpacks.hand13.'
def hand_geometries(original,und,dyed):
 assert len(original['bones'][-1]['cubes'])==41
 lanes={x:[] for x in ('main','main_dyed','trim','trim_dyed','fixed')}
 count={x:0 for x in lanes}
 for b,u,v in zip(original['bones'][-1]['cubes'],und['elements'],dyed['elements'],strict=True):
  assert close(b['origin'],[8-u['to'][0],u['from'][1],u['from'][2]-8]),(b['origin'],u['from'],u['to'])
  assert close(b['size'],[to-fr for to,fr in zip(u['to'],u['from'],strict=True)])
  assert u['from']==v['from'] and u['to']==v['to'] and u.get('rotation')==v.get('rotation')
  assert set(b['uv'])==set(u['faces'])==set(v['faces'])
  faces={x:{} for x in lanes}
  for face,uv in b['uv'].items():
   old=u['faces'][face]; new=v['faces'][face]
   lane={None:'fixed',0:'main',1:'trim'}[new.get('tintindex')]
   faces[lane][face]=uv
   if lane=='fixed':assert old==new
   else:
    assert old['texture']==new['texture'] and old.get('rotation')==new.get('rotation')
    shift=[new['uv'][i]-old['uv'][i] for i in range(2)]
    assert close(shift,[new['uv'][i+2]-old['uv'][i+2] for i in range(2)])
    faces[lane+'_dyed'][face]={**uv,'uv':[a+b for a,b in zip(uv['uv'],shift)]}
  for lane,uv in faces.items():
   if uv:
    count[lane]+=len(uv)
    lanes[lane].append({**b,'uv':uv})
 assert count=={'main':59,'main_dyed':59,'trim':27,'trim_dyed':27,'fixed':109},count
 for lane,cubes in lanes.items():
  out=copy.deepcopy(original)
  ident=original['description']['identifier']+'.dbp_hand13_'+lane
  out['description']['identifier']=ident
  out['bones'][-1]['cubes']=cubes
  yield lane,ident,out
def color(v):return {'r':f'math.floor({v}/65536)/255','g':f'math.floor(math.mod({v},65536)/256)/255','b':f'math.mod({v},256)/255','a':1}
def prop(key):
 key='dogbackpacks:hand_'+key+'13'
 own='context.owning_entity'
 return f"(({own}->q.has_property('{key}')) ? ({own}->q.property('{key}')) : -1)"
def patched(data,tier,k):
 d=data['minecraft:attachable']['description']
 old_links=copy.deepcopy(d['render_controllers'])
 old_anim=copy.deepcopy(d['scripts']['animate'])
 assert len(old_links)==11
 jbase='assets/dogbackpacks/models/item/ground_original/'+tier
 und=json.loads(j[jbase+'.json']);dyed=json.loads(j[jbase+'_dye_3.json'])
 assert j['assets/dogbackpacks/textures/item/backpack/'+tier+'.png']==f['textures/dbp/wear_r8/'+tier+'.png']
 for v,p in [('tier','tier'),('m','body'),('t','edge')]:
  d['scripts']['pre_animation'].append(f"v.dbph13_{v} = context.item_slot == 'main_hand' ? {prop('main_'+p)} : {prop('off_'+p)};")
 active=f"(v.dbph13_tier == {k}) && (v.dbph13_m >= 0 || v.dbph13_t >= 0)"
 d['textures']['dbp_hand13_atlas']='textures/dbp/wear_r8/'+tier
 out=[]
 for idx,tag in enumerate(old_links[:4]):
  [original_name]=tag
  cond=tag[original_name]
  orig_ctl=external[original_name]
  geom_slot=orig_ctl['geometry'].split('.')[1].lower()
  orig_geom=geom[d['geometry'][geom_slot]]
  out.append({original_name:f"({cond}) && !({active})"})
  for lane,ident,split in hand_geometries(orig_geom,und,dyed):
   if ident in gg:assert gg[ident]==split
   else:gg[ident]=split
   key='dbp_hand13_'+str(idx)+'_'+lane
   d['geometry'][key]=ident
   ctlname=prefix+str(idx)+'.'+lane
   ct=copy.deepcopy(orig_ctl);ct['geometry']='Geometry.'+key;ct['textures']=['Texture.dbp_hand13_atlas']
   if lane.endswith('_dyed'):
    ct['materials']=[{'*':'Material.dbp8_tint'}]
    ct['color']=color('v.dbph13_m' if lane.startswith('main') else 'v.dbph13_t')
   if ctlname in ctrl:assert ctrl[ctlname]==ct
   else:ctrl[ctlname]=ct
   state={'main':'v.dbph13_m < 0','main_dyed':'v.dbph13_m >= 0','trim':'v.dbph13_t < 0','trim_dyed':'v.dbph13_t >= 0','fixed':'1'}[lane]
   out.append({ctlname:f"({cond}) && ({active}) && ({state})"})
 d['render_controllers']=out+old_links[4:]
 assert d['render_controllers'][-7:]==old_links[4:] and d['scripts']['animate']==old_anim
 return data
for k,tier in enumerate(tiers,1):
 n='attachables/ce/dogbackpacks/bedrock_wear/'+tier+'.attachable.json'
 f[n]=js(patched(json.loads(f[n]),tier,k))
f['models/entity/dbp/hand13.geo.json']=js({'format_version':'1.12.0','minecraft:geometry':list(gg.values())})
f['render_controllers/dbp/hand13.json']=js({'format_version':'1.10.0','render_controllers':ctrl})
assert len(ctrl)==20
m=json.loads(f['manifest.json'])
for x in [m['header'],*m['modules']]:x['version']=[1,0,15]
f['manifest.json']=js(m)
if sys.argv[1]=='extract':
 (w/'classes'/'Mounted-old.class').write_bytes(p['cn/bigblackdog/backpacks/integration/MountedBackProjection.class'])
 print('PASS verified all 6 3D source geometry/mask/atlas matches and preserved original four transforms and all chest links')
 sys.exit(0)
def add(pkg,kind,stems):
 cls=w/'classes'/Path(pkg)
 for path in cls.glob('*.class'):
  if path.stem.split('$')[0] in stems and path.stem!='Unified$Sent':kind[pkg+path.name]=path.read_bytes()
add('cn/bigblackdog/backpacks/integration/',p,{'BedrockHandColor13','MountedBackProjection'})
add('cn/bigblackdog/backpacks/unified/',g,{'HandTint13','Unified'})
write(out/fname,f)
g[fname]=(out/fname).read_bytes();g['pack.sha256']=sha(g[fname]).encode()
write(out/pold.name,p);write(out/gold.name,g)
