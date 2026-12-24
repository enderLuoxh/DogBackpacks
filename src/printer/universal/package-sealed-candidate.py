from pathlib import Path
import hashlib,json,zipfile
d=Path.cwd()
p=d/'DogBackpacks-Printer-Companion-0.2.3-universal-OFFLINE.jar'
names=set()
with zipfile.ZipFile(p,'w') as out:
    for folder in ('seed','classes'):
        base=d/folder
        for f in sorted(base.rglob('*')):
            if not f.is_file(): continue
            rel=f.relative_to(base).as_posix()
            assert rel not in names
            assert rel.endswith('.class') or rel in {'fabric.mod.json','dogbackpacks_printer_routes.tsv','dogbackpacks_printer_universal.mixins.json'}
            assert not rel.endswith('GateChecks.class')
            info=zipfile.ZipInfo(rel,(2026,12,24,0,0,0));info.compress_type=zipfile.ZIP_DEFLATED
            out.writestr(info,f.read_bytes())
            names.add(rel)
with zipfile.ZipFile(p) as z:
    assert z.testzip() is None
    assert len(z.namelist())==len(set(z.namelist()))
    cfg=json.loads(z.read('dogbackpacks_printer_universal.mixins.json'))
    assert 'client' not in cfg and 'mixins' not in cfg
    assert sum('.mixin.' in name.replace('/','.') for name in names)==4
print(p.name,hashlib.sha256(p.read_bytes()).hexdigest().upper())
