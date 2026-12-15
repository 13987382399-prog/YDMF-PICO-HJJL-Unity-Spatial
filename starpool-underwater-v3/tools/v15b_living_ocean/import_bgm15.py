"""One-click Suno / MiniMax BGM seamless loop importer for StarPool Sea03.

Examples:
  python3 -B import_bgm15.py --shallow shallow.mp3 --deep deep.mp3
  python3 -B import_bgm15.py --single sakura_sea.wav --crossfade 3.5 --lufs -16
"""
from pathlib import Path
import argparse
import ctypes as ct
import ctypes.util
import json
import os
import subprocess as sp
import numpy as np

ROOT = Path(__file__).resolve().parent
OUT_DIR = ROOT / 'audio_cache'
FFMPEG = '/opt/homebrew/bin/ffmpeg'
FFPROBE = '/opt/homebrew/bin/ffprobe'


def probe_duration(path: Path) -> float:
    out = sp.check_output(
        [FFPROBE, '-v', 'error', '-show_entries', 'format=duration', '-of', 'default=noprint_wrappers=1:nokey=1', str(path)],
        text=True,
    ).strip()
    return float(out)


def convert_loop(src: Path, dst: Path, crossfade: float, lufs: float, pre_filter: str = '') -> dict:
    assert src.is_file(), f'Missing input audio: {src}'
    OUT_DIR.mkdir(parents=True, exist_ok=True)
    tmp_trim = OUT_DIR / f'.tmp_trim_{dst.stem}.wav'
    try:
        # 1. Decode to 48kHz stereo & trim dead silence at head/tail
        af_trim = (
            'aresample=48000,aformat=sample_fmts=fltp:channel_layouts=stereo,'
            'silenceremove=start_periods=1:start_duration=0.05:start_threshold=-55dB,'
            'areverse,silenceremove=start_periods=1:start_duration=0.05:start_threshold=-55dB,areverse'
        )
        if pre_filter:
            af_trim = f'{af_trim},{pre_filter}'
        sp.run([FFMPEG, '-y', '-nostdin', '-v', 'error', '-i', str(src), '-af', af_trim, '-c:a', 'pcm_f32le', str(tmp_trim)], check=True)

        dur = probe_duration(tmp_trim)
        cf = min(crossfade, max(0.4, dur * 0.22))
        body_end = max(cf + 1.0, dur - cf)

        # 2. Splice tail [body_end .. dur] into head [0 .. cf] with equal-power sine crossfade, normalize loudness
        tmp_norm = OUT_DIR / f'.tmp_norm_{dst.stem}.wav'
        try:
            fc = (
                f'[0:a]atrim=0:{body_end:.6f},asetpts=PTS-STARTPTS[main];'
                f'[0:a]atrim={body_end:.6f}:{dur:.6f},asetpts=PTS-STARTPTS[tail];'
                f'[tail][main]acrossfade=d={cf:.6f}:c1=qsin:c2=qsin,'
                f'loudnorm=I={lufs:.1f}:TP=-1.5:LRA=11[out]'
            )
            sp.run(
                [
                    FFMPEG, '-y', '-nostdin', '-v', 'error',
                    '-i', str(tmp_trim),
                    '-filter_complex', fc,
                    '-map', '[out]',
                    '-ar', '48000', '-ac', '2',
                    '-c:a', 'pcm_f32le',
                    str(tmp_norm),
                ],
                check=True,
            )
            pcm = sp.check_output([FFMPEG, '-nostdin', '-v', 'error', '-i', str(tmp_norm), '-f', 'f32le', '-'])
            arr = np.ascontiguousarray(np.frombuffer(pcm, '<f4').reshape(-1, 2))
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
                info = SF_INFO(0, 48000, 2, 0x200060, 0, 0)
                fh = sf.sf_open(os.fsencode(dst), 0x20, ct.byref(info))
                assert fh, f'Cannot open libsndfile Vorbis for {dst}'
                qual = ct.c_double(0.50)
                sf.sf_command(fh, 0x1300, ct.byref(qual), ct.sizeof(qual))
                written = 0
                step = 65536
                for off in range(0, len(arr), step):
                    blk = np.ascontiguousarray(arr[off:off + step], dtype=np.float32)
                    written += int(sf.sf_writef_float(fh, blk.ctypes.data_as(ct.POINTER(ct.c_float)), len(blk)))
                assert sf.sf_close(fh) == 0 and written == len(arr)
            else:
                sp.run([FFMPEG, '-y', '-nostdin', '-v', 'error', '-i', str(tmp_norm), '-c:a', 'vorbis', '-strict', 'experimental', '-b:a', '160k', str(dst)], check=True)
        finally:
            tmp_norm.unlink(missing_ok=True)
        out_dur = probe_duration(dst)
        size_kb = round(dst.stat().st_size / 1024.0, 1)
        info = {'target': dst.name, 'duration_sec': round(out_dur, 2), 'crossfade_sec': round(cf, 2), 'lufs_target': lufs, 'size_kb': size_kb}
        print('IMPORTED:', json.dumps(info, ensure_ascii=False))
        return info
    finally:
        tmp_trim.unlink(missing_ok=True)


def main():
    ap = argparse.ArgumentParser(description='Import BGM track(s) as seamless 48kHz Ogg Vorbis loops for StarPool.')
    ap.add_argument('--shallow', type=Path, help='Input audio for Scene 1 (Shallow Reef)')
    ap.add_argument('--deep', type=Path, help='Input audio for Scene 2 (Deep Ocean)')
    ap.add_argument('--single', type=Path, help='Single track mode: auto-creates airy shallow + warm deep variants')
    ap.add_argument('--crossfade', type=float, default=3.5, help='Seamless loop boundary crossfade duration in seconds')
    ap.add_argument('--lufs', type=float, default=-16.0, help='Target integrated loudness (LUFS)')
    args = ap.parse_args()

    if args.single:
        convert_loop(args.single, OUT_DIR / 'sea03_shallow_bgm.ogg', args.crossfade, args.lufs, pre_filter='highshelf=f=2200:g=1.5')
        convert_loop(args.single, OUT_DIR / 'sea03_ambient.ogg', args.crossfade, args.lufs - 0.5, pre_filter='lowpass=f=4800,lowshelf=f=180:g=2.0')
    else:
        if not args.shallow and not args.deep:
            ap.error('Provide --single <audio> or --shallow <audio> / --deep <audio>')
        if args.shallow:
            convert_loop(args.shallow, OUT_DIR / 'sea03_shallow_bgm.ogg', args.crossfade, args.lufs)
        if args.deep:
            convert_loop(args.deep, OUT_DIR / 'sea03_ambient.ogg', args.crossfade, args.lufs - 0.5)


if __name__ == '__main__':
    main()
