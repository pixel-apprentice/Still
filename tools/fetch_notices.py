import pathlib, urllib.request, hashlib, json
root=pathlib.Path(__file__).resolve().parents[1]
folder=root/'app/src/main/assets/licenses'; folder.mkdir(exist_ok=True)
sources={
 'Apache-2.0.txt':'https://www.apache.org/licenses/LICENSE-2.0.txt',
 'Kokoro-model-card.md':'https://huggingface.co/hexgrad/Kokoro-82M/raw/main/README.md',
 'kokoro-onnx-MIT.txt':'https://raw.githubusercontent.com/thewh1teagle/kokoro-onnx/main/LICENSE',
}
for name,url in sources.items():
    path=folder/name
    if not path.exists(): urllib.request.urlretrieve(url,path)
    print(name,hashlib.sha256(path.read_bytes()).hexdigest())

