"""Prepare a project-local Windows SDK from official, checksum-verified Google archives."""
from pathlib import Path
import concurrent.futures
import hashlib
import shutil
import urllib.request
import xml.etree.ElementTree as ET
import zipfile

ROOT = Path(__file__).resolve().parents[1]
SDK = ROOT / "work" / "android-sdk"
CACHE = ROOT / "work" / "downloads"
CACHE.mkdir(parents=True, exist_ok=True)
BASE = "https://dl.google.com/android/repository/"
repository = ET.fromstring(urllib.request.urlopen(BASE + "repository2-1.xml", timeout=60).read())
wanted = {"platforms;android-36": "platform-36_r02.zip",
          "build-tools;35.0.0": "build-tools_r35_windows.zip",
          "platform-tools": None}

def install(item):
    path, archive = item
    details = archive.find("complete")
    url = details.findtext("url")
    download = CACHE / url
    expected = details.findtext("checksum")
    if not download.exists() or hashlib.sha1(download.read_bytes()).hexdigest() != expected:
        print("Downloading", url, flush=True)
        with urllib.request.urlopen(BASE + url, timeout=120) as response, download.open("wb") as output:
            shutil.copyfileobj(response, output)
    if hashlib.sha1(download.read_bytes()).hexdigest() != expected:
        raise RuntimeError("Checksum mismatch: " + url)
    destination = SDK.joinpath(*path.split(";"))
    destination.mkdir(parents=True, exist_ok=True)
    with zipfile.ZipFile(download) as bundle:
        for member in bundle.infolist():
            relative = Path(*Path(member.filename).parts[1:])
            if not relative.parts:
                continue
            target = (destination / relative).resolve()
            if not target.is_relative_to(destination.resolve()):
                raise RuntimeError("Invalid SDK archive path")
            if member.is_dir():
                target.mkdir(parents=True, exist_ok=True)
            else:
                target.parent.mkdir(parents=True, exist_ok=True)
                with bundle.open(member) as source, target.open("wb") as output:
                    shutil.copyfileobj(source, output)
    print("Installed", path, flush=True)

selected = {}
for package in repository:
    path = package.get("path")
    if path not in wanted:
        continue
    for archive in package.findall("archives/archive"):
        url = archive.findtext("complete/url")
        if archive.findtext("host-os") not in (None, "windows"):
            continue
        if wanted[path] is not None and wanted[path] != url:
            continue
        selected[path] = archive
if set(selected) != set(wanted):
    raise RuntimeError("Required SDK archives not found")
with concurrent.futures.ThreadPoolExecutor(max_workers=3) as pool:
    list(pool.map(install, selected.items()))
(ROOT / "local.properties").write_text("sdk.dir=" + SDK.as_posix().replace(":", "\\:") + "\n", encoding="utf-8")
print("Project SDK ready:", SDK)
