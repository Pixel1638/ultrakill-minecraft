"""Starts the launcher installation "ULTRAKILL Passthrough" (fabric-loader-0.19.3-26.3) straight from its own files, without the
Minecraft Launcher: the same libraries, Fabric Loader and mods the launcher would use, offline as "Dev", in its game folder
(game\\minecraft). For checking that a new build gets through Minecraft's start there: the dev client runs a newer MixinExtras, and even
with the fallback flags (Loader 0.19.3) it didn't show round 33's crash (a @Redirect), which this did.

    python tools\\start_installed.py
    python tools\\start_installed.py --guest [--join localhost:25570]

--guest (round 34, demo 46) starts it as a second player for the multiplayer test instead: offline as "Guest", in a game folder of its
own (game\\minecraft-guest, with copies of game\\minecraft's mods), its link to ULTRAKILL on port 25601 (tools\\fake_guest.py plays that
ULTRAKILL), joining the dev client's world opened to LAN. With UKPASSTHROUGH_DEMO=47 it takes its own F2 screenshots there.

--print only prints the command line (JSON): started from this script (or from Git Bash) the game stops silently while loading its
fonts, so start java itself with PowerShell's Start-Process -RedirectStandardOutput (see PROGRESS.md, round 34).

The game's log is game\\minecraft\\logs\\latest.log (its console output start_installed-console.txt beside it, or
start_installed-guest-console.txt); a crash at the start leaves a report in game\\minecraft\\crash-reports. It writes that folder's
options as the launcher would. Close it by its process id (its command line has "--username Dev" or "--username Guest").
"""
import argparse
import json
import os
import shutil
import subprocess
import sys

MC = os.path.expandvars(r"%APPDATA%\.minecraft")
VERSION = "fabric-loader-0.19.3-26.3"
VERSIONS = os.path.join(MC, "versions")
LIBS = os.path.join(MC, "libraries")
GAME_DIR = os.path.abspath(os.path.join(os.path.dirname(__file__), "..", "game", "minecraft"))
# the multiplayer test's second player has a folder of its own (its options, logs and screenshots), with copies of the mods
GUEST_DIR = os.path.abspath(os.path.join(os.path.dirname(__file__), "..", "game", "minecraft-guest"))
JAVA = os.path.join(os.environ.get("JAVA_HOME", r"C:\Program Files\Eclipse Adoptium\jdk-25.0.4.101-hotspot"), "bin", "java.exe")


def allowed(lib):
    """A library's rules, for Windows."""
    for rule in lib.get("rules", []):
        here = rule.get("os", {}).get("name") in (None, "windows")
        if (rule["action"] == "allow") != here:
            return False
    return True


