"""Plays the game by touch on a 1080x2400 phone emulator and keeps screenshots.

python tools/play.py <debug apk> <re-signed release apk> <output folder>
The presses made are read back from the app's own save, so a touch that only looks right does not pass.
What lies where is read from what the game tells a screen reader, and what a press should pop and how the rest should rise is worked out here again.
"""
import re, subprocess, sys, time
from pathlib import Path

DEBUG, RELEASE, OUT = sys.argv[1], sys.argv[2], Path(sys.argv[3])
PKG = "com.jeiel85.toktok.debug"; D = 2.625
OUT.mkdir(parents=True, exist_ok=True)

def adb(*a, raw=False, wait=240):
    # A command the emulator never answers is named at once, instead of holding the whole run until its time is up.
    try: r = subprocess.run(["adb", *a], capture_output=True, check=True, timeout=wait).stdout
    except subprocess.TimeoutExpired: print(f"FAILED adb {' '.join(a)[:90]} gave no answer in {wait} s", flush=True); raise
    return r if raw else r.decode("utf-8", "replace")
def sh(c): return adb("shell", c)
def shot(name): (OUT / f"{name}.png").write_bytes(adb("exec-out", "screencap", "-p", raw=True)); print("shot", name, flush=True)
def save(): return sh(f"run-as {PKG} cat shared_prefs/play.xml 2>/dev/null || true")
def steps(): m = re.search(r'name="log">([^<]*)<', save()); return [s for s in (m[1] if m else "").split(",") if s]
def number(): m = re.search(r'name="glass" value="(\d+)"', save()); return int(m[1]) if m else 1
def screen(tries=3):
    xml = sh("uiautomator dump /data/local/tmp/u.xml >/dev/null 2>&1; cat /data/local/tmp/u.xml 2>/dev/null; rm -f /data/local/tmp/u.xml")
    # Another app of the emulator that hangs puts its dialog over the game: it is told to wait, and the screen is read again.
    m = re.search(r'text="Wait"[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', xml)
    if not m or not tries: return xml
    x0, y0, x1, y1 = map(int, m.groups()); sh(f"input tap {(x0 + x1) // 2} {(y0 + y1) // 2}"); time.sleep(1)
    return screen(tries - 1)
def drag(a, b, ms=260): sh(f"input swipe {int(a[0])} {int(a[1])} {int(b[0])} {int(b[1])} {ms}"); time.sleep(.5)
def tap(p): sh(f"input tap {int(p[0])} {int(p[1])}"); time.sleep(.7)
def check(ok, what, seconds=6):
    """ok may be a function: it is then asked again for a few seconds. The game writes its save a moment after the screen shows the change,
    and on a slow emulator that moment can outlast the pause after a tap."""
    if callable(ok):
        end = time.time() + seconds; good = ok()
        while not good and time.time() < end: time.sleep(.5); good = ok()
        ok = good
    print("ok" if ok else "FAILED", what, flush=True)
    if not ok: shot("failed"); raise SystemExit(what)
def wait(f, seconds=4):
    """What f gives, asked again for a few seconds while it gives nothing: the save and the screen reader's tree both lag a little behind a touch."""
    end = time.time() + seconds; v = f()
    while not v and time.time() < end: time.sleep(.5); v = f()
    return v
def press(p, done, what, seconds=8):
    """Taps p and waits for done. The emulator now and then loses a tap while the game is still warming up: it is then tapped once more, and that is said."""
    tap(p)
    if not wait(done, seconds): print("a second tap for:", what, flush=True); tap(p)
    check(done, what, seconds)
BULB = "하나 터뜨려 주기"; W = 1080; bar, gap = 60 * D, 20 * D; top, low = 128, 63
def measure(xml):
    """Where things are is taken from the game's own screen: the bars of the emulator are not always there, and then everything lies a little lower."""
    global top, low, H, bulb, again
    b = re.search(rf'content-desc="{BULB}"[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', xml); t = re.search(r'text="\d+번째 [^"]*"[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', xml)
    if b and t and abs((int(b[1]) + int(b[3])) / 2 - (W - 40 * D)) < 4:
        low = round(2400 - 30 * D - (int(b[2]) + int(b[4])) / 2); top = round((int(t[2]) + int(t[4])) / 2 - 30 * D)
    H = 2400 - top - low; bulb = (W - 16 * D - 24 * D, 2400 - low - 30 * D); again = (bulb[0] - 48 * D, bulb[1])
    print("bars", top, low, flush=True)
