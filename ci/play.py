import asyncio
import json
import os
import signal
import time
import tomllib
import uuid
from datetime import datetime, timezone
from pathlib import Path
from urllib.parse import urlparse

from aiohttp import ClientError, ClientSession, web

ROOT = Path(__file__).resolve().parents[1]
BRAND = tomllib.loads((ROOT / "branding.toml").read_text())
WIRE = tomllib.loads((ROOT / "protocol/transport.toml").read_text())
HOMES = {g["prefix"].lower(): g for g in BRAND["home_guild"]}
GUILD, CHANNEL, ECO, APP = "7001", "7010", "7011", "7020"
ROLE_NAMES = ["Navigator", "Pathfinder", "Warden", "Envoy", "Luminary"]
ROLES = [dict(id=str(9001+i), name=name, position=10*(i+1), color=rgb, mentionable=True)
         for i, (name, rgb) in enumerate(zip(ROLE_NAMES, [0x5865f2, 0x3ba55c, 0xf0b232, 0xeb459e, 0xd490ff]))]
CAST = [
    ("Wren", None, [1]), ("Kestrel", None, [2, 5]),
    ("Brannoc", "b7a22000-0000-4000-8000-00000000000b", [3]),
    ("Ysolde", "75017000-0000-4000-8000-00000000000c", [4]),
    ("Thessaly", "7e55a000-0000-4000-8000-00000000000d", [2]), ("Pip", None, []),
    (BRAND["name"]+"_Scout", "5c0a7000-0000-4000-8000-00000000000a", [1]),
    (BRAND["name"]+"_Alt", "5c0a7000-0000-4000-8000-0000000000a1", [1]),
]
MEMBERS, PLAYERS = {}, {}
for index, (name, account, roles) in enumerate(CAST):
    key = str(900000000000000101 + index)
    MEMBERS[key] = dict(user=dict(id=key, username=name), roles=[str(9000+r) for r in roles])
    if account:
        PLAYERS[name] = dict(id=key, uuid=account, name=name, guild=list(HOMES)[-1 if index == 4 else 0])

BIND = os.environ["LAB_BIND"]
MOJANG = os.environ["LAB_MOJANG_BIND"]
ORIGIN = os.environ["LAB_PUBLIC_ORIGIN"]
HALL = "127.0.0.1:47824"
BASE = "http://" + HALL
for endpoint in ('http://' + BIND, BASE, ORIGIN, "http://" + MOJANG, os.environ["DATABASE_URL"]):
    if urlparse(endpoint).hostname != "127.0.0.1":
        raise SystemExit("play requires loopback addresses")


def now():
    return datetime.now(timezone.utc).isoformat()


