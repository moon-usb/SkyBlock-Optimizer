"""Bundle the whole source tour as a single offline HTML file for a reviewer."""
from base64 import b64encode
import json
from pathlib import Path
import re

ROOT = Path(__file__).resolve().parents[1]


def read(name):
    return (ROOT / name).read_text(encoding="utf-8")


def inline(value):
    # Java source can contain HTML-like text in comments or string literals.
    return json.dumps(value, ensure_ascii=True).replace("<", "\\u003c")


def main():
    js = read("docs/site.js")
    code = {}
    for tree in ("main", "test"):
        for path in sorted((ROOT / f"src/{tree}/java/dev/skyblockoptimizer").glob("*.java")):
            if path.stem in code:
                raise ValueError(f"Duplicate file name {path.name}")
            code[path.stem] = path.read_text(encoding="utf-8")
    names = re.findall(r'const (?:client|tests) = (\[.*?\]);', js, re.S)
    expected = [name for array in names for name in json.loads(array)]
    if sorted(expected) != sorted(code):
        raise ValueError("Update the source browser catalogue to match the Java files")
    html = read("index.html")
    icon = "src/main/resources/assets/skyblock_optimizer/icon.png"
    pictures = {}
    for name in (icon, "docs/images/shards.png", "docs/images/echoes.png", "docs/images/runs.png"):
        data = "data:image/png;base64," + b64encode((ROOT / name).read_bytes()).decode("ascii")
        html = html.replace('"' + name + '"', '"' + data + '"')
        if name != icon:
            pictures[name] = data
    html = html.replace('<link rel="stylesheet" href="docs/site.css">',
                        "<style>" + read("docs/site.css") + "</style>")
    boot = "window.offlineImages=" + inline(pictures) + ";\nwindow.offlineCode=" + inline(code) + ";"
    html = html.replace('<script src="docs/site.js"></script>',
                        "<script>" + boot + "</script>\n<script>" + js + "</script>")
    out = ROOT / "build/SkyBlock-Optimizer.html"
    out.parent.mkdir(exist_ok=True)
    out.write_text(html, encoding="utf-8", newline="\n")
    print(f"Wrote {out.name} with {len(code)} Java files ({out.stat().st_size:,} bytes)")


if __name__ == "__main__":
    main()
