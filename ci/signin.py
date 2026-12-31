import asyncio
import hashlib
import json
import os
import tempfile
from pathlib import Path

from play import BRAND, ORIGIN, PLAYERS, WIRE


async def run(*cmd):
    proc = await asyncio.create_subprocess_exec(*cmd)
    try:
        if await proc.wait():
            raise RuntimeError(f"{cmd[0]} failed")
    finally:
        if proc.returncode is None:
            proc.kill()
            await proc.wait()


async def proxy(mode):
    gson = Path(".build/gson.jar")
    if not gson.exists():
        await run("curl", "-fsSL", "--retry", "3", "-o", gson,
                  "https://repo.maven.apache.org/maven2/com/google/code/gson/gson/2.13.2/gson-2.13.2.jar")
    if hashlib.sha256(gson.read_bytes()).hexdigest() != "dd0ce1b55a3ed2080cb70f9c655850cda86c206862310009dcb5e5c95265a5e0":
        raise RuntimeError("Unexpected Gson jar")
    with tempfile.TemporaryDirectory() as work:
        root = Path(work)
        cert, key, trust = (root/name for name in ("cert.pem", "key.pem", "trust.p12"))
        await run("openssl", "req", "-x509", "-newkey", "ec", "-pkeyopt", "ec_paramgen_curve:prime256v1",
                  "-nodes", "-days", "1", "-subj", "/CN=localhost", "-addext", "subjectAltName=IP:127.0.0.1",
                  "-out", cert, "-keyout", key)
        await run("keytool", "-importcert", "-noprompt", "-file", cert, "-keystore", trust, "-storepass", "changeit")
        fields = dict(SERVER=ORIGIN, ID=BRAND["slug"], DOMAIN=WIRE["proof_domain"],
                      VERSION_HEADER=WIRE["version_header"], VERSION="1.0.0")
        brand = root/"Brand.java"
        brand.write_text("package odyssey; public class Brand {\n" + "".join(
            f"public static final String {name} = {json.dumps(value)};\n" for name, value in fields.items()) + "}")
        net = Path("mod/src/main/java/odyssey/net")
        await run("javac", "-cp", gson, "-d", work, brand, "ci/Live.java",
                  *(net/f"{name}.java" for name in ("Server", "Lists", "Model", "Wire")))
        edge = await asyncio.create_subprocess_exec("node", "ci/edge.mjs", cert, key, "55484", "47824",
                                                    stdout=asyncio.subprocess.PIPE)
        try:
            assert await edge.stdout.readline() == b"ready\n"
            player = PLAYERS["Brannoc"]
            await run("java", "-Djavax.net.ssl.trustStore="+str(trust), "-Djavax.net.ssl.trustStorePassword=changeit",
                      "-cp", os.pathsep.join((work, str(gson))), "odyssey.net.Live", player["uuid"], player["name"], mode)
        finally:
            if edge.returncode is None:
                edge.terminate()
            report = (await edge.communicate())[0].decode().splitlines()
            print("HTTP/2 forwarding (version, method, length or encoding, status)", *report, sep="\n")
        assert report[0] == "2.0 POST chunked 200" and report[2] == "2.0 POST 2 200"
        assert all(row.startswith("2.0 ") for row in report)
        if mode != "login":
            assert any(row.startswith("2.0 PUT ") and row.endswith(" 200") for row in report)
            assert [row.split()[-1] for row in report if row.startswith("2.0 GET ")] == [
                "200", "200", "404", "200", "200", "304", "304", "404", "304", "200"]
