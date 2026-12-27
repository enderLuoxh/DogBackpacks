from pathlib import Path
from zipfile import ZipFile,ZipInfo,ZIP_DEFLATED
from hashlib import sha256
from struct import unpack_from
import sys,json,re
root=Path(__file__).resolve().parent
original=Path(sys.argv[1])
raw=original.read_bytes()
assert sha256(raw).hexdigest()=="f782bfad77af78fa358ab720771d90807f039ba19cbaea0588e51bc4fb201ea4"
out={}
prefix='work/jzrxh/dogbackpacks/printer/'
with ZipFile(original) as f:
    for n in f.namelist():
        if n==prefix+'UniversalInitializer.class' or n.startswith(prefix) and n.endswith('.class') or n=='dogbackpacks_printer_routes.tsv':
            raw=f.read(n)
            out[n]=raw
replace={}
for p in sorted((root/'classes').rglob('*.class')):
    n=p.relative_to(root/'classes').as_posix()
    assert n.startswith(('cn/bigblackdog/backpacks/',prefix+'mixin/')),n
    raw=p.read_bytes()
    assert unpack_from('>H',raw,6)[0]==65,(n,"not Java21")
    if n in out:replace[n]=sha256(out[n]).hexdigest()
    out[n]=raw
assert len(replace)==4,replace
for p in (root/'resources').iterdir():out[p.name]=p.read_bytes()
assert all(not n.startswith(('net/','me/aleksilassila/','org/','com/')) and not n.endswith('.jar') for n in out)
assert all(not n.endswith('source') for n in out)
meta=json.loads(out['fabric.mod.json'])
assert meta['id']=='dogbackpacks_client_companion'
assert len(meta['depends']['minecraft'])==19
branches=out['dogbackpacks_client_view.tsv'].decode().splitlines()
assert len(branches)==len(set(s.split('\t')[0] for s in branches))
printer=[x.split(chr(9)) for x in out['dogbackpacks_printer_routes.tsv'].decode().splitlines()]
assert len(printer)==23 and len({(x[0],x[1],x[3]) for x in printer})==21
f=root/'[背包客户端]DogBackpacks-View-Printer-Fabric-0.3.0.jar'
with ZipFile(f,'w',ZIP_DEFLATED,compresslevel=9) as z:
    for n,b in sorted(out.items()):
        info=ZipInfo(n,(1980,1,1,0,0,0));info.compress_type=ZIP_DEFLATED
        z.writestr(info,b)
print(f'COMBINED_PACKAGE_PASS entries={len(out)} view={len(branches)} printer=21 SHA256={sha256(f.read_bytes()).hexdigest()}')
