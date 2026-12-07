from pathlib import Path
from zipfile import ZIP_DEFLATED, ZipFile, ZipInfo


project = Path(__file__).resolve().parent
source = project / "module"
metadata = (source / "module.prop").read_text(encoding="utf-8")
properties = dict(line.split("=", 1) for line in metadata.splitlines())
archive = project / f"PersonalSettings-{properties['version']}.zip"

with ZipFile(archive, "w") as package:
    for path in sorted(source.iterdir()):
        if not path.is_file():
            continue

        entry = ZipInfo(path.name)
        entry.create_system = 3
        mode = 0o100755 if path.suffix == ".sh" else 0o100644
        entry.external_attr = mode << 16
        payload = path.read_bytes()
        if path.suffix in (".sh", ".prop"):
            payload = payload.replace(b"\r\n", b"\n")
        package.writestr(entry, payload, compress_type=ZIP_DEFLATED)

print(archive)
