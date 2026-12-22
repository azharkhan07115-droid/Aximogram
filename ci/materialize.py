#!/usr/bin/env python3
from pathlib import Path
import json,zipfile,urllib.request,hashlib,sys,shutil,subprocess
CI=Path(__file__).resolve().parent;repo=CI.parent;lock=json.loads((CI/'lock.json').read_text());dest=Path(sys.argv[1]).resolve()
if dest.exists() and any(dest.iterdir()): raise SystemExit('Destination must be empty')
dest.mkdir(parents=True,exist_ok=True)
archive=dest.parent/'axiom-upstream.zip'
url='https://codeload.github.com/exteraless/exteraless/zip/'+lock['upstream_commit']
with urllib.request.urlopen(url,timeout=180) as r,archive.open('wb') as f:shutil.copyfileobj(r,f)
def verify(path,expected):
    with path.open('rb') as f: actual=hashlib.file_digest(f,'sha256').hexdigest()
    if actual!=expected:raise SystemExit('SHA256 mismatch: '+str(path))
verify(archive,lock['upstream_archive_sha256']);verify(CI/'axiom-overlay.zip',lock['overlay_sha256'])
def extract(path,strip_root=False):
    with zipfile.ZipFile(path) as z:
        if z.testzip() is not None: raise SystemExit('ZIP CRC failed')
        for i in z.infolist():
            if i.is_dir():continue
            name=i.filename.split('/',1)[1] if strip_root else i.filename
            target=(dest/name).resolve()
            if not target.is_relative_to(dest):raise SystemExit('Unsafe archive path')
            target.parent.mkdir(parents=True,exist_ok=True);target.write_bytes(z.read(i))
            mode=(i.external_attr>>16)&0o777
            if mode:target.chmod(mode)
extract(archive,True);extract(CI/'axiom-overlay.zip');archive.unlink()
# Apply the separately reviewable diagnostics integration to this exact source overlay.
verify(CI/'reporting.patch', lock['reporting_patch_sha256'])
subprocess.run(['git', 'apply', '--check', str(CI/'reporting.patch')], cwd=dest, check=True)
subprocess.run(['git', 'apply', str(CI/'reporting.patch')], cwd=dest, check=True)
# Apply the reviewed account/JNI isolation and owner-credential update.
verify(CI/'native-account-fix.patch', lock['native_account_patch_sha256'])
subprocess.run(['git', 'apply', '--check', str(CI/'native-account-fix.patch')], cwd=dest, check=True)
subprocess.run(['git', 'apply', str(CI/'native-account-fix.patch')], cwd=dest, check=True)
verify(CI/'studio.patch', lock['studio_sha256'])
subprocess.run(['git','apply',str(CI/'studio.patch')],cwd=dest,check=True)
verify(CI/'1277.patch', lock['patch1277_sha256'])
subprocess.run(['git','apply',str(CI/'1277.patch')],cwd=dest,check=True)
verify(CI/'play.patch', lock['play_sha256'])
subprocess.run(['git','apply',str(CI/'play.patch')],cwd=dest,check=True)
verify(CI/'arm.patch', lock['arm_sha256'])
subprocess.run(['git','apply',str(CI/'arm.patch')],cwd=dest,check=True)
verify(CI/'startup.patch', lock['startup_sha256'])
subprocess.run(['git','apply','--check',str(CI/'startup.patch')],cwd=dest,check=True)
subprocess.run(['git','apply',str(CI/'startup.patch')],cwd=dest,check=True)
verify(CI/'immediate-send.patch', lock['immediate_send_sha256'])
subprocess.run(['git','apply','--check',str(CI/'immediate-send.patch')],cwd=dest,check=True)
subprocess.run(['git','apply',str(CI/'immediate-send.patch')],cwd=dest,check=True)
verify(CI/'appearance.patch', lock['appearance_sha256'])
verify(CI/'seaside.jpg', lock['seaside_sha256'])
subprocess.run(['git','apply','--check',str(CI/'appearance.patch')],cwd=dest,check=True)
subprocess.run(['git','apply',str(CI/'appearance.patch')],cwd=dest,check=True)
cover=dest/'TMessagesProj/src/main/res/drawable-nodpi/axiom_seaside.jpg'
cover.parent.mkdir(exist_ok=True,parents=True)
shutil.copyfile(CI/'seaside.jpg',cover)
import base64
verify(CI/'pins.b64',lock['pins_sha256'])
verify(CI/'badge.patch',lock['badge_sha256'])
subprocess.run(['git','apply','--whitespace=error',str(CI/'badge.patch')],cwd=dest,check=True)
cover.with_name('axiom_pins.webp').write_bytes(base64.b64decode((CI/'pins.b64').read_bytes(),validate=True))
verify(CI/'style.patch',lock['style_sha256'])
subprocess.run(['git','apply','--whitespace=error',str(CI/'style.patch')],cwd=dest,check=True)
verify(CI/'pins18.patch',lock['pins18_sha256'])
subprocess.run(['git','apply','--whitespace=error',str(CI/'pins18.patch')],cwd=dest,check=True)
verify(CI/'local19.patch',lock['local19_sha256'])
subprocess.run(['git','apply','--whitespace=error',str(CI/'local19.patch')],cwd=dest,check=True)
(dest/'TMessagesProj/src/main/java/app/exteraless/status/AxiomStyles.java').unlink()
verify(CI/'polish20.patch',lock['polish20_sha256'])
subprocess.run(['git','apply','--whitespace=error',str(CI/'polish20.patch')],cwd=dest,check=True)
# Use only this app's Firebase registration; remove inherited variant configs.
firebase = json.loads((CI/'firebase/google-services.json').read_text())
clients = firebase.get('client', [])
if len(clients) != 1 or clients[0]['client_info']['android_client_info']['package_name'] != 'com.axiomgram.app':
    raise SystemExit('Firebase configuration must contain only com.axiomgram.app')
for inherited in (dest/'TMessagesProj').rglob('google-services.json'):
    inherited.unlink()
(dest/'TMessagesProj/google-services.json').write_text(json.dumps(firebase, indent=2)+'\n')
# Export before installing dependencies or creating any private build configuration.
out=repo/'output';out.mkdir(exist_ok=True)
with zipfile.ZipFile(out/'Axiomgram-1287-source.zip','w',zipfile.ZIP_DEFLATED,compresslevel=6) as z:
    for p in sorted(dest.rglob('*')):
        if p.is_file():z.write(p,'Axiomgram-1287/'+p.relative_to(dest).as_posix())
print('Verified pinned source and overlay materialized:',dest)