def start(n=None):
    sh(f"am force-stop {PKG}")
    if n:
        xml = f'<?xml version="1.0" encoding="utf-8" standalone="yes" ?><map><int name="glass" value="{n}" /></map>'
        subprocess.run(["adb", "shell", f"run-as {PKG} sh -c 'mkdir -p shared_prefs; cat > shared_prefs/play.xml'"], input=xml.encode(), check=True)
    sh(f"am start -W -n {PKG}/com.jeiel85.toktok.ui.MainActivity"); began = time.time()
    while "번째 잔" not in screen():
        if time.time() - began > 40: check(False, "the game came up")
    time.sleep(1); measure(screen())

adb("install", "-r", DEBUG)
sh("settings put global hide_error_dialogs 1")  # dialogs about other apps of the emulator would cover the game
sh("cmd overlay enable com.android.internal.systemui.navbar.gestural || true"); time.sleep(3)
def settle(limit=90):
    """For a minute or so after the emulator says it is up it is still busy starting its own apps, and a touch or a save can then come seconds late.
    The game is started once the processors are mostly idle; after `limit` seconds it is started anyway. How idle they were is said either way."""
    def idle():
        try: a = [int(v) for v in sh("head -1 /proc/stat").split()[1:9]]; time.sleep(2); b = [int(v) for v in sh("head -1 /proc/stat").split()[1:9]]
        except (ValueError, subprocess.CalledProcessError): return None
        d = [y - x for x, y in zip(a, b)]; return d[3] / max(1, sum(d))
    began = time.time(); share = idle()
    while share is not None and share < .6 and time.time() - began < limit: time.sleep(3); share = idle()
    print("how busy the emulator is could not be read" if share is None else f"the emulator was {share:.0%} idle after {time.time() - began:.0f} s", flush=True)
settle(); start()



NAMES = ["레몬", "딸기", "청포도", "블루베리", "복숭아", "민트"]; BIG = 6; RAINBOW = 8
def find(words, xml=None):
    """The middle of the thing on the screen that says exactly these words, or None."""
    m = re.search(rf'(?:text|content-desc)="{re.escape(words)}"[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', xml or screen())
    return ((int(m[1]) + int(m[3])) / 2, (int(m[2]) + int(m[4])) / 2) if m else None
def glass(xml=None):
    """The glass as the screen tells it: how wide and tall, the bubble on every cell (0-5 a kind, 6 a big bubble, 8 + kind a rainbow bubble),
    how many the screen says hang together with it (0 where it says nothing), and the middle of every cell. None once the glass is done."""
    xml = xml or screen()
    m = re.search(r'content-desc="\d+번째 잔, 가로 (\d+)칸 세로 (\d+)칸"', xml)
    if not m: return None
    wide, tall = int(m[1]), int(m[2]); on, told, mid = {}, {}, {}
    for k in re.finditer(r'content-desc="(\d+)행 (\d+)열 (큰 방울|(?:레몬|딸기|청포도|블루베리|복숭아|민트)(?: 무지개 방울)?)(?:, (혼자|이어진 (\d+)개))?"[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', xml):
        cell = (int(k[1]) - 1) * wide + int(k[2]) - 1; name = k[3]
        on[cell] = BIG if name == "큰 방울" else RAINBOW + NAMES.index(name.split()[0]) if name.endswith("무지개 방울") else NAMES.index(name)
        told[cell] = 1 if k[4] == "혼자" else int(k[5]) if k[5] else 0
        mid[cell] = ((int(k[6]) + int(k[8])) / 2, (int(k[7]) + int(k[9])) / 2)
    return (wide, tall, [on[c] for c in range(wide * tall)], [told[c] for c in range(wide * tall)], mid) if len(on) == wide * tall else None
def wanted(xml=None): return {NAMES.index(k): (int(n), int(g)) for k, n, g in re.findall(r'content-desc="모을 (\S+) (\d+)개 중 (\d+)개"', xml or screen())}
def beside(c, wide, size): return [n for n in ((c - 1 if c % wide else -1), (c + 1 if c % wide < wide - 1 else -1), c - wide, (c + wide if c + wide < size else -1)) if n >= 0]
def bunch(on, wide, cell):
    seen, todo = {cell}, [cell]
    while todo and on[cell] < BIG:
        for n in beside(todo.pop(), wide, len(on)):
            if on[n] == on[cell] and n not in seen: seen.add(n); todo.append(n)
    return seen
