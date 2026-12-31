import asyncio
import hashlib
import json
import struct
import tomllib
import zlib
from pathlib import Path

root = Path(__file__).resolve().parents[2]
brand = tomllib.loads((root.parent / "branding.toml").read_text())
frames = json.loads((root / "../protocol/v3/frames.json").read_text())
server = frames["server"]
account = server[0]["accounts"][0]["uuid"]
protocol = brand["slug"] + ".v3"
state = {}


def picture():
    def block(tag, data):
        return struct.pack(">I", len(data)) + tag + data + struct.pack(">I", zlib.crc32(tag + data))
    pixels = bytearray()
    for y in range(120):
        pixels.append(0)
        for x in range(192):
            color = (69, 108, 208) if y < 72 else (25, 55, 94)
            if (x-139)**2 + (y-37)**2 < 19**2:
                color = (255, 215, 144)
            if y > 45+abs(x-50)*.5 or y > 55+abs(x-149)*.4:
                color = (14, 28, 54)
            if y > 80:
                color = (46, 75, 135) if y % 8 else (125, 163, 209)
            pixels.extend(color)
    return b"\x89PNG\r\n\x1a\n" + block(b"IHDR", struct.pack(">IIBBBBB", 192, 120, 8, 2, 0, 0, 0)) + block(b"IDAT", zlib.compress(pixels)) + block(b"IEND", b"")


async def serve(req):
    if req.path == "/api/v1/auth/minecraft/challenge":
        state.clear()
        state.update(ids={}, opens=0, uploaded=False)
        return web.json_response(dict(challenge_id="A"*43, server_id="1"*40, expires_in=60, proof_version=2))
    if req.path == "/api/v3/auth/minecraft/complete":
        assert (await req.json())["username"] == "Brannoc"
        return web.json_response(dict(token="rehearsal", expires_at="2099-01-01T00:00:00Z", minecraft_uuid=account))
    if req.path == "/state":
        return web.json_response(state)
    assert req.headers.get("Authorization") == "Bearer rehearsal"
    if req.path.endswith("/pings"):
        return web.json_response([dict(name="Defense", aliases=["def", "defend"])])
    if req.path.startswith("/api/v3/images/"):
        data = await req.read()
        assert data.startswith(b"\x89PNG") and len(data) <= 65536
        state["uploaded"] = True
        return web.Response()
    if "GET " + req.path in frames["https"]:
        return web.json_response(frames["https"]["GET " + req.path])
    assert req.path == "/api/v3/ws"
    ws = web.WebSocketResponse(protocols=[protocol])
    await ws.prepare(req)
    hello = await ws.receive_json()
    assert hello["type"] == "hello" and ws.ws_protocol == protocol
    state["opens"] += 1
    if state["opens"] > 1:
        assert hello["after"] == 4126
        await asyncio.sleep(3)
    if state["opens"] == 1:
        await ws.send_json(dict(server[2], link="https://discord.gg/example"))
        await asyncio.sleep(2)
        await ws.send_json(server[1])
        await asyncio.sleep(.8)
    member = dict(server[0], relay=dict(server[0]["relay"], grant=6 + state["opens"]))
    await ws.send_json(member)
    await ws.send_json(server[4])
    await ws.send_json(dict(type="people", set=[dict(server[4]["set"][0], id="900000000000000102", name="Kestrel", accounts=[], role=dict(label="Warden", colors=[0xff947f, 0xf6d994, 0x9acfff]))]))
    await ws.send_json(next(row for row in server if row["type"] == "me"))
    for row in server:
        if row["type"] == "chat":
            await ws.send_json(row)
    steady = 7732
    async for msg in ws:
        row = msg.json()
        key = row["id"]
        if row.get("text", "").startswith("steady "):
            lines = int(row["text"].split()[1])
            await ws.send_json(dict(type="ack", id=key, ok=True))
            clock = asyncio.get_running_loop().time
            start = clock()
            for i in range(lines):
                await asyncio.sleep(start + (i + 1) * 60 / lines - clock())
                text = f"At the docks, party {steady} <a:dance:{910000000000001000 + i % 50}>"
                await ws.send_json(dict(type="chat", source="discord", seq=steady, id=f"sample-{steady}",
                                        text=text, sent_at="2026-12-28T00:10:12Z", **{"from": "900000000000000102"}))
                steady += 1
            continue
        if row.get("text") in ("hour", "icons"):
            bulk = row["text"] == "hour"
            start = 4127 if bulk else 7727
            for i in range(3600 if bulk else 5):
                text = f"Meet at the dock in {i % 20 + 1} minutes" if bulk else "".join(
                    f"<a:dance:{910000000000001000 + i * 10 + k}>" for k in range(10))
                await ws.send_json(dict(type="chat", source="discord", seq=start + i, id=f"sample-{start+i}",
                                        text=text, sent_at="2026-12-28T00:10:12Z", **{"from": "900000000000000102"}))
                if i % 12 == 0:
                    await asyncio.sleep(.05)
            await ws.send_json(dict(type="ack", id=key, ok=True))
            continue
        if row.get("text") in ("past-named", "past-unnamed"):
            guest = "900000000000000198"
            photo = next(item for item in server if item.get("seq") == 4124)["files"]
            if row["text"] == "past-named":
                await ws.send_json({"type": "chat", "seq": 4128, "id": "m4128", "source": "channel",
                                    "from": guest, "author": "Mara", "text": "By the oak", "files": photo})
            else:
                await ws.send_json({"type": "chat", "seq": 4129, "id": "m4129", "source": "discord",
                                    "from": guest, "text": "At the lake", "files": photo})
                await ws.send_json({"type": "chat", "seq": 4130, "id": "m4130", "source": "channel",
                                    "from": "900000000000000102", "text": "See you there",
                                    "reply": {"id": "m4128", "from": guest, "text": "By the oak"}})
        if row.get("text") == "scroll":
            await ws.send_json({"type": "chat", "source": "discord", "seq": 4127, "id": "m4127",
                                "from": "900000000000000102", "text": "Hi <:hello:910000000000000056>"})
        if row.get("text") == "delete":
            await ws.send_json(dict(type="gone", id="m4127"))
        ids = state["ids"]
        if row["type"] == "say" and state["opens"] == 1 and ids:
            ids[key] = row
            await ws.close(code=1012)
            return ws
        if key in ids:
            assert ids[key] == row
            state["replayed"] = True
        ids[key] = row
        ack = dict(type="ack", id=key, ok=True)
        if row.get("items"):
            ack["image"] = "m4123"
        await ws.send_json(ack)
    return ws


