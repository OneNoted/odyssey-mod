import base64
import hashlib
import json
import os
import random
import struct
import sys
from datetime import datetime, timedelta, timezone
from pathlib import Path

import bridge

NAMES = "Brindle Ostrea Marrow Corvane Fenn Quill Alder Pell Hesper Wrenna Ludo Isolde Garrick Sabine Thessaly Bram Odalys Finch Junia Kestrel".split()
ENDS = ["", "wick", "haven", "field", "dene", "_II", "moor", "more"]
LOOKS = [{}, {"name": "name-dawn"}, {}, {"frame": "frame-ring"}, {"accent": "accent-dusk"}, {}, {"name": "name-lake", "title": "title-night"}]
ROLES = [("Warden", 15774258), ("Scout", 5223514), ("Keeper", 15035304)]
ME = "900000000000000101"
OWN = bridge.server[0]["accounts"]
live = {}
wallet = {}
SHOP = [
    ("name-dawn", "name", "Dawn", 600, {"colors": [16757575, 16740207]}), ("frame-ring", "frame", "Ring", 400, {"art": "ring"}),
    ("name-pine", "name", "Pine", 150, {"colors": [6930596]}), ("name-lake", "name", "Lake", 1500, {"colors": [6860031]}),
    ("accent-copper", "accent", "Copper", 300, {"colors": [14850141]}), ("title-early", "title", "Early bird", 250, {"text": "Early bird"}),
    ("accent-dusk", "accent", "Dusk", 300, {"colors": [9602022, 16485309]}), ("title-night", "title", "Night owl", 250, {"text": "Night owl"})]


def uuid(n):
    return "00000000-0000-4000-8000-%012x" % n


