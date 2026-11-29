"""Fetch the FTB Evolution 2 versions used to build and test the 26.1.2 port."""
import argparse
import hashlib
import json
from pathlib import Path
import shutil
from urllib.error import URLError
from urllib.request import Request, urlopen

ROOT = Path(__file__).resolve().parents[1]
LOCKFILE = ROOT / "tools/ftb-evolution-2-1.11.0.json"
DEFAULT_DIR = ROOT / "build/ftb-evolution-2/mods"


def valid(path, sha256):
    return path.is_file() and hashlib.sha256(path.read_bytes()).hexdigest() == sha256


def fetch(destination):
    dependencies = json.loads(LOCKFILE.read_text(encoding="utf-8"))["files"]
    destination.mkdir(parents=True, exist_ok=True)
    for dependency in dependencies:
        name = dependency["name"]
        checksum = dependency["sha256"]
        jar = destination / name
        partial = destination / (name + ".part")
        if valid(jar, checksum):
            print(f"Verified {name}")
            continue

        errors = []
        for url in dependency["urls"]:
            try:
                request = Request(url, headers={"User-Agent": "Applied-Agristics-build/1.4.1"})
                with urlopen(request, timeout=60) as source, partial.open("wb") as output:
                    shutil.copyfileobj(source, output)
                if not valid(partial, checksum):
                    raise ValueError("SHA-256 differs from the pinned FTB manifest")
                partial.replace(jar)
                print(f"Downloaded and verified {name}")
                break
            except (OSError, URLError, ValueError) as error:
                errors.append(str(error))
            finally:
                partial.unlink(missing_ok=True)
        else:
            raise RuntimeError(f"{name}: " + "; ".join(errors))


if __name__ == "__main__":
    parser = argparse.ArgumentParser()
    parser.add_argument("--directory", type=Path, default=DEFAULT_DIR)
    fetch(parser.parse_args().directory)
