from pathlib import Path
from PIL import Image
import hashlib,zipfile,io,json,copy,subprocess
def sha(d):return hashlib.sha256(d).hexdigest().upper()
def js(d):return json.dumps(d,ensure_ascii=False,separators=(',',':')).encode()
def load(name,pin):
 data=Path('r10',name).read_bytes();assert sha(data)==pin
 with zipfile.ZipFile(io.BytesIO(data)) as f:
  files={n:f.read(n) for n in f.namelist()};assert len(files)==len(f.namelist());return files
def put(name,files):
 with zipfile.ZipFile(Path('candidate',name),'w') as f:
  for n,data in files.items():f.writestr(zipfile.ZipInfo(n,(2026,12,26,0,0,0)),data,compress_type=zipfile.ZIP_DEFLATED)
 print(sha(Path('candidate',name).read_bytes()),name)
paper='[精妙背包]DogBackpacks-1.0.jar';ext='[精妙背包]DogBackpacks-Geyser.jar'
p=load(paper,'FA087F5854C1184B3E6DB2D3E7C62740341094D1E728DE3B60C93520AE12699D')
g=load(ext,'0792B671BD66E2D72C1785C9AA43F4A433E0E0904A74D58DE59C15AEA3393992')
ce=load('craftengine.cedata','0EC86467AEC336DD3F70018FE127CCAE204BA151F3EC6B7692531B8DC89F0F5A')
f=load('DogBackpacks.mcpack','13695FD6A44A64352F5C1EC24EA08B461B1C1CC854E655938B19A011AD2472E5')
assert g['DogBackpacks.mcpack']==Path('r10/DogBackpacks.mcpack').read_bytes()
k='models/entity/dbp/wear_r8.geo.json';geo=json.loads(f[k]);assert len(geo['minecraft:geometry'])==6
for model in geo['minecraft:geometry']:
 bone=model['bones'][-1];assert bone['name']=='dbp_chest' and bone['pivot']==[0,19.96,5.95] and 'rotation' not in bone
 bone['pivot'][2]=5.45 # midpoint of the complete R10 model, shared by every masked layer
 bone['rotation']=[0,180,0]
f[k]=js(geo)
manifest=json.loads(f['manifest.json'])
for m in [manifest['header'],*manifest['modules']]:m['version']=[1,0,13]
f['manifest.json']=js(manifest)
atlas=json.loads(f['textures/item_texture.json'])
items=json.loads(ce['craftengine/items.json']);initial=len(items['entries'])
palette=[int(line.split()[1]) for line in Path('palette.txt').read_text(encoding='utf-8-sig').splitlines()];assert len(set(palette))==16
lang=[]
for tier,label in zip('leather copper iron gold diamond netherite'.split(),'皮革 铜 铁 金 钻石 下界合金'.split()):
 e=next(e for e in items['entries'] if e.get('model')=='dogbackpacks:backpack/'+tier)
 base,mask=[Image.open(io.BytesIO(f['textures/dbp_gui/'+tier+'_'+n])).convert('RGBA') for n in ['base.png','dyed.tga']]
 for rgb in palette:
  suffix=tier+'_'+format(rgb,'06x')
  img=base.copy();pixels=[]
  for a,b in zip(base.get_flattened_data(),mask.get_flattened_data()):
   pixels.append(tuple(round(b[i]*((rgb>>s)&255)/255) for i,s in enumerate([16,8,0]))+(a[3],) if b[3]==255 else a)
  img.putdata(pixels);data=io.BytesIO();img.save(data,format='PNG')
  texture='textures/dbp_gui/r11_'+suffix;f[texture+'.png']=data.getvalue()
  icon='dbp:r11_'+suffix;atlas['texture_data'][icon]={'textures':texture}
  new=copy.deepcopy(e);new['model']='dogbackpacks:preview/'+suffix;new['bedrock_identifier']='ce:dogbackpacks/preview/'+suffix
  new['components']={'minecraft:item_name':{'text':label+'背包'},'minecraft:max_stack_size':1}
  new['variants']=[{'bedrock_identifier':new['bedrock_identifier'],'resources':{'generated':True,'icon':icon}}]
  items['entries'].append(new)
  name=new['bedrock_identifier'];lang.extend([name+'='+label+'背包','item.'+name+'.name='+label+'背包'])
assert not any(k.startswith('texts/') for k in f)
f['texts/languages.json']=js(['en_US','zh_CN','zh_TW'])
for locale in ['en_US','zh_CN','zh_TW']:f['texts/'+locale+'.lang']=('\n'.join(lang)+'\n').encode('utf-8')
assert len(items['entries'])==initial+96
ce['craftengine/items.json']=js(items);f['textures/item_texture.json']=js(atlas)
put('DogBackpacks.mcpack',f);put('craftengine.cedata',ce)
g['DogBackpacks.mcpack']=Path('candidate/DogBackpacks.mcpack').read_bytes()
g['pack.sha256']=sha(g['DogBackpacks.mcpack']).encode()
put(ext,g)
root='cn/bigblackdog/backpacks/integration/'
Path('test/FusionProtection.orig').write_bytes(p[root+'FusionProtection.class'])
subprocess.run(['java','-cp','classes;lib/*','Seal11','test/FusionProtection.orig','test/FusionProtection.class'],check=True)
p[root+'FusionProtection.class']=Path('test/FusionProtection.class').read_bytes()
for n in ('StandR11','BedrockDyePreviewR10'):p[root+n+'.class']=Path('classes',root+n+'.class').read_bytes()
put(paper,p)