fault = {}


async def delayed(req):
    if fault.get("down"):
        req.transport.abort()
        raise web.HTTPServiceUnavailable()
    if req.path.endswith("/challenge"):
        fault["waiting"].set()
        await fault["release"].wait()
    if req.path != "/api/v3/ws":
        return await serve(req)
    ws = web.WebSocketResponse(protocols=[protocol])
    await ws.prepare(req)
    assert (await ws.receive_json())["type"] == "hello"
    fault.update(ws=ws, transport=req.transport)
    await ws.send_json(server[0])
    async for msg in ws:
        fault["sent"] += 1
    return ws


async def visit(req):
    if req.path != "/api/v3/ws":
        return await serve(req)
    ws = web.WebSocketResponse(protocols=[protocol])
    await ws.prepare(req)
    assert (await ws.receive_json())["type"] == "hello"
    fault["ws"] = ws
    await ws.send_json(dict(server[1], accounts=server[0]["accounts"]))
    await ws.send_json(server[4])
    async for msg in ws:
        row = msg.json()
        fault["sent"].append((row["type"], row.get("text")))
        await ws.send_json(dict(type="ack", id=row["id"], ok=True))
        if row["type"] == "line":
            fault["waiting"].set()
        if row["type"] == "say":
            await ws.send_json({"type": "chat", "seq": 2, "id": "m2", "source": "channel",
                                "from": server[0]["person"], "text": "See you there"})
    return ws


