"""The minigame loop, end to end: a panel and an agent on this machine run Velocity, the lobby and the Pumpkin
test mode, and the test client joins, picks the mode from the lobby's menu, plays its round and lands back in the
lobby. Then the mode closes, which takes it out of the menu, and is removed.

Usage: python3 -I tools/test-client/loop.py WORK
with the modules' zips in dist/ (make), Chunkfleet's programs in chunkfleet/dist/ (make in chunkfleet/), or in
CHUNKFLEET_DIST, MariaDB
on 127.0.0.1 with Velocity's user as the deploy guide makes it, its password in VELOCITY_DB_PASSWORD, and the test
client set up. WORK is a folder of its own; a run keeps only the agent's download cache from the run before.
"""
import json, os, shutil, signal, subprocess, sys, time, urllib.error, urllib.request

HERE = os.path.dirname(os.path.abspath(__file__))
REPO = os.path.dirname(os.path.dirname(HERE))
WORK = os.path.abspath(sys.argv[1])
PANEL = "http://127.0.0.1:18090"
LOBBY = os.environ.get("LOBBY", "lobby")  # the lobby component's name
procs = []


def step(text):
    print(time.strftime("%H:%M:%S"), text, flush=True)


def fail(text):
    step("FAIL: " + text)
    try:
        tc("screen", os.path.join(WORK, "fail.png"))
    except Exception:
        pass
    stop()
    sys.exit(1)


def api(method, path, body=None, want=(200, 201, 202, 204)):
    data = json.dumps(body).encode() if body is not None else None
    req = urllib.request.Request(PANEL + path, data=data, method=method, headers={"Authorization": "Bearer " + token})
    try:
        with urllib.request.urlopen(req, timeout=120) as resp:
            status, text = resp.status, resp.read().decode()
    except urllib.error.HTTPError as e:
        status, text = e.code, e.read().decode()
    if status not in want:
        fail(f"{method} {path}: {status} {text}")
    return status, (json.loads(text) if text.strip() else None)


def wait(what, check, seconds):
    end = time.monotonic() + seconds
    while time.monotonic() < end:
        got = check()
        if got:
            return got
        time.sleep(1)
    fail("waited " + str(seconds) + " s for " + what)


def instances():
    return {i["name"]: i for i in api("GET", "/v1/instances")[1]}


def players(name):
    base = instances().get(name, {}).get("base") or {}
    return base.get("players", 0) if base.get("ready") else -1


def tc(fn, *args):
    out = subprocess.run([os.path.join(HERE, "tc.sh"), json.dumps({"fn": fn, "args": list(args)})],
                         capture_output=True, text=True, timeout=30).stdout.strip().splitlines()
    result = json.loads(out[-1]) if out else {"ok": False, "error": "no answer"}
    if not result.get("ok"):
        raise RuntimeError(f"{fn}: {result.get('error')}")
    return result.get("result")


def menu():
    """Right clicks with the compass and lists the items of the lobby's menu."""
    tc("player_inventory_select_slot", 0)
    tc("player_press_use", True)
    time.sleep(0.3)
    tc("player_press_use", False)
    time.sleep(1.5)
    return tc("container_get_items") or []


def stop():
    for p in reversed(procs):
        if p.poll() is None:
            p.send_signal(signal.SIGINT)
            try:
                p.wait(timeout=60)
            except subprocess.TimeoutExpired:
                p.kill()


password = os.environ.get("VELOCITY_DB_PASSWORD")
if not password:
    sys.exit("VELOCITY_DB_PASSWORD is missing: the password of Velocity's MariaDB user")
zips = {name.rsplit("-", 1)[0]: os.path.join(REPO, "dist", name) for name in os.listdir(os.path.join(REPO, "dist"))}
# Chunkfleet's programs: those built in the submodule, or others in CHUNKFLEET_DIST, such as a newer build.
programs = os.environ.get("CHUNKFLEET_DIST") or os.path.join(REPO, "chunkfleet", "dist")

# A fresh panel and agent; the agent's cache stays, so a second run downloads nothing.
os.makedirs(WORK, exist_ok=True)
for entry in os.listdir(WORK):
    if entry != "agent-data":
        path = os.path.join(WORK, entry)
        shutil.rmtree(path) if os.path.isdir(path) and not os.path.islink(path) else os.remove(path)
shutil.rmtree(os.path.join(WORK, "agent-data", "instances"), ignore_errors=True)
for saved in ("desired.json", "views.json"):  # or the agent would start the last run's servers until the panel answers
    if os.path.exists(os.path.join(WORK, "agent-data", saved)):
        os.remove(os.path.join(WORK, "agent-data", saved))
