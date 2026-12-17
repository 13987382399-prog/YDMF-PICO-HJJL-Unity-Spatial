"""Install, verify ECO15 startup logs, capture native PICO spatial screenshots,
and exercise forward-swim route + reset on emulator-5554."""
from pathlib import Path
import sys, time, subprocess as sp, hashlib, json

P = Path(__file__).resolve().parents[2]
v = 'v15b_living_ocean'
qa = P / '06_QA/Sea03' / v
apk = P / '08_Releases/Sea03' / f'StarPool-Sea03-{v}.apk'
pkg = 'com.yidianmofa.starpool.underwater.sea03'
dev = 'emulator-5554'
act = 'com.yidianmofa.starpool.underwater.platform.LaunchActivity'


def call(*a, ok=True):
    p = sp.run(list(map(str, a)), stdout=sp.PIPE, stderr=sp.STDOUT, text=True, timeout=45)
    if ok and p.returncode:
        raise RuntimeError(p.stdout[-800:])
    return p.stdout.strip()


def adb(*a, **k):
    return call('adb', '-s', dev, *a, **k)


def guard():
    x = adb('shell', 'getprop ro.boot.qemu;getprop ro.product.model;getprop sys.boot_completed;getprop ro.build.display.id').splitlines()
    assert x == ['1', 'swan_arm64', '1', '6.3.0'], x


def still():
    guard()
    assert pkg + '/' + act in adb('shell', 'dumpsys activity activities|grep mFocusedApp')


def log():
    raw = adb('shell', 'pidof', pkg, ok=False).strip()
    pid = raw.split()[0] if raw else ''
    if not pid.isdigit():
        return ''
    txt = adb('logcat', '-d', '--pid=' + pid, '-v', 'threadtime',
              'UnderwaterV3:I', 'ReefSwim:I', 'Sea03:I', 'Sea03Audio:I', 'StarPool:I', 'StarPoolInput:I', 'StarPoolInteract:I', 'JellyEncounterV3:I', 'AndroidRuntime:E', '*:S')
    (qa / 'runtime.log').write_text(txt)
    return txt


def shot(n):
    still()
    pose = json.loads(call('pico-cli', 'camera', 'get', '--device', dev, '--format', 'json'))['data']
    assert not pose['injected']
    (qa / f'{n}.pose.json').write_text(json.dumps(pose))
    img = qa / f'{n}.png'
    data = call('pico-cli', 'capture', 'screenshot', '--device', dev, '--spatial', '--size', '1280x960', '--replace', '--out', img, '--format', 'json')
    (qa / f'{n}.json').write_text(data)
    assert img.is_file()
    call('sips', '-s', 'format', 'jpeg', '-s', 'formatOptions', '88', img, '--out', qa / f'{n}.jpg')
    print('CAPTURE', img, flush=True)


def key(k):
    still()
    adb('shell', 'input', '-d', '0', 'keyevent', 'KEYCODE_' + k)


guard()
mode = sys.argv[1]
if mode == 'install':
    apkhash = hashlib.sha256(apk.read_bytes()).hexdigest()
    assert (qa / 'apk.sha256').read_text().split()[0] == apkhash
    assert 'BUILD SUCCESSFUL' in (qa / 'build.log').read_text()
    assert call('aapt', 'dump', 'badging', apk).startswith(f"package: name='{pkg}'")
    assert 'v2 scheme (APK Signature Scheme v2): true' in call('apksigner', 'verify', '--verbose', apk)
    prev = adb('shell', 'pm', 'path', pkg, ok=False)
    flags = ['-r'] if prev else []
    guard()
    out = adb('install', *flags, apk)
    assert 'Success' in out, out
    path = adb('shell', 'pm', 'path', pkg).removeprefix('package:')
    assert pkg in path and adb('shell', 'sha256sum', path).split()[0] == apkhash
    (qa / 'install.log').write_text(out + '\nMatched deployed APK SHA-256: ' + apkhash)
    print('Install and hash OK:', apkhash, flush=True)

    adb('shell', 'am', 'force-stop', pkg)
    time.sleep(0.5)
    guard()
    t_start = time.monotonic()
    print(adb('shell', 'am', 'start', '-n', pkg + '/' + act), flush=True)
    shallow_t = None
    deep_t = None
    txt = ''
    for _ in range(110):
        txt = log()
        if shallow_t is None and 'StarPool shallow ready' in txt:
            shallow_t = time.monotonic() - t_start
            print(f'TIMING shallow_ready={shallow_t:.2f}s', flush=True)
        if 'loaded successfully' in txt and 'ECO15 ready' in txt and 'StarPool unified ready: chapters=2' in txt:
            deep_t = time.monotonic() - t_start
            print(f'TIMING deep_ready={deep_t:.2f}s', flush=True)
            break
        if 'Failed to initialize' in txt or 'FATAL EXCEPTION' in txt:
            break
        time.sleep(0.30)
    print(txt[-1600:], flush=True)
    for token in ('loaded successfully', 'StarPool shallow ready', 'Whale skeletal rig ready', 'ECO15 ready', 'StarPool unified ready: chapters=2'):
        assert token in txt, f'Missing log token: {token}'
    assert 'FATAL EXCEPTION' not in txt and 'Failed to initialize' not in txt
    time.sleep(1.5)
    shot('01-entry')

elif mode == 'route':
    def settled(z, limit=10.5):
        start = time.monotonic()
        txt = ''
        while time.monotonic() - start < limit:
            txt = log()
            lines = [l for l in txt.splitlines() if 'ReefSwim' in l]
            if lines and 'settledWorld=' in lines[-1] and abs(float(lines[-1].split(',')[-1]) - z) < 0.01:
                return
            time.sleep(0.33)
        tail = '\n'.join(txt.splitlines()[-10:])
        raise RuntimeError(f'Timeout waiting for stroke: {z}\n{tail}')

    def wait_chapter(target, limit=6.0):
        start = time.monotonic()
        txt = ''
        while time.monotonic() - start < limit:
            txt = log()
            if f'StarPool chapter={target}' in txt:
                return
            time.sleep(0.25)
        tail = '\n'.join(txt.splitlines()[-10:])
        raise RuntimeError(f'Timeout waiting for chapter={target}\n{tail}')

    still()
    time.sleep(0.8)
    # Exercise Scene 1 eco-pulse interaction, then swim naturally through shallow exit portal (4 x W) into Scene 2
    key('E')
    time.sleep(0.8)
    for _ in range(4):
        key('W')
        time.sleep(0.30)
    wait_chapter('DEEP_OCEAN')
    time.sleep(1.2)
    shot('02-shelf')

    # Swim forward in Scene 2 + trigger ecosystem pulse (`E`) + fish interaction (`F`), capture mid-drop with whisper
    for _ in range(4):
        key('W')
        time.sleep(0.28)
    settled(2.4)
    key('E')
    time.sleep(0.4)
    key('F')
    time.sleep(0.8)
    shot('03-drop')
    assert 'StarPoolInteract' in log(), 'Missing StarPoolInteract event after KEYCODE_F'

    # Toggle HUD off (`H`) and advance to deep drop-off (`4.2m`) for clean frame, then verify `1` returns to Scene 1
    key('H')
    for _ in range(3):
        key('W')
        time.sleep(0.25)
    settled(4.2)
    time.sleep(0.8)
    shot('04-reset')
    key('1')
    wait_chapter('SHALLOW_REEF')
    still()
    print('Verified unified dual-scene route, interactions, HUD toggle, and return.')
