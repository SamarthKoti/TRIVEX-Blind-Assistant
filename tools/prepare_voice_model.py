"""Bundle the official small English Vosk model for offline command recognition."""
from pathlib import Path, PurePosixPath
import hashlib, json, shutil, urllib.request, zipfile

ROOT = Path(__file__).resolve().parents[1]
NAME = 'vosk-model-small-en-us-0.15'
URL = f'https://alphacephei.com/vosk/models/{NAME}.zip'
archive = ROOT / 'work/downloads' / (NAME + '.zip')
archive.parent.mkdir(parents=True, exist_ok=True)
if not archive.exists():
    with urllib.request.urlopen(URL, timeout=120) as source, archive.open('wb') as target:
        shutil.copyfileobj(source, target)
digest = hashlib.sha256(archive.read_bytes()).hexdigest()
destination = ROOT / 'app/src/main/assets/voice-model'
destination.mkdir(parents=True, exist_ok=True)
with zipfile.ZipFile(archive) as bundle:
    for entry in bundle.infolist():
        parts = PurePosixPath(entry.filename).parts
        if not parts or parts[0] != NAME or '..' in parts or PurePosixPath(entry.filename).is_absolute():
            raise ValueError('Unexpected archive path')
        if len(parts) == 1 or entry.is_dir():
            continue
        target = destination.joinpath(*parts[1:])
        if not target.resolve().is_relative_to(destination.resolve()):
            raise ValueError('Archive path escapes model directory')
        target.parent.mkdir(parents=True, exist_ok=True)
        with bundle.open(entry) as source, target.open('wb') as output:
            shutil.copyfileobj(source, output)
for required in ['am/final.mdl', 'conf/model.conf', 'graph/HCLr.fst', 'graph/Gr.fst']:
    if not (destination / required).is_file():
        raise ValueError(f'Missing {required}')
(destination / 'uuid').write_text(digest + '\n', encoding='ascii')
(ROOT / 'app/src/main/assets/voice-model-manifest.json').write_text(json.dumps({
    'model': NAME, 'source': URL, 'archive_sha256': digest,
    'license': 'Apache-2.0', 'purpose': 'English open camera command, offline',
    'hash_note': 'Recorded download digest for provenance; not a vendor-published checksum.'
}, indent=2) + '\n', encoding='utf-8')
print(f'Bundled {NAME}: {digest}', flush=True)
