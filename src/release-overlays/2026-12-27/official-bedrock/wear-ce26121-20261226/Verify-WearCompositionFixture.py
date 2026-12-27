"""Resource composition unit tests only, fabricates minimal inputs in temporary directory.
Never an official CEDATA generation output, never install these fixtures."""
import io,json,sys,zipfile,tempfile,subprocess
from pathlib import Path

TIERS=("leather","copper","iron","gold","diamond","netherite")
BASE=("leather","copper_ingot","iron_ingot","gold_ingot","diamond","netherite_ingot")
def set_json(z,k,v): z.writestr(k,json.dumps(v,separators=(',',':')))
def fixture(path,mixed=False):
  mc=io.BytesIO()
  with zipfile.ZipFile(mc,"w") as z:
    for t in TIERS:
      item='test:fixture/'+t
      rules=[{'controller.render.authored_test.hand':"context.item_slot == 'main_hand' || context.item_slot != 'head'" if mixed and t=='iron' else "context.item_slot == 'main_hand'"},{'controller.render.authored_test.offhand':"context.item_slot == 'off_hand'"}]
      set_json(z,'attachables/authored_test/'+t+'.json',{'format_version':'1.10.0','minecraft:attachable':{'description':{'identifier':item,'render_controllers':rules}}})
  with zipfile.ZipFile(path,'w') as z:
    set_json(z,"craftengine/fonts.json",{"gui_images":{"dogbackpacks:gui":dict.fromkeys(range(718),"mock")}})
    set_json(z,"craftengine/blocks.json",{"entries":[]})
    items=[{"model":f"dogbackpacks:backpack/{t}","item_type":f"minecraft:{m}","components":{"minecraft:equippable":{"slot":"chest"},"minecraft:max_stack_size":1},"variants":[{"bedrock_identifier":f"test:fixture/{t}"}]} for t,m in zip(TIERS,BASE)]
    items +=[{"model":f"dogbackpacks:ground_original/{t}{s}"} for t in TIERS for s in ("","_diagonal")]
    set_json(z,"craftengine/items.json",{"entries":items})
    z.writestr('client.mcpack',mc.getvalue())

own=Path(sys.argv[1])
app=Path(__file__).with_name('BuildNativeWear.py')
with tempfile.TemporaryDirectory(prefix='dogwear-only-test-') as tmp:
  tmp=Path(tmp); made=tmp/'never-deploy.cedata'; no=tmp/'ambiguous.cedata'; out=tmp/'mock-merged.mcpack'
  fixture(made);fixture(no,True)
  ret=subprocess.run([sys.executable,str(app),str(made),str(own),str(out)],check=True,capture_output=True,text=True)
  assert 'target' in ret.stdout
  with zipfile.ZipFile(out) as z, zipfile.ZipFile(own) as old:
    for path in ['models/entity/dbp/native138.geo.json','render_controllers/dbp/fused142.json','attachables/golden_chestplate.player.json']:
      assert z.read(path)==old.read(path),path
    for index,t in enumerate(TIERS,1):
      paths=[n for n in z.namelist() if n.endswith('/'+t+'.player.json') and '/ordinary26121/' in n]
      assert len(paths)==1,paths
      desc=json.loads(z.read(paths[0]))['minecraft:attachable']['description']
      assert desc['identifier']=='test:fixture/'+t+'.player'
      assert len(desc['render_controllers'])==5
      base=desc['render_controllers'][:2]
      assert base==[{'controller.render.authored_test.hand':"context.item_slot == 'main_hand'"},{'controller.render.authored_test.offhand':"context.item_slot == 'off_hand'"}]
      for new in desc['render_controllers'][2:]:
        condition=next(iter(new.values()))
        assert '!context.is_first_person' in condition and "context.item_slot != 'main_hand'" in condition and "context.item_slot != 'off_hand'" in condition
        assert "property('dogbackpacks:native_worn140')) == "+str(index) in condition and 'fused_tier142' not in condition
      print(f'PASS {t}: one chest attachable, original hands unchanged, first person/other slots excluded, no fused selectors')
  bad=tmp/'never-written.mcpack'
  ret=subprocess.run([sys.executable,str(app),str(no),str(own),str(bad)],capture_output=True,text=True)
  assert ret.returncode!=0 and 'hand-only' in ret.stderr and not bad.exists()
  print('PASS unsafe mixed chest/hand rule refused; original fused attachable, controllers and geometry byte-identical')