with open(os.path.join(WORK, "chunkfleet.toml"), "w") as f:
    f.write('listen = "127.0.0.1:18090"\ndatabase = "sqlite:chunkfleet.db"\nfiles = "files"\n')
log = open(os.path.join(WORK, "panel.log"), "w")
procs.append(subprocess.Popen([os.path.join(programs, "chunkfleet"), "serve", "-config", os.path.join(WORK, "chunkfleet.toml")],
                              stdout=log, stderr=subprocess.STDOUT))
token = wait("the admin token", lambda: next((l.split(": ")[1].strip() for l in open(os.path.join(WORK, "panel.log"))
                                             if l.startswith("Admin token")), None), 10)
step("panel started")
machine = api("POST", "/v1/machines", {"name": "main"})[1]
with open(os.path.join(WORK, "chunkfleet-agent.toml"), "w") as f:
    f.write(f'panel = "{PANEL}"\ntoken = "{machine["token"]}"\ndata = "agent-data"\n')
procs.append(subprocess.Popen([os.path.join(programs, "chunkfleet-agent"), "-config", os.path.join(WORK, "chunkfleet-agent.toml")],
                              stdout=open(os.path.join(WORK, "agent.log"), "w"), stderr=subprocess.STDOUT))
jdk = api("GET", "/v1/settings/newest-jdk")[1]
api("PATCH", "/v1/settings", {"jdk-url": jdk["jdk-url"], "jdk-sha256": jdk["jdk-sha256"], "db-address": "127.0.0.1"})
step("agent started, with OpenJDK " + jdk["version"])
versions = {}
for name in ("velocity", "lobby", "pumpkin-mode"):
    with open(zips[name], "rb") as f:
        req = urllib.request.Request(PANEL + "/v1/modules", data=f.read(), method="POST", headers={"Authorization": "Bearer " + token})
    with urllib.request.urlopen(req) as resp:
        versions[name] = json.loads(resp.read())["version"]
api("POST", "/v1/components", {"name": "velocity", "module": "velocity", "version": versions["velocity"],
                               "settings": {"online-mode": "false", "db-password": password}})
api("POST", "/v1/components", {"name": LOBBY, "module": "lobby", "version": versions["lobby"]})
api("POST", "/v1/components", {"name": "pumpkin-mode", "module": "pumpkin-mode", "version": versions["pumpkin-mode"],
                               "settings": {"round-length": "20"}})
wait("Velocity and the lobby", lambda: players("velocity-1") >= 0 and players(LOBBY + "-1") >= 0, 600)
step("Velocity and the lobby run")

# A player joins, and the menu shows the mode.
env = dict(os.environ, JAVA_HOME=os.environ.get("JAVA_HOME", "/opt/java/current"))
procs.insert(0, subprocess.Popen([os.path.join(HERE, "run.sh"), "LoopTester", "127.0.0.1:25565"], env=env,
                                 stdout=open(os.path.join(WORK, "client.log"), "w"), stderr=subprocess.STDOUT))
wait("the player in the lobby", lambda: players(LOBBY + "-1") == 1, 180)
time.sleep(3)
items = menu()
slot = next((i["slot"] for i in items if "carved_pumpkin" in str(i.get("item"))), None)
if slot is None:
    fail("the menu lacks the mode: " + json.dumps(items))
step(f"the menu shows the mode, in slot {slot}")

# The mode starts for the player, who plays its round and lands back in the lobby.
tc("click_slot", slot)
first = wait("the player in the mode", lambda: next((n for n, i in instances().items()
                                                    if n.startswith("pumpkin-mode-") and players(n) == 1), None), 120)
step(f"the player plays on {first}")
wait("the round's end", lambda: first not in instances() and players(LOBBY + "-1") == 1, 120)
step("the round ended, its instance went, and the player is back in the lobby")

# Closed, the mode leaves the menu; removed, it goes.
api("PATCH", "/v1/components/pumpkin-mode", {"closed": True})
time.sleep(3)
tc("player_press_use", False)
items = menu()
if any("carved_pumpkin" in str(i.get("item")) for i in items):
    fail("the closed mode is still in the menu: " + json.dumps(items))
step("closed, the mode is out of the menu")
status, _ = api("DELETE", "/v1/components/pumpkin-mode")
wait("the removed component to go", lambda: api("GET", "/v1/components/pumpkin-mode", want=(200, 404))[0] == 404, 60)
step(f"removed ({status}), the component is gone")
stop()
step("PASS")
