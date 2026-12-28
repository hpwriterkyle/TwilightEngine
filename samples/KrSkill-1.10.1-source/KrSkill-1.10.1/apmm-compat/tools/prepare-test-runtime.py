# Relocate the local Kotlin 1.8 stdlib for AP's runtime namespace, for offline tests only.
import sys,zipfile,struct,pathlib
source=pathlib.Path(sys.argv[1]); target=pathlib.Path(sys.argv[2]); target.parent.mkdir(parents=True,exist_ok=True)
def relocate(data):
 count=struct.unpack_from('>H',data,8)[0]; pos=10; chunks=[data[:10]]; index=1
 while index<count:
  start=pos; tag=data[pos]; pos+=1
  if tag==1:
   size=struct.unpack_from('>H',data,pos)[0];pos+=2
   value=data[pos:pos+size].replace(b'kotlin/',b'kotlin180/').replace(b'kotlin.',b'kotlin180.');pos+=size
   chunks.append(bytes([tag])+struct.pack('>H',len(value))+value)
  else:
   size={3:4,4:4,5:8,6:8,7:2,8:2,9:4,10:4,11:4,12:4,15:3,16:2,17:4,18:4,19:2,20:2}[tag];pos+=size;chunks.append(data[start:pos])
   if tag in (5,6):index+=1
  index+=1
 chunks.append(data[pos:]);return b''.join(chunks)
with zipfile.ZipFile(source) as src,zipfile.ZipFile(target,'w',zipfile.ZIP_DEFLATED) as dst:
 for name in src.namelist():
  if name.startswith('META-INF/') or name.endswith('/'):continue
  value=src.read(name)
  dst.writestr(name.replace('kotlin/','kotlin180/'),relocate(value) if name.endswith('.class') else value)
print(target)
