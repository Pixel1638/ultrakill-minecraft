"""A stand-in for a second player's ULTRAKILL, for testing online multiplayer (round 34, demo 46) on one PC.

The second Minecraft (tools\\start_installed.py --guest) has its link on 127.0.0.1:25601; this connects there like the plugin, and
plays a V1 that the Minecraft mod drives the player with: it stands where Minecraft puts it (the world's spawn, a /tp), sways a block
back and forth, and sends its pose for the other players' ULTRAKILL to draw. Once the host's demo has put it beside the host's V1 (the
first "moved"), it does what a player's ULTRAKILL would, a few seconds apart, and says what came back:

  - three revolver hits on the host (the stand-in Minecraft lists with flag 8, only where players may hurt each other);
  - a rocket's explosion in the floor 3 blocks beside it, and the Jackhammer on the block under it;
  - hits on the first mob that comes within 4 blocks until it's dead (the host's demo summons a husk);
  - an impact frame (Minecraft's world mustn't freeze for everyone: two players are on);
  - V1's death, then its respawn;
  - one of ULTRAKILL's own enemies beside it for a while.

Round 35 (shared ULTRAKILL enemies), once the host's ULTRAKILL enemy is in its mob list (flag 16):

  - a light hit on it (it should turn to this V1), and its shots on this V1 (hurt, from that enemy's entity);
  - an enemy of its own, made like the host's (the look the server sent in "ghosts"), 3 blocks south: the host's V1 shoots it, and
    after two of those hits it dies here ("ukkilled", then its look with "dead");
  - the host's enemy killed with a big hit ("ghostkill" comes back).

Round 35c (--shots, with the host's demo 51 instead of 46): only the shots. It counts the host's shots and explosions that reach it
("fx": projectiles, ones that went, beams, explosions, and their prefabs) and sends each batch back 3 blocks further south as its own,
1.5 s later (the host's screenshots then show the copies alone), which the host's ULTRAKILL draws. PASS when beams, projectiles, their ends and explosions all came.

Round 36 (--r36, with the host's demo 52 and the guest's 53): three hits on the host 6 s after it was put beside it (the host's PvP
is off then: the server refuses them) and three more 21 s after (PvP on for both: they land); an enemy the server hands here
("adopt") is listed as this ULTRAKILL's own (enemy 900, at half the health it had) until the server hands it away again ("release").
It plays as Steve for 7 s, 41 s after it was put beside the host (its camera stops). It logs whenever the host's enemies it's shown
("ghosts") change. PASS when the hits were answered and an enemy came and went.

At the end it prints a summary of what Minecraft sent it (damage, windups, hit results, the other V1s) and exits 0 when V1 was hurt,
the host's V1 was seen, every hit was answered, and round 35's parts all came back.

    tools\\.venv\\Scripts\\python tools\\fake_guest.py [--port 25601] [--seconds 240] [--shots | --r36]
"""

import argparse
import asyncio
import json
import math
import os
import sys
import time

import websockets

PROTOCOL = 35


def log(*parts):
    print(time.strftime("%H:%M:%S"), *parts, flush=True)


class Guest:
    def __init__(self):
        self.world = 0
        self.move = 0
        self.feet = None
        self.yaw = 0.0
        self.mobs = []
        self.got = {}
        self.hurt = 0
        self.hits_sent = 0
        self.hits_answered = 0
        self.mob_killed = False
        self.others = 0
        self.moved_at = None
        self.counts = {"j": 0, "s": 0, "pu": 0, "co": 0, "wc": 0}
        self.dead = False
        self.hit_id = 0
        self.enemy_until = 0.0
        # round 35
        self.ghost_msgs = 0
        self.ghost_look = None
        self.ghost_dead = 0
        self.player_ukhurt = 0
        self.last_ukhurt_by = 0
        self.ghostkills = []
        self.hurt_srcs = []
        self.own_dead = False
        self.r35_enemy = None
        # round 35c
        self.fx = {"n": 0, "x": 0, "b": 0, "e": 0}
        self.fx_kinds = set()
        self.fx_from = set()
        self.echo = False
        self.echoed = 0
        # round 36
        self.adopted = None
        self.adopt_from = None
        self.adopt_count = 0
        self.released = []
        self.own_task = None
        self.ghost_ids = None
        self.watched = None
        self.steve_until = 0.0
        # round 37
        self.steve_hits = 0
        self.steve_ukhurt = 0

    def eye(self):
        x, y, z = self.feet
        return [x, y + 1.6, z]


