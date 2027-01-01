"""Compile the standalone SkyBlock Optimizer client and check the packaged JAR.

Uses Python's standard library and a Java 25 JDK. Dependency downloads stay in
the build cache. Running this script never opens Minecraft or installs anything.
"""
import argparse
from concurrent.futures import ThreadPoolExecutor
import hashlib
import json
import os
from pathlib import Path
import shutil
import subprocess
from tempfile import TemporaryDirectory
from urllib.request import urlopen
from zipfile import ZipFile, ZipInfo, ZIP_DEFLATED

from markets import examples

ROOT = Path(__file__).resolve().parents[1]
BUILD = ROOT / "build"
RES = ROOT / "src/main/resources"
TARGET = json.loads((ROOT / "tools/target.json").read_text(encoding="utf-8"))
META = json.loads((RES / "fabric.mod.json").read_text(encoding="utf-8"))
GAME = TARGET["minecraft"]
NAME = f"skyblock-optimizer-{META['version']}+mc{GAME}.jar"


def cached(pin, path, offline):
    """Check cached and downloaded bytes against the same version pin."""
    algo = next(key for key in ("sha512", "sha256", "sha1") if key in pin)

    def valid(data):
        return hashlib.new(algo, data).hexdigest() == pin[algo]

    if path.is_file() and valid(path.read_bytes()):
        return path
    if offline:
        raise SystemExit(f"Missing or invalid cached file: {path.name}")
    url = pin["url"]
    if not url.startswith("https://"):
        raise ValueError("Expected HTTPS for " + path.name)
    with urlopen(url, timeout=90) as response:
        data = response.read()
    if not valid(data):
        raise ValueError("Checksum mismatch for " + path.name)
    path.parent.mkdir(parents=True, exist_ok=True)
    temp = path.with_suffix(path.suffix + ".part")
    temp.write_bytes(data)
    temp.replace(path)
    return path


def dependencies(cache, work, offline):
    version = json.loads(cached(TARGET["metadata"], cache / "version.json", offline).read_bytes())
    if version["id"] != GAME or META["depends"]["minecraft"] != GAME:
        raise ValueError("Minecraft versions disagree")
    jobs = [(version["downloads"]["client"], cache / "minecraft-client.jar")]
    for lib in version["libraries"]:
        artifact = lib.get("downloads", {}).get("artifact")
        if artifact:
            path = (cache / "libraries" / artifact["path"]).resolve()
            if not path.is_relative_to(cache / "libraries"):
                raise ValueError("Invalid library path")
            jobs.append((artifact, path))
    api = cache / "fabric-api.jar"
    jobs += [(TARGET["loader"], cache / "fabric-loader.jar"),
             (TARGET["api"], api), (TARGET["mixin"], cache / "sponge-mixin.jar")]
    with ThreadPoolExecutor(max_workers=4) as pool:
        files = list(pool.map(lambda pair: cached(*pair, offline), jobs))
    # Fabric API embeds its individual modules. Only the compiler needs these copies.
    with ZipFile(api) as source:
        for name in sorted(source.namelist()):
            if name.startswith("META-INF/jars/") and name.endswith(".jar"):
                module = work / Path(name).name
                module.write_bytes(source.read(name))
                files.append(module)
    return os.pathsep.join(str(f) for f in files)


def java(tool, args, work):
    """Argument files keep long Windows classpaths out of the shell."""
    home = os.environ.get("JAVA_HOME")
    exe = tool + (".exe" if os.name == "nt" else "")
    program = str(Path(home) / "bin" / exe) if home else shutil.which(exe)
    if not program or not Path(program).is_file():
        raise SystemExit("Set JAVA_HOME to the root of your JDK 25 installation.")
    path = work / "args.txt"
    path.write_text("\n".join('"' + str(a).replace("\\", "/").replace('"', '\\"') + '"'
                              for a in args), encoding="utf-8")
    subprocess.run([program, "@" + str(path)], cwd=work, check=True)


def compile_tree(tree, dest, cp, work):
    sources = sorted((ROOT / "src" / tree / "java").rglob("*.java"))
    print(f"Compiling {len(sources)} {tree} sources", flush=True)
    java("javac", ["-encoding", "UTF-8", "-proc:none", "--release", "25", "-g:source,lines",
                   "-d", dest, "-cp", cp, *sources], work)


def package(classes, output):
    # Stable member order and timestamps allow byte-for-byte comparisons.
    entries = {f.relative_to(RES).as_posix(): f for f in RES.rglob("*") if f.is_file()}
    entries.update({f.relative_to(classes).as_posix(): f for f in classes.rglob("*.class")})
    with ZipFile(output, "w") as jar:
        for name, path in sorted(entries.items()):
            jar.writestr(ZipInfo(name, (2026, 12, 31, 0, 0, 0)), path.read_bytes(),
                         compress_type=ZIP_DEFLATED, compresslevel=9)
    with ZipFile(output) as jar:
        if jar.testzip() or "dev/skyblockoptimizer/PublicClient.class" not in jar.namelist():
            raise ValueError("Invalid client JAR")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--cache", type=Path, default=BUILD / "deps" / GAME,
                        help="Directory for verified dependencies")
    parser.add_argument("--offline", action="store_true", help="Require a populated cache")
    parser.add_argument("--markets", nargs=5, type=Path, metavar="JSON",
                        help="Use five local Bazaar snapshots instead of generated test books")
    args = parser.parse_args()
    BUILD.mkdir(exist_ok=True)
    with TemporaryDirectory(dir=BUILD, prefix="compile-") as directory:
        work = Path(directory)
        cp = dependencies(args.cache.resolve(), work, args.offline)
        compile_tree("main", work / "classes", cp, work)
        jar = work / NAME
        package(work / "classes", jar)
        checks = work / "checks"
        compile_tree("test", checks, str(jar) + os.pathsep + cp, work)
        books = [p.resolve() for p in args.markets] if args.markets else examples(RES, work)
        java("java", ["-Djava.awt.headless=true", "-Xmx192m", "-ea", "-cp",
                      os.pathsep.join((str(checks), str(jar), cp)),
                      "dev.skyblockoptimizer.PublicChecks", *books], work)
        out = BUILD / "libs"
        out.mkdir(exist_ok=True)
        digest = hashlib.sha256(jar.read_bytes()).hexdigest()
        jar.replace(out / NAME)
        (out / "SHA256.txt").write_text(f"{digest}  {NAME}\n", encoding="ascii")
        print(f"Built build/libs/{NAME}\nSHA-256 {digest}")


if __name__ == "__main__":
    main()
