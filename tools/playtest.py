# Runs on GitHub with an Android emulator: opens key moments and takes screenshots, then lets the game play itself
# through all episodes and reports any crash. Results go to the "playtest" branch as contact sheets.
import json, glob, os, re, subprocess, sys, time
PKG = "app.steady.personal"; OUT = "playtest-out"; os.makedirs(OUT, exist_ok=True)
def adb(*a, **k): return subprocess.run(["adb", *a], capture_output=True, **k)
def sh(c): return adb("shell", c).stdout.decode(errors="replace")
KEEP = re.compile(r"AndroidRuntime|Steady(Auto|Live|Voice|Film|Arabic)|ANR in|WATCHDOG|lowmemorykiller|lmkd|Fatal signal|am_(anr|crash|kill|proc_died|proc_start|low_memory)|Process app\.steady|boot_progress_(start|system_run)|has died|app\.steady.*(exit|died|kill)", re.I)
KEPT = []; CRASHES = []
mode = sys.argv[1] if len(sys.argv) > 1 else "all"
if mode.startswith("game-"): PKG = "app.steady.game"; mode = mode.removeprefix("game-")  # the version for Google Play; before "ar-": game-ar-tour
LANG = "ar" if mode.startswith("ar-") else "en"; mode = mode.removeprefix("ar-"); WOMAN = mode.startswith("w-"); mode = mode.removeprefix("w-")  # w-: played as a woman; ar-tour: the same tour, in Arabic
def crashes():
    """every crash or freeze of our own app since the last look, with where it happened"""
    ev = [l for l in adb("logcat", "-d", "-b", "events").stdout.decode(errors="replace").splitlines() if re.search(r"am_(crash|anr)", l) and PKG in l]
    if ev: CRASHES.extend(ev); CRASHES.extend(l for l in adb("logcat", "-d", "-b", "crash").stdout.decode(errors="replace").splitlines()[-60:]); print("CRASH", *ev, sep="\n")
def clear():
    """a fresh log, after keeping what matters of the old one"""
    crashes()
    KEPT.extend(l for l in adb("logcat", "-d", "-b", "main,system,events,crash").stdout.decode(errors="replace").splitlines() if KEEP.search(l)); adb("logcat", "-c")
def start(ep, at=None, auto=False, slow=False, told=False):
    sh(f"am force-stop {PKG}")
    sh(f"am start -W -n {PKG}/app.steady.MainActivity --es lang {LANG} --es ep {ep}" + ((" --es hero w,2,4,2,g,1" if WOMAN else " --es hero m,1,0,0,-,2") if PKG.endswith("game") else "") + (f" --es at {at}" if at else "") + (" --ez auto true" if auto else "") + (" --ez slow true" if slow else "") + (" --ez told true" if told else ""))
def ready(limit=120):
    """waits until the first picture of the film is on the screen"""
    t0 = time.time()
    while time.time() - t0 < limit:
        l = adb("logcat", "-d", "-s", "SteadyFilm:*", "AndroidRuntime:E").stdout.decode(errors="replace")
        if "first picture" in l or "FATAL" in l or " E " in l: return
        time.sleep(1)
def shot(name):
    d = adb("exec-out", "screencap", "-p").stdout
    open(f"{OUT}/{name}.png", "wb").write(d)
A = "app/src/main/assets/" + ("ar/" if LANG == "ar" else "")  # where the texts are
eps = {json.load(open(f))["id"]: json.load(open(f)) for f in sorted(glob.glob(A + "mind/*.json"))}
WORDS = json.load(open(A + "words.json")) if LANG == "ar" else {}
sh("wm size 720x1600"); sh("wm density 280")  # the same layout as on a real phone, with half the dots to draw
sh("settings put global window_animation_scale 1"); sh(f"pm grant {PKG} android.permission.POST_NOTIFICATIONS")
sh("settings put secure immersive_mode_confirmations confirmed"); sh("settings put global hide_error_dialogs 1"); sh("pm disable-user --user 0 com.google.android.apps.nexuslauncher"); time.sleep(60)
adb("logcat", "-c")
targets = []
if mode == "talks":
    # straight into a conversation: does the picture come, and how long does it take?
    for eid, at in [("s1e1", "estimate/talk"), ("s2e1", "night/talk"), ("s3e2", None), ("s8e1", None)]:
        if at is None: at = next(s["id"] for s in eps[eid]["scenes"] if s.get("talk")) + "/talk"
        clear(); start(eid, at); ready(); t0 = time.time()
        for n in (1, 5, 10, 18, 28): time.sleep(max(0, t0 + n - time.time())); shot(f"{eid}_{at.replace('/', '_')}_{n:02d}")
