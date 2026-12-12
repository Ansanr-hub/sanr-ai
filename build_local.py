# -*- coding: utf-8 -*-
"""sanr-ai 一键构建：javac 直编 -> 单 jar -> 产物校验（GGUF Q5 版）。"""
import json
import os
import shutil
import subprocess
import zipfile
from pathlib import Path

ROOT = Path(__file__).resolve().parent
MC_BASE = Path("F:/桌面/桌面/.minecraft/versions/26.2-Fabric 0.19.5")
MC_JAR = MC_BASE / "26.2-Fabric 0.19.5.jar"
LIBS = Path("F:/桌面/桌面/.minecraft/libraries")
MODS = MC_BASE / "mods"
FAPI_JAR = next(MODS.glob("fabric-api-*.jar"))
DEPS = ROOT / ".deps"

SRC = ROOT / "src" / "main" / "java"
RES = ROOT / "src" / "main" / "resources"
CLASSES = ROOT / "build" / "classes"
MOD_VERSION = json.loads((RES / "fabric.mod.json").read_text(encoding="utf-8"))["version"]
JAR_OUT = ROOT / "build" / "libs" / f"sanr-ai-{MOD_VERSION}.jar"
MAX_JAR_BYTES = 2_000_000_000  # 服务器单文件上传上限 2GB


def prepare():
    DEPS.mkdir(parents=True, exist_ok=True)
    if not any(DEPS.glob("*.jar")):
        with zipfile.ZipFile(FAPI_JAR) as z:
            for name in z.namelist():
                if name.startswith("META-INF/jars/") and name.endswith(".jar"):
                    (DEPS / Path(name).name).write_bytes(z.read(name))
    return [MC_JAR, FAPI_JAR] + sorted(DEPS.glob("*.jar")) + sorted(LIBS.rglob("*.jar"))


def write_entry(z, p, rel, store=False):
    info = zipfile.ZipInfo.from_file(p, rel)
    info.compress_type = zipfile.ZIP_STORED if store else zipfile.ZIP_DEFLATED
    with p.open("rb") as src, z.open(info, "w") as dst:
        shutil.copyfileobj(src, dst)


def main():
    classpath = prepare()
    shutil.rmtree(CLASSES, ignore_errors=True)
    CLASSES.mkdir(parents=True, exist_ok=True)
    sources = sorted(SRC.rglob("*.java"))
    argfile = ROOT / "build" / "javac.args"
    argfile.parent.mkdir(parents=True, exist_ok=True)

    cp = ";".join(str(p).replace("\\", "/") for p in classpath)
    argfile.write_text(
        "--release 25\n-encoding UTF-8\n-nowarn\n-cp\n\"" + cp + "\"\n-d\n" + str(CLASSES) + "\n"
        + "\n".join(str(p) for p in sources), encoding="utf-8")

    print("classpath jars:", len(classpath), "| sources:", len(sources))
    r = subprocess.run(["javac", "@" + str(argfile)], capture_output=True)
    if r.returncode:
        print(r.stdout.decode("gbk", "replace")[-4000:])
        print(r.stderr.decode("gbk", "replace")[-2000:])
        raise SystemExit("javac failed")

    for p in RES.rglob("*"):
        if p.is_file() and p.stat().st_size < 100 * 1024 * 1024:
            dest = CLASSES / p.relative_to(RES)
            dest.parent.mkdir(parents=True, exist_ok=True)
            shutil.copy2(p, dest)

    JAR_OUT.parent.mkdir(parents=True, exist_ok=True)
    with zipfile.ZipFile(JAR_OUT, "w", zipfile.ZIP_DEFLATED) as z:
        for root, _, files in os.walk(CLASSES):
            for f in files:
                p = Path(root) / f
                rel = p.relative_to(CLASSES)
                if (RES / rel).is_file():
                    continue
                z.write(p, rel.as_posix())
        for p in sorted(RES.rglob("*")):
            if not p.is_file():
                continue
            rel = p.relative_to(RES).as_posix()
            write_entry(z, p, rel, p.stat().st_size >= 100 * 1024 * 1024)

    if JAR_OUT.stat().st_size >= MAX_JAR_BYTES:
        raise SystemExit(f"jar too large for 2GB upload: {JAR_OUT} {JAR_OUT.stat().st_size}")
    with zipfile.ZipFile(JAR_OUT) as z:
        assert z.testzip() is None, "zip bad"
        fm = json.loads(z.read("fabric.mod.json").decode("utf-8"))
        assert fm["id"] == "sanr-ai", fm["id"]
        assert "com/ansanr/ai/SanrAi.class" in z.namelist()
        assert "qwen-q5.gguf" in z.namelist()
        assert "model.onnx_data" not in z.namelist()
        print("zip OK | id:", fm["id"], "| version:", fm["version"])
        print("jar:", JAR_OUT, JAR_OUT.stat().st_size, "bytes")


if __name__ == "__main__":
    main()
