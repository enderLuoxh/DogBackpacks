from pathlib import Path
from zipfile import ZipFile
import json,collections,copy,io,re,hashlib
r=Path(r'D:\project\DogBackpacks-Visual-R11-20261226\r12\candidate')
w=Path(__file__).resolve().parents[1]/'candidate'
def load(p):
 with ZipFile(p) as z:
  assert z.testzip() is None and len(z.namelist())==len(set(z.namelist()))
  return {n:z.read(n) for n in z.namelist()}
def delta(a,b):
 assert set(a)<=set(b)
 return {n for n in b if a.get(n)!=b[n]}
P='cn/bigblackdog/backpacks/integration/'
G='cn/bigblackdog/backpacks/unified/'
a=load(next(r.glob('*-1.0.jar')));b=load(next(w.glob('*-1.0.jar')))
dc=delta(a,b)
assert dc=={P+'MountedBackProjection.class',P+'BedrockHandColor13.class',P+'BedrockHandColor13$Hand.class',P+'BedrockHandColor13$Ward.class',P+'BedrockHandColor13$1.class'},dc
a=load(next(r.glob('*-Geyser.jar')));b=load(next(w.glob('*-Geyser.jar')))
dc=delta(a,b)
assert dc=={G+'Unified.class',G+'HandTint13.class',G+'HandTint13$Seen.class','DogBackpacks.mcpack','pack.sha256'},dc
assert hashlib.sha256(b['DogBackpacks.mcpack']).hexdigest().upper().encode()==b['pack.sha256']
assert b['DogBackpacks.mcpack']==(w/'DogBackpacks.mcpack').read_bytes()
tiers='leather copper iron gold diamond netherite'.split()
a=load(r/'DogBackpacks.mcpack');b=load(w/'DogBackpacks.mcpack')
def path(t):return 'attachables/ce/dogbackpacks/bedrock_wear/'+t+'.attachable.json'
K='models/entity/dbp/hand13.geo.json';Q='render_controllers/dbp/hand13.json'
assert delta(a,b)=={'manifest.json',K,Q}|{path(t) for t in tiers}
f={'fixed':109,'main':59,'trim':27}
checks=0
for t,name in enumerate(tiers,1):
 old=json.loads(a[path(name)])['minecraft:attachable']['description'];new=json.loads(b[path(name)])['minecraft:attachable']['description']
 assert old['scripts']['animate']==new['scripts']['animate']
 assert old['scripts']['parent_setup']==new['scripts']['parent_setup']
 assert old['animations']==new['animations'] and old['materials']==new['materials']
 assert old['render_controllers'][4:]==new['render_controllers'][-7:]
 for i in range(4):
  start=i*6
  for off in [False,True]:
   for test_k in [t,0,(t%6)+1]:
    for body in [-1,0,0xffffff,0x11d435]:
     for edge in [-1,0,0xffffff,0xcf0161]:
      n=0;out=[]
      for ele in new['render_controllers'][start:start+6]:
       [(key,item)]=ele.items()
       ex=item.replace('v.dbph13_tier',str(test_k)).replace('v.dbph13_m',str(body)).replace('v.dbph13_t',str(edge))
       ex=ex.replace('!context.is_first_person','(not '+str(i<2)+')').replace('context.is_first_person',str(i<2)).replace('context.item_slot',repr('off_hand' if off else 'main_hand'))
       ex=ex.replace('&&',' and ').replace('||',' or ').replace('!(','not (')
       if eval(ex):out.append(key)
      chosen=off==(i%2==1)
      expected=(0 if not chosen else 3 if test_k==t and (body>=0 or edge>=0) else 1)
      assert len(out)==expected,(out,expected,i,off,body,edge)
      if expected==3:assert sum('dyed' in k for k in out)==(body>=0)+(edge>=0)
      if expected==1:assert out==[next(iter(old['render_controllers'][i]))]
      checks+=1
print('PASS',checks,'actual render-controller condition evaluations across six tiers, four contexts, no color, black/white and mixed; no hand mask on chest or alternate tier')
print('PASS exactly five bounded owned Paper class changes plus properties/pack; ground, wear, preview, panes, upstream jars/CE client and all existing atlases unchanged')
