"""Module B2: Build 10 dense overlapping 3D ocean fish streams (820 sculpted v2_fish_hero fish)
into 3 thick volumetric ocean schools for Sea03 Living Ocean (<32,768 verts per GLB).
Combined with 32 autonomous 3D Reynolds Boids + 18 SilverRun03 fish = 870 sculpted fish total.
"""
from read07 import *
import math, random, sys
import numpy as np

sys.argv = ['geo_check.py', 'v15b_living_ocean']
exec((p / 'geo_check.py').read_text().split('grass,_')[0])
out = asset
exec((p / 'geology.py').read_text().split('rocks=Mesh()')[0])
out = asset

for stale in (
    's03_school_pelagic.glb', 's03_school_ribbon_a.glb', 's03_school_ribbon_b.glb', 's03_school_reef.glb',
    's03_stream_inner.glb', 's03_stream_mid_a.glb', 's03_stream_mid_b.glb',
    's03_stream_pelagic_a.glb', 's03_stream_pelagic_b.glb',
):
    f_stale = asset / stale
    if f_stale.exists():
        f_stale.unlink()

hero_file = root / '01_PICO_App/Current_Runtime_R28/app-proj/app/src/main/assets/models/v2_fish_hero.glb'
raw = hero_file.read_bytes()
sz = struct.unpack_from('<I', raw, 12)[0]
g = json.loads(raw[20:20 + sz])
buf = raw[28 + sz:]


def acc(idx):
    a = g['accessors'][idx]
    bv = g['bufferViews'][a['bufferView']]
    dt = {5126: '<f4', 5125: '<u4', 5123: '<u2', 5121: 'u1'}[a['componentType']]
    n = {'SCALAR': 1, 'VEC2': 2, 'VEC3': 3, 'VEC4': 4}[a['type']]
    return np.frombuffer(buf[bv.get('byteOffset', 0):bv.get('byteOffset', 0) + bv['byteLength']], dt).reshape(-1, n).copy()


prim = g['meshes'][0]['primitives'][0]
proto_pos = acc(prim['attributes']['POSITION']).astype(np.float32)
proto_tri = acc(prim['indices']).reshape(-1, 3).astype(np.int64)
nv = len(proto_pos)
assert nv == 377 and len(proto_tri) == 664

tail_w = np.clip((0.13 - proto_pos[:, 0]) / 0.26, 0.0, 1.0).astype(np.float32)

# EXACT t=0 sweeping ocean-current ribbon parameters mirrored identically in v3_fish.glsl s15StreamPos(...)
STREAMS = [
    # Ribbon A: Upper-mid sunlit silver current (328 fish, unified dir=+1)
    (0, 'stream_0', 4.10, 3.15, 2.55, 0.36, -11.60, 4.10, 0.52, 0.72, '82 sculpted fish - upper-mid sunlit silver current 0'),
    (1, 'stream_1', 4.30, 3.25, 2.76, 0.38, -11.95, 4.20, 0.50, 0.70, '82 sculpted fish - upper-mid sunlit silver current 1'),
    (2, 'stream_2', 3.95, 3.10, 2.36, 0.34, -12.20, 4.05, 0.54, 0.76, '82 sculpted fish - upper-mid sunlit silver current 2'),
    (3, 'stream_3', 4.45, 3.30, 2.54, 0.38, -12.60, 4.30, 0.52, 0.74, '82 sculpted fish - upper-mid sunlit silver current 3'),
    # Ribbon B: Lower-right deep canyon linear stream (246 fish, unified dir=-1, breaks dark void)
    (4, 'stream_4', 4.95, 2.40, 1.05, 0.24,  -9.20, 3.40, 0.56, 0.78, '82 sculpted fish - lower-right deep canyon stream 4'),
    (5, 'stream_5', 5.20, 2.50, 1.28, 0.26,  -9.65, 3.55, 0.54, 0.76, '82 sculpted fish - lower-right deep canyon stream 5'),
    (6, 'stream_6', 4.80, 2.35, 0.85, 0.22,  -9.90, 3.45, 0.58, 0.80, '82 sculpted fish - lower-right deep canyon stream 6'),
    # Ribbon C: Distant cobalt pelagic current (246 fish, unified dir=+1)
    (7, 'stream_7', 6.15, 3.30, 3.25, 0.45, -17.60, 4.30, 0.72, 1.02, '82 sculpted fish - distant cobalt pelagic current 7'),
    (8, 'stream_8', 6.35, 3.40, 2.95, 0.42, -18.20, 4.40, 0.76, 1.08, '82 sculpted fish - distant cobalt pelagic current 8'),
    (9, 'stream_9', 5.95, 3.35, 2.65, 0.40, -18.80, 4.35, 0.78, 1.10, '82 sculpted fish - distant cobalt pelagic current 9'),
]