if mode in ("all", "shots"):
    seen = {}
    for i, (eid, e) in enumerate(eps.items()):
        for s in e["scenes"]:
            g = s.get("game", {}).get("type")
            if g and seen.get(g, 0) < 3 and not (g == "steady" and seen.get(g, 0) >= 1):
                seen[g] = seen.get(g, 0) + 1; targets.append((eid, s["id"], "game"))
            if s.get("echo") and i % 3 == 0: targets += [(eid, s["id"], "last"), (eid, s["id"], "choice")]
            if any(o.get("needs") for o in s["choice"]["options"]): targets.append((eid, s["id"], "choice"))
        s = [x for x in e["scenes"] if not x.get("echo")][i % 3]
        targets += [(eid, s["id"], ["last", "choice", "outcome0", "outcome1", "debrief", "talk"][i % 6])]
    for eid, sc, step in targets:
        clear(); start(eid, f"{sc}/{step}"); ready(); time.sleep(4); shot(f"{eid}_{sc}_{step}")
    # play each kind of game by touch
    w, h = [int(x) for x in sh("wm size").strip().split()[-1].split("x")]
    def tap(x, y): sh(f"input tap {int(w*x)} {int(h*y)}")
    def bounds(text):
        sh("uiautomator dump /sdcard/u.xml"); x = sh("cat /sdcard/u.xml")
        import re
        m = re.search(r'text="' + text + r'[^"]*"[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', x)
        return ((int(m[1]) + int(m[3])) // 2, (int(m[2]) + int(m[4])) // 2) if m else None
    def press(text):
        b = bounds(re.escape(WORDS.get(text, text)))
        if b: sh(f"input tap {b[0]} {b[1]}")
        return bool(b)
    for eid, sc, words in [("s1e1", "abtest", ["Start"]), ("s1e4", "souk", ["Start talking"]), ("s2e1", "call", ["Start"])]:
        start(eid, f"{sc}/game"); time.sleep(2); print(eid, sc, [press(x) for x in words]); time.sleep(2.2); shot(f"play_{eid}_{sc}_a")
        if sc == "abtest":
            for k in range(6): press("← "); time.sleep(0.5)
        elif sc == "call": sh(f"input swipe {w//2} {int(h*.6)} {w//2} {int(h*.6)} 3000")
        else: time.sleep(3)
        time.sleep(1.5); shot(f"play_{eid}_{sc}_b")
    start("s1e1", "estimate/game"); time.sleep(2)
    g = next(x for x in eps["s1e1"]["scenes"] if x["id"] == "estimate")["game"]
    for x in g["spots"][:3]: press(x["name"])
    time.sleep(1.5); shot("play_search_end")
    start("s1e2", "pitch/game"); time.sleep(2); press(WORDS.get("“Our clients", "“Our clients")); time.sleep(1.5); shot("play_catch_end")
if mode == "peek":
    start("s1e1"); time.sleep(25)
    for at in ["s2e2/x/sunday/open1", "s2e2/x/bike/open7", "s2e5/x/dinner/open1", "s2e5/x/balcony/open3", "s3e1/x/collapse/open3", "s3e2/x/order/open2", "s3e3/x/roux/open2", "s4e1/x/resolutions/open2",
               "s5e1/x/question/open3", "s6e1/x/bonus/open2", "s6e3/x/bandwidth/open1", "s6e5/x/trip/open2", "s7e4/x/slide/open2", "s8e4/x/search/open2", "s8e5/x/hug/out4/1", "s8e5/x/mum_open/choice", "s9e3/x/test/out1/1", "s9e4/x/victim/open3", "s9e5/x/end/open0", "s9e5/x/end/credits"]:
        ep, at = at.split("/x/"); clear(); start(ep, at); ready(); time.sleep(4); shot(ep + "_" + at.replace("/", "_"))
if mode == "tour":
    # two or three shots of every episode: the title, something from the middle, now and then an outcome or the ending
    import json, glob, random
    random.seed(5); start("s1e1"); time.sleep(25)
    for p in sorted(glob.glob("app/src/main/assets/mind/s*e*.json")):
        e = json.load(open(p)); sc = e["scenes"]; op = sc[0]["film"]["open"]
        ti = next(i for i, x in enumerate(op) if x["shot"] == "title")
        s = random.choice(sc); k = random.randrange(len(s["film"]["open"])); r = random.choice(sc); o = random.randrange(len(r["film"]["outcomes"]))
        at = [f"{s['id']}/open{k}"] + ([f"{sc[0]['id']}/open{ti}"] if e["number"] % 2 else [f"{r['id']}/out0/{o}"]) + ([f"{sc[-1]['id']}/end1"] if e["number"] == 3 else [])
        for a in at: clear(); start(e["id"], a); ready(); time.sleep(4); shot(f"{e['id']}_" + a.replace("/", "_"))
if mode == "walks":
    # the walks through the places: each one walked by itself, a picture every now and then
    start("s1e1"); time.sleep(25)
    for k in json.load(open("app/src/main/assets/missions.json")):
        ep, sc = k.split("/"); clear(); start(ep, f"{sc}/walk0"); ready(); time.sleep(8); shot(f"{ep}_{sc}_0"); clear(); start(ep, f"{sc}/walk0", auto=True, slow=True); ready()
        for n in range(1, 5): time.sleep(2.2); shot(f"{ep}_{sc}_{n}")
if mode == "film":
    start("s1e1"); time.sleep(25)  # the first launch is slow
    for at in ["estimate/open0", "estimate/open1", "estimate/open2", "estimate/open3", "estimate/open4", "estimate/open5", "estimate/open7", "estimate/talk", "estimate/pre0", "estimate/choice",
               "estimate/out2/0", "estimate/out1/1", "estimate/note/0", "estimate/debrief/0", "vendor/open1", "vendor/open2", "vendor/open3", "vendor/open7", "vendor/choice", "abtest/open2",
               "abtest/open5", "abtest/out4/0", "abtest/game", "dashboard/open0", "dashboard/open4", "dashboard/open8", "dashboard/talk", "dashboard/pre0", "churn/open1", "churn/open3",
               "churn/pre0", "churn/choice", "churn/end0", "churn/end4", "churn/end9", "churn/credits"]:
        clear(); start("s1e1", at); ready(); time.sleep(4); shot("film_" + at.replace("/", "_"))
    # and as a player would see it: from the start, one picture every few seconds
    sh(f"am force-stop {PKG}"); start("s1e1")
    w, h = [int(x) for x in sh("wm size").strip().split()[-1].split("x")]
    for n in range(40):
        time.sleep(1.5); shot(f"run_{n:02d}")
        if n > 8 and n % 2: sh(f"input tap {w // 2} {int(h * .93)}")
def swipe(times=1):
    for _ in range(times): sh("input swipe 360 1250 360 350 500"); time.sleep(1.2)
if mode == "begin":
    # a new player, with real touches all the way: welcome, choose the hero, begin, then change the hero, and open the first episode
    sh(f"pm clear {PKG}"); sh(f"am start -W -n {PKG}/app.steady.MainActivity --es lang {LANG}"); time.sleep(40); shot("0_welcome")
    X = (lambda x: 720 - x) if LANG == "ar" else (lambda x: x)
    def tap(x, y, wait=2): sh(f"input tap {x} {y}"); time.sleep(wait)
    def spot(word):
        """the middle of the first thing on the screen that has this word"""
        for _ in range(4):
            sh("uiautomator dump /sdcard/u.xml"); n = next((e for e in re.findall(r"<node[^>]*>", sh("cat /sdcard/u.xml")) if word in e), None)
            if n: x = list(map(int, re.findall(r"\d+", n[n.index("bounds="):])))[:4]; print(word, x); return (x[0] + x[2]) // 2, (x[1] + x[3]) // 2
            time.sleep(3)
        print("not on the screen:", word); return None
    def name(n):
        sh("input swipe 360 1300 360 850 500"); time.sleep(2); b = spot("EditText"); tap(*b, 4); shot(f"{n}_typing"); sh("input text Nora"); time.sleep(3); shot(f"{n}_named"); sh("input keyevent 4"); time.sleep(3)
    tap(360, 1390); ready(); time.sleep(6)
    if WOMAN: tap(X(530), 820, 15)
    tap(X(240), 972); tap(X(240), 1255, 6); shot("1_chosen"); name("2"); shot("3_before"); tap(360, 1502, 30); shot("4_after_begin")
    swipe(); shot("5_home"); sh("input swipe 360 350 360 1250 500"); time.sleep(2)
    b = spot("تغيير" if LANG == "ar" else "Change")
    if b:
        tap(*b, 15); shot("6_change"); tap(X(190) if WOMAN else X(530), 820, 15); shot("7_other"); tap(360, 1502, 30); shot("8_after_save"); swipe(); shot("9_home")
if mode == "screens":
    # the pages around the story: the first launch, then every page once a few episodes have been played
    sh(f"pm clear {PKG}"); sh(f"am start -W -n {PKG}/app.steady.MainActivity --es lang {LANG}"); time.sleep(40); shot("00_welcome")
    sh("input tap 360 1390"); ready(); time.sleep(9); shot("00_hero_0"); sh("input swipe 360 1300 360 850 500"); time.sleep(1); shot("00_hero_1"); sh("input swipe 360 1300 360 700 500"); time.sleep(1); shot("00_hero_2")
    sh("logcat -c"); start("hero"); ready(); time.sleep(9); shot("00_hero_3")
    start("s1e1", auto=True); t0 = time.time()
    while time.time() - t0 < 900:
        time.sleep(10); l = adb("logcat", "-d", "-s", "SteadyAuto:I", "AndroidRuntime:E").stdout.decode(errors="replace")
        if l.count("finished s") >= 7 or "FATAL" in l: break
    clear(); start("mind"); time.sleep(12)
    for n in range(9): shot(f"01_home_{n}"); swipe()
    for k, (page, n) in enumerate([("card:1001", 3), ("card:1022", 2), ("quiz:s1e1", 1), ("case", 1), ("patterns", 3), ("achievements", 3), ("people", 3), ("replay:s1e1", 3), ("voices", 2), ("credits", 3)]):
        clear(); start(page); time.sleep(7)
        for i in range(n): shot(f"{k + 2:02d}_{page.replace(':', '_')}_{i}"); swipe()
if mode in ("all", "live", "call"):  # "call": only played through
    # the live 3D scene: moments of each take, then played through by itself with all three answers
    def said(words, limit):
        t0 = time.time()
        while time.time() - t0 < limit:
            l = adb("logcat", "-d", "-s", "SteadyLive:*", "AndroidRuntime:E").stdout.decode(errors="replace")
            if words in l or "FATAL" in l: return l
            time.sleep(2)
        return l
    start("mind"); time.sleep(20); shot("live_home")
    for at in [] if mode == "call" else ["call/2.6", "call/7.2", "call/12.4", "call/22.6", "fired/5.0", "named/11.5", "hungup/1.6", "wait/2.0", "wait/8.0", "fired/16.5", "named/17.5"]:
        clear(); start("live", at); l = said("shown", 240); time.sleep(6); shot("live_" + at.replace("/", "_")); print(l[-400:])
    clear(); start("live", auto=True); l = said("one picture", 150 if mode == "call" else 400)
    if "one picture" not in l and "FATAL" not in l: shot("live_first_try"); clear(); start("live", auto=True); said("one picture", 300)  # the cold test phone gave up: once more
    t0 = time.time(); n = 0
    while time.time() - t0 < 420:
        time.sleep(4); shot(f"live_run_{n:02d}"); n += 1
        l = adb("logcat", "-d", "-s", "SteadyLive:*", "AndroidRuntime:E").stdout.decode(errors="replace")
        if "ALL DONE" in l or "FATAL" in l: break
    print(l[-1500:])
if mode in ("all", "voices"):
    # an episode at its real pace: every character speaks, the answers are given by themselves; in the first one the phone reads the story text too
    for ep in ("s1e1", "s2e1"):
        clear(); start(ep, auto=True, slow=True, told=ep == "s1e1"); t0 = time.time(); n = 0
        while time.time() - t0 < 150: time.sleep(4); shot(f"voice_{ep}_{n:02d}"); n += 1
        l = adb("logcat", "-d", "-s", "SteadyVoice:*", "SteadyAuto:*", "AndroidRuntime:E").stdout.decode(errors="replace"); print(l[-6000:])
if mode in ("all", "auto", "film", "peek") or mode.startswith("from-"):  # from-s5e2: play on from there
    start(mode[5:] if mode.startswith("from-") else "s1e1", auto=True)
    t0 = time.time(); done = 0
    while time.time() - t0 < 2500:
        time.sleep(10)
        log = adb("logcat", "-d", "-s", "SteadyAuto:I", "AndroidRuntime:E").stdout.decode(errors="replace")
        done = log.count("finished s")
        if "ALL DONE" in log or "FATAL" in log or mode in ("film", "peek") and done >= 3: break
        if done and done % 9 == 0: shot(f"auto_{done:02d}")
    print("episodes finished by the test player:", done, "in", int(time.time() - t0), "s")
clear(); open(f"{OUT}/crashes.txt", "w").write("\n".join(CRASHES) or "none"); open(f"{OUT}/log.txt", "w").write("\n".join(l for l in KEPT if "AndroidRuntime: " not in l or "FATAL" in l or "steady" in l.lower() or "at " in l)[-200000:]); open(f"{OUT}/mem.txt", "w").write(sh("cat /proc/meminfo | head -4"))
miss = sorted({l.split("no Arabic for: ", 1)[1].strip() for l in KEPT if "no Arabic for: " in l}); open(f"{OUT}/missing.txt", "w").write("\n".join(miss)); print(len(miss), "texts without Arabic")
from PIL import Image, ImageDraw
files = sorted(glob.glob(f"{OUT}/*.png")); N = 10
for n in range(0, len(files), N):
    ims = []
    for f in files[n:n + N]:
        try: im = Image.open(f).convert("RGB")
        except Exception: continue
        im.thumbnail((380, 900)); ims.append((os.path.basename(f)[:-4], im))
    if not ims: continue
    cw, ch = 390, max(i.height for _, i in ims) + 24
    sheet = Image.new("RGB", (cw * 5, ch * ((len(ims) + 4) // 5)), "#333")
    d = ImageDraw.Draw(sheet)
    for j, (nm, im) in enumerate(ims):
        x, y = (j % 5) * cw, (j // 5) * ch
        d.text((x + 6, y + 5), nm, fill="white"); sheet.paste(im, (x, y + 22))
    sheet.save(f"{OUT}/sheet_{n // N:02d}.jpg", quality=80)
if mode in ("shots", "screens", "walks", "begin"):   # some of them in full size
    os.makedirs(f"{OUT}/full", exist_ok=True)
    for f in files:
        try: Image.open(f).convert("RGB").save(f"{OUT}/full/{os.path.basename(f)[:-4]}.jpg", quality=86)
        except Exception: pass
for f in files: os.remove(f)
