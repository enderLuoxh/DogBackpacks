from pathlib import Path
from zipfile import ZipFile
import re,struct,sys,json,hashlib

root=Path(__file__).resolve().parent
def file_sha(p,a="sha1"):
    with open(p,"rb") as s: return hashlib.file_digest(s,a).hexdigest()

def desc(t):
    t=t.strip()
    p=''
    while t.endswith('[]'):p+='[';t=t[:-2]
    return p+({'byte':'B','char':'C','double':'D','float':'F','int':'I','long':'J','short':'S','boolean':'Z','void':'V'}.get(t) or 'L'+t.replace('.','/')+';')

klass_desc=re.compile(r'L([^;]+);')
def subst(d,c):
    return klass_desc.sub(lambda m:'L'+c.get(m.group(1),m.group(1))+';',d)

def official(p):
    names={}; fields={}; methods={}; cls=None
    for line in p.read_text(encoding='utf-8-sig').splitlines():
        if not line or line.startswith('#'):continue
        if not line[0].isspace():
            x=re.fullmatch(r'(.+) -> ([^:]+):',line)
            if x:
                cls=x[1].replace('.','/')
                names[cls]=x[2].replace('.','/')
            continue
        if not cls or ' -> ' not in line:continue
        line,obf=line.strip().rsplit(' -> ',1)
        line=re.sub(r'^(?:\d+:\d+:)+','',line)
        if '(' in line:
            m=re.match(r'([^ ]+) ([^(]+)\(([^)]*)\)',line)
            if m:
                ret,name,args=m.groups()
                methods.setdefault((cls,name,'('+''.join(map(desc,args.split(',')))+')'+desc(ret) if args else '()'+desc(ret)),obf)
        else:
            t,name=line.split(' ',1)
            fields[(cls,name,desc(t))]=obf
    return names,fields,methods
def inter(p):
    cn={}; fn={}; mn={}; cls=None
    with ZipFile(p) as z:
        for line in z.read('mappings/mappings.tiny').decode().splitlines():
            t=line.split('\t')
            if t[0]=='tiny':assert t[3:] == ['official','intermediary']
            elif t[0]=='c':cls=t[1];cn[cls]=t[2]
            elif t[0]=='' and t[1]=='f':fn[(cls,t[3],t[2])]=t[4]
            elif t[0]=='' and t[1]=='m':mn[(cls,t[3],t[2])]=t[4]
    return cn,fn,mn

class Class:
    def __init__(self,blob):
        self.data=blob
        assert blob[:4]==b'\xca\xfe\xba\xbe'
        self.pos=8
        self.cp=[None]*self.u2()
        j=1
        while j<len(self.cp):
            t=self.u1()
            if t==1:
                ln=self.u2(); self.cp[j]=blob[self.pos:self.pos+ln].decode('utf-8',errors='replace');self.pos+=ln
            elif t in (3,4):self.pos+=4
            elif t in (5,6):self.pos+=8;j+=1
            elif t in (7,8,16,19,20):self.cp[j]=self.u2()
            elif t in (9,10,11,12,17,18):self.pos+=4
            elif t==15:self.pos+=3
            else:raise ValueError(t)
            j+=1
        self.acc=self.u2();self.own=self.name(self.u2());self.parent=self.name(self.u2())
        self.impl=[self.name(self.u2()) for _ in range(self.u2())]
        self.fields=self.members()
        self.methods=self.members()
    def name(self,idx):return self.cp[self.cp[idx]] if idx else None
    def u1(self):v=self.data[self.pos];self.pos+=1;return v
    def u2(self):v=struct.unpack_from('>H',self.data,self.pos)[0];self.pos+=2;return v
    def u4(self):v=struct.unpack_from('>I',self.data,self.pos)[0];self.pos+=4;return v
    def members(self):
        result={}
        for _ in range(self.u2()):
            acc=self.u2();name=self.cp[self.u2()];d=self.cp[self.u2()]
            result[(name,d)]=acc
            for __ in range(self.u2()):
                at=self.u2();ln=self.u4();self.pos+=ln
        return result

