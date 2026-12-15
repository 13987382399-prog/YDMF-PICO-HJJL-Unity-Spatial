"""Module A3: Procedural underwater ambient soundscape & arrival chime for Sea03 Living Ocean.
Generates 48 kHz stereo Ogg Vorbis files inside audio_cache/:
  - sea03_ambient.ogg (28s seamless periodic underwater ambience loop)
  - sea03_cue.ogg     (2.4s gentle underwater water-bell arrival & jelly chime)
"""
from pathlib import Path
import ctypes as ct
import ctypes.util
import hashlib
import json
import math
import os
import subprocess as sp
import wave
import numpy as np

root = Path(__file__).resolve().parents[2]
p = Path(__file__).resolve().parent
out = p / 'audio_cache'
qa = root / '06_QA/Sea03/v15b_living_ocean'
out.mkdir(parents=True, exist_ok=True)
qa.mkdir(parents=True, exist_ok=True)

rng = np.random.default_rng(150328)
FS = 48000
TAU = 2.0 * np.pi
LOOP_SEC = 28
N_LOOP = LOOP_SEC * FS
x_loop = np.arange(N_LOOP, dtype=np.float64) / FS


def timeline(sec):
    return np.arange(int(round(FS * sec)), dtype=np.float64) / FS


def rms(y):
    return float(np.sqrt(np.mean(y * y)))


def db(v):
    return float(20.0 * np.log10(max(1e-10, v)))


def smooth(z):
    z = np.clip(z, 0.0, 1.0)
    return z * z * (3.0 - 2.0 * z)


def eq_band(a, lo, hi, k=2):
    f = np.fft.rfftfreq(len(a), 1.0 / FS)
    lo_resp = np.where(f > 0.0, np.sqrt(1.0 - 1.0 / (1.0 + (f / max(1e-3, lo)) ** (2 * k))), 0.0)
    hi_resp = 1.0 / np.sqrt(1.0 + (f / max(1e-3, hi)) ** (2 * k))
    return np.fft.irfft(np.fft.rfft(a) * lo_resp * hi_resp, n=len(a))


def surf(n, lo, hi):
    a = eq_band(rng.normal(size=n), lo, hi)
    return a / max(1e-9, rms(a))


def stereo(mono, pan):
    ang = np.pi * 0.25 * (1.0 + pan)
    return np.vstack((mono * np.cos(ang), mono * np.sin(ang)))


def emit(dst, src, at_sec):
    j = int(round(at_sec * FS)) % dst.shape[1]
    k = min(src.shape[1], dst.shape[1] - j)
    dst[:, j:j + k] += src[:, :k]
    if k < src.shape[1]:
        dst[:, :src.shape[1] - k] += src[:, k:]


def tide(t, phase, harmonics):
    return 1.0 + 0.28 * np.sin(TAU * (t * harmonics / LOOP_SEC + phase)) + 0.14 * np.sin(TAU * (t * (harmonics + 2) / LOOP_SEC + 0.31))


def deep_swell(freq_hz, life_sec, pan):
    t = timeline(life_sec)
    env = smooth(t / 2.2) * smooth((life_sec - t) / 3.2)
    vib = 0.0014 * np.sin(TAU * 0.11 * t + rng.random() * TAU)
    phase = TAU * freq_hz * np.cumsum(1.0 + vib) / FS
    sig = (
        0.70 * np.sin(phase + rng.random() * TAU)
        + 0.24 * np.sin(phase * 1.0028 + rng.random() * TAU)
        + 0.18 * np.sin(phase * 1.998 + rng.random() * TAU)
        + 0.045 * np.sin(phase * 3.004 + rng.random() * TAU)
    )
    sig += 0.04 * surf(len(t), freq_hz * 0.65, freq_hz * 1.8)
    dyn_pan = pan + 0.06 * np.sin(0.55 * t + rng.random() * TAU)
    return stereo(sig * env, dyn_pan)


def whale_call(f0, f1, life_sec, pan):
    t = timeline(life_sec)
    u = t / life_sec
    env = smooth(t / 0.65) * smooth((life_sec - t) / 1.15)
    freq = f0 + (f1 - f0) * smooth(u * 0.85) - 18.0 * np.sin(np.pi * u)
    phase = TAU * np.cumsum(freq) / FS
    sig = (
        0.72 * np.sin(phase)
        + 0.22 * np.sin(phase * 2.003 + 0.4)
        + 0.07 * np.sin(phase * 3.006 + 0.9)
    )
    return stereo(sig * env, pan)


