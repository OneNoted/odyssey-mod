import base64
import hashlib
import io
import json
import os
import re
import sys
import tempfile
import tomllib
import urllib.parse
import urllib.request
from pathlib import Path
from subprocess import CalledProcessError, check_output
from zipfile import ZipFile

brand = tomllib.loads(Path("branding.toml").read_text())
slug = brand["slug"]
repo = os.getenv("GITHUB_REPOSITORY", "example/project")
sha = os.getenv("GITHUB_SHA")
base = f"https://github.com/{repo}/releases"
build = Path("mod/build")
properties = "mod/gradle.properties"
version = re.search(r"^version=(.+)$", Path(properties).read_text(), re.M)[1]
tag = f"v{version}"
notes = Path("mod/RELEASE.md").read_text().strip()
title = f"{brand['name']} {tag}"
message = f"## {title}\n{notes}"


def api(path, *args):
    return json.loads(check_output(["gh", "api", f"repos/{repo}/{path}", *args]))


def candidate(tree):
    for pr in api(f"commits/{sha}/pulls"):
        head = pr["head"]
        if pr["merge_commit_sha"] != sha or not pr["merged_at"] or (head["repo"] or {}).get("full_name") != repo:
            continue
        runs = api(f"actions/workflows/mod.yml/runs?event=pull_request&status=success&head_sha={head['sha']}")
        for run in runs["workflow_runs"]:
            if (run["path"] != ".github/workflows/mod.yml" or run["event"] != "pull_request" or run["conclusion"] != "success"
                    or (run["head_repository"] or {}).get("full_name") != repo or run["head_sha"] != head["sha"]):
                continue
            name = f"mod-{tree}-{run['run_attempt']}"
            for asset in api(f"actions/runs/{run['id']}/artifacts")["artifacts"]:
                if asset["name"] == name and not asset["expired"]:
                    return asset["id"]


def select():
    before = os.environ["BEFORE"]
    if before == "0" * 40:
        return
    previous = check_output(["git", "rev-parse", "HEAD^1"]).decode().strip()
    if before == previous:
        old = check_output(["git", "show", f"{before}:{properties}"])
    else:
        old = base64.b64decode(api(f"contents/{properties}?ref={before}")["content"])
    if f"version={version}".encode() in old.splitlines() or not existing().get("draft", True):
        return
    tree = check_output(["git", "rev-parse", "HEAD^{tree}"]).decode().strip()
    try:
        artifact = candidate(tree)
    except CalledProcessError:
        artifact = None
    print(f"release={tag}")
    print(f"artifact={artifact}" if artifact else f"tree={tree}")


def public(key):
    der = check_output(["openssl", "pkey", "-pubout", "-outform", "DER"], input=key)
    return base64.b64encode(der).decode()


def generate():
    return check_output(["openssl", "genpkey", "-algorithm", "Ed25519"])


def setup(path):
    key = generate()
    with open(path, "xb", opener=lambda name, flags: os.open(name, flags, 0o600)) as backup:
        backup.write(key)
    check_output(["gh", "secret", "set", "MOD_SIGNING_KEY", "--env", "mod-release"], input=key)
    print(public(key))


def digest(data):
    return hashlib.sha256(data).hexdigest()


def targets():
    found = re.findall(r'"(mc\w+)" to Target\("([0-9.]+)", "([^"]+)"', Path("mod/build.gradle.kts").read_text())
    if len(found) != len(list(Path("mod/src").glob("mc*"))) or not found:
        raise ValueError("Check Minecraft targets")
    return sorted(found, key=lambda target: [int(n) for n in target[1].split(".")], reverse=True)


def assets(out, read, key):
    for project, game, accepts in targets():
        jar = out / f"{slug}-{game}.jar"
        data = read(f"{project}/libs/{jar.stem}-{version}.jar")
        with ZipFile(io.BytesIO(data)) as archive:
            raw = archive.read("fabric.mod.json")
        meta = json.loads(raw)
        deps = meta["depends"]
        if (len(data) > 32 << 20 or len(raw) > 16384 or meta["id"] != slug or meta["version"] != version
                or meta["environment"] != "client" or set(deps) != {"minecraft", "java", "fabricloader", "fabric-api"}
                or deps["minecraft"] != accepts or any(not re.fullmatch(r"[^\r\n]+", v) for v in deps.values())):
            raise ValueError(f"Invalid Fabric metadata for {jar.name}")
        jar.write_bytes(data)
        fields = dict(format=1, version=version, url=f"{base}/download/{tag}/{jar.name}",
                      size=len(data), sha256=digest(data), metadataSha256=digest(raw))
        fields.update({f"requires.{k}": v for k, v in deps.items()})
        manifest = out / f"update-{game}.manifest"
        manifest.write_bytes("".join(f"{k}={v}\n" for k, v in fields.items()).encode())
        if manifest.stat().st_size > 16384:
            raise ValueError("Update manifest exceeds 16 KiB")
        if key:
            sig = check_output(["openssl", "pkeyutl", "-sign", "-rawin", "-inkey", "/dev/stdin", "-in", manifest], input=key)
            if len(sig) != 64:
                raise ValueError("Expected an Ed25519 signature")
            manifest.with_suffix(".manifest.sig").write_bytes(sig)