def maven_path(name):
    parts = name.split(":")
    group, artifact, version = parts[0], parts[1], parts[2]
    classifier = "-" + parts[3] if len(parts) > 3 else ""
    return os.path.join(LIBS, *group.split("."), artifact, version, f"{artifact}-{version}{classifier}.jar")


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--guest", action="store_true", help="a second player for the multiplayer test (demo 46)")
    ap.add_argument("--join", default="localhost:25570", help="with --guest: the world to join")
    ap.add_argument("--print", action="store_true", help="only print the command line (JSON), for PowerShell's Start-Process")
    args = ap.parse_args()

    fabric = json.load(open(os.path.join(VERSIONS, VERSION, VERSION + ".json")))
    vanilla = json.load(open(os.path.join(VERSIONS, fabric["inheritsFrom"], fabric["inheritsFrom"] + ".json")))
    classpath = []
    seen = set()
    # Fabric's libraries first: where both name one (ASM), the launcher keeps Fabric's
    for lib in fabric["libraries"] + vanilla["libraries"]:
        if not allowed(lib):
            continue
        parts = lib["name"].split(":")
        key = ":".join(parts[:2] + parts[3:])
        if key in seen:
            continue
        seen.add(key)
        art = lib.get("downloads", {}).get("artifact")
        path = os.path.join(LIBS, art["path"]) if art else maven_path(lib["name"])
        if os.path.exists(path):
            classpath.append(path)
        else:
            print("missing library", path, file=sys.stderr)

    classpath.append(os.path.join(VERSIONS, VERSION, VERSION + ".jar"))
    name = "Guest" if args.guest else "Dev"
    game_dir = GAME_DIR
    if args.guest:
        game_dir = GUEST_DIR
        mods = os.path.join(GUEST_DIR, "mods")
        os.makedirs(mods, exist_ok=True)
        for old in os.listdir(mods):
            os.remove(os.path.join(mods, old))
        for jar in os.listdir(os.path.join(GAME_DIR, "mods")):
            shutil.copy2(os.path.join(GAME_DIR, "mods", jar), mods)
        # a new game folder shows Minecraft's first-start screens (accessibility, the first server's warning), and the join waits for them
        options = os.path.join(GUEST_DIR, "options.txt")
        lines = open(options, encoding="utf-8").read().splitlines() if os.path.exists(options) else []
        wanted = {"onboardAccessibility": "false", "joinedFirstServer": "true", "skipMultiplayerWarning": "true", "tutorialStep": "none"}
        lines = [line for line in lines if line.split(":", 1)[0] not in wanted] + [k + ":" + v for k, v in wanted.items()]
        with open(options, "w", encoding="utf-8") as f:
            f.write("\n".join(lines) + "\n")
    # the version file's own Java options (round 34): without the stack shadow pages, native code that needs more stack (the graphics
    # driver, font loading) now and then crashed the JVM silently while the game was still loading (round 33's "stops while loading
    # fonts": Windows logged an access violation in java.exe, and the JVM wrote no report)
    jvm = [JAVA, "-Xmx4G", "-XX:StackShadowPages=32", "--enable-native-access=ALL-UNNAMED", "--add-exports", "java.base/jdk.internal.misc=ALL-UNNAMED",
           "-DFabricMcEmu= net.minecraft.client.main.Main "]
    if args.guest:
        # its own link port (the dev client's is 25600), and so its own shared memory for ULTRAKILL's picture
        jvm.append("-Dukpassthrough.port=25601")
    game = ["--username", name, "--version", VERSION, "--gameDir", game_dir, "--assetsDir", os.path.join(MC, "assets"),
            "--assetIndex", vanilla["assetIndex"]["id"], "--uuid", "00000000000000000000000000000001" if args.guest else "00000000000000000000000000000000",
            "--accessToken", "0", "--userType", "legacy"]
    if args.guest:
        game += ["--quickPlayMultiplayer", args.join, "--width", "960", "--height", "540"]
    args_list = jvm + ["-cp", os.pathsep.join(classpath), fabric["mainClass"]] + game
    if args.print:
        # the arguments in a java @-file too: the command line is longer than cmd.exe takes
        argfile = os.path.join(game_dir, "start_installed-args.txt")
        with open(argfile, "w", encoding="utf-8") as f:
            for a in args_list[1:]:
                f.write('"' + a.replace("\\", "\\\\").replace('"', '\\"') + '"\n')
        print(json.dumps({"exe": args_list[0], "args": args_list[1:], "dir": game_dir, "argfile": argfile}))
        return 0
    console = os.path.join(game_dir, "logs", "start_installed-guest-console.txt" if args.guest else "start_installed-console.txt")
    print(f"{VERSION} as {name}: {len(classpath)} jars, game folder {game_dir}, console output in {console}", flush=True)
    # the game's console output goes to a file: started from a hidden window with nowhere to write it, the game stopped while loading
    # its fonts, without a word
    os.makedirs(os.path.dirname(console), exist_ok=True)
    with open(console, "w", encoding="utf-8") as out:
        return subprocess.call(args_list, cwd=game_dir, stdin=subprocess.DEVNULL, stdout=out, stderr=subprocess.STDOUT)


if __name__ == "__main__":
    sys.exit(main())