def droplet(f_hz, pan, life_sec=0.28):
    t = timeline(life_sec)
    phase = TAU * f_hz * (t + 0.25 * (t - 0.038 * (1.0 - np.exp(-t / 0.038))))
    sig = np.sin(phase) * np.exp(-t / 0.032) * smooth(t / 0.006) * smooth((life_sec - t) / 0.055)
    return stereo(sig, pan)


def water_bell(note_midi, pan, life_sec=2.1):
    f = 440.0 * (2.0 ** ((note_midi - 69) / 12.0))
    t = timeline(life_sec)
    p = TAU * f * t
    sig = (
        0.75 * np.sin(p) * np.exp(-t / 0.62)
        + 0.16 * np.sin(p * 2.008 + 0.05 * np.sin(3.0 * t)) * np.exp(-t / 0.38)
        + 0.04 * np.sin(p * 2.98) * np.exp(-t / 0.16)
    )
    return stereo(sig * smooth(t / 0.022) * smooth((life_sec - t) / 0.36), pan)


def add_reverb(y, amount, loop):
    n = y.shape[1]
    size = n if loop else n * 2
    m = int(round(FS * (3.6 if loop else 1.2)))
    t = np.arange(m, dtype=np.float64) / FS
    ir_ffts = []
    for _ in range(2):
        h = surf(m, 120, 1450) * np.exp(-t / (0.62 if loop else 0.28))
        h += 0.24 * surf(m, 550, 2900) * np.exp(-t / 0.18)
        h *= smooth((t - 0.045) / 0.12) * smooth((t[-1] - t) / 0.16)
        h /= max(1e-9, math.sqrt(float(np.dot(h, h))))
        h *= 0.42
        for at, g in [(0.078, 0.11), (0.155, 0.072), (0.265, 0.06), (0.43, 0.05)]:
            idx = min(m - 1, int(round((at + rng.uniform(-0.015, 0.015)) * FS)))
            h[idx] += g
        ir_ffts.append(np.fft.rfft(h, n=size))
    send = np.fft.rfft(y.mean(axis=0), n=size)
    wet = np.vstack([np.fft.irfft(send * ir, n=size)[:n] for ir in ir_ffts])
    return y + amount * wet


def build_ambient():
    current = np.zeros((2, N_LOOP), dtype=np.float64)
    bed = np.zeros_like(current)
    details = np.zeros_like(current)

    # 1. Deep hydrophone current & low-frequency oceanic pressure rumble
    for idx, (lo, hi, g) in enumerate([(38, 132, 0.082), (82, 360, 0.036), (220, 880, 0.011)]):
        mid = surf(N_LOOP, lo, hi) * tide(x_loop, 0.19 * idx, 2 + idx)
        side = surf(N_LOOP, lo * 1.08, hi * 1.06) * tide(x_loop, 0.37 * idx, 3 + idx) * (0.16 if idx == 0 else 0.48)
        current += g * np.vstack((mid + side, mid - side))

    # 2. Warm submerged harmonic chord swells (D-dorian / deep cobalt atmosphere)
    chords = [
        [73.42, 110.00, 164.81, 220.00],
        [65.41,  98.00, 146.83, 220.00],
        [61.74,  92.50, 138.59, 196.00],
        [69.30, 103.83, 155.56, 207.65],
    ]
    for ci, ch in enumerate(chords):
        for vi, f_hz in enumerate(ch):
            g = [0.22, 0.15, 0.095, 0.055][vi]
            emit(bed, g * deep_swell(f_hz, 9.6, [-0.08, 0.14, -0.24, 0.26][vi]), 7.0 * ci - 1.6 + vi * 0.28)

    # 3. Distant shrouded humpback whale glissando phrases (2 sparse moments per 28s loop)
    emit(details, 0.11 * whale_call(168.0, 112.0, 3.8, -0.34), 4.2)
    emit(details, 0.095 * whale_call(142.0, 186.0, 3.2, 0.38), 18.4)

    # 4. Gentle underwater rising bubble filaments & sparse crystalline harmonics
    for at_sec, pan in [(2.4, -0.45), (8.9, 0.42), (13.6, -0.28), (21.1, 0.48), (25.5, -0.18)]:
        t_cur = at_sec
        for _ in range(int(rng.integers(2, 5))):
            emit(details, rng.uniform(0.018, 0.045) * droplet(rng.uniform(430, 1180), pan), t_cur)
            t_cur += rng.uniform(0.08, 0.34)
    for at_sec, midi, pan in [(3.6, 74, -0.38), (11.2, 76, 0.32), (19.6, 81, -0.26)]:
        emit(details, 0.042 * water_bell(midi, pan), at_sec)

    raw_mix = add_reverb(details + 0.68 * bed, 0.92, loop=True) + 0.32 * bed + current
    filtered = np.vstack([eq_band(ch, 34, 4800, k=3) for ch in raw_mix])
    gain = min((10.0 ** (-22.5 / 20.0)) / max(1e-9, rms(filtered)), 0.58 / max(1e-9, float(np.abs(filtered).max())))
    filtered *= gain
    # Choose calmest zero-cross boundary inside first 150ms for rock-solid seamless looping
    span = int(0.15 * FS)
    score = np.sum(filtered[:, :span] ** 2 + 800.0 * np.diff(filtered[:, :span + 1], axis=1) ** 2, axis=0)
    shift = int(np.argmin(score))
    return np.roll(filtered, -shift, axis=1)


