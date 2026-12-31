import asyncio
import json
import os
import signal
import socket
import subprocess
import sys
import tempfile
import uuid
from pathlib import Path

from aiohttp import ClientSession, web

os.environ.update(LAB_BIND="127.0.0.1:47834", LAB_MOJANG_BIND="127.0.0.1:47836",
                  LAB_PUBLIC_ORIGIN="https://127.0.0.1:47834", DATABASE_URL="postgres://127.0.0.1")
from play import APP, CHANNEL, ECO, GUILD, MEMBERS, ORIGIN, PLAYERS, ROLES, ROOT, Lab, now

AUDIT = "7012"
IGNORED = "7013"
THREADS = ("7014", "7015")
EMOJI = [{"id": "7701", "name": "Sprout", "animated": True}]
SPEAKER = list(MEMBERS.values())[4]


class Gateway(Lab):
    def __init__(self, client):
        super().__init__(client)
        self.frames = []
        self.connections = set()
        self.closes = []
        self.identifies = 0
        self.resumes = []
        self.overlap = self.refuse = False
        self.audit = []
        self.after_close = None
        self.fail_emoji = False
        self.emoji_requests = 0

    async def upstream(self, req):
        if req.path.endswith("/emojis"):
            self.emoji_requests += 1
            if self.fail_emoji:
                return web.json_response({"code": 50013}, status=403)
            return web.json_response(EMOJI)
        if req.path.endswith("/audit-logs"):
            return web.json_response({"audit_log_entries": [], "users": []})
        if req.path.endswith(f"/channels/{AUDIT}/messages") and req.method == "POST":
            self.audit.append(await req.json())
            return web.json_response({"id": str(30000 + len(self.audit))})
        return await super().upstream(req)

    def append(self, kind, data):
        frame = dict(op=0, t=kind, s=len(self.frames)+1, d=data)
        self.frames.append(frame)
        return frame

    async def connect(self, req):
        ws = web.WebSocketResponse()
        await ws.prepare(req)
        self.overlap |= bool(self.connections)
        self.connections.add(ws)
        try:
            await ws.send_json(dict(op=10, d=dict(heartbeat_interval=1500)))
            async for message in ws:
                row = message.json()
                if row["op"] == 2:
                    self.identifies += 1
                    self.frames.clear()
                    self.session = f"synthetic-session-{self.identifies}"
                    await ws.send_json(self.append("READY", dict(user=dict(id=APP), application=dict(id=APP),
                        session_id=self.session, resume_gateway_url="wss://resume.discord.gg")))
                    await ws.send_json(self.append("GUILD_CREATE", dict(id=GUILD, roles=ROLES, emojis=EMOJI,
                        guild_scheduled_events=[dict(id="7070", name="Practice")],
                        threads=[dict(id=THREADS[0], parent_id=IGNORED, type=11)],
                        voice_states=[dict(user_id=SPEAKER["user"]["id"], channel_id="7050")])))
                elif row["op"] == 8:
                    await ws.send_json(self.append("GUILD_MEMBERS_CHUNK", dict(guild_id=GUILD,
                        members=list(MEMBERS.values()), chunk_index=0, chunk_count=1)))
                    await ws.send_json(self.append("THREAD_CREATE", dict(id=THREADS[1], guild_id=GUILD,
                                                                         parent_id=IGNORED, type=11)))
                elif row["op"] == 6:
                    data = row["d"]
                    assert data["session_id"] == self.session
                    assert self.emoji_requests == len(self.resumes) + 1
                    self.resumes.append(data["seq"])
                    if self.refuse:
                        await ws.send_json(dict(op=9, d=False))
                        continue
                    for frame in self.frames[max(0, data["seq"]-1):]:
                        await ws.send_json(frame)
                        await ws.send_json(frame)
                    await ws.send_json(self.append("RESUMED", {}))
                elif row["op"] == 1:
                    await ws.send_json(dict(op=11, d=None))
        finally:
            self.closes.append(ws.close_code)
            self.connections.discard(ws)
            if self.after_close is not None:
                self.missed(self.after_close)
                self.after_close = None
        return ws

    def missed(self, index):
        member = list(MEMBERS.values())[index]
        if index == 0:
            for thread in THREADS:
                hidden = self.message(member["user"], "private thread", thread)
                del self.messages[hidden["id"]]
                self.append("MESSAGE_CREATE", dict(hidden, id="81" + thread))
                self.append("MESSAGE_UPDATE", dict(hidden, id="81" + thread, content="private thread edit",
                                                   edited_timestamp=now()))
            self.append("VOICE_STATE_UPDATE", dict(guild_id=GUILD, channel_id=None,
                                                   user_id=SPEAKER["user"]["id"], member=SPEAKER))
        msg = self.message(member["user"], f"before {index}")
        del self.messages[msg["id"]]
        self.append("MESSAGE_CREATE", dict(msg, member=member))
        self.append("MESSAGE_UPDATE", dict(msg, content=f"after {index}", edited_timestamp=now()))
        self.append("VOICE_STATE_UPDATE", dict(guild_id=GUILD, channel_id="7050",
                                               user_id=member["user"]["id"], member=member))


