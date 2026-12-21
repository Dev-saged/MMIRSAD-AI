"""Compare a delivered evaluation APK with a locally assembled unsigned Release.
Run from project root with Python 3.10+, Android build-tools 36 and ANDROID_HOME.
"""
import hashlib
import os
from pathlib import Path
import subprocess
import sys
from zipfile import ZipFile


def digest(file):
    h = hashlib.sha256()
    with file.open('rb') as source:
        for block in iter(lambda: source.read(1024 * 1024), b''):
            h.update(block)
    return h.hexdigest()


def entries(file):
    with ZipFile(file) as apk:
        if len(apk.infolist()) != len(set(apk.namelist())):
            raise SystemExit('Duplicate APK entries')
        if not {'AndroidManifest.xml', 'classes.dex', 'resources.arsc'} <= set(apk.namelist()):
            raise SystemExit('Missing app components')
        return {name: hashlib.sha256(apk.read(name)).digest() for name in apk.namelist()}


if __name__ == '__main__':
    tools = Path(os.environ['ANDROID_HOME']) / 'build-tools' / '36.0.0'
    signed = Path(sys.argv[1] if len(sys.argv)>1 else 'MIRSAD-AI-Release.apk').resolve()
    local = Path('android/app/build/outputs/apk/release/app-release-unsigned.apk')
    subprocess.run([tools/'apksigner', 'verify', '--print-certs', signed], check=True)
    subprocess.run([tools/'zipalign', '-c', '-P', '16', '4', signed], check=True)
    package = subprocess.check_output([tools/'aapt', 'dump', 'badging', signed], text=True)
    if not package.startswith("package: name='ai.mirsad' versionCode='3' versionName='0.2.1'"):
        raise SystemExit('Unexpected package')
    for f in (local, signed):
        print(f.name, f.stat().st_size, digest(f))
    left, right = entries(local), entries(signed)
    metadata = {'META-INF/EVALUATI.RSA','META-INF/EVALUATI.SF','META-INF/MANIFEST.MF'}
    for name in sorted(metadata & (right.keys() - left.keys())):
        print('Signing metadata added:', name)
        del right[name]
    delta = sorted(n for n in left.keys() | right.keys() if left.get(n)!=right.get(n))
    if delta:
        raise SystemExit('Differences: '+', '.join(delta))
    print('PASS:', len(left), 'identical payload entries (excluding listed signing metadata)')