def reach(on, wide, cell):
    """What a press on cell should pop, worked out here: a bunch of two or more; all around a big bubble; every plain bubble of a rainbow bubble's kind;
    and a big or rainbow bubble caught by one goes off too."""
    if on[cell] < BIG: b = bunch(on, wide, cell); return b if len(b) >= 2 else set()
    gone, todo = set(), [cell]
    while todo:
        s = todo.pop()
        if s in gone: continue
        gone.add(s)
        hit = [c for c in range(len(on)) if abs(c % wide - s % wide) <= 1 and abs(c // wide - s // wide) <= 1] if on[s] == BIG else [c for c in range(len(on)) if on[c] == on[s] - RAINBOW]
        for c in hit:
            if on[c] < BIG: gone.add(c)
            else: todo.append(c)
    return gone
def pressed(g, cell, what):
    """Presses a bubble and checks what follows: the save has the cell, and column by column what was left lies from the top in its order,
    with a big or rainbow bubble where a large bunch was pressed, and under it only new plain bubbles. Gives the glass as it then is; None when it is done."""
    wide, tall, on, _, mid = g; want = reach(on, wide, cell); log = steps(); had = wanted()
    left = -1 if on[cell] >= BIG or len(want) < 5 else RAINBOW + on[cell] if len(want) >= 8 else BIG
    tap(mid[cell])
    check(lambda: steps() == log + [str(cell)], f"{what}: the press on cell {cell} was written down ({len(want)} to pop{', leaving a big bubble' if left == BIG else ', leaving a rainbow bubble' if left > BIG else ''})", 10)
    end = time.time() + 10; got = None; xml = ""
    while time.time() < end:
        xml = screen(); p = glass(xml)
        if p is None and "다음 잔으로" in xml: return None   # everything the glass wanted is in
        if p and p[2] != on: got = p; break
        time.sleep(.4)
    check(got is not None, f"{what}: the glass tells of the press")
    for x in range(wide):
        stay = [(left if y * wide + x == cell and left >= 0 else on[y * wide + x]) for y in range(tall) if y * wide + x not in want or (y * wide + x == cell and left >= 0)]
        now = [got[2][y * wide + x] for y in range(tall)]
        if now[:len(stay)] != stay or any(b >= BIG for b in now[len(stay):]): check(False, f"{what}: column {x + 1} should hold {stay} from the top and new plain bubbles under them, and holds {now}")
    now = wanted(xml)
    for kind, (many, before) in had.items(): check(now[kind][1] == min(many, before + sum(1 for c in want if on[c] == kind)), f"{what}: the count of {NAMES[kind]} went from {before} to {now[kind][1]}")
    return got

shot("1-start")
g = wait(glass, 10); check(g is not None, "the glass tells a screen reader what lies on every cell")
wide, tall, first, told, mid = g
check((wide, tall) == (6, 7) and set(first) <= {0, 1, 2}, "the first glass is six by seven with three kinds of bubbles")
goal = wanted(); check(len(goal) == 1 and list(goal.values()) == [(50, 0)], f"it asks for fifty of one kind ({NAMES[list(goal)[0]] if goal else '?'}), none gathered yet")
check(all(told[c] == len(bunch(first, wide, c)) for c in range(len(first))), "every bubble is told with how many of its kind hang together with it, as counted here")
alone = [c for c in range(len(first)) if len(bunch(first, wide, c)) == 1]
if alone:
    tap(mid[alone[0]]); time.sleep(1.5); again_ = glass()
    check(steps() == [] and again_ is not None and again_[2] == first, f"a press on the lone bubble on cell {alone[0]} popped nothing")
else: print("no bubble of the first glass is alone: a press that does nothing was not tried", flush=True)
# A small bunch first: it leaves nothing behind.
small = min((c for c in range(len(first)) if 2 <= len(bunch(first, wide, c)) <= 4), key=lambda c: (len(bunch(first, wide, c)), c), default=None)
check(small is not None, "there is a bunch of two to four to begin with")
second = pressed(g, small, "the first press")
press(again, lambda: steps() == [], "the button took the press back")
check(lambda: (glass() or [0, 0, 0])[2] == first and wanted() == goal, "and the glass and the count are as at the start", 10)
third = pressed(g, small, "the same press again"); check(third[2] == second[2], "and it gave the same glass as before")
start(); check(lambda: steps() == [str(small)] and (glass() or [0, 0, 0])[2] == second[2], "the glass is as it was after a restart", 10)
# Then the largest bunch each time, until a big or rainbow bubble has come and has been pressed too.
g = glass(); seen = set(); set_off = False
for turn in range(14):
    wide, tall, on, _, mid = g
    special = [c for c in range(len(on)) if on[c] >= BIG]
    cell = special[0] if special else max(range(len(on)), key=lambda c: (len(reach(on, wide, c)), -c))
    if special: set_off = True; seen.add("big" if on[cell] == BIG else "rainbow")
    g = pressed(g, cell, f"press {turn + 2}" + (f" on a {'big' if on[cell] == BIG else 'rainbow'} bubble" if special else ""))
    if turn == 2: shot("2-popping")
    if g is None or (set_off and turn >= 4): break
check(set_off, f"a large bunch left a special bubble ({', '.join(sorted(seen))}), and pressing it popped what was worked out here")
def helped(times, what):
    """Presses help so many times, each press waiting for its pop to be written down. Stops when the glass is done."""
    for k in range(times):
        if "다음 잔으로" in screen(): return k
        n = len(steps()); press(bulb, lambda: len(steps()) > n or "다음 잔으로" in screen(), f"{what}: help made press {k + 1}", 10)
    return times
helped(60, "glass 1")
check(lambda: "다음 잔으로" in screen() and "한 잔이 완성됐어요" in screen(), "the first glass is done, and the game says so", 10)
time.sleep(2); shot("3-done")
tap(find("다음 잔으로")); time.sleep(1.5); check(lambda: number() == 2, "the next glass came")

for n, size, kinds in ((2, (6, 7), 3), (5, (7, 8), 4), (9, (7, 8), 5), (14, (7, 9), 5), (21, (8, 9), 6), (26, (8, 9), 6)):
    start(n); g = wait(glass, 10); check(g is not None, f"glass {n} tells what lies in it")
    check((g[0], g[1]) == size and max(g[2]) < kinds and len(wanted()) == (1 if n <= 2 else 2 if n <= 7 else 3), f"glass {n} is {g[0]} by {g[1]} with up to {kinds} kinds and asks for {len(wanted())}")
    helped(9, f"glass {n}"); time.sleep(.8); shot(f"glass-{n:02d}")
# Help alone finishes a glass.
start(4); made = helped(80, "glass 4")
check(lambda: "다음 잔으로" in screen() and "한 잔이 완성됐어요" in screen(), f"help alone finished glass 4 in {made} presses", 10)
time.sleep(2); shot("glass-04-done")
start(14); tap(find("완성한 잔 보기")); time.sleep(6); shot("4-album")
for size in ("2400x1080", "1080x420", "420x1080"):  # a phone on its side, and a sliver of a split screen both ways
    sh(f"wm size {size}"); time.sleep(3); start(21); shot(f"size-{size}")
    w, h = map(int, size.split("x"))
    for x, y in ((.3, .6), (.7, .8), (.5, .5), (.2, .5)): tap((x * w, y * h))
sh("wm size reset"); time.sleep(3); start(23)
print(sh(f"monkey -p {PKG} -s 7 --throttle 15 --pct-touch 60 --pct-motion 30 --pct-rotation 5 --pct-syskeys 0 --pct-appswitch 5 --ignore-security-exceptions 3000 2>&1 | tail -3"))
sh("cmd statusbar collapse"); sh("input keyevent 4")  # the monkey sometimes leaves the shade of the system, or a dialog opened from it, over the game
# Other apps on the emulator crash too, so keep every trace but judge only by this game's.
crashes = adb("logcat", "-b", "crash", "-d"); (OUT / "crashes.txt").write_text(crashes, "utf-8")
check(f"Process: {PKG}" not in crashes and f">>> {PKG} <<<" not in crashes, "the game never crashed"); print(adb("logcat", "-d", "-s", "Toktok:W")[-300:])
sh("input keyevent 3"); time.sleep(1)  # home first: what the monkey left open is not in the way of the next start
adb("install", "-r", RELEASE); sh("am start -n com.jeiel85.toktok/.ui.MainActivity")
check(lambda: "com.jeiel85.toktok/" in sh("dumpsys activity activities | grep topResumed || true"), "the shrunk release build runs", 30); time.sleep(6); shot("5-release")
