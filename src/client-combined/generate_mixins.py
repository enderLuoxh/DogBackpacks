from pathlib import Path
import json
root=Path(__file__).resolve().parent
res=root/'resources'; java=root/'generated'
res.mkdir(exist_ok=True); java.mkdir(exist_ok=True)
report=json.loads((root/'abi-results.json').read_text(encoding='utf8'))
symbols={};tab=[]
for row in report['rows']:
    rend,method,ds=row['render']; sig=method+ds
    key=(rend,sig,row['cull'])
    if key not in symbols:
        n=f"DisplayViewRoute{len(symbols)}"
        symbols[key]=n
        st=("java.lang.Object" if not row['cull'] else "java.lang.Boolean")
        ann="true" if row['cull'] else "false"
        location="HEAD" if row['cull'] else "TAIL"
        extra=("CallbackInfoReturnable<Boolean>" if row['cull'] else "CallbackInfo")
        args=(", double x,double y,double z" if row['cull'] else ", float tick")
        body=("if(ViewRuntime.hideBeforeRender(entity))ci.setReturnValue(false);" if row['cull'] else "ViewRuntime.check(entity,frame);")
        src=f'''package cn.bigblackdog.backpacks.client.view.mixin;
import cn.bigblackdog.backpacks.client.ViewRuntime;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(targets="{rend.replace('/', '.')}",remap=false)
abstract class {n} {{
    @Inject(method="{sig}",at=@At("{location}"),cancellable={ann},remap=false,require=0)
    private void dogbackpacks$ownView(@Coerce Object entity,@Coerce Object frame{args},{extra} ci){{
        {body}
    }}
}}
'''
        (java/(n+'.java')).write_text(src,encoding='utf8')
    n=symbols[key]
    tab.append('\t'.join(map(str,(row['version'],row['java'],row['namespace'],n,rend,method,ds,*(x for triple in row['bind'] for x in triple)))))
(res/'dogbackpacks_client_view.tsv').write_text('\n'.join(tab)+'\n',encoding='utf8')
ids=[v.strip() for v in (root/'metadata'/'release-ids.txt').read_text(encoding='utf-8-sig').splitlines() if v.strip()]
manifest={
    "schemaVersion":1, "id":"dogbackpacks_client_companion","version":"0.3.0",
    "name":"DogBackpacks Client Companion", "description":"Local first-person backpack view and optional, exact-match printer adapter.","environment":"client",
    "entrypoints":{"client":["cn.bigblackdog.backpacks.client.ClientEntrypoint"]},
    "mixins":["dogbackpacks-client-view.mixins.json","dogbackpacks-client-printer.mixins.json"],
    "depends":{"fabricloader":">=0.20.1","minecraft":["="+v for v in ids],"java":">=21"},
    "suggests":{"fabric-networking-api-v1":"*"},
    "breaks":{"dogbackpacks_self_view":"*","dogbackpacks_printer_companion":"*"}
}
for k,x in {
 "fabric.mod.json":manifest,
 "dogbackpacks-client-view.mixins.json":{
  "required":False, "package":"cn.bigblackdog.backpacks.client.view.mixin","compatibilityLevel":"JAVA_21",
  "plugin":"cn.bigblackdog.backpacks.client.OptionalViewGate","injectors":{"defaultRequire":0}},
 "dogbackpacks-client-printer.mixins.json":{
  "required":False,"package":"work.jzrxh.dogbackpacks.printer.mixin","compatibilityLevel":"JAVA_21",
  "plugin":"cn.bigblackdog.backpacks.client.OptionalPrinterGate","injectors":{"defaultRequire":1}},
 }.items():
    (res/k).write_text(json.dumps(x,indent=2)+'\n',encoding='utf8')
print("VIEW_ABI_ROUTES",len(tab),"hooks",len(symbols),"Fabric releases",len(ids))
