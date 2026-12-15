"""StarPool SEA03. Isolated build from sealed R28; no repo or working-copy writes."""
from pathlib import Path
import hashlib, json, subprocess, shlex, shutil, os, sys, tempfile
p=Path(__file__).resolve().parent; root=p.parents[1]
base=root/'01_PICO_App/Current_Runtime_R28'; src=base/'app-proj'
hashf=lambda f:hashlib.sha256(f.read_bytes()).hexdigest()
manifest=json.loads((base/'Evidence/R28Native/source-manifest.json').read_text())
for n,h in manifest.items(): assert hashf(src/n)==h, n
assert shutil.disk_usage(root).free>1.5*2**30
v=sys.argv[1]; assert v in ['v15b_living_ocean']
qa=root/'06_QA/Sea03'/v
if sys.argv[2]=='stage':
 qa.mkdir(parents=True,exist_ok=True)
 stage=Path(tempfile.mkdtemp(prefix='Sea03-'))
 (qa/'stage.txt').write_text(str(stage))
 (qa/'source-R28.json').write_text(json.dumps(manifest,indent=1))
 (stage/'app').mkdir()
 for n in ['gradle','gradlew','gradle.properties','settings.gradle.kts','build.gradle.kts','app/build.gradle.kts','app/proguard-rules.pro','local.properties','editor-asset','app/src']:
  f=src/n
  if f.is_dir():shutil.copytree(f,stage/n,ignore=shutil.ignore_patterns('UserSettings','.CacheData','*.log','.DS_Store','underwater-v2.bundle','underwater-v2.scenes.json'))
  else:shutil.copy2(f,stage/n)
 print('STAGED',stage)
else:
 stage=Path((qa/'stage.txt').read_text()); assert stage.name.startswith('Sea03-') and stage.is_dir()
asset=stage/'app/src/main/assets/models'; shaders=stage/'editor-asset/UnderwaterContent/Sources/Assets/Shaders/v3'
kt=stage/'app/src/main/java/com/yidianmofa/starpool/underwater'
def run(cmd,log,timeout):
 print('RUN',cmd,flush=True)
 with open(qa/log,'w') as f:
  r=subprocess.run(shlex.split(cmd),cwd=stage,stdout=f,stderr=subprocess.STDOUT,timeout=timeout)
 print((qa/log).read_text()[-1400:],flush=True)
 r.check_returncode()
if sys.argv[2]=='pack':
 usda=stage/'editor-asset/UnderwaterContent/Sources/Scenes/V2Materials.usda'
 if 'inputs:uv1' not in usda.read_text().split('def Material "Mat_OceanRock"')[0]:
  exec((p/'sandgraph.py').read_text())
 for f in p.glob('v3_*.glsl'):shutil.copy2(f,shaders/f.name)
 common_src=(src/'editor-asset/UnderwaterContent/Sources/Assets/Shaders/v3/v3_common.glsl').read_text()
 (shaders/'v3_common.glsl').write_text(common_src+'\n'+(p/'optics.glsl').read_text())
 shutil.rmtree(stage/'editor-asset/UnderwaterContent/.CacheData', ignore_errors=True)
 shutil.rmtree(stage/'editor-asset/UnderwaterContent/UserSettings', ignore_errors=True)
 for old in [asset.parent/'underwater-v2.bundle', asset.parent/'underwater-v2.scenes.json']:
  if old.exists(): old.unlink()
 run('pico-cli editor pack --project editor-asset/UnderwaterContent/UnderwaterContent.spatialproject --target-app-root . --bundle-name underwater-v2 --format plain','pack.log',150)
 bundle=asset.parent/'underwater-v2.bundle'
 assert bundle.exists() and hashf(bundle)!=hashf(src/'app/src/main/assets/underwater-v2.bundle')
 from bundle_check import verify; verify(bundle)
 print('NEW BUNDLE',hashf(bundle))
if sys.argv[2]=='geo':
 run('python3 -B '+shlex.quote(str(p/'geology.py'))+' '+shlex.quote(str(asset)), 'geology.log',70)
if sys.argv[2]=='build':
 assert (asset.parent/'underwater-v2.bundle').is_file()
 exec((p/'patch.py').read_text())
 run('python3 -B '+shlex.quote(str(p/'verify15.py')), 'verify15.log',30)
 run('./gradlew --offline --max-workers=2 -PdirectorSuffix=sea03 assembleDebug testDebugUnitTest --console=plain','build.log',130)
 apk=root/'08_Releases/Sea03'/('StarPool-Sea03-'+v+'.apk')
 if apk.exists(): apk.unlink()
 shutil.copy2(stage/'app/build/outputs/apk/debug/app-debug.apk',apk)
 run('aapt dump badging '+shlex.quote(str(apk)),'apk-info.txt',10)
 run('apksigner verify --verbose '+shlex.quote(str(apk)),'apk-sign.txt',20)
 assert "package: name='com.yidianmofa.starpool.underwater.sea03'" in (qa/'apk-info.txt').read_text()
 for n,h in manifest.items(): assert hashf(src/n)==h,n
 (qa/'apk.sha256').write_text(hashf(apk)+'  '+apk.name+'\n')
 (qa/'candidate.json').write_text(json.dumps({str(f.relative_to(stage)):hashf(f) for q in [stage/'app/src',shaders] for f in q.rglob('*') if f.is_file()},indent=1))
 shutil.copytree(p,qa/'overlay',ignore=shutil.ignore_patterns('__pycache__','V8-CODEX*'),dirs_exist_ok=True)
 print('SEA03 READY',hashf(apk))
