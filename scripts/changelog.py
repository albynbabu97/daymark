"""Build Daymark's offline release history from the complete checkout."""
from pathlib import Path
import subprocess
import re
import json

def git(*args):
    return subprocess.check_output(["git", *args], text=True).strip()

tags = [t for t in git("tag", "--merged", "HEAD", "--sort=version:refname").splitlines()
        if re.fullmatch(r"v\d+\.\d+\.\d+", t)]
changes = []
previous = None
for tag in tags + ["HEAD"]:
    span = tag if not previous else f"{previous}..{tag}"
    commits = git("log", "--format=%s", span).splitlines()
    if commits:
        changes.append(dict(version=tag if tag != "HEAD" else "Unreleased",
                            date=git("log", "-1", "--format=%as", tag),
                            changes=commits))
    previous = tag

Path("app/src/main/assets/changelog.json").write_text(
    json.dumps(changes[::-1], indent=2, ensure_ascii=False) + "\n")
