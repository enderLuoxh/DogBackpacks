from zipfile import ZipFile
from pathlib import Path
import hashlib,subprocess,shutil
from copy import copy
def sha(p):return hashlib.sha256(p.read_bytes()).hexdigest().upper()
own=Path(__file__).resolve().parent
prev=Path(r'D:\project\DogBackpacks-JavaDye-R12-20261226')
base=next((prev/'combined-candidate').glob('*1.0.jar'))
assert sha(base)=='7404E1074404BCCF51BBA2999A6D42AE039AB73C2D7B2701467ADE4C0CDD29D7'
sdk=Path(r'D:\project\DogBackpacks-Visual-R11-20261226\lib')
java=Path(r'D:\Java\25\bin')
out=own/'candidate'; out.mkdir(exist_ok=True)
tmp=own/'classes'; tmp.mkdir(exist_ok=True)
subprocess.run([str(java/'javac.exe'),'-cp',str(sdk/'*'),'-encoding','UTF-8','-d',str(tmp),str(own/'WireGround14.java')],check=True)
m='cn/bigblackdog/backpacks/integration/GroundDye140.class'
with ZipFile(base) as z:
 old=tmp/'old.class'; new=tmp/'new.class'; old.write_bytes(z.read(m))
 subprocess.run([str(java/'java.exe'),'-cp',f'{tmp};{sdk}/*','WireGround14',str(old),str(new)],check=True)
 with ZipFile(out/base.name,'w') as w:
  for i in z.infolist():w.writestr(copy(i),new.read_bytes() if i.filename==m else z.read(i.filename))
 with ZipFile(out/base.name) as w:
  assert w.testzip() is None and set(w.namelist())==set(z.namelist()) and len(w.namelist())==len(z.namelist())
  assert all(z.read(n)==w.read(n) for n in z.namelist() if n!=m)
for x in (prev/'combined-candidate').iterdir():
 if x.suffix in {'.jar','.mcpack'} and x.name!=base.name:
  shutil.copyfile(x,out/x.name);assert sha(x)==sha(out/x.name)
x=prev/'DogBackpacks-R12-JavaDye-LOCAL-REFERENCE.zip'
shutil.copyfile(x,out/x.name)
assert sha(x)==sha(out/x.name)
(out/'SHA256SUMS.txt').write_text(''.join(f'{sha(p)}  {p.name}\n' for p in sorted(out.iterdir()) if p.suffix!='.txt'),encoding='utf-8')
print((out/'SHA256SUMS.txt').read_text(encoding='utf-8'))