class Lab:
    def __init__(self, client):
        self.client = client
        self.hanging = set()
        self.uncertain = False
        self.joins, self.faults, self.hooks = {}, {}, {}
        self.posts, self.messages, self.answers = [], {}, []
        self.ready, self.roster = asyncio.Event(), asyncio.Event()
        self.gateway, self.sequence, self.beats = None, 0, 0

    async def dispatch(self, kind, data):
        self.sequence += 1
        await self.gateway.send_json(dict(op=0, t=kind, s=self.sequence, d=data))

    async def connect(self, req):
        socket = web.WebSocketResponse()
        await socket.prepare(req)
        self.gateway = socket
        await socket.send_json(dict(op=10, d=dict(heartbeat_interval=1500)))
        async for message in socket:
            op = message.json()["op"]
            if op == 2:
                await self.dispatch("READY", dict(user=dict(id=APP), application=dict(id=APP),
                                                  session_id="local", resume_gateway_url="wss://gateway.discord.gg"))
            if op == 6:
                await self.dispatch("RESUMED", {})
            if op == 1:
                self.beats += 1
                await socket.send_json(dict(op=11, d=None))
        return socket

    async def upstream(self, req):
        path = req.path.removeprefix("/api/v10")
        parts = path.split("/")
        service = {"session": "mojang", "v3": "wynncraft"}.get(parts[1], "discord")
        fault = self.faults.get(service, {})
        if fault.get("times") != 0:
            if fault.get("times"):
                fault["times"] -= 1
            if delay := fault.get("delay_ms"):
                self.hanging.add(service)
                try:
                    await asyncio.wait_for(fault["resume"].wait(), delay / 1000)
                except TimeoutError:
                    pass
                finally:
                    self.hanging.discard(service)
            if fault.get("status"):
                return web.json_response({}, status=fault["status"])
        if path.endswith("/join"):
            body = json.loads(await req.read())
            self.joins[body["serverId"]] = body["selectedProfile"].replace("-", "")
            return web.Response(status=204)
        if path.endswith("/hasJoined"):
            player = PLAYERS.get(req.query["username"])
            profile = self.joins.pop(req.query["serverId"], None)
            if not player or profile != player["uuid"].replace("-", ""):
                return web.Response(status=204)
            return web.json_response(dict(id=profile, name=player["name"], properties=[]))
        if path.startswith("/session/minecraft/profile/"):
            return web.Response(status=204)
        if service == "wynncraft":
            guild, home = next((k, v) for k, v in HOMES.items() if v["name"] == parts[-1])
            members = {p["uuid"]: dict(username=p["name"], online=True, server="WC1")
                       for p in PLAYERS.values() if p["guild"] == guild}
            if guild == list(HOMES)[-1]:
                self.roster.set()
            return web.json_response(dict(home, uuid=str(uuid.uuid5(uuid.NAMESPACE_DNS, guild)),
                                          members=dict(total=len(members), captain=members)))
        if path == "/gateway/bot":
            return web.json_response(dict(url="wss://gateway.discord.gg",
                session_start_limit=dict(total=100, remaining=100, reset_after=60000, max_concurrency=1)))
        if parts[-1] == "roles":
            return web.json_response(ROLES + [dict(id=GUILD, name="@everyone", permissions="536939520")])
        if parts[-1] == "channels":
            return web.json_response([dict(id=CHANNEL, name="chat", type=0), dict(id=ECO, name="events", type=0)])
        if parts[-1] == "members":
            return web.json_response([*MEMBERS.values(), dict(user=dict(id=APP, username="Guide"), roles=[])])
        if parts[-1] == "commands":
            return web.json_response([])
        if parts[-1] == "webhooks":
            channel = parts[2]
            if req.method == "POST":
                hook = dict(type=1, application_id=APP, channel_id=channel, id="8"+channel, token="play")
                self.hooks[channel] = hook
                return web.json_response(hook)
            return web.json_response([self.hooks[channel]] if channel in self.hooks else [])
        if parts[-1] == "messages":
            before, after = int(req.query.get("before", 2**64)), int(req.query.get("after", 0))
            msgs = [m for m in self.messages.values() if m["channel_id"] == parts[2] and after < int(m["id"]) < before]
            return web.json_response((msgs[:100] if after else msgs[-100:])[::-1])
        if parts[1] in ("interactions", "webhooks"):
            if req.content_type.startswith("multipart"):
                reader = await req.multipart()
                payload = json.loads(await (await reader.next()).read())
                await reader.release()
            else:
                payload = json.loads(await req.read())
            if parts[1] == "interactions" or req.method == "PATCH":
                self.answers.append(payload)
                return web.json_response({})
            channel = parts[2][1:]
            msg = self.message(dict(id=parts[2], username=payload["username"]), payload["content"], channel)
            msg["webhook_id"] = parts[2]
            self.posts.append(dict(message_id=msg["id"], timestamp=msg["timestamp"], username=payload["username"],
                                   content=msg["content"], payload=payload))
            if self.uncertain:
                self.uncertain = False
                return web.json_response({}, status=503)
            return web.json_response(msg)
        raise web.HTTPNotFound()

    def message(self, author, text, channel=CHANNEL):
        key = str(((time.time_ns() // 1000000 - 1420070400000) << 22) + len(self.messages))
        msg = dict(id=key, type=0, guild_id=GUILD, channel_id=channel, timestamp=now(),
                   content=text, author=author, attachments=[], mentions=[])
        self.messages[key] = msg
        return msg

    async def control(self, req):
        await self.ready.wait()
        path = req.path
        parts = path.split("/")
        data = await req.json() if req.can_read_body else {}
        if path == "/lab":
            return web.json_response(dict(players=list(PLAYERS.values()), roles=ROLES,
                members=list(MEMBERS.values()), beats=self.beats, hanging=list(self.hanging), endpoints=[
                "/lab/webhook/posts", "/lab/discord/messages", "/lab/{guild}/observe", "/lab/events",
                "/lab/players/{name}/guild", "/lab/roster/refresh", "/lab/faults/{service}"]))
        if path == "/lab/uncertain":
            self.uncertain = True
            return web.json_response({})
        if path == "/lab/resume":
            self.message(MEMBERS[data["person"]]["user"], data["missed"])
            await self.gateway.send_json(dict(op=7, d=None))
            return web.json_response({})
        if path == "/lab/interactions":
            if req.method == "POST":
                member = MEMBERS[data.pop("person")]
                permission = "32" if member["user"]["id"] == PLAYERS["Brannoc"]["id"] else "0"
                await self.dispatch("INTERACTION_CREATE", dict(id="7777", token="test", application_id=APP,
                    guild_id=GUILD, channel_id=CHANNEL, member=dict(member, permissions=permission), **data))
            return web.json_response(self.answers)
        if path == "/lab/webhook/posts":
            return web.json_response(self.posts)
        if path == "/lab/discord/messages":
            member = MEMBERS[data["author_id"]]
            msg = self.message(member["user"], data["content"])
            if target := data.get("reply_to_message_id"):
                msg.update(type=19, message_reference=dict(channel_id=CHANNEL, message_id=target),
                           referenced_message=self.messages.get(target))
            observed = {}
            watcher = next(p for p in PLAYERS.values() if p["guild"])
            async with observer(self.client, watcher) as ws:
                await self.dispatch("MESSAGE_CREATE", msg)
                try:
                    async with asyncio.timeout(1):
                        async for frame in ws:
                            row = frame.json()
                            if row.get("discord_message", {}).get("message_id") == msg["id"]:
                                observed = row
                                break
                except TimeoutError:
                    pass
            return web.json_response(dict(message_id=msg["id"], bridged=bool(observed),
                event_id=observed.get("event_id"), discord_message=observed.get("discord_message"), reply=observed.get("reply")))
        if parts[2] == "players":
            guild = data["guild"]
            if guild and guild.lower() not in HOMES:
                raise web.HTTPBadRequest()
            PLAYERS[parts[3]]["guild"] = guild and guild.lower()
        elif parts[2] == "faults":
            if previous := self.faults.get(parts[3]):
                previous["resume"].set()
            self.faults[parts[3]] = dict(data, resume=asyncio.Event())
        elif parts[-1] == "observe":
            player = PLAYERS[data["author"]]
            if player["guild"] != parts[2] or player["name"] not in [s[0] for s in CAST[2:5]]:
                raise web.HTTPBadRequest()
            async with observer(self.client, player) as ws:
                key = str(uuid.uuid4())
                await ws.send_json(dict(v=2, type="observer_state", active=True))
                await ws.send_json(dict(v=2, type="guild_observation", id=key,
                                        author_username=player["name"], content=data["content"]))
                async with asyncio.timeout(5):
                    async for frame in ws:
                        if frame.json().get("id") == key:
                            return web.json_response(frame.json())
                raise web.HTTPBadGateway()
        elif path == "/lab/events":
            async with self.client.get(BASE+path) as result:
                return web.json_response(await result.json())
        elif path == "/lab/roster/refresh":
            self.roster.clear()
            async with self.client.post(BASE+path) as result:
                result.raise_for_status()
            await asyncio.wait_for(self.roster.wait(), 6)
        else:
            raise web.HTTPNotFound()
        return web.json_response({})


def observer(client, player):
    return client.ws_connect(BASE+"/api/v1/ws", protocols=[WIRE["subprotocol"]], headers={
        "Authorization": "Bearer play-"+player["uuid"], WIRE["version_header"]: "play",
        WIRE["capabilities_header"]: "guild_events,guild_management_events,chat_replies,discord_links"})


async def pipe(source, target):
    while chunk := await source.read(65536):
        target.write(chunk)
        await target.drain()


async def proxy(reader, writer):
    sender = None
    try:
        initial = await reader.readline()
        if not initial:
            return
        host = MOJANG if b" /lab" in initial else HALL
        remote, sender = await asyncio.open_connection("127.0.0.1", int(host.split(":")[1]))
        sender.write(initial)
        pair = [asyncio.create_task(pipe(reader, sender)), asyncio.create_task(pipe(remote, writer))]
        await asyncio.wait(pair, return_when=asyncio.FIRST_COMPLETED)
        for task in pair:
            task.cancel()
        await asyncio.gather(*pair, return_exceptions=True)
    except ConnectionError:
        pass
    finally:
        if sender:
            sender.close()
        writer.close()


async def main():
    async with ClientSession() as client:
        lab = Lab(client)
        app = web.Application(client_max_size=4*1024*1024)
        app.router.add_get("/gateway", lab.connect)
        app.router.add_route("*", "/lab{tail:.*}", lab.control)
        app.router.add_route("*", "/{tail:.*}", lab.upstream)
        server = web.AppRunner(app, access_log=None, shutdown_timeout=0.1)
        await server.setup()
        await web.TCPSite(server, "127.0.0.1", int(MOJANG.split(":")[1])).start()
        port = server.addresses[0][1]
        link = await asyncio.start_server(proxy, "127.0.0.1", int(BIND.split(":")[1]))
        env = dict(os.environ, HALL_BIND=HALL, HALL_ORIGIN=ORIGIN, HALL_ROOT=str(ROOT),
                   HALL_GUILD=GUILD, HALL_CHANNEL=CHANNEL, HALL_ECO_CHANNEL=ECO, HALL_APPLICATION=APP,
                   HALL_ROLES=",".join(role["id"] for role in ROLES), LAB_PORT=str(port),
                   LAB_CAST=json.dumps(list(PLAYERS.values())))
        proc = await asyncio.create_subprocess_exec(ROOT / ".build/play", env=env)
        for sig in (signal.SIGTERM, signal.SIGINT):
            asyncio.get_running_loop().add_signal_handler(sig, lambda: proc.returncode is None and proc.terminate())
        try:
            while proc.returncode is None:
                try:
                    async with client.get(BASE+"/health/ready") as response:
                        if response.status == 200:
                            lab.ready.set()
                            break
                except ClientError:
                    pass
                await asyncio.sleep(0.05)
            raise SystemExit(await proc.wait())
        finally:
            link.close()
            await server.cleanup()


if __name__ == "__main__":
    asyncio.run(main())
