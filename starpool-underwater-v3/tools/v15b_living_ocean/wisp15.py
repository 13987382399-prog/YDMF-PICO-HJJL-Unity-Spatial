"""Generate Black Myth: Wukong-inspired wispy guiding thread GLBs for Sea03 Living Ocean:
  - models_cache/s03_wisp.glb         (Deep Ocean guiding ribbon through gold orb & deep curve)
  - models_cache/s03_wisp_shallow.glb (Shallow Reef guiding ribbon through exit portal orb)
"""
from pathlib import Path
import json
import math
import struct
import numpy as np

root = Path(__file__).resolve().parent
out = root / 'models_cache'
out.mkdir(parents=True, exist_ok=True)


def ease(u: float) -> float:
    u = max(0.0, min(1.0, u))
    return u * u * (3.0 - 2.0 * u)


def catmull_rom(pts: np.ndarray, n_samples: int) -> np.ndarray:
    m = len(pts)
    ext = np.vstack([pts[0:1] * 2.0 - pts[1:2], pts, pts[-1:] * 2.0 - pts[-2:-1]])
    ts = np.linspace(0.0, m - 1 - 1e-6, n_samples)
    res = np.zeros((n_samples, 3), dtype=np.float64)
    for k, u_all in enumerate(ts):
        i = int(math.floor(u_all))
        u = u_all - i
        p0, p1, p2, p3 = ext[i], ext[i + 1], ext[i + 2], ext[i + 3]
        u2, u3 = u * u, u * u * u
        res[k] = 0.5 * (
            (2.0 * p1)
            + (-p0 + p2) * u
            + (2.0 * p0 - 5.0 * p1 + 4.0 * p2 - p3) * u2
            + (-p0 + 3.0 * p1 - 3.0 * p2 + p3) * u3
        )
    res[-1] = pts[-1]
    return res


def tide_point(a: float) -> np.ndarray:
    x = 1.042 + 0.445 * a + 0.27 * math.sin(0.91 * a)
    y = 1.99 + 0.26 * ease(a / 2.3) - 0.68 * ease((a - 2.12) / 2.6)
    z = -9.22 - 1.33 * a
    return np.array([x, y, z], dtype=np.float64)


def parallel_frames(pts: np.ndarray):
    n = len(pts)
    tan = np.zeros_like(pts)
    tan[0] = pts[1] - pts[0]
    tan[-1] = pts[-1] - pts[-2]
    tan[1:-1] = pts[2:] - pts[:-2]
    tan /= np.maximum(1e-8, np.linalg.norm(tan, axis=1, keepdims=True))

    right = np.zeros_like(pts)
    up = np.zeros_like(pts)
    ref = np.array([0.0, 1.0, 0.0], dtype=np.float64)
    if abs(float(np.dot(tan[0], ref))) > 0.92:
        ref = np.array([1.0, 0.0, 0.0], dtype=np.float64)
    r0 = np.cross(ref, tan[0])
    r0 /= max(1e-8, np.linalg.norm(r0))
    u0 = np.cross(tan[0], r0)
    right[0], up[0] = r0, u0

    for i in range(1, n):
        r = right[i - 1] - tan[i] * float(np.dot(right[i - 1], tan[i]))
        rn = float(np.linalg.norm(r))
        if rn < 1e-6:
            r = np.cross(up[i - 1], tan[i])
            rn = float(np.linalg.norm(r))
        r /= max(1e-8, rn)
        right[i] = r
        up[i] = np.cross(tan[i], r)
    return tan, right, up


