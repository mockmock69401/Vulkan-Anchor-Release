import hashlib
import io
import json
import re
import shutil
import struct
import zipfile
from pathlib import Path

# The fabric branch's release check: the jar of fabric/build.gradle (the root project's Forge jar is released from main)
root = Path(__file__).resolve().parents[2]
props = dict(re.findall(r"^([a-z_]+)\s*=\s*(.*?)\s*$", (root / "gradle.properties").read_text(), re.M))
version = props["mod_version"]
jar = root / "fabric/build/libs" / f"{props['archives_base_name']}-fabric-{version}.jar"
if not jar.is_file():
    raise RuntimeError(f"Missing production JAR {jar.name}")
payloads = {
    "lwjgl-vulkan-3.3.3.jar": "org/lwjgl/vulkan/VK.class",
    "lwjgl-shaderc-3.3.3.jar": "org/lwjgl/util/shaderc/Shaderc.class",
    "lwjgl-vma-3.3.3.jar": "org/lwjgl/util/vma/Vma.class",
}
for module, stem in (("shaderc", "shaderc"), ("vma", "lwjgl_vma")):
    for suffix, platform, extension, prefix in (
        ("windows", "windows/x64", "dll", ""),
        ("linux", "linux/x64", "so", "lib"),
        ("macos", "macos/x64", "dylib", "lib"),
        ("macos-arm64", "macos/arm64", "dylib", "lib"),
    ):
        payloads[f"lwjgl-{module}-3.3.3-natives-{suffix}.jar"] = f"{platform}/org/lwjgl/{module}/{prefix}{stem}.{extension}"
for suffix, arch in (("macos", "x64"), ("macos-arm64", "arm64")):
    payloads[f"lwjgl-vulkan-3.3.3-natives-{suffix}.jar"] = f"macos/{arch}/org/lwjgl/vulkan/libMoltenVK.dylib"
expected = {"META-INF/jars/" + name: payload for name, payload in payloads.items()}
with zipfile.ZipFile(jar) as archive:
    names = archive.namelist()
    if len(names) != len(set(names)) or archive.testzip() is not None:
        raise RuntimeError("Invalid or duplicate release entries")
    if any(re.search(r"test.?control|local-validation|(^|/)\.env", n, re.I) for n in names):
        raise RuntimeError("Development files found in release")
    if any(n in names for n in ("META-INF/mods.toml", "META-INF/neoforge.mods.toml")):
        raise RuntimeError("Forge metadata found in the Fabric release")
    metadata = json.loads(archive.read("fabric.mod.json"))
    if metadata.get("id") != "vulkanmod" or metadata.get("name") != "Vulkan Anchor" or metadata.get("version") != version:
        raise RuntimeError("Incorrect release mod metadata")
    if metadata.get("license") != "LGPL-3.0-only":
        raise RuntimeError("Incorrect license metadata")
    depends = metadata.get("depends", {})
    if depends.get("minecraft") != props["minecraft_version"] or "fabricloader" not in depends or "fabric-api" not in depends:
        raise RuntimeError("Unsupported Minecraft/loader dependency boundary")
    for legal in ("LICENSE_", "COPYING_", "NOTICE_"):
        candidates = [n for n in names if n.startswith(legal)]
        if len(candidates) != 1 or archive.read(candidates[0]) != (root / legal[:-1]).read_bytes():
            raise RuntimeError(f"Missing or mismatched {legal}")
    for name in names:
        if name.endswith(".class"):
            data = archive.read(name)
            if data[:4] != b"\xca\xfe\xba\xbe" or struct.unpack(">H", data[6:8])[0] > 61:
                raise RuntimeError(f"Incorrect Java target: {name}")
    nested = {n for n in names if n.startswith("META-INF/jars/") and n.endswith(".jar")}
    if nested != set(expected) or {item["file"] for item in metadata.get("jars", [])} != nested:
        raise RuntimeError("Incorrect bundled LWJGL artifacts")
    for name, payload in expected.items():
        with zipfile.ZipFile(io.BytesIO(archive.read(name))) as inner:
            entries = inner.namelist()
            if len(entries) != len(set(entries)) or inner.testzip() is not None or payload not in entries or not inner.read(payload):
                raise RuntimeError(f"Invalid nested dependency payload: {name}")
out = root / "build/release"
out.mkdir(parents=True, exist_ok=True)
shutil.copy2(jar, out / jar.name)
print(f"Verified {jar.name}: {hashlib.sha256(jar.read_bytes()).hexdigest()}")
