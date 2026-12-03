import hashlib
import json
import tempfile
from pathlib import Path
from urllib.request import Request, urlopen


def fetch(target, url, expected_hash):
    if target.is_file() and hashlib.sha256(target.read_bytes()).hexdigest() == expected_hash:
        return
    request = Request(url, headers={"User-Agent": "IFN-build/0.1"})
    with urlopen(request, timeout=90) as response:
        data = response.read()
    if hashlib.sha256(data).hexdigest() != expected_hash:
        raise ValueError(f"Checksum mismatch for {target.name}")
    with tempfile.NamedTemporaryFile(dir=target.parent, delete=False) as temp:
        temporary = Path(temp.name)
        try:
            temp.write(data)
        except BaseException:
            temp.close()
            temporary.unlink(missing_ok=True)
            raise
    try:
        temporary.replace(target)
    finally:
        temporary.unlink(missing_ok=True)
    print(f"Downloaded {target.name}")


if __name__ == "__main__":
    root = Path(__file__).resolve().parents[1]
    libraries = root / "libs"
    libraries.mkdir(exist_ok=True)
    dependencies = json.loads((root / "gradle/compile-mods.json").read_text(encoding="utf-8"))
    for name, entry in dependencies.items():
        fetch(libraries / name, entry["url"], entry["sha256"])
