#!/usr/bin/env python3
"""Check APK package/version, ZIP integrity and architecture before distribution."""
import zipfile,sys,os,subprocess,pathlib,re,tempfile
apk=pathlib.Path(sys.argv[1]);sdk=pathlib.Path(os.environ.get('ANDROID_HOME',os.environ.get('ANDROID_SDK_ROOT','')))
aapt=sdk/'build-tools/36.0.0/aapt2'
badging=subprocess.check_output([str(aapt),'dump','badging',str(apk)],text=True)
assert "package: name='com.axiomgram.app' versionCode='1287' versionName='13.4.6-Axiomgram.1.1.18'" in badging

def check_trace_metric(archive):
    """Inspect the actual R8 output. A string in Protobuf metadata alone is insufficient."""
    descriptor = "'Lcom/google/firebase/perf/v1/TraceMetric;'"
    with tempfile.TemporaryDirectory() as directory:
        dex = pathlib.Path(directory) / 'classes.dex'
        for name in archive.namelist():
            if not re.fullmatch(r'classes\d*\.dex', name):
                continue
            data = archive.read(name)
            if b'Lcom/google/firebase/perf/v1/TraceMetric;' not in data:
                continue
            dex.write_bytes(data)
            del data
            in_trace = False
            with subprocess.Popen([str(aapt.with_name('dexdump')), str(dex)],
                                  stdout=subprocess.PIPE, text=True, errors='replace') as proc:
                try:
                    for line in proc.stdout:
                        key, _, value = line.partition(':')
                        if key.strip() == 'Class descriptor':
                            in_trace = value.strip() == descriptor
                        elif in_trace and key.strip() == 'name' and value.strip() == "'isAuto_'":
                            print('Firebase TraceMetric.isAuto_ present in', name)
                            return
                finally:
                    if proc.poll() is None:
                        proc.terminate()
    raise SystemExit('Missing Firebase TraceMetric.isAuto_ in packaged DEX (startup crash)')

with zipfile.ZipFile(apk) as z:
    check_trace_metric(z)
    assert z.testzip() is None
    names=z.namelist();assert 'classes.dex' in names
    abis={n.split('/')[1] for n in names if n.startswith('lib/') and n.endswith('.so')}
    assert abis == {'armeabi-v7a','arm64-v8a'},abis
    for abi in abis:
        libs=[n for n in names if n.startswith('lib/'+abi+'/')]
        assert any(re.search(r'/libtmessages\.\d+\.so$',n) for n in libs),libs
        assert 'lib/'+abi+'/libtwidget.so' in libs
        assert 'lib/'+abi+'/libchaquopy_java.so' in libs
        for n in libs:
            with z.open(n) as entry: b=entry.read(20)
            assert b[:4]==b'\x7fELF' and b[4]==(2 if abi=='arm64-v8a' else 1) and b[5]==1,n
            assert int.from_bytes(b[18:20],'little') == (183 if abi=='arm64-v8a' else 40),n
    assert any('bootstrap' in n and n.startswith('assets/chaquopy/') for n in names)
print('APK structure and metadata PASS:',apk)