async def bad(req):
    import socket

    step = req.match_info["step"]
    if step in ("start", "guest"):
        if "runner" in fault:
            await fault["runner"].cleanup()
        sock = socket.socket()
        sock.bind(("127.0.0.1", 0))
        app = web.Application()
        app.router.add_route("*", "/{tail:.*}", visit if step == "guest" else delayed)
        runner = web.AppRunner(app, access_log=None, shutdown_timeout=.2)
        await runner.setup()
        fault.clear()
        fault.update(runner=runner, sock=sock, waiting=asyncio.Event(), release=asyncio.Event(), sent=0)
        if step == "guest":
            fault["sent"] = []
            await web.SockSite(runner, sock).start()
        return web.Response(text=str(sock.getsockname()[1]))
    if step == "slow":
        site = web.SockSite(fault["runner"], fault["sock"])
        fault["site"] = site
        await site.start()
        await asyncio.wait_for(fault["waiting"].wait(), 20)
    elif step == "release":
        fault["release"].set()
    elif step == "sharing":
        await fault["ws"].send_json(dict(server[1], accounts=server[0]["accounts"], guild_chat=True))
        await fault["ws"].send_json({"type": "chat", "seq": 1, "id": "m1", "source": "guild",
                                     "from": server[0]["person"], "text": "Welcome aboard"})
    elif step == "stale":
        await fault["ws"].send_json(dict(server[0], state="guest", person=server[1]["person"]))
    elif step == "member":
        await fault["ws"].send_json(server[0])
    elif step == "relayed":
        await asyncio.wait_for(fault["waiting"].wait(), 10)
    elif step == "verify":
        await fault["runner"].cleanup()
        assert fault["sent"] == [("say", "Meet at the docks"), ("line", "Member control")]
    elif step == "page":
        ws = fault["ws"]
        people = server[4]["set"]
        wren, pip, jay = people[0]["id"], people[1]["id"], "900000000000000102"
        await ws.send_json(dict(server[4], set=people + [dict(people[0], id=jay, name="Kestrel",
            accounts=[dict(people[0]["accounts"][0], name="Kestrel", uuid="b7a22000-0000-4000-8000-00000000000c")],
            role=dict(label="Warden", colors=[0xff947f, 0xf6d994, 0x9acfff]))]))
        photo = next(row for row in server if row.get("seq") == 4124)["files"]
        wave = "<a:wave:910000000000001000>"
        lines = [(jay, "discord", "Anyone up for a raid?", {}),
                 (pip, "channel", "Count me in " + wave, {}),
                 (wren, "channel", "Meet by the docks?", {}),
                 (jay, "discord", "Yep! Here's the spot", {"reply": {"id": "m3", "from": wren, "text": "Meet by the docks?"}, "files": photo}),
                 (pip, "channel", "On my way <a:yay:910000000000001001>", {})]
        for seq, (author, source, text, fields) in enumerate(lines, 1):
            await ws.send_json({"type": "chat", "id": f"m{seq}", "seq": seq, "source": source, "from": author, "text": text, **fields})
    elif step == "down":
        fault["down"] = True
        await fault["site"].stop()
        fault["transport"].abort()
    elif step == "end":
        await fault["runner"].cleanup()
        return web.Response(text=str(fault["sent"]))
    else:
        raise web.HTTPNotFound()
    return web.Response(text="ok")


if __name__ == "__main__":
    if len(__import__("sys").argv) == 2:
        path = Path(__import__("sys").argv[1]) / f".{brand['slug']}-cache" / "pictures"
        path.mkdir(parents=True, exist_ok=True)
        for link in (file["url"] for row in server for file in row.get("files", [])):
            (path / hashlib.sha256(link.encode()).hexdigest()).write_bytes(picture())
        for number in (55, 56):
            emoji = f"https://cdn.discordapp.com/emojis/9100000000000000{number}.png"
            (path / hashlib.sha256(emoji.encode()).hexdigest()).write_bytes(picture())
        raise SystemExit()
    from aiohttp import web
    app = web.Application()
    app.router.add_post("/bad/{step}", bad)
    app.router.add_route("*", "/{tail:.*}", serve)
    web.run_app(app, host="127.0.0.1", port=58482, access_log=None)