class Abi:
    def __init__(self,d):
        manifest=json.loads((d/'manifest.json').read_text('utf-8'))
        self.version=d.name; self.java=manifest['javaVersion']['majorVersion']
        assert manifest['id']==self.version
        client=d/'client.jar'
        if not client.exists():raise ValueError("client binary missing")
        assert file_sha(client)==manifest['downloads']['client']['sha1']
        self.z=ZipFile(client)
        self.cache={}
        if self.version.startswith('1.21'):
            p=d/'client-mappings.txt';assert file_sha(p)==manifest['downloads']['client_mappings']['sha1']
            self.na,self.nf,self.nm=official(p);self.rt,self.rf,self.rm=inter(d/'intermediary.jar')
            self.namespace='intermediary'
        else:
            self.na={};self.nf={};self.nm={};self.rt={};self.rf={};self.rm={}
            self.namespace='official'
        self.reverse={v:k for k,v in self.na.items()}
        self.data={'version':self.version,'java':self.java,'namespace':self.namespace,'clientSha1':manifest['downloads']['client']['sha1']}
    def C(self,n):
        n=n.replace('.','/')
        ob=self.na.get(n,n)
        return self.rt.get(ob,ob)
    def cfile(self,ob):
        if ob not in self.cache:
            self.cache[ob]=Class(self.z.read(ob+'.class'))
        return self.cache[ob]
    def choose(self,*names):
        for a in names:
            n=a.replace('.','/')
            ob=self.na.get(n,n)
            if ob+'.class' in self.z.namelist():return n
        raise ValueError("Absent class "+repr(names))
    def field(self,owner,name,t,static=False):
        owner=owner.replace('.','/');d=desc(t)
        ob=self.na.get(owner,owner)
        on=self.nf.get((owner,name,d),name)
        od=subst(d,self.na)
        members=self.cfile(ob).fields
        acc=members.get((on,od),0)
        if not acc&1 or bool(acc&8)!=static:raise ValueError("No public field "+str((self.version,owner,name,d,on,od)))
        return [self.C(owner), self.rf.get((ob,on,od),on), subst(od,self.rt)]
    def method(self,owner,name,ret,*arg,static=False,inherited=False):
        owner=owner.replace('.','/')
        d='('+''.join(map(desc,arg))+')'+desc(ret)
        ob=self.na.get(owner,owner); od=subst(d,self.na)
        def search(cur):
            original=self.reverse.get(cur,cur)
            key=self.nm.get((original,name,d),name)
            cl=self.cfile(cur);acc=cl.methods.get((key,od),0)
            if (acc&1) and bool(acc&8)==static:
                return [cur,key]
            if inherited:
                for base in [*cl.impl,cl.parent]:
                    if base and base+'.class' in self.z.namelist():
                        r=search(base)
                        if r:return r
            return None
        result=search(ob)
        if not result:raise ValueError("No public method "+str((self.version,owner,name,d,od)))
        cur,key=result
        return [self.C(owner), self.rm.get((cur,key,od),key), subst(od,self.rt)]
    def run(self):
        className=self.choose
        ident=className('net.minecraft.resources.Identifier','net.minecraft.resources.ResourceLocation')
        mc=className('net.minecraft.client.Minecraft')
        options=className('net.minecraft.client.Options')
        cam=className('net.minecraft.client.CameraType')
        ent=className('net.minecraft.world.entity.Entity')
        player=className('net.minecraft.client.player.LocalPlayer')
        item=className('net.minecraft.world.entity.Display$ItemDisplay')
        im=className('net.minecraft.world.entity.Display$ItemDisplay$ItemRenderState')
        ct=className('net.minecraft.core.component.DataComponentType')
        dc=className('net.minecraft.core.component.DataComponents')
        stack=className('net.minecraft.world.item.ItemStack')
        rs=className('net.minecraft.client.renderer.entity.state.ItemDisplayEntityRenderState')
        isOld=self.version in ('1.21.2','1.21.3')
        if isOld:
            renderer=className('net.minecraft.client.renderer.entity.EntityRenderer')
            fr=className('net.minecraft.client.renderer.culling.Frustum')
            self.data['render']=self.method(renderer,'shouldRender','boolean',ent,fr,'double','double','double')
            self.data['cull']=True
            stateTail=[["-","-","-"],["-","-","-"]]
        else:
            irs=className('net.minecraft.client.renderer.item.ItemStackRenderState')
            renderer=className('net.minecraft.client.renderer.entity.DisplayRenderer$ItemDisplayRenderer')
            self.data['render']=self.method(renderer,'extractRenderState','void',item,rs,'float')
            self.data['cull']=False
            stateTail=[self.field(rs,'item',irs),self.method(irs,'clear','void')]
        self.data['bind']=[
            self.method(mc,'getInstance',mc,static=True),self.field(mc,'player',player),self.method(mc,'getCameraEntity',ent),self.field(mc,'options',options),
            self.method(options,'getCameraType',cam),self.method(cam,'isFirstPerson','boolean'),self.method(item,'getVehicle',ent,inherited=True),
            self.method(item,'itemRenderState',im),self.method(im,'itemStack',stack),self.field(dc,'ITEM_MODEL',ct,static=True),
            self.method(stack,'get','java.lang.Object',ct,inherited=True),
            self.method(ident,'getNamespace','java.lang.String'),self.method(ident,'getPath','java.lang.String'),
            *stateTail]
        return self.data

rows=[];gaps={}
for v in (root/'metadata/release-ids.txt').read_text(encoding='utf-8-sig').splitlines():
    v=v.strip()
    if not v:continue
    if v in ('1.21','1.21.1'):
        gaps[v]="Mojang introduced minecraft:item_model in 1.21.2; safe identity signal missing"
        continue
    try:
        a=Abi(root/'abi-input'/v)
        try:rows.append(a.run())
        finally:a.z.close()
    except Exception as e:
        gaps[v]=str(e); print("ABI_UNVERIFIED",v,e)
for x in rows: print('ABI_VERIFIED',x['version'],x['namespace'],x['java'],
    '.'.join(x['render'][:2]),x['render'][2])
report={'rows':rows,'gaps':gaps}
(root/'abi-results.json').write_text(json.dumps(report,indent=2)+'\n',encoding='utf8')
