from pathlib import Path
from zipfile import ZipFile, ZIP_DEFLATED
from copy import deepcopy
import hashlib,json,sys
folder=Path(__file__).resolve().parent
source=Path(sys.argv[1]) if len(sys.argv)>1 else Path(r'D:\project\PaperGeyserSurvival\plugins\CraftEngine\generated\candidate26-12-1-gui-ground\resource_pack.zip')
target=folder/'DogBackpacks-R12-JavaDye-LOCAL-REFERENCE.zip'
tiers=('leather','copper','iron','gold','diamond','netherite')
p='assets/dogbackpacks/'
def cond(prop,t,f,**kw):return {'type':'minecraft:condition','property':'minecraft:'+prop,'on_true':t,'on_false':f,**kw}
def model(t, mask=0):
 name='dogbackpacks:item/backpack/'+t
 if mask: return {'type':'minecraft:model','model':name+'_java_dye_'+str(mask),'tints':[{'type':'minecraft:custom_model_data','index':i,'default':d} for i,d in enumerate((13394234,6434330))]}
 return {'type':'minecraft:model','model':name}
def absent(channel,t,f):
 node=cond('component',t,f,predicate='minecraft:custom_data',value='{dogbackpacks_basic:{dye_'+channel+':-1}}')
 return cond('component',t,node,predicate='minecraft:custom_data',value='{dogbackpacks_render_tint:{dye_'+channel+':-1}}')
out={}
with ZipFile(source) as b:
 for t in tiers:
  base=json.loads(b.read(p+'models/item/backpack/'+t+'.json'))
  raw=json.loads(b.read(p+'items/backpack/'+t+'.json'))
  assert raw['model'] in [{'type':'minecraft:model','model':'dogbackpacks:item/backpack/'+t},{'type':'model','model':'dogbackpacks:item/backpack/'+t}]
  out[p+'items/backpack/'+t+'.json']={**raw,'model':cond('has_component',absent('main',absent('trim',model(t),model(t,2)),absent('trim',model(t,1),model(t,3))),model(t),component='minecraft:custom_model_data')}
  dyed=json.loads(b.read(p+'models/item/ground_original/'+t+'_dye_3.json'))
  baseline=json.loads(b.read(p+'models/item/ground_original/'+t+'.json'))
  assert len(base['elements'])==len(dyed['elements'])==len(baseline['elements'])==41
  assert b.read(p+'textures/item/backpack/'+t+'.png') == b.read(p+'textures/ground_original/'+t+'.png')
  for m in range(1,4):
   hybrid=deepcopy(base)
   counts=[0,0]
   for el,plain,mat in zip(hybrid['elements'],baseline['elements'],dyed['elements']):
    assert el['faces']==plain['faces']
    assert set(el['faces'])==set(mat['faces'])
    for d, face in el['faces'].items():
     df=mat['faces'][d]; i=df.get('tintindex')
     if i is not None and m & (1<<i):
      assert set(df)<=set(face)|{'tintindex'}
      el['faces'][d]=deepcopy(df); counts[i]+=1
   assert counts==[59 if m&1 else 0,27 if m&2 else 0], (t,m,counts)
   assert hybrid['display']==base['display']
   out[p+'models/item/backpack/'+t+'_java_dye_'+str(m)+'.json']=hybrid
 contents={k:(json.dumps(v,separators=(',',':'))+'\n').encode() for k,v in out.items()}
 for k,v in contents.items():
  x=folder/'Java-only-overlay'/k; x.parent.mkdir(parents=True,exist_ok=True); x.write_bytes(v)
 with ZipFile(target,'w',ZIP_DEFLATED,compresslevel=6) as z:
  for n in b.namelist():
   if n not in contents:z.writestr(n,b.read(n))
  for n, data in contents.items(): z.writestr(n,data)
 with ZipFile(target) as z:
  expected=set(b.namelist())|set(contents)
  assert set(z.namelist())==expected and len(z.namelist())==len(expected)
  assert all(z.read(n)==b.read(n) for n in b.namelist() if n not in contents)
  assert z.testzip() is None
 print(f'{source.name} SHA1 {hashlib.sha1(source.read_bytes()).hexdigest()}')
 print(f'{target.name} SHA1 {hashlib.sha1(target.read_bytes()).hexdigest()} SHA256 {hashlib.sha256(target.read_bytes()).hexdigest()}')
 print(f'{len(contents)} affected Java-only files; {len(expected)-len(contents)} byte-identical entries')
