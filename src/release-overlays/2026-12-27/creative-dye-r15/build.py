from zipfile import ZipFile
from pathlib import Path
import hashlib,subprocess,shutil
from copy import copy
def sha(p):return hashlib.sha256(p.read_bytes()).hexdigest().upper()
d=Path(__file__).resolve().parent
r=d.parent/'DogBackpacks-JavaDye-R14-20261226'/'candidate'
p=next(r.glob('*1.0.jar'))
assert sha(p)=='63FD6FC43D893815F163711BE46049A03561109CE3A555297CC5AED6928D386C'
jdk=Path(r'D:\Java\25\bin')
lib=Path(r'D:\project\DogBackpacks-Visual-R11-20261226\lib')
cl=d/'classes'
subprocess.run([str(jdk/'javac.exe'),'-proc:none','-encoding','UTF-8','-cp',f'{p};{lib}/*;{lib}/upstream1352.bin','-d',str(cl),str(d/'CreativeDyeEcho15.java'),str(d/'WireCreativeDyeEcho15.java')],check=True)
pkg='cn/bigblackdog/backpacks/integration/'
m=pkg+'CreativeBagMoves.class';t=pkg+'CreativeDyeEcho15.class'
out=d/'candidate';out.mkdir(exist_ok=True);dst=out/p.name
with ZipFile(p) as z:
 a=cl/'old.class';b=cl/'new.class';a.write_bytes(z.read(m))
 subprocess.run([str(jdk/'java.exe'),'-cp',f'{cl};{lib}/*','WireCreativeDyeEcho15',str(a),str(b)],check=True)
 with ZipFile(dst,'w') as w:
  for i in z.infolist():w.writestr(copy(i),b.read_bytes() if i.filename==m else z.read(i.filename))
  w.write(cl/t,t)
 with ZipFile(dst) as w:
  assert w.testzip() is None
  assert all(z.read(n)==w.read(n) for n in z.namelist() if n!=m)
for x in r.iterdir():
 if x!=p and x.suffix in {'.jar','.mcpack','.zip'}:
  shutil.copyfile(x,out/x.name);assert sha(x)==sha(out/x.name)
(out/'SHA256SUMS.txt').write_text(''.join(f'{sha(p)}  {p.name}\n' for p in sorted(out.iterdir()) if p.suffix!='.txt'),encoding='utf-8')
print((out/'SHA256SUMS.txt').read_text(encoding='utf-8'))
