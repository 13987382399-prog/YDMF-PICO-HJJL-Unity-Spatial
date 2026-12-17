"""Generate dual-track Sakamoto x Hisaishi inspired BGM for StarPool via Kie Suno V5 API.
Reads KIE_API_KEY exclusively from environment variables (never hardcoded or printed).
"""
from pathlib import Path
import json
import os
import sys
import time
import urllib.error
import urllib.parse
import urllib.request

ROOT = Path(__file__).resolve().parent
RAW_DIR = ROOT / 'audio_cache' / 'suno_raw'
RAW_DIR.mkdir(parents=True, exist_ok=True)

NEG = (
    'drums, percussion, beat, rhythmic impacts, bass hits, kick, snare, '
    'hi-hats, cymbals, vocals, lyrics, spoken word, aggressive, EDM, rock, '
    'trap, dramatic climax, trailer build'
)

TRACKS = [
    {
        'name': 'shallow',
        'out': RAW_DIR / 'shallow_suno.mp3',
        'title': '星潭微光 · 浅滩',
        'style': (
            'Instrumental minimalist felt piano solo with sparse warm chamber strings '
            'and delicate celesta harmonics, peaceful sunlit shallow ocean reef, '
            'meditative healing atmosphere, D major 9th, 66 BPM, 4/4, generous breathing '
            'space and gentle lyrical motifs, intimate warm hall reverb, emotionally '
            'consistent throughout, constant calm dynamics, smooth seamless loop feel, '
            'no drums, no percussion, no vocals'
        ),
    },
    {
        'name': 'deep',
        'out': RAW_DIR / 'deep_suno.mp3',
        'title': '星潭深潜 · 鲸咏',
        'style': (
            'Instrumental ambient neoclassical ocean sanctuary, deep warm solo cello '
            'and lush slow sustained chamber strings with sparse distant muted felt '
            'piano notes, vast tranquil deep sea with gentle underwater tidal swells, '
            'D dorian, 58 BPM, 4/4, spacious meditative healing reverb, constant serene '
            'dynamics, smooth seamless loop feel, no drums, no percussion, no vocals'
        ),
    },
]


def api_json(url: str, key: str, payload: dict | None = None) -> dict:
    headers = {'Authorization': f'Bearer {key}', 'Accept': 'application/json'}
    data = None
    method = 'GET'
    if payload is not None:
        headers['Content-Type'] = 'application/json'
        data = json.dumps(payload, ensure_ascii=False).encode('utf-8')
        method = 'POST'
    req = urllib.request.Request(url, data=data, headers=headers, method=method)
    try:
        with urllib.request.urlopen(req, timeout=60) as resp:
            return json.loads(resp.read().decode('utf-8'))
    except urllib.error.HTTPError as exc:
        detail = exc.read().decode('utf-8', errors='replace')[:800]
        print(f'HTTP_ERROR {exc.code}: {detail}', file=sys.stderr, flush=True)
        sys.exit(2)


def submit(track: dict, key: str) -> str:
    payload = {
        'customMode': True,
        'instrumental': True,
        'model': 'V5',
        'style': track['style'],
        'title': track['title'],
        'negativeTags': NEG,
        'styleWeight': 0.90,
        'weirdnessConstraint': 0.14,
        'audioWeight': 0.82,
        'callBackUrl': 'https://example.com/kie-callback',
    }
    res = api_json('https://api.kie.ai/api/v1/generate', key, payload)
    tid = (res.get('data') or {}).get('taskId')
    print(json.dumps({'submit': track['name'], 'code': res.get('code'), 'msg': res.get('msg'), 'taskId': tid}, ensure_ascii=False), flush=True)
    if res.get('code') != 200 or not tid:
        raise RuntimeError(f"Submit failed for {track['name']}: {res}")
    return str(tid)


def poll_until_ready(tids: dict[str, str], key: str, timeout_sec: int = 300) -> dict[str, dict]:
    t0 = time.monotonic()
    done: dict[str, dict] = {}
    while len(done) < len(tids) and (time.monotonic() - t0) < timeout_sec:
        for name, tid in tids.items():
            if name in done:
                continue
            url = 'https://api.kie.ai/api/v1/generate/record-info?' + urllib.parse.urlencode({'taskId': tid})
            obj = api_json(url, key)
            data = obj.get('data') or {}
            status = str(data.get('status') or '')
            resp = data.get('response') or {}
            variants = resp.get('sunoData') or []
            if status in ('CREATE_TASK_FAILED', 'GENERATE_AUDIO_FAILED', 'CALLBACK_EXCEPTION', 'SENSITIVE_WORD_ERROR'):
                raise RuntimeError(f"Suno generation failed for {name} ({status}): {data.get('errorMessage')}")
            ready_variants = [v for v in variants if v.get('audioUrl')]
            print(f"[{int(time.monotonic()-t0):3d}s] {name}: status={status} variants_with_url={len(ready_variants)}", flush=True)
            if status == 'SUCCESS' and ready_variants:
                done[name] = ready_variants[0]
            elif status == 'FIRST_SUCCESS' and ready_variants and (time.monotonic() - t0) > 150:
                done[name] = ready_variants[0]
        if len(done) < len(tids):
            time.sleep(8)
    if len(done) < len(tids):
        missing = [k for k in tids if k not in done]
        raise TimeoutError(f'Timed out waiting for Suno tasks: {missing}')
    return done


def download_audio(url: str, dst: Path):
    req = urllib.request.Request(url, headers={'User-Agent': 'Mozilla/5.0 StarPool/1.0'})
    with urllib.request.urlopen(req, timeout=90) as resp:
        dst.write_bytes(resp.read())


def main():
    key = os.environ.get('KIE_API_KEY', '').strip()
    if not key:
        raise SystemExit('KIE_API_KEY environment variable is empty')
    tids = {tr['name']: submit(tr, key) for tr in TRACKS}
    results = poll_until_ready(tids, key)
    summary = {}
    for tr in TRACKS:
        v = results[tr['name']]
        download_audio(v['audioUrl'], tr['out'])
        summary[tr['name']] = {
            'title': v.get('title'),
            'duration': v.get('duration'),
            'bytes': tr['out'].stat().st_size,
            'path': str(tr['out']),
        }
    (RAW_DIR / 'suno-manifest.json').write_text(json.dumps(summary, indent=2, ensure_ascii=False))
    print('SUNO DOWNLOADED:', json.dumps(summary, indent=2, ensure_ascii=False), flush=True)


if __name__ == '__main__':
    main()
