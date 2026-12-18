"""Join isolated loader namespaces for one Minecraft version, never game dependencies."""
import hashlib, json, re, sys, zipfile
from pathlib import Path
root=Path(__file__).resolve().parents[1]
version=re.search(r'mod_version=([^\n]+)',(root/'gradle.properties').read_text())[1].strip()
dest=root/'build'/'release'
dest.mkdir(exist_ok=True,parents=True)
for mc in sys.argv[1:] or "1.21 1.21.1 1.21.11 26.1.2 26.2 26.3 26.4".split():
    name=f'axle-{version}-mc{mc}-neoforge'
    target=dest/(name+('-fabric' if mc!='1.21' else '')+'.jar')
    with zipfile.ZipFile(root/'build'/mc/'libs'/(name+'.jar')) as neo:
        files={n:neo.read(n) for n in neo.namelist() if not n.endswith('/')}
    if mc!='1.21':
        with zipfile.ZipFile(root/'fabric/build'/mc/'libs'/f'axle-mc{mc}-fabric-{version}.jar') as fabric:
            assert json.loads(fabric.read('fabric.mod.json'))['depends']['minecraft']==mc
            for name in fabric.namelist():
                if name.endswith('/') or name=='LICENSE':continue
                data=fabric.read(name)
                if name=='META-INF/MANIFEST.MF':
                    attrs=[x for x in data.splitlines() if x.startswith(b'Fabric-')]
                    data=files[name].rstrip()+b'\r\n'+b'\r\n'.join(attrs)+b'\r\n\r\n'
                elif name in files and files[name]!=data:raise ValueError('conflicting resource '+name)
                files[name]=data
    assert not any(n.startswith(('trial/', 'qaentry/')) or n.endswith('.jar') for n in files)
    # Reject stale loader classes even when an old build directory is reused.
    for path in files:
        if path.startswith('dev/unikon/axlefab/') and path.endswith('.class'):
            java = path[:-6].split('$')[0] + '.java'
            if not (root/'fabric/build'/mc/'port/java'/java).is_file():
                raise ValueError('orphaned Fabric class: '+path)
    with zipfile.ZipFile(target,'w') as out:
        for n in sorted(files,key=lambda k:(k!='META-INF/MANIFEST.MF',k)):
            out.writestr(zipfile.ZipInfo(n,(2026,1,1,0,0,0)),files[n],compress_type=zipfile.ZIP_DEFLATED)
    print(hashlib.sha256(target.read_bytes()).hexdigest(),target.name)