async def until(test, what):
    try:
        async with asyncio.timeout(25):
            while not test():
                await asyncio.sleep(.1)
    except TimeoutError:
        raise AssertionError(what) from None


async def run(binary, url, query):
    async with ClientSession() as client:
        lab = Gateway(client)
        app = web.Application()
        app.router.add_get("/gateway", lab.connect)
        app.router.add_route("*", "/{tail:.*}", lab.upstream)
        server = web.AppRunner(app, access_log=None, shutdown_timeout=.1)
        await server.setup()
        await web.TCPSite(server, "127.0.0.1", 0).start()
        env = dict(PATH=os.environ["PATH"], HALL_ROOT=str(ROOT), HALL_ORIGIN=ORIGIN, DATABASE_URL=url,
                   HALL_GUILD=GUILD, HALL_CHANNEL=CHANNEL, HALL_ECO_CHANNEL=ECO, HALL_APPLICATION=APP,
                   HALL_ROLES=",".join(role["id"] for role in ROLES), LAB_PORT=str(server.addresses[0][1]),
                   LAB_SHARED="1", HALL_FEATURES="audit", DISCORD_AUDIT_LOG_CHANNEL_ID=AUDIT)
        procs = []
        output = tempfile.TemporaryFile()
        locks = (" FROM pg_locks WHERE locktype='advisory' AND database=(SELECT oid FROM pg_database "
                 "WHERE datname=current_database()) AND (classid::bigint<<32)+objid::bigint=7633174703761304684")

        async def launch():
            with socket.socket() as sock:
                sock.bind(("127.0.0.1", 0))
                address = "127.0.0.1:" + str(sock.getsockname()[1])
            proc = await asyncio.create_subprocess_exec(binary, env=dict(env, HALL_BIND=address),
                                                        stdout=output, stderr=output)
            procs.append(proc)
            return proc, "http://" + address

        async def emoji(origin):
            async with client.get(origin + "/api/v3/emoji", headers={"Authorization": "Bearer lab-emoji"}) as response:
                assert response.status == 200, response.status
                return await response.json()

        def caught_up():
            return query("SELECT s.seq FROM hall.gateway_session s JOIN hall.audit_cursor c "
                         "ON c.guild=s.guild AND c.seq=s.seq") == str(len(lab.frames))

        def posts(title):
            return sum(title in json.dumps(post) for post in lab.audit)

        try:
            leader, origin = await launch()
            await until(lambda: len(lab.frames) == 4 and caught_up(), "initial guild snapshot and chunk")
            player = next(iter(PLAYERS.values()))
            query(f"""INSERT INTO identity_links(discord_user_id,minecraft_uuid,minecraft_username)
                      VALUES ('{player["id"]}','{player["uuid"]}','{player["name"]}');
                      INSERT INTO hall.room_sessions(token_hash,minecraft_uuid)
                      VALUES (sha256(convert_to('lab-emoji','UTF8')),'{player["uuid"]}');
                      INSERT INTO audit_log_settings(guild_id,ignored_channel_ids) VALUES ('{GUILD}',ARRAY['{IGNORED}'])
                      ON CONFLICT(guild_id) DO UPDATE SET ignored_channel_ids=excluded.ignored_channel_ids""")
            before = await emoji(origin)
            assert before == {"emoji": EMOJI}, before
            for index, stop in enumerate(("release", "crash", "lost lock", "refused", "missing emoji inventory")):
                last = len(lab.frames)
                standby, origin = await launch()
                await until(lambda: query("SELECT 1" + locks + " AND NOT granted") == "1",
                            "standby waiting for leadership")
                lab.refuse = stop == "refused"
                lab.fail_emoji = stop == "missing emoji inventory"
                if not lab.refuse and not lab.fail_emoji:
                    lab.after_close = index
                if stop == "lost lock":
                    terminated = query("SELECT pg_terminate_backend(pid)" + locks + " AND granted")
                    assert terminated == "t"
                else:
                    leader.send_signal(signal.SIGKILL if stop == "crash" else signal.SIGTERM)
                await asyncio.wait_for(leader.wait(), 10)
                await until(lambda: len(lab.closes) > index, "socket closed")
                if stop != "crash":
                    assert lab.closes[index] == 4000, lab.closes
                leader = standby
                if not lab.fail_emoji:
                    await until(lambda: len(lab.resumes) == index+1, "resume request")
                    assert lab.resumes[-1] == last, lab.resumes
                if lab.refuse or lab.fail_emoji:
                    gaps = 2 if lab.fail_emoji else 1
                    await until(lambda: lab.identifies == gaps+1 and posts("Audit Coverage Interrupted") == gaps,
                                "fresh session and one gap notification")
                    await until(caught_up, "new guild snapshot")
                    assert len(lab.resumes) == 4 and lab.emoji_requests == index+1
                    assert await emoji(origin) == before
                else:
                    await until(caught_up, "replay checkpoint")
                    await until(lambda: posts("Message Edited") >= index+1 and posts("Joined Voice") >= index+1,
                                "edit and voice posts")
                    assert query("SELECT count(*) FROM bridge_events WHERE source_discord_id IS NOT NULL") == str(index+1)
                    assert posts("Message Edited") == posts("Joined Voice") == index+1
                    await until(lambda: posts("Left Voice") == 1, "departure from the original voice channel")
                    assert await emoji(origin) == before
                    assert query("SELECT body->>'name' FROM hall.audit_context WHERE kind='event' AND id='7070'") == "Practice"
                    assert query("SELECT count(*) FROM hall.audit_context WHERE kind='member'") == str(len(MEMBERS))
                    for table in ("audit_message_cache", "audit_log_events"):
                        assert query(f"SELECT count(*) FROM {table} WHERE channel_id IN ('7014','7015')") == "0"
                    assert not posts("private thread")
                    assert not posts("Audit Coverage Interrupted") and lab.identifies == 1
                assert query("SELECT count(*) FROM audit_log_events WHERE event_type='audit_gap'") == str(lab.identifies-1)
                assert not lab.overlap
                print(stop, "passed", flush=True)
        finally:
            for proc in procs:
                if proc.returncode is None:
                    proc.terminate()
                    await proc.wait()
            await server.cleanup()
            output.seek(0)
            assert b"synthetic-session-" not in output.read()
            output.close()


if __name__ == "__main__":
    binary = Path(sys.argv[1] if len(sys.argv) > 1 else ROOT / ".build/play").resolve(strict=True)
    name = "resume_" + uuid.uuid4().hex
    port = int(os.getenv("HALL_TEST_PORT", "55481"))
    target = f"postgres://hall@127.0.0.1:{port}/{name}?sslmode=disable"
    args = ["-h", "127.0.0.1", "-p", str(port), "-U", "hall", name]
    subprocess.run(["createdb", *args], check=True)
    try:
        asyncio.run(run(binary, target, lambda sql: subprocess.check_output(
            ["psql", "-XAt", target, "-c", sql], text=True).strip()))
    finally:
        subprocess.run(["dropdb", *args], check=True)
