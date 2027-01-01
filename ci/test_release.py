import base64
import io
import json
import os
import subprocess
import tempfile
import unittest
from contextlib import redirect_stdout
from pathlib import Path
from unittest.mock import patch
from zipfile import ZipFile

import release as mod


class Selection(unittest.TestCase):
    def setUp(self):
        self.pr = dict(merge_commit_sha=mod.sha, merged_at="today", head=dict(repo=dict(full_name=mod.repo), sha="head"))
        self.run = dict(id=45, run_attempt=2, path=".github/workflows/mod.yml", event="pull_request",
                        head_repository=dict(full_name=mod.repo), head_sha="head", conclusion="success")
        self.asset = dict(name="mod-tree-2", expired=False, id=91)

    def select(self, old=b"version=previous", releases=(), before="parent"):
        responses = {
            f"contents/{mod.properties}?ref=older": dict(content=base64.b64encode(old)),
            "releases?per_page=100": [releases],
            f"commits/{mod.sha}/pulls": [self.pr],
            "actions/workflows/mod.yml/runs?event=pull_request&status=success&head_sha=head": {"workflow_runs": [self.run]},
            "actions/runs/45/artifacts": {"artifacts": [self.asset]},
        }
        git = {("rev-parse", "HEAD^1"): b"parent", ("show", f"parent:{mod.properties}"): old,
               ("rev-parse", "HEAD^{tree}"): b"tree"}
        with patch.dict(os.environ, BEFORE=before), patch.object(mod, "api", side_effect=lambda url, *args: responses[url]), \
                patch.object(mod, "check_output", side_effect=lambda cmd: git[tuple(cmd[1:])]), redirect_stdout(io.StringIO()) as log:
            mod.main(["select"])
        return dict(line.split("=", 1) for line in log.getvalue().splitlines())

    def test_first_push_builds_without_cutting_a_release(self):
        self.assertEqual(self.select(before="0" * 40), {})

    def test_selects_only_successful_merge_tree_and_attempt(self):
        self.assertEqual(self.select(), dict(release=mod.tag, artifact="91"))
        self.assertEqual(self.select(before="older"), self.select())
        for obj, change in (
            (self.pr, dict(merged_at=None)), (self.pr, dict(merge_commit_sha="other")),
            (self.pr["head"], dict(repo=dict(full_name="fork/project"))),
            (self.run, dict(head_repository=dict(full_name="fork/project"))), (self.run, dict(head_sha="other")),
            (self.run, dict(path=".github/workflows/other.yml")), (self.run, dict(event="push")),
            (self.run, dict(conclusion="failure")), (self.asset, dict(name="mod-other-2")),
            (self.asset, dict(name="mod-tree-1")), (self.asset, dict(expired=True)),
        ):
            with self.subTest(change=change), patch.dict(obj, change):
                self.assertEqual(self.select(), dict(release=mod.tag, tree="tree"))

    def test_unavailable_build_metadata_uses_main(self):
        with patch.object(mod, "candidate", side_effect=subprocess.CalledProcessError(1, ["gh"])):
            self.assertEqual(self.select(), dict(release=mod.tag, tree="tree"))

    def test_skip_unchanged_and_published_but_resume_draft(self):
        self.assertEqual(self.select(Path(mod.properties).read_bytes()), {})
        release = dict(tag_name=mod.tag, draft=False)
        self.assertEqual(self.select(releases=[release]), {})
        self.assertIn("artifact", self.select(releases=[dict(release, draft=True)]))


