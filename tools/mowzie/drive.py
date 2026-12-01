"""drive.py <tag> <jar,jar,...> <seed> <radius-chunks> [level-type]

Fresh world in G:/VBPTest/mowzie/server with the listed jars (from jars/), pregenerates a square of the given
chunk radius around 0,0 with Chunk Pregenerator, stops, keeps the world as world-<tag> and the log as out-<tag>.log.
Configs in cfg/ are copied into server/config first. Writes the java PID to server/server.pid.
"""
import os, shutil, subprocess, sys, threading, time

R = r"G:\VBPTest\mowzie"
SRV = os.path.join(R, "server")
tag, jars, seed, radius = sys.argv[1], sys.argv[2].split(","), sys.argv[3], int(sys.argv[4])
level_type = sys.argv[5] if len(sys.argv) > 5 else None

for d in ("world", "logs", "crash-reports", "mods"):
    shutil.rmtree(os.path.join(SRV, d), ignore_errors=True)
os.makedirs(os.path.join(SRV, "mods"))
for j in jars:
    shutil.copy(os.path.join(R, "jars", j), os.path.join(SRV, "mods", j))
if os.path.isdir(os.path.join(R, "cfg")):
    shutil.copytree(os.path.join(R, "cfg"), os.path.join(SRV, "config"), dirs_exist_ok=True)
props = ["online-mode=false", "level-seed=" + seed, "spawn-protection=0", "max-tick-time=-1", "view-distance=4",
         "spawn-npcs=true", "spawn-animals=true", "spawn-monsters=true", "difficulty=2", "server-port=25871"]
if level_type:
    props.append("level-type=" + level_type)
open(os.path.join(SRV, "server.properties"), "w").write("\n".join(props) + "\n")

log = open(os.path.join(R, "out-%s.log" % tag), "w", encoding="utf-8", errors="replace")
p = subprocess.Popen([r"C:\Program Files\Java\jdk-1.8\bin\java.exe", "-Xmx8G", "-jar",
                      "forge-1.12.2-14.23.5.2847-universal.jar", "nogui"], cwd=SRV, stdin=subprocess.PIPE,
                     stdout=subprocess.PIPE, stderr=subprocess.STDOUT)
open(os.path.join(SRV, "server.pid"), "w").write(str(p.pid))
print("pid", p.pid, flush=True)
state = {"done": False, "pregen_done": False, "last": time.time()}


def reader():
    for raw in p.stdout:
        line = raw.decode("utf-8", "replace")
        log.write(line)
        log.flush()
        state["last"] = time.time()
        low = line.lower()
        if "done (" in low and "for help" in low:
            state["done"] = True
        if "pregen" in low or "chunkpregen" in low or "task" in low:
            print(line.rstrip(), flush=True)
        if "pregenerated:" in low:
            state["pregen_done"] = True


t = threading.Thread(target=reader, daemon=True)
t.start()


def send(cmd):
    p.stdin.write((cmd + "\n").encode())
    p.stdin.flush()


start = time.time()
while not state["done"] and p.poll() is None and time.time() - start < 600:
    time.sleep(1)
if not state["done"]:
    print("server did not start", flush=True)
    p.kill()
    sys.exit(1)
print("started in %.0fs" % (time.time() - start), flush=True)
send("pregen gen startradius square 0 0 %d" % radius)
t0 = time.time()
while not state["pregen_done"] and p.poll() is None and time.time() - t0 < 5 * 3600:
    time.sleep(5)
print("pregen ended after %.0fs (flag %s)" % (time.time() - t0, state["pregen_done"]), flush=True)
time.sleep(10)
send("save-all")
time.sleep(15)
send("stop")
try:
    p.wait(300)
except subprocess.TimeoutExpired:
    p.kill()
time.sleep(2)
dst = os.path.join(R, "world-" + tag)
shutil.rmtree(dst, ignore_errors=True)
shutil.copytree(os.path.join(SRV, "world"), dst)
print("done", tag, flush=True)
