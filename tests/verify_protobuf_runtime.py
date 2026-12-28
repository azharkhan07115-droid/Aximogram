#!/usr/bin/env python3
"""Exercise actual resolved Firebase generated messages with the selected Protobuf runtime."""
from pathlib import Path
import json,sys,zipfile,tempfile,subprocess,os
report=json.loads(Path(sys.argv[1]).read_text());runtime=Path(report['fullRuntime']);aar=Path(report['performanceAar'])
with tempfile.TemporaryDirectory() as directory:
    temp=Path(directory);perf=temp/'firebase-perf.jar'
    with zipfile.ZipFile(aar) as z:perf.write_bytes(z.read('classes.jar'))
    with zipfile.ZipFile(runtime) as full,zipfile.ZipFile(perf) as firebase:
        duplicates={n for n in full.namelist() if n.endswith('.class')} & {n for n in firebase.namelist() if n.endswith('.class')}
        if duplicates:raise SystemExit('Runtime/SDK duplicate classes: '+str(sorted(duplicates)))
    source=Path(__file__).with_name('ProtobufFirebaseCompatibility.java')
    classpath=os.pathsep.join([str(perf),str(runtime)])
    subprocess.run(['java','-m','jdk.compiler/com.sun.tools.javac.Main','-cp',classpath,'-d',str(temp),str(source)],check=True)
    subprocess.run(['java','-cp',os.pathsep.join([str(temp),classpath]),'ProtobufFirebaseCompatibility',str(perf)],check=True,timeout=30)
print('Resolved runtime compatibility PASS:',report['runtimeVersion'])