def build_wisp_mesh(pts: np.ndarray, hw_main: float, hw_spiral: float, spiral_rad: float, turns: float):
    n = len(pts)
    _, right, up = parallel_frames(pts)
    positions = []
    normals = []
    uvs = []
    indices = []

    def add_ribbon(center_fn, dir_fn, nrm_fn, half_w: float):
        base = len(positions)
        for i in range(n):
            s = i / float(n - 1)
            taper = math.sin(math.pi * s) ** 0.35
            w = half_w * max(0.08, taper)
            c = center_fn(i, s)
            d = dir_fn(i, s)
            nrm = nrm_fn(i, s)
            for edge_idx, side in enumerate((-1.0, 1.0)):
                p = c + d * (side * w)
                positions.append((float(p[0]), float(p[1]), float(p[2])))
                normals.append((float(nrm[0]), float(nrm[1]), float(nrm[2])))
                uvs.append((8.0 + s, float(edge_idx)))
        for i in range(n - 1):
            a0 = base + i * 2
            a1 = base + i * 2 + 1
            b0 = base + (i + 1) * 2
            b1 = base + (i + 1) * 2 + 1
            indices.extend([a0, b0, b1, a0, b1, a1])

    # 1. Primary horizontal ribbon
    add_ribbon(
        lambda i, s: pts[i],
        lambda i, s: right[i],
        lambda i, s: up[i],
        hw_main,
    )
    # 2. Orthogonal vertical ribbon (stereo VR stability at all gaze angles)
    add_ribbon(
        lambda i, s: pts[i],
        lambda i, s: up[i],
        lambda i, s: right[i],
        hw_main,
    )
    # 3. Delicate harmonic spiral silk filament around the spine
    def spiral_off(i, s):
        ang = turns * 2.0 * math.pi * s
        amp = spiral_rad * (0.45 + 0.55 * math.sin(math.pi * s))
        return right[i] * (math.cos(ang) * amp) + up[i] * (math.sin(ang) * amp)

    def spiral_dir(i, s):
        ang = turns * 2.0 * math.pi * s + math.pi * 0.5
        return right[i] * math.cos(ang) + up[i] * math.sin(ang)

    def spiral_nrm(i, s):
        ang = turns * 2.0 * math.pi * s
        return right[i] * math.cos(ang) + up[i] * math.sin(ang)

    add_ribbon(
        lambda i, s: pts[i] + spiral_off(i, s),
        spiral_dir,
        spiral_nrm,
        hw_spiral,
    )

    pos_arr = np.array(positions, dtype=np.float32)
    nrm_arr = np.array(normals, dtype=np.float32)
    uv_arr = np.array(uvs, dtype=np.float32)
    idx_arr = np.array(indices, dtype=np.uint16)
    assert len(pos_arr) < 6000
    assert np.isfinite(pos_arr).all() and np.isfinite(nrm_arr).all() and np.isfinite(uv_arr).all()
    assert float(uv_arr[:, 0].min()) >= 8.0 and float(uv_arr[:, 0].max()) <= 9.0
    return pos_arr, nrm_arr, uv_arr, idx_arr