def build_shallow_ambient():
    current = np.zeros((2, N_LOOP), dtype=np.float64)
    bed = np.zeros_like(current)
    details = np.zeros_like(current)

    for idx, (lo, hi, g) in enumerate([(75, 240, 0.048), (180, 680, 0.032), (420, 1450, 0.014)]):
        mid = surf(N_LOOP, lo, hi) * tide(x_loop, 0.23 * idx, 2 + idx)
        side = surf(N_LOOP, lo * 1.07, hi * 1.05) * tide(x_loop, 0.41 * idx, 3 + idx) * (0.24 if idx == 0 else 0.52)
        current += g * np.vstack((mid + side, mid - side))

    chords = [
        [146.83, 220.00, 293.66, 369.99],
        [123.47, 185.00, 246.94, 329.63],
        [98.00, 146.83, 220.00, 293.66],
        [110.00, 164.81, 246.94, 329.63],
    ]
    for ci, ch in enumerate(chords):
        for vi, f_hz in enumerate(ch):
            g = [0.16, 0.13, 0.095, 0.065][vi]
            emit(bed, g * deep_swell(f_hz, 9.2, [-0.12, 0.16, -0.26, 0.24][vi]), 7.0 * ci - 1.2 + vi * 0.25)

    for at_sec, midi, pan in [(1.8, 76, -0.30), (6.4, 81, 0.28), (11.8, 83, -0.22), (17.2, 86, 0.34), (22.6, 81, -0.18)]:
        emit(details, 0.048 * water_bell(midi, pan, 2.3), at_sec)

    raw_mix = add_reverb(details + 0.72 * bed, 0.85, loop=True) + 0.28 * bed + current
    filtered = np.vstack([eq_band(ch, 55, 6200, k=3) for ch in raw_mix])
    gain = min((10.0 ** (-22.0 / 20.0)) / max(1e-9, rms(filtered)), 0.58 / max(1e-9, float(np.abs(filtered).max())))
    filtered *= gain
    span = int(0.15 * FS)
    score = np.sum(filtered[:, :span] ** 2 + 800.0 * np.diff(filtered[:, :span + 1], axis=1) ** 2, axis=0)
    shift = int(np.argmin(score))
    return np.roll(filtered, -shift, axis=1)


def build_cue():
    n = int(round(2.4 * FS))
    y = np.zeros((2, n), dtype=np.float64)
    for t, midi, g, pan in [(0.01, 64, 0.42, -0.15), (0.14, 71, 0.35, 0.18), (0.36, 76, 0.24, 0.24)]:
        emit(y, g * water_bell(midi, pan, 1.9), t)
    emit(y, 0.085 * droplet(760, -0.14), 0.18)
    emit(y, 0.065 * droplet(1120, 0.22), 0.42)
    wet = add_reverb(y, 0.85, loop=False)
    filtered = np.vstack([eq_band(ch, 40, 5200, k=3) for ch in wet])
    t = np.arange(filtered.shape[1], dtype=np.float64) / FS
    filtered *= smooth(t / 0.006) * smooth((t[-1] - t) / 0.48)
    gain = min((10.0 ** (-23.5 / 20.0)) / max(1e-9, rms(filtered)), 0.58 / max(1e-9, float(np.abs(filtered).max())))
    return filtered * gain


