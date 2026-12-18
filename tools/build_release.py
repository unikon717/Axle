"""Run from a checkout with both JDKs and Gradle 9.6 installed."""
import os
from pathlib import Path
import subprocess
import sys

ROOT = Path(__file__).resolve().parents[1]
TARGETS = "1.21 1.21.1 1.21.11 26.1.2 26.2 26.3 26.4".split()
WRAPPER = "gradlew.bat" if os.name == "nt" else "gradlew"


def build(mc):
    old = mc.startswith("1.")
    jdk = os.environ["JAVA21_HOME" if old else "JAVA25_HOME"]
    gradle = ROOT / WRAPPER if old else os.environ.get("GRADLE96", "gradle")
    flags = [f"-Pmc={mc}", "--max-workers=4", "--daemon"]
    subprocess.run([gradle, *flags, "check", "jar"], cwd=ROOT,
                   env=dict(os.environ, JAVA_HOME=jdk), check=True)
    if mc != "1.21":
        fabric = ROOT / "fabric"
        # Clear only this Minecraft target before generating its loader sources.
        subprocess.run([fabric / WRAPPER, *flags, "clean"], cwd=fabric, check=True,
                       env=dict(os.environ, JAVA_HOME=os.environ["JAVA25_HOME"]))
        subprocess.run([sys.executable, "prepare.py", mc], cwd=fabric, check=True)
        subprocess.run([fabric / WRAPPER, *flags, "build"], cwd=fabric, check=True,
                       env=dict(os.environ, JAVA_HOME=os.environ["JAVA25_HOME"]))


if __name__ == "__main__":
    versions = sys.argv[1:] or TARGETS
    if not set(versions).issubset(TARGETS):
        sys.exit("Expected one or more of " + ", ".join(TARGETS))
    for target in versions:
        build(target)
    subprocess.run([sys.executable, ROOT / "tools/package_release.py", *versions],
                   cwd=ROOT, check=True)
