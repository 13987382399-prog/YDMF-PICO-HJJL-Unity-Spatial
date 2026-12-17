"""Offline geometry, V-flip recovery, botanical substrate rules, shader binary
fingerprints, and R28 immutability verification for Sea03 v15_living_ocean."""
from read07 import *
import sys, zipfile
import numpy as np

sys.argv = ['geo_check.py', 'v15b_living_ocean']
exec((p / 'geo_check.py').read_text().split('grass,_')[0])

stage = Path((qa / 'stage.txt').read_text())
models = stage / 'app/src/main/assets/models'

targets = [
    ('s03_meadow_beds.glb', 4.95, 5.95),
    ('s03_coral.glb', 5.95, 6.95),
    ('s03_fan_ledge.glb', 6.95, 7.95),
    ('s03_kelp_groves.glb', 7.95, 8.95),
    ('s03_turtle.glb', 7.95, 8.95),
    ('s03_manta.glb', 9.95, 10.95),
    ('s03_shark.glb', 11.95, 12.95),
    ('s03_whale.glb', 12.95, 13.95),
    ('s03_stream_0.glb', 13.95, 14.95),
    ('s03_stream_1.glb', 14.95, 15.95),
    ('s03_stream_2.glb', 15.95, 16.95),
    ('s03_stream_3.glb', 16.95, 17.95),
    ('s03_stream_4.glb', 17.95, 18.95),
    ('s03_stream_5.glb', 18.95, 19.95),
    ('s03_stream_6.glb', 19.95, 20.95),
    ('s03_stream_7.glb', 20.95, 21.95),
    ('s03_stream_8.glb', 21.95, 22.95),
    ('s03_stream_9.glb', 22.95, 23.95),
    ('s03_pair.glb', 1.95, 2.95),
    ('s03_shelter.glb', 3.95, 4.95),
]
for fname, lo, hi in targets:
    raw = (models / fname).read_bytes()
    sz = struct.unpack_from('<I', raw, 12)[0]
    g = json.loads(raw[20:20 + sz])
    buf = raw[28 + sz:]

    def bv_arr(idx, cols, dt='<f4'):
        bv = g['bufferViews'][idx]
        s = bv.get('byteOffset', 0)
        return np.frombuffer(buf[s:s + bv['byteLength']], dt).reshape(-1, cols)

    pos = bv_arr(0, 3)
    norm = bv_arr(1, 3)
    uv0 = bv_arr(2, 2)
    uv1 = bv_arr(3, 2)
    assert len(pos) < 65536, f'{fname} vertex count {len(pos)}'
    if fname.startswith('s03_stream_') or fname in ('s03_meadow_beds.glb', 's03_kelp_groves.glb'):
        assert len(pos) < 32768, f'{fname} exceeded 32k vert cap: {len(pos)}'
    assert np.isfinite(pos).all() and np.isfinite(norm).all() and np.isfinite(uv0).all() and np.isfinite(uv1).all()
    y = uv1[:, 1]
    green = uv0[:, 1]
    assert np.all((y >= lo) & (y <= hi)), f'{fname} tag out of range [{lo},{hi}]: {y.min()}..{y.max()}'
    for flip in (False, True):
        tag_in = 1.0 - y if flip else y
        g_in = 1.0 - green if flip else green
        rec_tag = np.where(tag_in < -0.5, 1.0 - tag_in, tag_in)
        rec_g = np.where(tag_in < -0.5, 1.0 - g_in, g_in)
        assert np.all((rec_tag >= lo) & (rec_tag <= hi)), f'{fname} flip={flip} misclassified'
        assert np.max(np.abs(rec_tag - y)) < 1e-5 and np.max(np.abs(rec_g - green)) < 1e-6
    print(f'PASS GLB+Vflip {fname:24s} verts={len(pos):5d} tag=[{y.min():.2f},{y.max():.2f}]')

anchors = json.loads((qa / 'botany-anchors.json').read_text())
for kind, items in anchors.items():
    pts = np.array([[it['x'], 0.0, it['z']] for it in items], dtype=np.float32)
    sy = tops(pts, 'sand')
    ry = tops(pts, 'schist')
    for it, s_val, r_val in zip(items, sy, ry):
        x, y, z, sub = it['x'], it['y'], it['z'], it['substrate']
        assert not (-0.75 <= x <= 0.75 and -4.2 <= z <= 1.8), f'{kind} intrudes swim lane'
        if sub == 'sand':
            assert s_val >= r_val - 0.01, f'{kind} must be on sand: {s_val} vs {r_val}'
            burial = float(s_val) - y
        else:
            assert r_val > s_val + 0.08, f'{kind} must be on rock: {s_val} vs {r_val}'
            burial = float(r_val) - y
        assert 0.03 <= burial <= 0.18, f'{kind} at ({x},{z}) bad burial={burial:.4f}'
    print(f'PASS BotanyRules {kind:10s} count={len(items)}')

