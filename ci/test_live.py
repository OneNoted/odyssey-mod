import asyncio
import os
import statistics
import sys
import time
import uuid
from contextlib import AsyncExitStack
from pathlib import Path

from aiohttp import ClientError, ClientSession, TCPConnector

os.environ.update(HALL_FEATURES="progression", LAB_BIND="127.0.0.1:55482", LAB_MOJANG_BIND="127.0.0.1:55483",
                  LAB_PUBLIC_ORIGIN="https://127.0.0.1:55484",
                  DATABASE_URL=f"postgres://hall@127.0.0.1:{os.getenv('HALL_TEST_PORT', '55481')}/postgres")
from play import BRAND, PLAYERS, observer
from signin import proxy

BASE = "http://" + os.environ["LAB_BIND"]


async def run(client, proc, duration):
    async def api(path="", body=None):
        async with client.request("GET" if body is None else "POST", BASE+path, json=body) as res:
            res.raise_for_status()
            return await res.json()

    async def wait(path, test):
        async with asyncio.timeout(9):
            while proc.returncode is None:
                try:
                    value = await api(path)
                    if test(value):
                        return value
                except ClientError:
                    pass
                await asyncio.sleep(.025)
            raise AssertionError("lab exited")

    await wait("/lab", bool)
    if duration in ("login", "proxy"):
        await proxy(duration)
        if duration == "proxy":
            await wait("/lab/webhook/posts", lambda posts: any(p["payload"].get("embeds") for p in posts))
        return
    pid = Path(f"/proc/{proc.pid}/task/{proc.pid}/children").read_text().split()[0]

    def rss():
        return int(Path(f"/proc/{pid}/status").read_text().split("VmRSS:")[1].split()[0])

    async with AsyncExitStack() as stack:
        author, other = (PLAYERS[n] for n in ("Brannoc", "Thessaly"))
        source = await stack.enter_async_context(observer(client, author))
        sink = await stack.enter_async_context(observer(client, other))
        for ws in [source, sink]:
            await ws.send_json(dict(v=2, type="observer_state", active=True))
            while not (await ws.receive_json()).get("complete"):
                pass

        async def line(text, **extra):
            key = str(uuid.uuid4())
            started = time.monotonic()
            await source.send_json(dict(v=2, type="guild_observation", id=key,
                                        author_username=author["name"], content=text, **extra))
            async with asyncio.timeout(2):
                while (reply := await sink.receive_json())["type"] != "chat":
                    pass
                elapsed = (time.monotonic()-started)*1000
                assert reply["content"].startswith(text.split()[0]), reply
                while (ack := await source.receive_json()).get("id") != key:
                    pass
                assert ack["status"] == "accepted"
            return elapsed

        code = chr(0xf0001)
        await api("/lab/uncertain", {})
        await line("trade "+code, item_shares=[dict(kind="wynntils", encoded=code, color=42, name="Blade")])
        post = (await wait("/lab/webhook/posts", bool))[0]
        await wait("/lab/events", lambda events: events and events[0]["delivery_state"] == "delivered")
        assert len(await api("/lab/webhook/posts")) == 1
        custom = post["payload"]["components"][0]["components"][0]["custom_id"]
        await api("/lab/interactions", dict(person=author["id"], type=3, message=dict(id=post["message_id"]),
                                            data=dict(custom_id=custom)))
        responses = await wait("/lab/interactions", bool)
        assert code in responses[0]["data"]["content"] and responses[0]["data"]["flags"] & 64
        await api("/lab/interactions", dict(person=author["id"], type=2, data=dict(name="online")))
        responses = await wait("/lab/interactions", lambda items: len(items) == 2)
        assert author["name"] in responses[-1]["data"]["embeds"][0]["description"]
        async with client.get(BASE+"/api/v1/guilds/online", headers={"Authorization": "Bearer play-"+author["uuid"]}) as res:
            assert res.status == 200 and len((await res.json())["members"]) == len(PLAYERS)
        print("Copy, command and HTTP online passed")
        await api("/lab/resume", dict(person=author["id"], missed="away"))
        async with asyncio.timeout(9):
            for ws in (source, sink):
                while (reply := await ws.receive_json())["type"] != "chat":
                    pass
                assert reply["content"] == "away"
        await wait("/health/ready", lambda _: True)
        print("Recovered accepted post and missed Discord message after resume")
        samples = []
        before = rss()
        started = time.monotonic()
        while time.monotonic()-started < duration:
            samples.append(await line("line "+str(len(samples))))
            await asyncio.sleep(.9)
        after = rss()
        print(f"{len(samples)} lines in {time.monotonic()-started:.1f}s, RSS {before} -> {after} KiB")
        for period in (samples[:20], samples[-20:], samples):
            print("ms p50, p95, max", *(round(x, 2) for x in
                  (statistics.median(period), sorted(period)[int(.95*len(period))], max(period))))
        await wait("/lab/webhook/posts", lambda posts: len(posts) == len(samples)+1)
        posts = await api("/lab/webhook/posts")
        assert [p["content"] for p in posts[1:]] == [f"line {i}" for i in range(len(samples))]
        async def interact(kind, **data):
            count = len(await api("/lab/interactions"))
            await api("/lab/interactions", dict(person=author["id"], type=kind, message=dict(id="5555"), data=data))
            return (await wait("/lab/interactions", lambda items: len(items) > count))[-1]["data"]

        def control(data, text):
            for node in data["components"][0]["components"]:
                for item in [*node.get("components", []), node.get("accessory", {})]:
                    if text in (item.get("placeholder"), item.get("label")):
                        return item["custom_id"]
            raise AssertionError(text)

        home = await interact(2, name="settings")
        assert home["flags"] == 32832 and home["allowed_mentions"]["parse"] == []
        pings = await interact(3, custom_id=control(home, "Jump to…"), values=["pings"])
        form = await interact(3, custom_id=control(pings, "Add a ping for a role"), values=["9003"])
        inputs = dict(name="Defense", aliases="Def, defend", person="30", pause="120")
        saved = await interact(5, custom_id=form["custom_id"], components=[
            dict(type=18, component=dict(type=4, custom_id=k, value=v)) for k, v in inputs.items()])
        enabled = await interact(3, custom_id=control(saved, "Turn on"))
        assert control(enabled, "Turn off")
        async with client.get(BASE+"/api/v1/guilds/pings", headers={"Authorization": "Bearer play-"+author["uuid"]}) as res:
            assert await res.json() == [dict(name="Defense", aliases=["def", "defend"])]
        await line("help @DEF")
        await line("again @def")
        posts = await wait("/lab/webhook/posts", lambda items: len(items) == len(samples)+3)
        assert posts[-2]["content"] == "help <@&9003>" and posts[-2]["payload"]["allowed_mentions"]["roles"] == ["9003"]
        assert posts[-1]["content"] == "again @def" and posts[-1]["payload"]["allowed_mentions"]["roles"] == []
        print("Private settings, autocomplete, role ping and pause passed")
        progression = await interact(3, custom_id=control(enabled, "Jump to…"), values=["progression"])
        events = next(row["accessory"] for row in progression["components"][0]["components"]
                      if any("**Events**" in item.get("content", "") for item in row.get("components", [])))
        await interact(3, custom_id=events["custom_id"])

        async def receive(ws, kind):
            while (frame := await ws.receive_json())["type"] != kind:
                pass
            return frame

        async with asyncio.timeout(9), client.ws_connect(BASE+"/api/v3/ws", protocols=[BRAND["slug"]+".v3"],
                headers={"Authorization": "Bearer play-"+author["uuid"]}) as current:
            await current.send_json(dict(type="hello", mod="1.0", minecraft="26.4", after=0))
            access = await current.receive_json()
            assert access["type"] == "access" and access["relay"]["grant"] > 0
            assert (await current.receive_json())["full"]
            assert (await current.receive_json())["type"] == "me"
            request = dict(type="say", id="lobby", text="Hello @"+other["name"])
            await current.send_json(request)
            ack = await receive(current, "ack")
            assert ack["ok"] and ack["id"] == request["id"]
            legacy = await receive(sink, "chat")
            assert legacy["content"] == request["text"] and legacy["author"]["minecraft_uuid"] == author["uuid"]
            await current.send_json(request)
            assert await receive(current, "ack") == ack
            sent = await wait("/lab/webhook/posts", lambda items: len(items) > len(posts))
            assert len(sent) == len(posts)+1 and sent[-1]["username"] == author["name"]
            assert sent[-1]["payload"]["allowed_mentions"]["users"] == [other["id"]]
            await api("/lab/discord/messages", dict(author_id=other["id"], content="Here",
                                                     reply_to_message_id=sent[-1]["message_id"]))
            reply = await receive(current, "chat")
            assert reply["seq"] > ack["seq"] and reply["reply"]["id"] == legacy["event_id"]
            assert (await receive(sink, "chat"))["content"] == "Here"
            async with client.ws_connect(BASE+"/api/v3/ws", protocols=[BRAND["slug"]+".v3"],
                    headers={"Authorization": "Bearer play-"+other["uuid"]}) as noisy:
                await noisy.send_json(dict(type="hello", mod="1.0", minecraft="26.4", after=reply["seq"]))
                assert (await receive(noisy, "access"))["state"] == "member"
                for batch in range(4):
                    for n in range(16):
                        await noisy.send_json(dict(type="do", action="join", id=f"bad-{batch}-{n}", event="\0"))
                        await noisy.send_json(dict(type="do", action="wear", id="bad-item", item="\ud800"))
                        await noisy.send_json(dict(type="line", id="bad-grant", grant=10**100))
                        await noisy.send_json(dict(type="say", id="bad-text", text=[False]))
                        await noisy.send_str("["*256 + "]"*256)
                    await line(f"still-here-{batch}")
                await noisy.send_json(dict(type="do", action="unknown", id="done"))
                while (reply := await receive(noisy, "ack"))["id"] != "done":
                    pass
                assert not reply["ok"]
            print("Chat continued through 320 malformed frames")
        print("Shared v3 and v2 chat, mention, duplicate and Discord reply passed")
        for upstream in ["discord", "mojang", "wynncraft"]:
            await api("/lab/faults/"+upstream, dict(delay_ms=60000))
        await line("held")
        await wait("/lab", lambda info: "discord" in info["hanging"])
        refresh = asyncio.create_task(api("/lab/roster/refresh", {}))
        challenge = await api("/api/v1/auth/minecraft/challenge", {})
        login = asyncio.create_task(api("/api/v1/auth/minecraft/complete", dict(
            challenge_id=challenge["challenge_id"], client_nonce="A"*43, username=author["name"])))
        state = await wait("/lab", lambda info: len(info["hanging"]) == 3)
        latency = await line("hello")
        print(f"with three calls stalled: {latency:.2f} ms")
        assert latency < 100
        await wait("/lab", lambda info: info["beats"] > state["beats"])
        assert not refresh.done() and not login.done()
        start = time.monotonic()
        proc.terminate()
        async with asyncio.timeout(2):
            async for _ in sink:
                pass
            assert sink.close_code == 1012 and proc.returncode is None
            await api("/lab/faults/discord", {})
        assert await asyncio.wait_for(proc.wait(), 5) == 0
        stop = time.monotonic()-start
        print(f"shutdown {stop:.3f}s")
        await asyncio.gather(refresh, login, return_exceptions=True)
        assert stop <= 2


async def main(duration):
    proc = await asyncio.create_subprocess_exec(sys.executable, "-Bu", "ci/play.py", start_new_session=True)
    try:
        async with ClientSession(connector=TCPConnector(force_close=True)) as client:
            async with asyncio.timeout(300):
                await run(client, proc, duration)
    finally:
        if proc.returncode is None:
            proc.terminate()
            try:
                await asyncio.wait_for(proc.wait(), 5)
            except TimeoutError:
                os.killpg(proc.pid, 9)
                await proc.wait()


if __name__ == "__main__":
    option = sys.argv[1] if len(sys.argv) > 1 else "180"
    asyncio.run(main("login" if option == "--login" else "proxy"))
    if option not in ("--login", "--proxy"):
        asyncio.run(main(int(option)))