def measure(y, loop):
    edge_delta = float(np.max(np.abs(y[:, 0] - y[:, -1])))
    return dict(
        samples=int(y.shape[1]),
        duration=round(y.shape[1] / FS, 3),
        rms_dbfs=round(db(rms(y)), 3),
        peak_dbfs=round(db(float(np.abs(y).max())), 3),
        edge_delta_max=round(edge_delta, 6),
        is_loop=loop,
    )


def export_ogg(name, sig, loop):
    wav_path = out / f'{name}.wav'
    ogg_path = out / f'{name}.ogg'
    with wave.open(str(wav_path), 'wb') as w:
        w.setnchannels(2)
        w.setsampwidth(2)
        w.setframerate(FS)
        w.writeframes(np.rint(np.clip(sig.T, -1.0, 1.0) * 32767.0).astype('<i2').tobytes())

    lib = ct.util.find_library('sndfile')
    if lib is None and os.path.exists('/opt/homebrew/lib/libsndfile.dylib'):
        lib = '/opt/homebrew/lib/libsndfile.dylib'
    if lib:
        class SF_INFO(ct.Structure):
            _fields_ = [
                ('frames', ct.c_int64), ('samplerate', ct.c_int), ('channels', ct.c_int),
                ('format', ct.c_int), ('sections', ct.c_int), ('seekable', ct.c_int),
            ]
        sf = ct.CDLL(lib)
        sf.sf_open.argtypes = [ct.c_char_p, ct.c_int, ct.POINTER(SF_INFO)]
        sf.sf_open.restype = ct.c_void_p
        sf.sf_command.argtypes = [ct.c_void_p, ct.c_int, ct.c_void_p, ct.c_int]
        sf.sf_writef_float.argtypes = [ct.c_void_p, ct.POINTER(ct.c_float), ct.c_int64]
        sf.sf_writef_float.restype = ct.c_int64
        sf.sf_close.argtypes = [ct.c_void_p]
        info = SF_INFO(0, FS, 2, 0x200060, 0, 0)
        f = sf.sf_open(os.fsencode(ogg_path), 0x20, ct.byref(info))
        if not f:
            raise RuntimeError(f'Cannot open libsndfile Vorbis for {ogg_path}')
        qual = ct.c_double(0.55)
        sf.sf_command(f, 0x1300, ct.byref(qual), ct.sizeof(qual))
        arr = np.ascontiguousarray(sig.T, dtype=np.float32)
        written = sf.sf_writef_float(f, arr.ctypes.data_as(ct.POINTER(ct.c_float)), len(arr))
        assert sf.sf_close(f) == 0 and written == len(arr)
        enc = 'libsndfile Vorbis q=0.55'
    else:
        sp.run(['ffmpeg', '-y', '-nostdin', '-v', 'error', '-i', str(wav_path), '-c:a', 'vorbis', '-strict', 'experimental', '-b:a', '144k', str(ogg_path)], check=True)
        enc = 'ffmpeg vorbis 144k'

    pcm = sp.check_output(['ffmpeg', '-nostdin', '-v', 'error', '-i', str(ogg_path), '-f', 'f32le', '-'])
    decoded = np.frombuffer(pcm, '<f4').reshape(-1, 2).T.astype(np.float64)
    src_m = measure(sig, loop)
    vor_m = measure(decoded, loop)
    assert vor_m['rms_dbfs'] > -35.0, f'{name} decoded too quiet: {vor_m}'
    if loop:
        assert src_m['edge_delta_max'] < 0.015, f'{name} loop seam discontinuous: {src_m}'
    wav_path.unlink(missing_ok=True)
    return dict(
        encoder=enc,
        bytes=ogg_path.stat().st_size,
        sha256=hashlib.sha256(ogg_path.read_bytes()).hexdigest(),
        source=src_m,
        vorbis=vor_m,
    )


report = {
    'sr': FS,
    'channels': 2,
    'sea03_cue': export_ogg('sea03_cue', build_cue(), False),
}
if not (out / 'sea03_ambient.ogg').is_file():
    report['sea03_ambient'] = export_ogg('sea03_ambient', build_ambient(), True)
if not (out / 'sea03_shallow_bgm.ogg').is_file():
    report['sea03_shallow_bgm'] = export_ogg('sea03_shallow_bgm', build_shallow_ambient(), True)
(qa / 'audio-qa.json').write_text(json.dumps(report, indent=2))
print('AUDIO READY:', json.dumps(report, indent=2))