def stream_pos_t0(s0, r_val, p_val, sid, bx, rx, by, ry, bz, rz):
    phi = s0 * math.tau
    ang = r_val * math.tau
    rad = 0.08 + 0.28 * math.sqrt(max(1e-4, p_val))
    cx = bx + rx * math.sin(phi) + 0.42 * math.sin(2.0 * phi) + 0.22 * math.cos(2.0 * phi + sid * 0.6) + rad * math.cos(ang) * 0.65
    cz = bz - rz * math.cos(phi) + 0.30 * math.sin(2.0 * phi - sid * 0.6) + rad * math.sin(ang) * 0.55
    cy = by + ry * math.sin(phi + 0.7 + sid * 0.5) + (p_val - 0.5) * 0.24
    return np.array([cx, cy, cz], dtype=np.float32)


meta = []
count = 82
for sid, name, bx, rx, by, ry, bz, rz, sc_min, sc_max, notes in STREAMS:
    rng = random.Random(1700 + sid)
    tag_base = 14.0 + sid
    all_pos = np.zeros((count * nv, 3), dtype=np.float32)
    all_ch = np.zeros((count * nv, 4), dtype=np.float32)
    all_tri = np.zeros((count * len(proto_tri), 3), dtype=np.int64)
    centers = np.zeros((count, 3), dtype=np.float32)

    for i in range(count):
        s0 = max(0.001, min(0.999, (i + 0.5) / count + rng.uniform(-0.30, 0.30) / count))
        r_val = 0.002 + 0.996 * rng.random()
        p_val = 0.002 + 0.996 * rng.random()
        c0 = stream_pos_t0(s0, r_val, p_val, sid, bx, rx, by, ry, bz, rz)
        centers[i] = c0
        sc = sc_min + (sc_max - sc_min) * ((p_val * 5.73 + r_val * 2.17) % 1.0)

        lo, hi = i * nv, (i + 1) * nv
        all_pos[lo:hi] = c0 + proto_pos * sc
        all_ch[lo:hi, 0] = s0
        all_ch[lo:hi, 1] = r_val
        all_ch[lo:hi, 2] = p_val
        all_ch[lo:hi, 3] = tag_base + 0.86 * tail_w
        tlo, thi = i * len(proto_tri), (i + 1) * len(proto_tri)
        all_tri[tlo:thi] = proto_tri + lo

    assert len(all_pos) < 32768, f'{name} verts={len(all_pos)}'
    terr = np.maximum(tops(centers, 'sand'), tops(centers, 'schist'))
    min_cl = float(np.min(centers[:, 1] - terr))
    assert min_cl > 0.25, f'{name} rest center too close to terrain: {min_cl:.3f}m'

    mesh = Mesh()
    mesh.v.extend(np.column_stack((all_pos, all_ch)).tolist())
    mesh.t.extend(all_tri.tolist())
    mesh.save(name)
    print(f'SEAL STREAM {name:12s}: fish={count:3d} verts={len(all_pos):5d} tris={len(all_tri):5d} minRestClearance={min_cl:.3f}m')
    meta.append(dict(
        source=str(hero_file.relative_to(root)),
        destination=f's03_{name}.glb',
        fish=count,
        verts=int(len(all_pos)),
        tris=int(len(all_tri)),
        minClearance=round(min_cl, 3),
        notes=notes,
    ))

(qa / 'swarms-source.json').write_text(json.dumps(meta, indent=1))
print('TOTAL STREAM SCULPTED FISH:', sum(m['fish'] for m in meta))
