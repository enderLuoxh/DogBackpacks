from zipfile import ZipFile, ZIP_DEFLATED
from pathlib import Path
from copy import copy
import sys, hashlib, subprocess, shutil
def sha(p):return hashlib.sha256(p.read_bytes()).hexdigest().upper()
own=Path(__file__).resolve().parent
org=Path(r'D:\project\DogBackpacks-Bedrock-HandColor-R13-20261227\candidate')
base=next(org.glob('*1.0.jar'))
assert sha(base)=='BC53B3088C2EAAE04B7160D35B6967E77B0257629A406744E030285FD70BB99C'
out=own/'combined-candidate'; out.mkdir(exist_ok=True)
tmp=own/'combined-build'; tmp.mkdir(exist_ok=True)
sdk=Path(r'D:\project\DogBackpacks-Visual-R11-20261226\lib')
j=Path(r'D:\Java\25\bin')
subprocess.run([str(j/'javac.exe'),'-proc:none','-encoding','UTF-8','-cp',f'{base};{sdk}/*','-d',str(tmp),str(own/'JavaRenderTint.java'),str(own/'WireRenderCopies.java')],check=True)
P='cn/bigblackdog/backpacks/menu/'
m=P+'NmsMenuData.class'; h=P+'JavaRenderTint.class'
before=tmp/'old-NmsMenuData.class'; after=tmp/'new-NmsMenuData.class'
with ZipFile(base) as a:
 names=set(a.namelist())
 assert h not in names
 assert not any(x.upper().endswith(('.SF','.DSA','.RSA','.EC')) and x.upper().startswith('META-INF/') for x in names)
 before.write_bytes(a.read(m))
 subprocess.run([str(j/'java.exe'),'-cp',f'{tmp};{sdk}/*','WireRenderCopies',str(before),str(after)],check=True)
 with ZipFile(out/base.name,'w',ZIP_DEFLATED,compresslevel=6) as b:
  for i in a.infolist():b.writestr(copy(i), after.read_bytes() if i.filename==m else a.read(i.filename))
  b.writestr(h,(tmp/h).read_bytes())
 with ZipFile(out/base.name) as b:
  assert b.testzip() is None and len(b.namelist())==len(a.namelist())+1
  assert set(b.namelist())==names|{h}
  assert all(a.read(n)==b.read(n) for n in names if n!=m)
 for x in org.iterdir():
  if x.suffix in {'.jar','.mcpack'} and x != base:
   shutil.copyfile(x,out/x.name)
   assert sha(out/x.name)==sha(x)
 print('Derived from',sha(base),'with only two own class entries changed')
 (out/'SHA256SUMS.txt').write_text(''.join(f'{sha(p)}  {p.name}\n' for p in sorted(out.iterdir()) if p.suffix in {'.jar','.mcpack'}),encoding='utf-8')
 print((out/'SHA256SUMS.txt').read_text(encoding='utf-8'))