bundle = stage / 'app/src/main/assets/underwater-v2.bundle'
assert bundle.is_file(), 'Missing packed underwater-v2.bundle'
fps = {
    'turtle': 0.19147, 'manta': 0.24317, 'shark': 0.13619, 'whale': 0.16317,
    'baitball': 0.04219, 'anthias': 0.03147, 'pelagic': 0.05129, 'stream_flow': 0.07137,
    'kelp': 0.14517, 'fan': 0.04819, 'meadow': 0.05413,
    'rock_turf': 0.31419, 'sand_detritus': 0.27183,
    'caustics_voronoi': 0.06193, 'volumetric_rays': 0.14573, 'rock_caustic_gold': 0.38471,
    'abyss_indigo': 0.03853, 'turtle_hydrofoil': 0.34127, 'cliff_depth': 0.48317, 'water_snell': 0.41729,
    'wisp_silk': 0.29137, 'optical_dof': 0.42719,
}
with zipfile.ZipFile(bundle) as z:
    shader_blobs = [z.read(n) for n in z.namelist() if n.endswith('.shader.data')]
    for label, val in fps.items():
        pat = struct.pack('<f', val)
        hits = sum(1 for b in shader_blobs if pat in b)
        assert hits >= 1, f'Missing compiled shader fingerprint for {label} ({val})'
        print(f'PASS ShaderFingerprint {label:18s} ({val}) in {hits} shader.data')

for wname in ('s03_wisp.glb', 's03_wisp_shallow.glb'):
    wpath = models / wname
    assert wpath.is_file(), f'Missing wisp GLB: {wpath}'
    wraw = wpath.read_bytes()
    wsz = struct.unpack_from('<I', wraw, 12)[0]
    wg = json.loads(wraw[20:20 + wsz])
    wbuf = wraw[28 + wsz:]
    wpos = np.frombuffer(wbuf[wg['bufferViews'][0].get('byteOffset', 0):wg['bufferViews'][0].get('byteOffset', 0) + wg['bufferViews'][0]['byteLength']], '<f4').reshape(-1, 3)
    wuv0 = np.frombuffer(wbuf[wg['bufferViews'][2].get('byteOffset', 0):wg['bufferViews'][2].get('byteOffset', 0) + wg['bufferViews'][2]['byteLength']], '<f4').reshape(-1, 2)
    assert np.isfinite(wpos).all() and np.isfinite(wuv0).all()
    assert np.all((wuv0[:, 0] >= 7.99) & (wuv0[:, 0] <= 9.01)), f'{wname} bad uv0.x'
    print(f'PASS WispGLB {wname:22s} verts={len(wpos):4d} uvx=[{wuv0[:,0].min():.2f},{wuv0[:,0].max():.2f}]')

for og in ('sea03_shallow_bgm.ogg', 'sea03_ambient.ogg', 'sea03_cue.ogg'):
    og_path = stage / 'app/src/main/res/raw' / og
    assert og_path.is_file() and og_path.stat().st_size > 1000, f'Missing/empty raw audio: {og_path}'
print('PASS AudioAssets sea03_shallow_bgm.ogg, sea03_ambient.ogg & sea03_cue.ogg staged')

base = root / '01_PICO_App/Current_Runtime_R28'
for bn in ('underwater-v2.bundle', 'underwater-v2.scenes.json'):
    r28_orig = base / 'app-proj/app/src/main/assets' / bn
    r28_staged = stage / 'app/src/main/assets' / bn.replace('underwater-v2', 'underwater-r28')
    assert r28_staged.is_file(), f'Missing staged R28 dual-scene asset: {r28_staged}'
    assert hashlib.sha256(r28_staged.read_bytes()).hexdigest() == hashlib.sha256(r28_orig.read_bytes()).hexdigest()
print('PASS DualBundle underwater-r28.bundle & scenes.json match sealed R28')
manifest = json.loads((base / 'Evidence/R28Native/source-manifest.json').read_text())
for n, h in manifest.items():
    assert hashlib.sha256((base / 'app-proj' / n).read_bytes()).hexdigest() == h, f'R28 mutated: {n}'
print('PASS verify15 complete.')
