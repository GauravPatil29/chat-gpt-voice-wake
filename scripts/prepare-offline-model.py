"""Fetch the official versioned model and prepare Offline-only assets."""
import hashlib
import pathlib
import shutil
import tempfile
import urllib.request
import zipfile

VERSION = "vosk-model-small-en-us-0.15"
URL = "https://alphacephei.com/vosk/models/" + VERSION + ".zip"
ROOT = pathlib.Path(__file__).resolve().parents[1]
DEST = ROOT / "app/src/offline/assets/model-en-us"
REQUIRED = ("am/final.mdl", "conf/model.conf", "conf/mfcc.conf",
            "graph/HCLr.fst", "graph/Gr.fst")

def validate(path):
    for name in REQUIRED:
        p = path / name
        if not p.is_file() or p.stat().st_size == 0:
            raise ValueError("Missing model component: " + name)
    if sum(p.stat().st_size for p in path.rglob("*") if p.is_file()) < 20_000_000:
        raise ValueError("Model payload is unexpectedly small")

def main():
    with tempfile.TemporaryDirectory() as tmp:
        archive = pathlib.Path(tmp) / "model.zip"
        with urllib.request.urlopen(URL, timeout=90) as response, archive.open("wb") as out:
            shutil.copyfileobj(response, out)
        digest = hashlib.sha256(archive.read_bytes()).hexdigest()
        print("Downloaded model SHA-256:", digest)
        with zipfile.ZipFile(archive) as z:
            for entry in z.infolist():
                path = pathlib.PurePosixPath(entry.filename)
                if path.is_absolute() or ".." in path.parts or not path.parts or path.parts[0] != VERSION:
                    raise ValueError("Unexpected archive path: " + entry.filename)
            z.extractall(tmp)
        model = pathlib.Path(tmp) / VERSION
        validate(model)
        # A changed UUID forces refresh of the broken previous model cache.
        (model / "uuid").write_text(VERSION + "-" + digest + "\n", encoding="utf-8")
        (model / "SOURCE.txt").write_text(URL + "\nLicense: Apache-2.0\nArchive SHA-256: " + digest + "\n", encoding="utf-8")
        if DEST.exists():
            shutil.rmtree(DEST)
        DEST.parent.mkdir(parents=True, exist_ok=True)
        shutil.copytree(model, DEST)
        print("Offline model prepared at", DEST)

if __name__ == "__main__":
    main()
