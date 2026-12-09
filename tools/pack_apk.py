"""Add DEX bytecode and Android 64-bit ONNX Runtime libraries."""
from pathlib import Path
import sys
from zipfile import ZIP_DEFLATED, ZIP_STORED, ZipFile

work = Path(sys.argv[1])
abis = ("arm64-v8a", "x86_64") if sys.argv[2] == "universal" else (sys.argv[2],)
bundle = len(sys.argv) > 3 and sys.argv[3] == "bundle"
with ZipFile(work / "base.apk") as base, ZipFile(work / ("base.zip" if bundle else "packed.apk"), "w") as apk:
    for info in base.infolist():
        if bundle and info.filename == "AndroidManifest.xml":
            apk.writestr("manifest/AndroidManifest.xml", base.read(info))
            continue
        apk.writestr(info, base.read(info))
    for dex in sorted((work / "dex").glob("classes*.dex")):
        apk.write(dex, f"dex/{dex.name}" if bundle else dex.name, ZIP_DEFLATED)
    for abi in abis:
        libraries = sorted((work / "ort" / "jni" / abi).glob("*.so"))
        if not libraries:
            raise ValueError(f"Missing ONNX Runtime libraries for {abi}")
        for library in libraries:
            apk.write(library, f"lib/{abi}/{library.name}", ZIP_STORED)