def person(i, online):
    dice = random.Random(i)
    name = "Bartholomew of the Seventeen Quiet Lanterns" if i == 3 else NAMES[i % 20] + ENDS[i // 20 % 8]
    if i == 6:
        name = "Älderð Œst"
    world = None if i >= online else "WC1" if dice.random() < .25 else "NA%d" % dice.randint(1, 1 + online // 6)
    accounts = [dict(uuid=uuid(100 + i * 3), name=name[:12].replace(" ", "_"), **({"world": world} if world else {}))]
    accounts += [dict(uuid=uuid(101 + i * 3 + k), name="Spare%d_%d" % (i, k)) for k in range(i % 3)]
    label, color = ROLES[i % 3]
    guest = i % 7 == 5
    return dict(id="9000000000000002%03d" % i, name=name, accounts=accounts, role=None if guest else dict(label=label, colors=[color]), level=dice.randint(1, 50), look=LOOKS[i % 7], guest=guest)


def quests():
    now = datetime.now(timezone.utc)
    day = (now + timedelta(days=1)).replace(hour=0, minute=0, second=0, microsecond=0)
    ends = {"daily": day, "weekly": day + timedelta(days=(7 - day.weekday()) % 7), "guild": day + timedelta(days=(7 - day.weekday()) % 7)}
    rows = [
        dict(id="d41", kind="daily", icon="raid", text="Complete 2 guild raids", done=1, goal=2, coins=10, note="Counts within two minutes"),
        dict(id="d42", kind="daily", icon="guild", text="Earn 950M guild XP", done=310000000, goal=950000000, coins=10, note="Counts within two minutes"),
        dict(id="d43", kind="daily", icon="cave", text="Explore a cave", done=1, goal=1, coins=10, state="paid"),
        dict(id="w12", kind="weekly", icon="lootrun", text="Finish 8 lootruns", done=5, goal=8, coins=80, other=dict(text="Be around on 4 days", done=1, goal=4)),
        dict(id="g12", kind="guild", icon="war", text="Fight 100 wars together", done=78, goal=100, coins=40, people=12, note="Everyone who was active this week gets it")]
    out = []
    for row in rows:
        row = {"state": "open", **row, "ends_at": ends[row["kind"]].isoformat().replace("+00:00", "Z"), **wallet["quests"].get(row["id"], {})}
        if row["id"] == wallet["swapped"]:
            row.update(id="d52", icon="dungeon", text="Finish 2 dungeons")
        elif row["kind"] == "daily" and row["state"] == "open" and row["done"] == 0 and not wallet["swapped"]:
            row["can_swap"] = True
        out.append(row)
    return out


def me():
    return dict(type="me", level=21, xp=42350, **{"from": 42000}, to=46200, coins=wallet["coins"], quests=quests(), look=wallet["look"])


def kestrel():
    return dict(person(0, 0), id="900000000000000102", name="Kestrel", accounts=[], role=dict(label="Warden", colors=[0xff947f, 0xf6d994, 0x9acfff]), guest=False)


def myself():
    return dict(id=ME, name="Wren", accounts=[dict(uuid=OWN[0]["uuid"], name="Brannoc", world="WC1"), dict(uuid=OWN[1]["uuid"], name="Brannoc_Alt")], role=dict(label="Warden", colors=[15774258]), level=21, look=wallet["look"], guest=False)


def act(row):
    if row["action"] == "swap":
        if wallet["swapped"]:
            return "swap_already_used"
        wallet["swapped"] = row["card"]
    if row["action"] == "join":
        wallet["joined"].append(row["event"])
    if row["action"] == "wear":
        wallet["look"] = {k: v for k, v in {**wallet["look"], row["slot"]: row["item"]}.items() if v}
    if row["action"] == "buy":
        wallet["tries"] += 1
        if wallet["tries"] == 1:
            return "too_expensive"
        wallet["coins"] -= next(price for name, _, _, price, _ in SHOP if name == row["item"])
        wallet["owned"].append(row["item"])
    return None


bare = next(row for row in bridge.server if row.get("files"))
bridge.server.append(dict(bare, seq=max(row.get("seq", 0) for row in bridge.server) + 1, id="m-bare", files=[{k: v for k, v in bare["files"][0].items() if k not in ("width", "height")}]))


async def serve(req):
    from aiohttp import web
    if req.path in ("/down", "/up"):
        live["down"] = req.path == "/down"
        if live["down"] and "ws" in live:
            await live["ws"].close()
        return web.Response()
    if req.path in ("/stranger", "/friend"):
        live["stranger"] = req.path == "/stranger"
        return web.Response()
    if live.get("stranger") and req.path.startswith("/api/"):
        return web.json_response(dict(error="identity_not_linked"), status=403)
    if live.get("down") and req.path.startswith("/api/"):
        return web.Response(status=502)
    if req.path.startswith("/crowd/"):
        online = int(req.path.split("/")[-1])
        people = [person(i, online) for i in range(online + online // 12)]
        await live["ws"].send_json(dict(type="people", full=True, set=[myself(), kestrel()] + people[:80]))
        if people[80:]:
            await live["ws"].send_json(dict(type="people", set=people[80:]))
        return web.Response()
    if req.path == "/gone":
        for row in bridge.server:
            if row.get("files"):
                await live["ws"].send_json(dict(type="gone", id=row["id"]))
        return web.Response()
    if req.path == "/as/visitor":
        people = [person(i, 40) for i in range(48)]
        for one in people + [mine := dict(myself(), guest=True, role=None)]:
            for account in one["accounts"]:
                account["online"] = account.pop("world", None) is not None
        await live["ws"].send_json(dict(type="access", state="guest", person=ME, accounts=mine["accounts"][:1], guild_chat=True))
        await live["ws"].send_json(dict(type="people", full=True, set=[mine] + people))
        await live["ws"].send_json(me())
        return web.Response()
    if req.path.startswith("/quest/"):
        _, _, quest, done, state = req.path.split("/")
        wallet["quests"][quest] = dict(done=int(done), state=state)
        if state == "paid":
            wallet["coins"] += next(row["coins"] for row in quests() if row["id"] == quest)
        await live["ws"].send_json(me())
        return web.Response()
    if req.path.startswith("/as/"):
        state = req.path.split("/")[-1]
        frame = dict(type="access", state="none", person=ME, accounts=[]) if state != "unlinked" else dict(type="access", state="unlinked", link="https://discord.gg/example")
        await live["ws"].send_json(bridge.server[0] if state == "member" else frame)
        if state == "member":
            await live["ws"].send_json(dict(type="people", full=True, set=[myself(), kestrel()] + [person(i, 80) for i in range(80)]))
            await live["ws"].send_json(me())
        if state == "ended":
            await live["ws"].send_json(dict(type="notice", code="guest_ended", text="Your guest pass ended. Ask for a new one in Discord."))
        return web.Response()
    if req.path == "/visit":
        await live["ws"].send_json(bridge.server[1])
        return web.Response()
    if req.path == "/api/v3/events":
        now = datetime.now(timezone.utc)
        start = now + timedelta(hours=1)
        return web.json_response(dict(events=[dict(id="e10", text="Boat race", icon="ship", must_join=True, individual=False, starts_at=start.isoformat(timespec="seconds").replace("+00:00", "Z"),
            ends_at=(start + timedelta(hours=2)).isoformat(timespec="seconds").replace("+00:00", "Z"), pay=40, people=14, joined="e10" in wallet.get("joined", []), goal=None)]))
    if req.path == "/api/v3/shop":
        return web.json_response(dict(coins=wallet["coins"], revision=1, sections=[], items=[dict(id=i, kind=k, text=t, price=p, owned=i in wallet["owned"], style=s, revision=1) for i, k, t, p, s in SHOP]))
    if req.path != "/api/v3/ws":
        return await bridge.serve(req)
    ws = web.WebSocketResponse(protocols=[bridge.protocol], heartbeat=20)
    await ws.prepare(req)
    await ws.receive_json()
    live["ws"] = ws
    wallet.update(coins=540, owned=["name-dawn", "name-pine"], look={"name": "name-dawn"}, swapped=None, joined=[], tries=0, quests={})
    await ws.send_json(bridge.server[0])
    await ws.send_json(dict(type="people", full=True, set=[myself(), kestrel()] + [person(i, 80) for i in range(80)]))
    await ws.send_json(me())
    for row in bridge.server:
        if row["type"] == "chat":
            await ws.send_json(row)
    async for msg in ws:
        row = msg.json()
        refusal = act(row) if row["type"] == "do" else None
        await ws.send_json(dict(type="ack", id=row["id"], ok=refusal is None, **({"reason": refusal} if refusal else {})))
        if row["type"] == "do" and refusal is None:
            await ws.send_json(me())
            await ws.send_json(dict(type="people", set=[myself()]))
    return ws


def head(account):
    dice = random.Random(account)
    skin, hair, eye = [(dice.randint(*r) << 16 | dice.randint(*g) << 8 | dice.randint(*b)) - (1 << 24) for r, g, b in (((150, 240), (110, 180), (80, 140)), ((20, 120), (15, 90), (10, 110)), ((0, 160), (60, 190), (90, 255)))]
    dots = []
    for i in range(64):
        x, y = i % 8, i // 8
        dots.append(hair if y < 2 or y < 5 and x in (0, 7) else -1 if y == 4 and x in (1, 6) else eye if y == 4 and x in (2, 5) else -7714240 if y == 6 and x in (3, 4) else skin)
    return base64.b64encode(struct.pack(">64i", *dots)).decode()


def film():
    wide, tall, frames = 160, 120, 12
    colors = bytes(v for i in range(128) for v in ((i * 53) % 256, (i * 97) % 256, (i * 151) % 256))
    out = b"GIF89a" + struct.pack("<HHBBB", wide, tall, 0xF6, 0, 0) + colors + b"\x21\xff\x0bNETSCAPE2.0\x03\x01\x00\x00\x00"
    for frame in range(frames):
        dots = [1 + frame if (x + y * wide // tall - frame * 13) % wide < 30 else 100 + y // 20 for y in range(tall) for x in range(wide)]
        codes = b"".join(b"\x80" + bytes(dots[i:i + 120]) for i in range(0, len(dots), 120)) + b"\x81"
        out += b"\x21\xf9\x04\x04" + struct.pack("<H", 20) + b"\x00\x00\x2c" + struct.pack("<HHHHB", 0, 0, wide, tall, 0) + b"\x07"
        out += b"".join(bytes([len(codes[i:i + 255])]) + codes[i:i + 255] for i in range(0, len(codes), 255)) + b"\x00"
    return out + b"\x3b"


if __name__ == "__main__":
    if len(sys.argv) == 2:
        accounts = [a["uuid"] for a in OWN] + [uuid(100 + i) for i in range(600) if i % 9]
        folder = Path(sys.argv[1]) / f".{bridge.brand['slug']}-cache"
        folder.mkdir(parents=True, exist_ok=True)
        (folder / "heads.txt").write_text("".join("%s %s %s\n" % (a, "0" * 40, head(a)) for a in accounts[:500]))
        (folder / "pictures").mkdir(exist_ok=True)
        for link in {file["url"] for row in bridge.server for file in row.get("files", [])}:
            (folder / "pictures" / hashlib.sha256(link.encode()).hexdigest()).write_bytes(film())
        raise SystemExit()
    from aiohttp import web
    bridge.web = web
    app = web.Application()
    app.router.add_route("*", "/{tail:.*}", serve)
    web.run_app(app, host="127.0.0.1", port=int(os.environ.get("PLAY_PORT", 58483)), access_log=None)
