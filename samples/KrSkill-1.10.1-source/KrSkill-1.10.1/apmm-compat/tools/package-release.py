"""Package the built plugin with source, examples, and fresh Maven verification."""
import pathlib, zipfile, json, hashlib, shutil, xml.etree.ElementTree as ET
root=pathlib.Path(__file__).resolve().parents[1]
ns={'m':'http://maven.apache.org/POM/4.0.0'}
version=ET.parse(root/'pom.xml').getroot().find('m:version',ns).text
out=root.parent/'dist'/('krdamageap-'+version)
out.mkdir(parents=True,exist_ok=True)
jarname='KrDamageAP-'+version+'.jar'
shutil.copy2(root/'target'/jarname,out/jarname)
shutil.copy2(root/'README.md',out/'安装与变更说明.md')
shutil.copy2(root/'src/main/resources/examples.yml',out/'examples.yml')
with zipfile.ZipFile(out/('KrDamageAP-'+version+'-source.zip'),'w',zipfile.ZIP_DEFLATED) as archive:
 for file in root.rglob('*'):
  if file.is_file() and not any(p in ('target','.git','__pycache__') for p in file.relative_to(root).parts):
   archive.write(file,'KrDamageAP/'+file.relative_to(root).as_posix())
jar=out/jarname
with zipfile.ZipFile(jar) as archive:
 assert 'cn/kr/apmm/KrDamageAP.class' in archive.namelist()
 assert ('version: '+version) in archive.read('plugin.yml').decode('utf-8')
 assert archive.read('examples.yml')==(root/'src/main/resources/examples.yml').read_bytes()
 assert archive.read('config.yml')==(root/'src/main/resources/config.yml').read_bytes()
 assert not any(n.startswith(('me/monsterxz/','cn/org/bukkit/cranecore/','kotlin180/')) for n in archive.namelist())
tests=[]
for file in sorted((root/'target/surefire-reports').glob('TEST-*.xml')):
 suite=ET.parse(file).getroot()
 tests.append({k:suite.get(k) for k in ('name','tests','failures','errors','skipped')})
assert tests and not any(int(t['failures']) or int(t['errors']) for t in tests)
report={'version':version,'java':'21','mythicmobs':'5.13.0','attributeplus':'3.3.3.5',
 'tests':tests,'passed':sum(int(t['tests'])-int(t['skipped']) for t in tests),
 'skipped':sum(int(t['skipped']) for t in tests),'live_server_tested':False,
 'notes':['MM shared parameter tests run its actual SkillMechanic and line parser with mocked numeric factories and plugin context.',
          'Native AP runtime integration tests require the complete AP/TabooLib server runtime.',
          'Hurt feedback regression checks use mocked Bukkit entities; actual in-game visuals still require verification.',
          'Paper kill-credit regression checks use a reflective setKiller bridge; actual XP pickup still requires a live Paper server check.',
          'Original APMM comparison test is opt-in; not rerun for this release.',
          'Invalid job listeners and passive/dodge effects remain pending; no lore-based effectiveness claim.'],
 'sha256':hashlib.sha256(jar.read_bytes()).hexdigest()}
(out/'verification.json').write_text(json.dumps(report,ensure_ascii=False,indent=2),encoding='utf-8')
print(json.dumps(report,ensure_ascii=False,indent=2))
print(out)
