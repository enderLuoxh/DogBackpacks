import binascii,struct,sys,zlib,json,zipfile
from pathlib import Path
root=Path(sys.argv[1])
out=root/'bedrock-wear-asset-input'/'assets'/'dogbackpacks'
definition=out/'equipment'/'bedrock_wear_anchor.json'
definition.parent.mkdir(parents=True,exist_ok=True)
definition.write_text('{"layers":{"humanoid":[{"texture":"dogbackpacks:bedrock_wear_anchor"}]}}',encoding='utf8')
def chunk(k,b):
 return struct.pack(">I",len(b))+k+b+struct.pack(">I",binascii.crc32(k+b)&0xffffffff)
body=out/'textures'/'entity'/'equipment'/'humanoid'/'bedrock_wear_anchor.png'
body.parent.mkdir(parents=True,exist_ok=True)
body.write_bytes(b'\x89PNG\r\n\x1a\n'+chunk(b'IHDR',struct.pack(">IIBBBBB",64,32,8,6,0,0,0))+chunk(b'IDAT',zlib.compress(bytes(32*(1+64*4))))+chunk(b'IEND',b''))
base=root/'manufacturer-output'/'resource_pack.zip'
with zipfile.ZipFile(base) as old,zipfile.ZipFile(root/'equipment-test-input.zip','w',zipfile.ZIP_DEFLATED) as target:
 for e in old.infolist():
  target.writestr(e,old.read(e))
 for file in (definition,body):
  name=file.relative_to(root/'bedrock-wear-asset-input').as_posix()
  assert name not in old.namelist()
  target.write(file,name)
