from pathlib import Path
from PIL import Image
import io,json,hashlib,zipfile,copy
def js(v):return json.dumps(v,ensure_ascii=False,separators=(',',':')).encode()
def sha(b):return hashlib.sha256(b).hexdigest().upper()
root=Path('r12');out=root/'candidate'
def read(n,pin):
 b=Path('candidate',n).read_bytes();assert sha(b)==pin
 with zipfile.ZipFile(io.BytesIO(b)) as z:
  a={k:z.read(k) for k in z.namelist()};assert len(a)==len(z.namelist());return a
def write(n,a):
 with zipfile.ZipFile(out/n,'w') as z:
  for k,v in a.items():z.writestr(zipfile.ZipInfo(k,(2026,12,26,0,0,0)),v,compress_type=zipfile.ZIP_DEFLATED)
 print(sha((out/n).read_bytes()),n)
P='[精妙背包]DogBackpacks-1.0.jar';G='[精妙背包]DogBackpacks-Geyser.jar';C='craftengine.cedata';F='DogBackpacks.mcpack'
p=read(P,'60E5DEFA82E1FB460D4A52539F54D32F4551BE0DC18AC95E3A8EA1355DE1B3C5')
g=read(G,'7CFF72410877652A9ABDA625FF86DA9BE8BC5266CD8279519849B3CECEA52D9A')
c=read(C,'13C4B3843CFEF2101AD3C32436C83FB4E62949BCB9E8A9AF89333FB124F8B83D')
f=read(F,'0FDEB76688F289BACE68CD2EEE64E31CD8DC37F47360563A5E767BB6216DA199')
tiers='leather copper iron gold diamond netherite'.split()
names=dict(zip(tiers,'皮革 铜 铁 金 钻石 下界合金'.split()))
palette=[int(l.split()[1]) for l in Path('palette.txt').read_text().splitlines()];assert len(palette)==16
manifest=json.loads(f['manifest.json'])
for m in [manifest['header'],*manifest['modules']]:m['version']=[1,0,14]
f['manifest.json']=js(manifest)
K='entity/dbp_ground_r9.entity.json';R='render_controllers/dbp/ground_r9.json'
entity=json.loads(f[K]);desc=entity['minecraft:client_entity']['description'];rcfile=json.loads(f[R]);rc=rcfile['render_controllers']
keys=[]
for tier in tiers:
 img=Image.open(io.BytesIO(f[desc['textures'][tier]+'.png'])).convert('RGBA')
 for rgb in palette:
  key=f'dbp12_{tier}_{rgb:06x}';keys.append('Texture.'+key)
  desc['textures'][key]='textures/dbp/ground12/'+key
  # Only dyed geometry samples these pages. The fixed and default surfaces retain the original atlas.
  shaded=Image.merge('RGBA',[img.getchannel(i).point([round(v*((rgb>>bit)&255)/255) for v in range(256)]) for i,bit in enumerate([16,8,0])]+[img.getchannel('A')])
  buf=io.BytesIO();shaded.save(buf,format='PNG');f[desc['textures'][key]+'.png']=buf.getvalue()
for lane in ('main','trim'):
 name='controller.render.dogbackpacks.ground_r9.'+lane+'_dyed'
 index="q.property('dogbackpacks:ground_"+lane+"_index12')"
 original=next(t for t in desc['render_controllers'] if name in t)
 active=original[name];original[name]=f"({active}) && ({index} == 0)"
 baked='controller.render.dogbackpacks.ground12.'+lane
 obj=copy.deepcopy(rc[name]);del obj['color'];obj['materials']=[{'*':'Material.default'}]
 obj['arrays']['textures']={'array.painted12':keys}
 obj['textures']=[f"array.painted12[math.clamp((q.property('dogbackpacks:ground_tier_r9') - 1) * 16 + {index} - 1,0,95)]"]
 rc[baked]=obj;desc['render_controllers'].append({baked:f"({active}) && ({index} > 0)"})
f[K]=js(entity);f[R]=js(rcfile)
items=json.loads(c['craftengine/items.json']);lang={};changed=0
for entry in items['entries']:
 model=entry.get('model','')
 if not model.startswith(('dogbackpacks:backpack/','dogbackpacks:ground_original/')):continue
 tier=model.split('/')[-1].removesuffix('_diagonal')
 assert tier in names
 label=names[tier]+'背包'
 entry['components']['minecraft:item_name']={'text':label};changed+=1
 for v in entry['variants']:
  code=v['bedrock_identifier']
  assert code.startswith(('ce:dogbackpacks/','ce:external/'))
  assert sum(1 for other in items['entries'] for var in other.get('variants',[]) if var.get('bedrock_identifier')==code)==1
  for k in [code,'item.'+code+'.name','item.'+code,'tile.'+code+'.name']:lang[k]=label
assert changed==18,changed
for name in ('zh_CN','zh_TW','en_US'):
 path='texts/'+name+'.lang';existing=f[path].decode().splitlines()
 assert not set(lang)&{x.split('=')[0] for x in existing}
 f[path]=('\n'.join(existing+[k+'='+v for k,v in lang.items()])+'\n').encode()
c['craftengine/items.json']=js(items)
write(F,f);write(C,c)
g['DogBackpacks.mcpack']=(out/F).read_bytes();g['pack.sha256']=sha(g['DogBackpacks.mcpack']).encode()
for folder,prefixes,dst in [('integration',['BedrockGroundTintR9','GroundHit12','OriginalGroundProjection57'],p),('unified',['GroundTint'],g)]:
 path='cn/bigblackdog/backpacks/'+folder+'/'
 for cls in (root/'classes'/path).glob('*.class'):
  if cls.name.split('$')[0].split('.')[0] in prefixes:dst[path+cls.name]=cls.read_bytes()
write(P,p);write(G,g)