class Release(unittest.TestCase):
    def setUp(self):
        temp = tempfile.TemporaryDirectory()
        self.addCleanup(temp.cleanup)
        self.folder = Path(temp.name) / "output"
        self.folder.mkdir()
        self.build = mod.build
        if not self.build.exists():
            self.build = Path(temp.name) / "build"
            self.enterContext(patch.object(mod, "build", self.build))
            for project, game, accepts in (("mc1_21_11", "1.21.11", "1.21.11"), ("mc26", "26.4.1", "~26.4")):
                jar = self.build / project / "libs" / f"{mod.slug}-{game}-{mod.version}.jar"
                jar.parent.mkdir(parents=True)
                deps = {"minecraft": accepts, "fabricloader": "*", "fabric-api": "*", "java": ">=21"}
                with ZipFile(jar, "w") as archive:
                    meta = dict(id=mod.slug, version=mod.version, environment="client", depends=deps)
                    archive.writestr("fabric.mod.json", json.dumps(meta) + "\n")
        self.jars = sorted(self.build.glob(f"mc*/libs/{mod.slug}-*-{mod.version}.jar"))
        self.assertEqual(len(self.jars), 2)

    def test_dry_run_real_jars_and_raw_signatures(self):
        out = self.folder / "assets"
        with redirect_stdout(io.StringIO()) as log:
            mod.main(["--dry-run", out])
        pub = self.folder / "public.der"
        pub.write_bytes(base64.b64decode(log.getvalue().splitlines()[-1]))
        self.assertIn(mod.message, log.getvalue())
        self.assertEqual(len(list(out.iterdir())), 6)
        for jar in self.jars:
            name = jar.stem.removesuffix(f"-{mod.version}")
            game = name.removeprefix(mod.slug + "-")
            update = out / f"update-{game}.manifest"
            sig = out / f"update-{game}.manifest.sig"
            self.assertEqual(sig.stat().st_size, 64)
            subprocess.check_output(["openssl", "pkeyutl", "-verify", "-rawin", "-pubin", "-inkey", pub,
                                     "-keyform", "DER", "-in", update, "-sigfile", sig])
            self.assertEqual((out / f"{name}.jar").read_bytes(), jar.read_bytes())
            with ZipFile(jar) as archive:
                raw = archive.read("fabric.mod.json")
            fields = dict(line.split("=", 1) for line in update.read_text().splitlines())
            self.assertEqual(fields, dict(format="1", version=mod.version, url=f"{mod.base}/download/{mod.tag}/{name}.jar",
                                          size=str(jar.stat().st_size), sha256=mod.digest(jar.read_bytes()),
                                          metadataSha256=mod.digest(raw),
                                          **{f"requires.{k}": v for k, v in json.loads(raw)["depends"].items()}))

    def test_reject_swapped_targets_and_stale_tag(self):
        with self.assertRaises(ValueError):
            mod.assets(self.folder, lambda name: self.jars[1].read_bytes(), None)
        wrong = dict(ref=f"refs/tags/{mod.tag}", object=dict(sha="other"))
        with patch.object(mod, "api", side_effect=[[[]], [wrong]]), self.assertRaises(ValueError):
            mod.publish(self.folder)

    def test_draft_upload_retry_and_conflict(self):
        mod.assets(self.folder, lambda name: (self.build / name).read_bytes(), None)
        files = set(self.folder.iterdir())
        self.assertEqual(len(files), 4)
        self.assertFalse(any(f.suffix == ".sig" for f in files))
        draft = dict(id=123, tag_name=mod.tag, draft=True, target_commitish=mod.sha, body=mod.notes, assets=[])
        with patch.object(mod, "api", side_effect=[[[]], [], draft]) as api, \
                patch.object(mod, "check_output", side_effect=OSError("interrupted")) as upload, self.assertRaises(OSError):
            mod.publish(self.folder)
        self.assertIn("draft=true", api.call_args.args)
        self.assertIn(f"target_commitish={mod.sha}", api.call_args.args)
        self.assertEqual(set(upload.call_args.args[0][4:]), files)
        done = files.pop()
        draft["assets"].append(dict(name=done.name, digest="sha256:" + mod.digest(done.read_bytes())))
        with patch.object(mod, "api", side_effect=[[[draft]], [], {}]) as api, patch.object(mod, "check_output") as upload:
            mod.publish(self.folder)
            self.assertEqual(set(upload.call_args.args[0][4:]), files)
            self.assertIn("draft=false", api.call_args.args)
        draft["assets"][0]["digest"] = "conflict"
        with patch.object(mod, "api", side_effect=[[[draft]], []]), patch.object(mod, "check_output") as upload:
            with self.assertRaises(ValueError):
                mod.publish(self.folder)
            upload.assert_not_called()

    def test_signing_key_and_backup(self):
        path = self.folder / "backup"
        key = mod.generate()
        with patch.object(mod, "generate", return_value=key), patch.object(mod, "check_output", return_value=b"public") as call, \
                redirect_stdout(io.StringIO()) as log:
            mod.main(["key", path])
            with self.assertRaises(FileExistsError):
                mod.main(["key", path])
        self.assertEqual(path.stat().st_mode & 0o777, 0o600)
        self.assertEqual(path.read_bytes(), key)
        self.assertEqual(log.getvalue().strip(), base64.b64encode(b"public").decode())
        self.assertEqual(call.call_args_list[0].args[0], ["gh", "secret", "set", "MOD_SIGNING_KEY", "--env", "mod-release"])
        self.assertEqual(call.call_args_list[0].kwargs["input"], key)

    def test_signed_publish_from_artifact_without_extracting(self):
        key = mod.generate()
        blob = io.BytesIO()
        with ZipFile(blob, "w") as archive:
            for jar in self.jars:
                archive.write(jar, jar.relative_to(self.build))
            archive.writestr("ci/release.py", "raise RuntimeError()")

        def command(cmd, **kwargs):
            if cmd[0] == "openssl":
                return subprocess.check_output(cmd, **kwargs)
            self.assertEqual(cmd, ["gh", "api", f"repos/{mod.repo}/actions/artifacts/91/zip"])
            return blob.getvalue()

        with patch.dict(os.environ, ARTIFACT="91", MOD_SIGNING_KEY=key.decode()), \
                patch.dict(mod.brand["updates"], releases=mod.base, key=mod.public(key)), \
                patch.object(mod, "check_output", side_effect=command), patch.object(mod, "publish") as publish:
            publish.side_effect = lambda out: self.assertEqual(len(list(out.glob("*.sig"))), 2)
            mod.main(["publish"])
            publish.assert_called_once()
            os.environ["MOD_SIGNING_KEY"] = mod.generate().decode()
            with self.assertRaises(ValueError):
                mod.main(["publish"])

    def test_hall_uses_public_origin_and_stable_key(self):
        answers = [io.BytesIO(b'{"value":""}'), io.BytesIO(b"new\r\n--jar"), io.BytesIO(b"old"), io.BytesIO()]
        with patch.dict(os.environ, ACTIONS_ID_TOKEN_REQUEST_URL="https://example.test/?x=1", ACTIONS_ID_TOKEN_REQUEST_TOKEN=""), \
                patch.object(mod.urllib.request, "urlopen", side_effect=answers) as send:
            mod.main(["announce"])
        audience = mod.brand["server"].rstrip("/") + "/api/v1/automations"
        oidc, *jars, post = (call.args[0] for call in send.call_args_list)
        names = [jar.rsplit("/", 1)[1] for jar in jars]
        self.assertEqual(names, [f"{mod.slug}-26.4.1.jar", f"{mod.slug}-1.21.11.jar"])
        self.assertIn(mod.urllib.parse.urlencode(dict(audience=audience)), oidc.full_url)
        self.assertEqual(post.full_url, f"{audience}/releases/messages/{mod.slug}:{mod.tag}")
        first, payload, *files, last = post.data.split(f"--{mod.boundary}".encode())
        self.assertEqual((first, last), (b"", b"--\r\n"))
        self.assertEqual([part.split(b"\r\n\r\n", 1)[1] for part in files], [b"new\r\n--jar\r\n", b"old\r\n"])
        self.assertEqual(json.loads(payload.split(b"\r\n\r\n", 1)[1]), mod.card(names))
        self.assertEqual(post.get_header("User-agent"), mod.slug + "-release")


if __name__ == "__main__":
    unittest.main()