def existing():
    return next((r for page in api("releases?per_page=100", "--paginate", "--slurp")
                 for r in page if r["tag_name"] == tag), {})


def publish(out):
    release = existing()
    if not release.get("draft", True):
        return
    for ref in api(f"git/matching-refs/tags/{tag}"):
        if ref["ref"] == f"refs/tags/{tag}" and ref["object"]["sha"] != sha:
            raise ValueError("Tag belongs to another commit")
    if not release:
        release = api("releases", "-f", f"tag_name={tag}", "-f", f"target_commitish={sha}",
                      "-f", f"name={title}", "-f", f"body={notes}", "-F", "draft=true")
    files = {f.name: f for f in out.iterdir()}
    if release["target_commitish"] != sha or release["body"].strip().splitlines() != notes.splitlines():
        raise ValueError("Draft belongs to another release")
    for asset in release["assets"]:
        if asset["name"] not in files or asset["digest"] != "sha256:" + digest(files.pop(asset["name"]).read_bytes()):
            raise ValueError(f"Conflicting asset {asset['name']}")
    if files:
        check_output(["gh", "release", "upload", tag, *files.values()])
    api(f"releases/{release['id']}", "-X", "PATCH", "-F", "draft=false", "-f", "make_latest=true")


boundary = f"{slug}-{version}-card"


def card(names):
    text = [dict(type=10, content=message), dict(type=14, spacing=1, divider=True)]
    jars = [dict(type=13, file=dict(url=f"attachment://{name}")) for name in names]
    link = [dict(type=10, content=f"-# The number in the file name is your Minecraft version. [All files on GitHub]({base}/tag/{tag})")]
    return dict(flags=32768, components=[dict(type=17, accent_color=int(brand["theme"]["main"][1:], 16), components=text + jars + link)],
                attachments=[dict(id=i, filename=name) for i, name in enumerate(names)])


def form(payload, files):
    parts = [('name="payload_json"', json.dumps(payload).encode())]
    parts += [(f'name="files[{i}]"; filename="{name}"', data) for i, (name, data) in enumerate(files)]
    body = b"".join(f"--{boundary}\r\nContent-Disposition: form-data; {head}\r\n\r\n".encode() + data + b"\r\n" for head, data in parts)
    return body + f"--{boundary}--\r\n".encode()


def announce():
    audience = brand["server"].rstrip("/") + "/api/v1/automations"
    url = os.environ["ACTIONS_ID_TOKEN_REQUEST_URL"] + "&" + urllib.parse.urlencode({"audience": audience})
    auth = {"Authorization": "Bearer " + os.environ["ACTIONS_ID_TOKEN_REQUEST_TOKEN"]}
    token = json.load(urllib.request.urlopen(urllib.request.Request(url, headers=auth), timeout=15))["value"]
    files = []
    for _, game, _ in targets():
        name = f"{slug}-{game}.jar"
        with urllib.request.urlopen(f"{base}/download/{tag}/{name}", timeout=30) as jar:
            files.append((name, jar.read()))
    post = urllib.request.Request(f"{audience}/releases/messages/{slug}:{tag}", form(card([name for name, _ in files]), files),
                                  {"Authorization": "Bearer " + token, "Content-Type": "multipart/form-data; boundary=" + boundary,
                                   "User-Agent": slug + "-release"})
    urllib.request.urlopen(post, timeout=100).close()


def main(args):
    if not re.fullmatch(r"(0|[1-9][0-9]{0,8})(\.(0|[1-9][0-9]{0,8})){2}", version):
        raise ValueError("Expected a stable version X.Y.Z")
    if not notes or len(message.encode("utf-16-le")) > 4000:
        raise ValueError("Expected release notes that fit in a Discord message")
    if args == ["select"]:
        select()
    elif args == ["announce"]:
        announce()
    elif len(args) == 2 and args[0] == "key":
        setup(args[1])
    elif len(args) == 2 and args[0] == "--dry-run":
        out = Path(args[1])
        out.mkdir()
        key = generate()
        assets(out, lambda name: (build / name).read_bytes(), key)
        print(message, public(key), sep="\n")
    elif args == ["publish"]:
        key = os.environ.pop("MOD_SIGNING_KEY", "").encode()
        updates = brand["updates"]
        if not updates["releases"] and not updates["key"]:
            key = None
        elif updates["releases"].rstrip("/") != base or not key or public(key) != updates["key"]:
            raise ValueError("Release URL or signing key does not match branding.toml")
        bundle = check_output(["gh", "api", f"repos/{repo}/actions/artifacts/{os.environ['ARTIFACT']}/zip"])
        with tempfile.TemporaryDirectory() as folder, ZipFile(io.BytesIO(bundle)) as archive:
            assets(Path(folder), archive.read, key)
            publish(Path(folder))
    else:
        raise SystemExit("Expected select, announce, key, --dry-run or publish")


if __name__ == "__main__":
    main(sys.argv[1:])
