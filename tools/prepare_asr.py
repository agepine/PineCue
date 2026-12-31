"""Fetch pinned APK inputs at build time. No network access at runtime."""
from pathlib import Path
from hashlib import sha256
import subprocess

ROOT = Path(__file__).resolve().parents[1] / "app"
MODEL = ("https://huggingface.co/csukuangfj/"
         "sherpa-onnx-streaming-zipformer-bilingual-zh-en-2023-02-20/"
         "resolve/98590b7ed6443e77b714204da2757d75e1a642f4/")
FILES = {
    "encoder-epoch-99-avg-1.int8.onnx": "8fa764187a261844f859d7143ebaa563af5d10adfece4c18a8f414c88cba2a9b",
    "decoder-epoch-99-avg-1.onnx": "2e3b5ec371f8899ee6acd829fd753ba45772df57a91bdf37cde3136354e7db7d",
    "joiner-epoch-99-avg-1.int8.onnx": "1ed689c5ed19dbaa725d9d191bb4822b5f4855a39e1ffd28cbc1f340d25b2ee0",
    "tokens.txt": "a8e0e4ec53810e433789b54a5c0134a7eaa2ffca595a6334d54c00da858841d3",
}


def valid(path, digest):
    if not path.is_file():
        return False
    h = sha256()
    with path.open("rb") as f:
        for chunk in iter(lambda: f.read(1 << 20), b""):
            h.update(chunk)
    return h.hexdigest() == digest


def fetch(folder, base, name, digest):
    folder.mkdir(parents=True, exist_ok=True)
    path = folder / name
    if not valid(path, digest):
        tmp = path.with_name(path.name + ".part")
        subprocess.run(["curl", "-fsSL", "--retry", "3", "-o", str(tmp), base + name], check=True)
        if not valid(tmp, digest):
            raise ValueError(f"{name} SHA-256 不匹配")
        tmp.replace(path)
    print("OK", name)


if __name__ == "__main__":
    fetch(ROOT / "libs", "https://github.com/k2-fsa/sherpa-onnx/releases/download/v2.0.4/",
          "sherpa-onnx-static-link-onnxruntime-2.0.4.aar",
          "0a8a733aeec4da28f0a22375606ee1c7d8b9c7125babd707a9a0d4e3a3975087")
    for filename, checksum in FILES.items():
        fetch(ROOT / "src/main/assets/asr", MODEL, filename, checksum)
    fetch(ROOT / "libs", "https://repo.maven.apache.org/maven2/com/microsoft/onnxruntime/onnxruntime-android/1.22.0/",
          "onnxruntime-android-1.22.0.aar", "04a4617a9c797cf49225595e45b5546081cb34c86ac817581141577d3b7dbfe2")
    source = "https://huggingface.co/BAAI/bge-small-zh-v1.5/resolve/7999e1d3359715c523056ef9478215996d62a620/"
    cache = ROOT.parent / ".local-asr/bge-7999e1d"
    assets = ROOT / "src/main/assets/semantic"
    fetch(assets, source, "vocab.txt",
          "45bbac6b341c319adc98a532532882e91a9cefc0329aa57bac9ae761c27b291c")
    target = assets / "semantic.onnx"
    digest = "c21e55b313c57d56a2c35287b6ff2fb07e21880246601a35955867db1de045ce"
    if not valid(target, digest):
        fetch(cache, source, "config.json", "3853a7979202c348751b753e36f579c41d8da7d36af617d3d907e1fc9b441f2a")
        fetch(cache, source, "model.safetensors",
              "354763b9b1357bc9c44f62c6be2276321081ed2567773608c0d0785b61d5a026")
        from export_bge import export
        tmp = cache / "semantic.onnx"
        export(cache, tmp, assets / "vocab.txt")
        if not valid(tmp, digest):
            raise ValueError("BGE 导出摘要不同，请核对 tools/bge-requirements.txt 和导出环境")
        tmp.replace(target)
    print("OK BAAI/bge-small-zh-v1.5 FP32")
