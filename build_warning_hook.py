from argparse import ArgumentParser
from pathlib import Path
from shutil import copyfile, copytree
from subprocess import run
from tempfile import TemporaryDirectory
from xml.etree import ElementTree
from zipfile import ZIP_DEFLATED, ZipFile
import os


parser = ArgumentParser(description="Build either PersonalSettings LSPosed APK.")
parser.add_argument("--android-sdk", required=True, type=Path)
parser.add_argument("--java-home", required=True, type=Path)
parser.add_argument("--xposed-api", required=True, type=Path)
parser.add_argument("--standalone", action="store_true", help="Build the standalone app with both switches.")
args = parser.parse_args()

project = Path(__file__).resolve().parent
companion = project / "warning-hook"
source = project / "lsposed" if args.standalone else companion
output = project / ".build"
output.mkdir(exist_ok=True)
if args.standalone:
    manifest = ElementTree.parse(source / "AndroidManifest.xml").getroot()
    version = manifest.attrib["{http://schemas.android.com/apk/res/android}versionName"]
    apk = project / f"PersonalSettings-LSPosed-v{version}.apk"
else:
    apk = output / "warning-hook.apk"
windows = os.name == "nt"
exe = ".exe" if windows else ""
tools = args.android_sdk / "build-tools" / "35.0.0"
android_jar = args.android_sdk / "platforms" / "android-35" / "android.jar"
java_bin = args.java_home / "bin"
env = dict(os.environ, JAVA_HOME=str(args.java_home.resolve()))


def execute(command, *arguments):
    if windows and command.suffix == ".bat":
        command_line = [os.environ["COMSPEC"], "/c", str(command), *map(str, arguments)]
    else:
        command_line = [str(command), *map(str, arguments)]
    run(command_line, check=True, env=env)


keystore = output / "warning-hook.p12"
if not keystore.exists():
    execute(java_bin / f"keytool{exe}", "-genkeypair", "-storetype", "PKCS12",
            "-keystore", keystore, "-storepass", "android", "-keypass", "android",
            "-alias", "personalsettings", "-keyalg", "RSA", "-keysize", 2048,
            "-dname", "CN=PersonalSettings", "-validity", 10000)

with TemporaryDirectory(prefix="personal-settings-apk-") as temp:
    work = Path(temp)
    # Windows aapt2 can fail to open resource paths containing non-ASCII characters.
    staged_source = work / "source"
    copytree(source, staged_source)
    if args.standalone:
        copyfile(companion / "src" / "WarningHook.java", staged_source / "src" / "WarningHook.java")
    classes = work / "classes"
    classes.mkdir()
    sources = sorted((staged_source / "src").rglob("*.java"))
    execute(java_bin / f"javac{exe}", "--release", 8, "-encoding", "UTF-8",
            "-cp", os.pathsep.join((str(android_jar), str(args.xposed_api))),
            "-d", classes, *sources)
    execute(java_bin / f"jar{exe}", "cf", work / "classes.jar", "-C", classes, ".")
    execute(tools / ("d8.bat" if windows else "d8"), "--release", "--min-api", 28,
            "--lib", android_jar, "--classpath", args.xposed_api,
            "--output", work, work / "classes.jar")

    aapt = tools / f"aapt2{exe}"
    resources = work / "resources.zip"
    execute(aapt, "compile", "--dir", staged_source / "res", "-o", resources)
    execute(aapt, "link", "-I", android_jar, "--manifest", staged_source / "AndroidManifest.xml",
            "-A", staged_source / "assets", "-o", work / "resources.apk", resources)
    unsigned = work / "unsigned.apk"
    copyfile(work / "resources.apk", unsigned)
    with ZipFile(unsigned, "a", compression=ZIP_DEFLATED) as package:
        package.write(work / "classes.dex", "classes.dex")

    aligned = work / "aligned.apk"
    execute(tools / f"zipalign{exe}", "-f", 4, unsigned, aligned)
    signer = tools / ("apksigner.bat" if windows else "apksigner")
    signed = work / "warning-hook.apk"
    execute(signer, "sign", "--ks", keystore, "--ks-pass", "pass:android",
            "--ks-key-alias", "personalsettings", "--out", signed, aligned)
    execute(signer, "verify", signed)
    copyfile(signed, apk)

print(apk)