def write_glb(path: Path, pos: np.ndarray, nrm: np.ndarray, uv: np.ndarray, idx: np.ndarray):
    b_pos = pos.tobytes()
    b_nrm = nrm.tobytes()
    b_uv = uv.tobytes()
    b_idx = idx.tobytes()

    chunks = [b_pos, b_nrm, b_uv, b_idx]
    offsets = []
    cur = 0
    for c in chunks:
        offsets.append(cur)
        cur += len(c)
        pad = (4 - (len(c) % 4)) % 4
        cur += pad

    blob = bytearray(cur)
    for c, off in zip(chunks, offsets):
        blob[off:off + len(c)] = c

    pmin = pos.min(axis=0).tolist()
    pmax = pos.max(axis=0).tolist()
    gltf = {
        'asset': {'version': '2.0', 'generator': 'StarPool wisp15.py'},
        'scene': 0,
        'scenes': [{'nodes': [0]}],
        'nodes': [{'mesh': 0, 'name': path.stem}],
        'meshes': [{
            'primitives': [{
                'attributes': {'POSITION': 0, 'NORMAL': 1, 'TEXCOORD_0': 2},
                'indices': 3,
                'mode': 4,
            }],
        }],
        'buffers': [{'byteLength': len(blob)}],
        'bufferViews': [
            {'buffer': 0, 'byteOffset': offsets[0], 'byteLength': len(b_pos), 'target': 34962},
            {'buffer': 0, 'byteOffset': offsets[1], 'byteLength': len(b_nrm), 'target': 34962},
            {'buffer': 0, 'byteOffset': offsets[2], 'byteLength': len(b_uv), 'target': 34962},
            {'buffer': 0, 'byteOffset': offsets[3], 'byteLength': len(b_idx), 'target': 34963},
        ],
        'accessors': [
            {'bufferView': 0, 'componentType': 5126, 'count': len(pos), 'type': 'VEC3', 'min': pmin, 'max': pmax},
            {'bufferView': 1, 'componentType': 5126, 'count': len(nrm), 'type': 'VEC3'},
            {'bufferView': 2, 'componentType': 5126, 'count': len(uv), 'type': 'VEC2'},
            {'bufferView': 3, 'componentType': 5123, 'count': len(idx), 'type': 'SCALAR'},
        ],
    }
    js = json.dumps(gltf, separators=(',', ':')).encode('utf-8')
    js_pad = b' ' * ((4 - (len(js) % 4)) % 4)
    js_bytes = js + js_pad
    bin_pad = b'\x00' * ((4 - (len(blob) % 4)) % 4)
    bin_bytes = bytes(blob) + bin_pad
    total = 12 + 8 + len(js_bytes) + 8 + len(bin_bytes)

    with open(path, 'wb') as f:
        f.write(struct.pack('<III', 0x46546C67, 2, total))
        f.write(struct.pack('<II', len(js_bytes), 0x4E4F534A))
        f.write(js_bytes)
        f.write(struct.pack('<II', len(bin_bytes), 0x004E4942))
        f.write(bin_bytes)


# 1. Deep Ocean guiding wisp: foreground corridor -> sunlit reef -> golden orb -> Tide04 curve
deep_ctrl = np.vstack([
    np.array([
        [0.06, 1.44, -2.55],
        [0.24, 1.56, -4.15],
        [0.58, 1.76, -5.95],
        [0.86, 1.91, -7.65],
    ], dtype=np.float64),
    np.array([tide_point(a) for a in (0.0, 0.9, 1.8, 2.7, 3.6, 4.4)], dtype=np.float64),
])
deep_pts = catmull_rom(deep_ctrl, 128)
pos, nrm, uv, idx = build_wisp_mesh(deep_pts, hw_main=0.058, hw_spiral=0.028, spiral_rad=0.065, turns=3.5)
deep_path = out / 's03_wisp.glb'
write_glb(deep_path, pos, nrm, uv, idx)
print(f'Wrote {deep_path.name}: verts={len(pos)} tris={len(idx)//3} bytes={deep_path.stat().st_size} uvx=[{uv[:,0].min():.2f},{uv[:,0].max():.2f}]')

# 2. Shallow Reef guiding wisp: entry sightline -> shallow portal orb -> trailing into reef gate
shallow_ctrl = np.array([
    [-0.18, 1.40, -1.45],
    [0.12, 1.58, -2.45],
    [0.05, 1.76, -3.45],
    [-0.08, 1.86, -4.35],
], dtype=np.float64)
shallow_pts = catmull_rom(shallow_ctrl, 72)
pos_s, nrm_s, uv_s, idx_s = build_wisp_mesh(shallow_pts, hw_main=0.042, hw_spiral=0.022, spiral_rad=0.048, turns=3.5)
shallow_path = out / 's03_wisp_shallow.glb'
write_glb(shallow_path, pos_s, nrm_s, uv_s, idx_s)
print(f'Wrote {shallow_path.name}: verts={len(pos_s)} tris={len(idx_s)//3} bytes={shallow_path.stat().st_size} uvx=[{uv_s[:,0].min():.2f},{uv_s[:,0].max():.2f}]')
