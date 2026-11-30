"""Download versioned upstream KWS assets for non-commercial experimental use."""
import hashlib, pathlib, shutil, subprocess, tarfile, tempfile, urllib.request, zipfile
import sentencepiece as spm
ROOT = pathlib.Path(__file__).resolve().parents[1]
DEST = ROOT / "app/src/offline/assets/kws"
OWW = "https://github.com/dscripka/openWakeWord/releases/download/v0.5.1/"
SHERPA = "https://github.com/k2-fsa/sherpa-onnx/releases/download/"
MODEL = "sherpa-onnx-kws-zipformer-gigaspeech-3.3M-2024-01-01"
PHRASES = ["hey jarvis", "hey friday", "hey atlas", "hey nova", "hello computer", "hey computer"]
def download(url, path):
    path.parent.mkdir(parents=True, exist_ok=True)
    with urllib.request.urlopen(urllib.request.Request(url, headers={"User-Agent":"GPTWake-CI"}), timeout=120) as r, path.open("wb") as out:
        shutil.copyfileobj(r,out)
    if path.stat().st_size < 1000: raise ValueError("Incomplete download: "+url)
    print(path.name, hashlib.sha256(path.read_bytes()).hexdigest(), flush=True)
def main():
    DEST.mkdir(parents=True, exist_ok=True)
    for name in ("melspectrogram.onnx","embedding_model.onnx","hey_jarvis_v0.1.onnx"):
        download(OWW+name, DEST/"oww"/name)
    aar = ROOT/"app/libs/sherpa-onnx-static.aar"
    download(SHERPA+"v2.0.3/sherpa-onnx-static-link-onnxruntime-2.0.3.aar",aar)
    with zipfile.ZipFile(aar) as z:
        assert "classes.jar" in z.namelist()
        assert "jni/arm64-v8a/libsherpa-onnx-jni.so" in z.namelist()
    # Static-link AAR may still ship a redundant ORT .so. Verify that every
    # retained ARM64 native library is independent of it before removing it.
    with tempfile.TemporaryDirectory() as d, zipfile.ZipFile(aar) as src:
        for name in src.namelist():
            if name.startswith("jni/arm64-v8a/") and name.endswith(".so") and not name.endswith("/libonnxruntime.so"):
                lib=pathlib.Path(d)/pathlib.PurePosixPath(name).name
                lib.write_bytes(src.read(name))
                report=subprocess.check_output(["readelf","-d",str(lib)],text=True)
                print(lib.name,report,flush=True)
                if "Shared library: [libonnxruntime.so" in report:
                    raise ValueError("Sherpa library is dynamically linked to ONNX Runtime: "+name)
        filtered=aar.with_suffix(".tmp")
        with zipfile.ZipFile(filtered,"w") as dst:
            for entry in src.infolist():
                n=entry.filename
                if n.startswith("jni/") and (not n.startswith("jni/arm64-v8a/") or n.endswith("/libonnxruntime.so")): continue
                dst.writestr(entry,src.read(entry))
    filtered.replace(aar)
    with tempfile.TemporaryDirectory() as d:
        archive=pathlib.Path(d)/"model.tar.bz2"
        download(SHERPA+"kws-models/"+MODEL+".tar.bz2",archive)
        target=DEST/"sherpa";target.mkdir(exist_ok=True)
        with tarfile.open(archive) as t:
            for name in ("encoder-epoch-12-avg-2-chunk-16-left-64.onnx","decoder-epoch-12-avg-2-chunk-16-left-64.onnx","joiner-epoch-12-avg-2-chunk-16-left-64.onnx","tokens.txt","bpe.model"):
                member=t.getmember(MODEL+"/"+name)
                if not member.isfile(): raise ValueError(name)
                with t.extractfile(member) as src, (target/name).open("wb") as dst: shutil.copyfileobj(src,dst)
        sp=spm.SentencePieceProcessor(model_file=str(target/"bpe.model"))
        tokens={line.rsplit(maxsplit=1)[0] for line in (target/"tokens.txt").read_text().splitlines() if line.strip()}
        import json
        table={}
        for phrase in PHRASES:
            pieces=sp.encode(phrase.upper(),out_type=str)
            if any(x not in tokens or x=="<unk>" for x in pieces): raise ValueError("Unsupported phrase "+phrase)
            table[phrase]=" ".join(pieces)+" @"+phrase.upper().replace(" ","_")
        (target/"phrases.json").write_text(json.dumps(table,ensure_ascii=False),encoding="utf-8")
        for phrase, encoded in table.items():
            (target/("keyword-"+phrase.replace(" ","-")+".txt")).write_text(encoded+"\n",encoding="utf-8")
        (target/"bpe.model").unlink()
    (DEST/"NOTICE.txt").write_text("openWakeWord v0.5.1 pretrained models: CC BY-NC-SA 4.0; https://github.com/dscripka/openWakeWord ; https://creativecommons.org/licenses/by-nc-sa/4.0/\nSherpa-ONNX v2.0.3 and GigaSpeech KWS model: upstream https://github.com/k2-fsa/sherpa-onnx ; model https://github.com/k2-fsa/sherpa-onnx/releases/tag/kws-models\n",encoding="utf-8")
if __name__=="__main__": main()
