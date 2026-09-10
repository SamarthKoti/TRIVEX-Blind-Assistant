from pathlib import Path
from concurrent.futures import ThreadPoolExecutor
import urllib.request, hashlib, json
root = Path(__file__).resolve().parents[1]
target = root / 'app/src/main/assets/tessdata'
target.mkdir(parents=True, exist_ok=True)
def fetch(language):
    url = f'https://raw.githubusercontent.com/tesseract-ocr/tessdata_fast/main/{language}.traineddata'
    path = target / (language + '.traineddata')
    if not path.exists():
        with urllib.request.urlopen(url, timeout=120) as response:
            payload = response.read()
        if len(payload) < 100000: raise ValueError('Invalid model size')
        path.write_bytes(payload)
    return {'language': language, 'source': url, 'sha256': hashlib.sha256(path.read_bytes()).hexdigest()}
with ThreadPoolExecutor(max_workers=3) as pool:
    entries = list(pool.map(fetch, ['eng','hin','kan','mar','tel']))
(root / 'app/src/main/assets/reading-model-manifest.json').write_text(json.dumps({'license':'Apache-2.0','models':entries},indent=2)+'\n')
print('Bundled five OCR language models')