async def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--port", type=int, default=25601)
    ap.add_argument("--seconds", type=float, default=240.0)
    ap.add_argument("--shots", action="store_true", help="round 35c: only the shared shots (the host runs demo 51)")
    ap.add_argument("--r36", action="store_true", help="round 36: PvP hits and enemies handed over (the host runs demo 52, the guest 53)")
    ap.add_argument("--r37", action="store_true", help="round 37: an enemy of its own hits the host as Steve (the host runs demo 54, the guest 55)")
    args = ap.parse_args()
    g = Guest()
    end = time.monotonic() + args.seconds

    ws = None

    async def connect():
        nonlocal ws
        ws = None
        while ws is None:
            try:
                ws = await websockets.connect(f"ws://127.0.0.1:{args.port}/", max_size=None)
            except OSError:
                if time.monotonic() > end:
                    raise
                await asyncio.sleep(1.0)
        log("connected to the guest's Minecraft")
        await ws.send(json.dumps({"t": "hello", "v": PROTOCOL, "side": "ultrakill", "plugin": "fake guest", "game": "fake", "unity": "fake", "pid": os.getpid()}))

    try:
        await connect()
    except OSError:
        log("never reached Minecraft's link")
        return 1

    async def send(m):
        try:
            await ws.send(json.dumps(m))
        except websockets.ConnectionClosed:
            pass

    async def pinger():
        n = 0
        while True:
            n += 1
            await send({"t": "ping", "id": n, "ts": time.perf_counter_ns()})
            await asyncio.sleep(1.0)

    async def camera():
        """V1's camera and feet 50 times a second, and its pose 20 times (every other... close enough: every 0.05 s)."""
        t0 = time.monotonic()
        last_pose = 0.0
        while True:
            await asyncio.sleep(0.02)
            if g.feet is None or g.world == 0 or time.monotonic() < g.steve_until:
                continue
            now = time.monotonic()
            # a block back and forth along x, every 4 s, so its legs move
            sway = math.sin((now - t0) * math.pi / 2.0) * 0.5
            v = math.cos((now - t0) * math.pi / 2.0) * 0.5 * math.pi / 2.0 / 20.0
            x, y, z = g.feet
            feet = [x + sway, y, z]
            eye = [feet[0], y + 1.6, z]
            await send({"t": "cam", "w": g.world, "m": g.move, "p": eye, "r": [g.yaw, 0.0, 0.0], "fov": 90.0, "pl": feet, "v": [v, 0.0, 0.0]})
            if now - last_pose >= 0.05:
                last_pose = now
                await send({"t": "mypose", "p": feet, "b": [feet[0], y + 0.1, z], "br": [0.0, g.yaw, 0.0], "c": [0.0, g.yaw, 0.0], "cl": [0.0, 0.0, 0.0],
                            "dodge": False, "air": False, "slide": False, "vx": 0.0, "vy": round(v * 20.0 / 7.5, 3), "w": 1, "alt": False, **g.counts})

    async def reader():
        while True:
            try:
                await read_all()
            except websockets.ConnectionClosed:
                pass
            # the guest's Minecraft went (it was restarted): wait for the next one
            log("the link closed: connecting again")
            g.world = 0
            await connect()

    async def read_all():
        async for raw in ws:
            if isinstance(raw, bytes):
                continue
            m = json.loads(raw)
            t = m.get("t")
            g.got[t] = g.got.get(t, 0) + 1
            if t == "ping":
                await send({"t": "pong", "id": m["id"], "ts": m["ts"]})
            elif t == "hello":
                log("Minecraft says hello:", m.get("mod"), "protocol", m.get("v"))
            elif t == "world":
                g.world = m["id"]
                if m.get("at"):
                    g.feet = list(m["at"])
                log("world", m.get("id"), m.get("dim"), "at", m.get("at"))
            elif t == "player" and g.feet is None:
                g.feet = list(m["p"])
            elif t == "moved":
                g.move = m["id"]
                g.feet = list(m["p"])
                g.yaw = m["r"][0] if m.get("r") else g.yaw
                log("moved to", m["p"], "facing", g.yaw)
                if g.moved_at is None:
                    g.moved_at = time.monotonic()
            elif t == "respawned":
                g.feet = list(m["p"])
                g.dead = False
                log("respawned at", m["p"])
            elif t == "mobs":
                a = m["m"]
                g.mobs = [a[i:i + 9] for i in range(0, len(a) - 8, 9)]
            elif t == "others":
                if m["o"]:
                    g.others += 1
                    if g.others == 1:
                        log("the other V1s near this one:", [(o.get("name"), o.get("id")) for o in m["o"]])
            elif t == "hurt":
                g.hurt += 1
                g.hurt_srcs.append(m.get("src"))
                log("V1 hurt:", m.get("dmg"), m.get("type"), "from", m.get("src"))
            elif t == "adopt":
                g.adopted = m.get("look")
                g.adopt_from = m.get("from")
                g.adopt_count += 1
                log("adopt: the server hands", g.adopt_from + "'s", (g.adopted or {}).get("k"), "here, health", (g.adopted or {}).get("hp"), "at", (g.adopted or {}).get("p"))
                if g.own_task is None or g.own_task.done():
                    g.own_task = asyncio.create_task(adopted_enemy())
            elif t == "release":
                g.released.append(m.get("id"))
                log("release: this ULTRAKILL's enemy", m.get("id"), "goes to", m.get("to"))
            elif t == "watched":
                if m.get("ids") != g.watched:
                    g.watched = m.get("ids")
                    log("watched: the host's V1 is fighting this ULTRAKILL's enemies", g.watched)
            elif t == "ghosts":
                g.ghost_msgs += 1
                ids = sorted((o.get("id"), o.get("o"), o.get("k")) for o in m["g"] if not o.get("dead"))
                if ids != g.ghost_ids:
                    g.ghost_ids = ids
                    log("ghosts: the other players' enemies shown here now:", ids)
                for o in m["g"]:
                    if o.get("dead"):
                        g.ghost_dead += 1
                        if g.ghost_dead == 1:
                            log("ghosts: the host's enemy died there:", o.get("id"), o.get("k"))
                    elif g.ghost_look is None:
                        g.ghost_look = o
                        log("ghosts: the host's enemy as this ULTRAKILL would draw it:", json.dumps(o)[:600])
            elif t == "fx":
                g.fx_from.add(m.get("o"))
                for k in g.fx:
                    for r in m.get(k, []):
                        g.fx[k] += 1
                        if k != "x" and r.get("k"):
                            kind = (r.get("c"), r.get("k"))
                            if kind not in g.fx_kinds:
                                g.fx_kinds.add(kind)
                                log("fx: the host's", kind[0], repr(kind[1]), "came:", json.dumps(r)[:300])
                if g.echo:
                    asyncio.create_task(later(echo(m)))
            elif t == "ghostkill":
                g.ghostkills.append(m.get("id"))
                log("ghostkill: this V1 killed the host's enemy", m)
            elif t == "windup":
                log("a mob winds up a hit:", m)
            elif t == "hitres":
                g.hits_answered += 1
                log("hit result:", m)
                if m.get("dead") and not m.get("player"):
                    g.mob_killed = True
            elif t == "ukhurt":
                log(t + ":", m)
                if m.get("player"):
                    g.player_ukhurt += 1
                    g.last_ukhurt_by = m.get("by", 0)
                    if m.get("id") == 901:
                        g.steve_ukhurt += 1
            elif t in ("push", "heal", "strike", "splat", "void", "boostboom", "progress", "stop", "say", "debug"):
                log(t + ":", m)

    def echo(m):
        """The host's batch as this ULTRAKILL's own, 3 blocks further south."""
        out = {"t": "fx"}
        for k in ("n", "x", "b", "e"):
            if k in m:
                out[k] = json.loads(json.dumps(m[k]))
        for r in out.get("n", []) + out.get("e", []):
            r["p"][2] += 3.0
        for r in out.get("b", []):
            r["a"][2] += 3.0
            r["b"][2] += 3.0
        return out

    async def later(m):
        await asyncio.sleep(1.5)
        await send(m)
        g.echoed += 1

    async def shots_script():
        while g.moved_at is None:
            await asyncio.sleep(0.2)
        log("round 35c: put beside the host: the host's shots go back from here 3 blocks south 1.5 s later, for 50 s")
        g.echo = True
        await asyncio.sleep(50.0)
        g.echo = False
        log("round 35c is over")

    async def script():
        while g.moved_at is None:
            await asyncio.sleep(0.2)
        log("put beside the host's V1: the script starts (after the host's screenshots)")
        await asyncio.sleep(10.0)

        players = [m for m in g.mobs if int(m[8]) & 8]
        log("players Minecraft lists for V1 to hit:", [(m[0], m[1:4]) for m in players])
        for _ in range(3):
            if not players:
                break
            g.counts["s"] += 1
            g.hit_id += 1
            g.hits_sent += 1
            await send({"t": "hit", "h": g.hit_id, "id": players[0][0], "dmg": 1.0, "hitter": "revolver", "f": [0.0, 0.0, 0.0]})
            await asyncio.sleep(0.3)

        await asyncio.sleep(2.0)
        x, y, z = g.feet
        log("a rocket's explosion 3 blocks south of V1, in the floor")
        await send({"t": "boom", "b": [x, y - 0.5, z + 3.0, 1.5], "k": ["rocket"]})
        await asyncio.sleep(2.0)
        log("the Jackhammer on the block under V1's front")
        await send({"t": "hammer", "p": g.eye(), "d": [0.0, -0.8, -0.6], "r": 4.0})
        await asyncio.sleep(3.0)

        # the host's demo summons a husk 2 blocks from here 15 s after putting V1 beside it
        deadline = time.monotonic() + 40.0
        target = None
        while time.monotonic() < deadline and not g.mob_killed:
            near = [m for m in g.mobs if not int(m[8]) & 8 and math.dist(m[1:4], g.feet) < 4.0 and m[7] > 0]
            if near and target is None:
                target = near[0][0]
                log("a mob came near:", near[0][:8], ": waiting 2 s, then hitting it")
                await asyncio.sleep(2.0)
            if target is not None:
                g.counts["s"] += 1
                g.hit_id += 1
                g.hits_sent += 1
                await send({"t": "hit", "h": g.hit_id, "id": target, "dmg": 3.0, "hitter": "revolver", "f": [0.0, 0.0, 0.0]})
                await asyncio.sleep(0.6)
            else:
                await asyncio.sleep(0.2)

        log("an impact frame (0.3 s)")
        await send({"t": "stop", "ms": 300})
        await asyncio.sleep(2.0)

        log("V1 dies")
        g.dead = True
        await send({"t": "died"})
        await asyncio.sleep(3.0)
        log("V1 comes back")
        await send({"t": "respawn"})
        await asyncio.sleep(4.0)

        log("one of ULTRAKILL's own enemies beside V1 for 5 s")
        g.enemy_until = time.monotonic() + 5.0
        while time.monotonic() < g.enemy_until:
            x, y, z = g.feet
            await send({"t": "ukenemies", "e": [777, x + 2.0, y, z, 0.8, 1.6]})
            await asyncio.sleep(0.05)
        await send({"t": "ukenemies", "e": []})
        await asyncio.sleep(3.0)
        log("the script is over")
        await round35()

    async def hit(target, dmg):
        g.counts["s"] += 1
        g.hit_id += 1
        g.hits_sent += 1
        await send({"t": "hit", "h": g.hit_id, "id": target, "dmg": dmg, "hitter": "revolver", "f": [0.0, 0.0, 0.0]})

    async def round35():
        log("round 35: waiting for the host's ULTRAKILL enemy in the mob list (flag 16)")
        deadline = time.monotonic() + 90.0
        enemy = None
        while enemy is None and time.monotonic() < deadline:
            enemy = next((m for m in g.mobs if int(m[8]) & 16), None)
            await asyncio.sleep(0.2)
        if enemy is None:
            log("round 35: the host's enemy never came")
            return
        g.r35_enemy = enemy[0]
        host = next((m for m in g.mobs if int(m[8]) & 8), None)
        log("round 35: the host's enemy:", enemy[:8], "flags", int(enemy[8]), "| the host:", host[:8] if host else None, "flags", int(host[8]) if host else None,
            "| ghost messages so far:", g.ghost_msgs)
        await asyncio.sleep(3.0)
        log("round 35: a light hit on the host's enemy: it should turn to this V1 once its attack is over")
        await hit(g.r35_enemy, 0.05)
        own = asyncio.create_task(own_enemy())
        await asyncio.sleep(12.0)
        log("round 35: killing the host's enemy")
        for _ in range(4):
            if g.ghostkills:
                break
            await hit(g.r35_enemy, 20.0)
            await asyncio.sleep(0.6)
        await own
        await asyncio.sleep(2.0)
        log("round 35 is over")

    async def own_enemy():
        """An enemy of this ULTRAKILL's, made like the host's (its look from "ghosts"), 3 blocks south: dies after two hits from a player."""
        start = time.monotonic()
        look = g.ghost_look
        log("round 35: this ULTRAKILL's own enemy 778 appears 3 blocks south" + ("" if look else " (no look from the host's: it isn't drawn there)"))
        while time.monotonic() - start < 45.0:
            x, y, z = g.feet
            lk = None
            if look:
                lk = {"id": 778, "k": look["k"], "p": [x, y, z + 3.0], "r": look.get("r", [0, 0, 0]), "s": look.get("s", [1, 1, 1]), "a": look.get("a", [])}
            if g.player_ukhurt >= 2:
                g.own_dead = True
                log("round 35: this ULTRAKILL's enemy dies of the host's hits")
                await send({"t": "ukkilled", "id": 778, "by": g.last_ukhurt_by})
                for _ in range(10):
                    await send({"t": "ukenemies", "e": [], "fight": True, "look": [dict(lk, dead=True)] if lk else []})
                    await asyncio.sleep(0.05)
                break
            await send({"t": "ukenemies", "e": [778, x, y, z + 3.0, 0.8, 1.6], "fight": True, "look": [lk] if lk else []})
            await asyncio.sleep(0.05)
        await send({"t": "ukenemies", "e": [], "look": []})

    async def adopted_enemy():
        """An enemy handed here (round 36): listed as this ULTRAKILL's own, enemy 900, at half its health, until it's handed away."""
        look = g.adopted
        p = look["p"]
        lk = dict(look, id=900, hp=round(float(look.get("hp", 2.0)) / 2.0, 3))
        log("round 36: the enemy that came is this ULTRAKILL's enemy 900 now, at", p, "health", lk["hp"])
        while 900 not in g.released and time.monotonic() < end:
            await send({"t": "ukenemies", "e": [900, p[0], p[1], p[2], 0.8, 1.6], "fight": True, "look": [lk]})
            await asyncio.sleep(0.05)
        await send({"t": "ukenemies", "e": [], "look": []})
        log("round 36: enemy 900 is no longer this ULTRAKILL's")

    async def hit_host(label):
        players = [m for m in g.mobs if int(m[8]) & 8]
        log(label, "| the players listed:", [(m[0], int(m[8])) for m in players])
        for _ in range(3):
            if not players:
                break
            await hit(players[0][0], 1.0)
            await asyncio.sleep(0.3)

    async def r36_script():
        while g.moved_at is None:
            await asyncio.sleep(0.2)
        log("round 36: put beside the host: hits on it 6 s and 21 s from now; enemies come and go as the server says")
        await asyncio.sleep(6.0)
        await hit_host("round 36: three hits on the host (its PvP off, this one's on): the server should refuse them")
        await asyncio.sleep(15.0 - 0.9)
        await hit_host("round 36: three hits on the host (PvP on for both): they should land")
        # Steve for 7 s while the host is Steve too, in third person: Minecraft draws this player there, with a depth box in its ULTRAKILL
        while time.monotonic() - g.moved_at < 41.0:
            await asyncio.sleep(0.2)
        log("round 36: Steve for 7 s (no camera: Minecraft takes the controls back)")
        g.steve_until = time.monotonic() + 7.0
        while time.monotonic() - g.moved_at < 110.0:
            await asyncio.sleep(0.5)
        log("round 36 is over")

    async def r37_script():
        """An enemy of its own (901) beside the host as Steve, 44 s after it was put here; it hits him every 1.5 s for 6 s."""
        while g.moved_at is None:
            await asyncio.sleep(0.2)
        log("round 37: put beside the host: an enemy of its own beside the host 44 s from now")
        while time.monotonic() - g.moved_at < 44.0:
            await asyncio.sleep(0.2)
        host = next((m for m in g.mobs if int(m[8]) & 8), None)
        if host is None:
            log("round 37: the host isn't in the mob list: no enemy")
            return
        log("round 37: the host in the mob list:", host[:8], "flags", int(host[8]))
        x, y, z = host[1] + 1.5, host[2], host[3] + 1.5
        look = g.ghost_look or {"k": "ultrakill.flith", "r": [0, 0, 0], "s": [1, 1, 1], "a": []}
        lk = {"id": 901, "k": look["k"], "p": [x, y, z], "r": look.get("r", [0, 0, 0]), "s": look.get("s", [1, 1, 1]), "a": look.get("a", []), "hp": 3.0}
        start = time.monotonic()
        next_hit = start + 2.0
        while time.monotonic() - start < 16.0:
            await send({"t": "ukenemies", "e": [901, x, y, z, 0.8, 1.6], "fight": True, "look": [lk]})
            now = time.monotonic()
            if next_hit <= now < start + 9.0:
                next_hit = now + 1.5
                host = next((m for m in g.mobs if int(m[8]) & 8), host)
                g.steve_hits += 1
                g.hit_id += 1
                g.hits_sent += 1
                await send({"t": "hit", "h": g.hit_id, "id": host[0], "dmg": 2.5, "hitter": "enemy", "enemy": True, "by": 901, "v1": 25.0, "f": [0.0, 0.0, 0.0]})
                log("round 37: enemy 901 hits the host (entity", host[0], ") for 25 of a V1's health")
            await asyncio.sleep(0.05)
        await send({"t": "ukenemies", "e": [], "look": []})
        log("round 37 is over")

    tasks = [asyncio.create_task(c()) for c in (pinger, camera, reader)]
    done = asyncio.create_task(shots_script() if args.shots else r36_script() if args.r36 else r37_script() if args.r37 else script())
    try:
        await asyncio.wait_for(done, timeout=max(1.0, end - time.monotonic()))
    except asyncio.TimeoutError:
        log("time's up before the script ended")
    for task in tasks:
        task.cancel()
    await ws.close()

    log("summary: messages", dict(sorted(g.got.items())))
    if args.shots:
        log(f"summary, round 35c: from {sorted(x or '?' for x in g.fx_from)}: projectiles {g.fx['n']} records, {g.fx['x']} ends, beams {g.fx['b']}, "
            f"explosions {g.fx['e']}; {g.echoed} batches sent back; kinds {sorted(g.fx_kinds)}")
        ok = g.fx["n"] > 0 and g.fx["x"] > 0 and g.fx["b"] > 0 and g.fx["e"] > 0 and g.echoed > 0
        log("summary:", "PASS" if ok else "FAIL")
        return 0 if ok else 1
    if args.r37:
        log(f"summary, round 37: enemy 901's hits on the host {g.steve_hits} sent, hits answered {g.hits_answered} of {g.hits_sent} | the host's hits on enemy 901 "
            f"(Steve's sword) {g.steve_ukhurt}")
        ok = g.steve_hits > 0 and g.hits_answered == g.hits_sent and g.steve_ukhurt > 0
        log("summary:", "PASS" if ok else "FAIL")
        return 0 if ok else 1
    if args.r36:
        log(f"summary, round 36: hits {g.hits_sent} sent, {g.hits_answered} answered | V1 hurt {g.hurt} times | enemies handed here {g.adopt_count} "
            f"(from {g.adopt_from}), handed away {g.released}")
        ok = g.hits_sent == 6 and g.hits_answered == 6 and g.adopt_count > 0 and 900 in g.released
        log("summary:", "PASS" if ok else "FAIL")
        return 0 if ok else 1
    log(f"summary: V1 hurt {g.hurt} times | the host's V1 seen in {g.others} lists | hits {g.hits_sent} sent, {g.hits_answered} answered | the mob killed: {g.mob_killed}")
    by_enemy = sum(1 for s in g.hurt_srcs if g.r35_enemy is not None and s == g.r35_enemy)
    log(f"summary, round 35: the host's enemy listed: {g.r35_enemy is not None} | ghost messages {g.ghost_msgs} (its death seen {g.ghost_dead > 0}) | "
        f"V1 hurt by the host's enemy {by_enemy} times | the host's V1's hits on this ULTRAKILL's enemy {g.player_ukhurt} (it died: {g.own_dead}) | "
        f"ghostkill {g.ghostkills}")
    ok = g.hurt > 0 and g.others > 0 and g.hits_sent > 0 and g.hits_answered == g.hits_sent
    ok = ok and g.r35_enemy is not None and g.ghost_msgs > 0 and by_enemy > 0 and g.player_ukhurt > 0 and g.own_dead and len(g.ghostkills) > 0
    log("summary:", "PASS" if ok else "FAIL")
    return 0 if ok else 1


if __name__ == "__main__":
    sys.exit(asyncio.run(main()))
