"""Module 2: Natural Benthic Flora & Substrate Grounding for Sea03 Living Ocean:
  - s03_meadow_beds.glb (tagS 5.x): 1,500 fine current-swept procedural eelgrass ribbons in 125 tufts
  - s03_kelp_groves.glb (tagS 8.x): 4 shadowed left basalt-wall Kelp_Current stalks (removes lone mid-shelf kelp)
  - s03_coral.glb       (tagS 6.x): 14 muted crevice-clustered staghorn colonies along reef ridges
  - s03_fan_ledge.glb   (tagS 7.x): 4 clustered cross-current drop-off sea fans
Auto-generates FloraLayout15.kt and botany-anchors.json.
"""
from read07 import *
import math, random, sys
import numpy as np

sys.argv = ['geo_check.py', 'v15b_living_ocean']
exec((p / 'geo_check.py').read_text().split('grass,_')[0])
out = asset
exec((p / 'geology.py').read_text().split('rocks=Mesh()')[0])
out = asset

# Clean up retired kelp_far GLB from earlier pass
if (asset / 's03_kelp_far.glb').exists():
    (asset / 's03_kelp_far.glb').unlink()

records = []


def load_all_primitives(path):
    raw = path.read_bytes()
    sz = struct.unpack_from('<I', raw, 12)[0]
    g = json.loads(raw[20:20 + sz])
    buf = raw[28 + sz:]

    def data(i):
        bv = g['bufferViews'][i]
        s = bv.get('byteOffset', 0)
        return buf[s:s + bv['byteLength']]

    def acc(i):
        a = g['accessors'][i]
        dt = {5126: '<f4', 5125: '<u4', 5123: '<u2', 5121: 'u1'}[a['componentType']]
        n = {'SCALAR': 1, 'VEC2': 2, 'VEC3': 3, 'VEC4': 4}[a['type']]
        arr = np.frombuffer(data(a['bufferView']), dt).reshape(-1, n).copy() if 'bufferView' in a else np.zeros((a['count'], n), dt)
        if a.get('normalized'):
            arr = arr.astype(np.float32) / np.iinfo(dt).max
        return arr

    node_trans = {}
    for nd in g.get('nodes', []):
        if 'mesh' in nd:
            node_trans[nd['mesh']] = np.array(nd.get('translation', [0.0, 0.0, 0.0]), dtype=np.float32)

    parts = []
    for mi, m in enumerate(g['meshes']):
        offset = node_trans.get(mi, np.zeros(3, dtype=np.float32))
        for prim in m['primitives']:
            attrs = {k: acc(v) for k, v in prim['attributes'].items()}
            pos = attrs['POSITION'].astype(np.float32) + offset
            tri = acc(prim['indices']).reshape(-1, 3).astype(np.int64)
            col = attrs['COLOR_0'][:, :3].astype(np.float32) if 'COLOR_0' in attrs else None
            uv0 = attrs['TEXCOORD_0'].astype(np.float32) if 'TEXCOORD_0' in attrs else None
            parts.append((m.get('name', f'm{mi}'), pos, tri, col, uv0))
    return g, data, parts


def euler_yxz_matrix(pitch_deg, yaw_deg, roll_deg):
    rx, ry, rz = math.radians(pitch_deg), math.radians(yaw_deg), math.radians(roll_deg)
    cx, sx = math.cos(rx), math.sin(rx)
    cy, sy = math.cos(ry), math.sin(ry)
    cz, sz = math.cos(rz), math.sin(rz)
    Rx = np.array([[1, 0, 0], [0, cx, -sx], [0, sx, cx]], dtype=np.float64)
    Ry = np.array([[cy, 0, sy], [0, 1, 0], [-sy, 0, cy]], dtype=np.float64)
    Rz = np.array([[cz, -sz, 0], [sz, cz, 0], [0, 0, 1]], dtype=np.float64)
    return (Ry @ Rx @ Rz).astype(np.float32)


def rock_slope_tilt(x, z):
    d = 0.14
    probe = np.array([[x + d, 0, z], [x - d, 0, z], [x, 0, z + d], [x, 0, z - d]], dtype=np.float32)
    h = tops(probe, 'schist')
    if np.any(h < -50.0):
        return 0.0, 0.0
    gx = (float(h[0]) - float(h[1])) / (2.0 * d)
    gz = (float(h[2]) - float(h[3])) / (2.0 * d)
    pitch_x = max(-16.0, min(16.0, math.degrees(math.atan(gz)) * 0.45))
    roll_z = max(-16.0, min(16.0, -math.degrees(math.atan(gx)) * 0.45))
    return round(pitch_x, 2), round(roll_z, 2)


def seal_flora(name, src_file, pos, tri, rgb, tag_base, norm_h, notes):
    fc = pos[tri]
    area = np.linalg.norm(np.cross(fc[:, 1] - fc[:, 0], fc[:, 2] - fc[:, 0]), axis=1)
    tri = tri[area > 1e-10]
    rgb = np.clip(rgb, 0.0, 1.0)
    norm_h = np.clip(norm_h, 0.0, 1.0)
    channels = np.column_stack((rgb[:, 0], rgb[:, 1], rgb[:, 2], tag_base + 0.86 * norm_h))
    assert np.isfinite(pos).all() and np.isfinite(channels).all() and len(pos) < 32768, f'{name} verts={len(pos)}'
    mesh = Mesh()
    mesh.v.extend(np.column_stack((pos, channels)).tolist())
    mesh.t.extend(tri.tolist())
    mesh.save(name)
    ver, indices = load(name)
    assert (tri == indices).all() and np.max(np.abs(ver - pos)) < 1e-5
    rec = dict(
        source=str(src_file.relative_to(root)),
        destination='s03_' + name + '.glb',
        source_sha=hashlib.sha256(src_file.read_bytes()).hexdigest(),
        runtime_sha=hashlib.sha256((asset / ('s03_' + name + '.glb')).read_bytes()).hexdigest(),
        triangles=int(len(tri)),
        vertices=int(len(pos)),
        bounds=[pos.min(0).tolist(), pos.max(0).tolist()],
        notes=notes,
    )
    records.append(rec)
    print(f'SEAL BOTANY {rec["destination"]:20s} verts={rec["vertices"]:5d} tris={rec["triangles"]:5d}')


# ---------------------------------------------------------------------------
# 0. Smooth stray small rock nub poking through the foreground sand chute
# ---------------------------------------------------------------------------
sand_raw = (asset / 's03_sand.glb').read_bytes()
sand_sz = struct.unpack_from('<I', sand_raw, 12)[0]
sand_g = json.loads(sand_raw[20:20 + sand_sz])
sand_buf = sand_raw[28 + sand_sz:]
def _sand_bv(idx, cols, dt='<f4'):
    bv = sand_g['bufferViews'][idx]
    s_o = bv.get('byteOffset', 0)
    return np.frombuffer(sand_buf[s_o:s_o + bv['byteLength']], dt).reshape(-1, cols).copy()
s_pos = _sand_bv(0, 3)
s_uv0 = _sand_bv(2, 2)
s_uv1 = _sand_bv(3, 2)
s_tri = _sand_bv(4, 1, '<u4').reshape(-1, 3)
chute = (s_pos[:, 0] >= -0.55) & (s_pos[:, 0] <= 0.90) & (s_pos[:, 2] >= -4.7) & (s_pos[:, 2] <= -2.0)
if np.any(chute):
    ry_c = tops(s_pos[chute], 'schist')
    need = np.maximum(0.0, np.where((ry_c > s_pos[chute, 1]) & (ry_c - s_pos[chute, 1] < 0.14), (ry_c - s_pos[chute, 1]) + 0.055, 0.0))
    if np.any(need > 0.0):
        # Smoothly lift sand over small rock nubs while preserving ripples & UVs
        idx_c = np.where(chute)[0]
        lift = np.zeros(len(s_pos), dtype=np.float32)
        for ii, dl in zip(idx_c[need > 0.0], need[need > 0.0]):
            d2 = np.sum((s_pos[:, [0, 2]] - s_pos[ii, [0, 2]]) ** 2, axis=1)
            lift = np.maximum(lift, dl * np.exp(-d2 / (0.28 ** 2)))
        s_pos[:, 1] += lift
        sm = Mesh()
        sm.v.extend(np.column_stack((s_pos, s_uv0, s_uv1)).tolist())
        sm.t.extend(s_tri.tolist())
        sm.save('sand')
        print(f'SMOOTHED SAND CHUTE: lifted {int(np.sum(lift > 0.002))} verts (max {float(lift.max()):.3f}m)')

# ---------------------------------------------------------------------------
# 1. Layered Multi-Patch Fine-Ribbon Seagrass Meadows (s03_meadow_beds.glb)
# ---------------------------------------------------------------------------
rng_grass = random.Random(1510)
sand_patches = [
    # (cx, cz, rx, rz, tuft_count, blades_per_tuft, h_min, h_max, min_d2)
    (-1.26, -2.54, 0.48, 0.72, 85, 14, 0.24, 0.64, 0.0040), # Drift 1: dense fore-left 3-tier canopy
    (-0.96, -3.25, 0.22, 0.38, 18, 12, 0.18, 0.42, 0.0038), # Drift 2: stepping drift along left rock seam
    (-0.15, -4.72, 0.44, 0.46, 28, 10, 0.16, 0.34, 0.0065), # Drift 3: mid-terrace foot pocket
    (-0.52,  3.05, 1.15, 0.52, 30, 10, 0.22, 0.44, 0.0085), # Drift 4: back cove bed
]

meadow_anchors = []
for cx, cz, rx, rz, target_n, blades_per_tuft, h_min, h_max, min_d2 in sand_patches:
    cands = []
    for _ in range(target_n * 36):
        r = math.sqrt(rng_grass.random())
        ang = rng_grass.uniform(0.0, math.tau)
        x = round(cx + rx * r * math.cos(ang), 3)
        z = round(cz + rz * r * math.sin(ang), 3)
        cands.append((x, z, r))
    pts = np.array([[c[0], 0.0, c[1]] for c in cands], dtype=np.float32)
    sy, ry = tops(pts, 'sand'), tops(pts, 'schist')
    offs = np.array([
        [x + dx, 0.0, z + dz]
        for (x, z, _) in cands
        for dx, dz in [(0.14, 0.0), (-0.14, 0.0), (0.0, 0.14), (0.0, -0.14)]
    ], dtype=np.float32)
    ry_nbr = tops(offs, 'schist').reshape(len(cands), 4).max(axis=1)
    chosen = []
    for (x, z, r), s_val, r_val, r_max in zip(cands, sy, ry, ry_nbr):
        if s_val < -50.0 or s_val < r_val - 0.01 or r_max > s_val + 0.02:
            continue
        if -0.75 <= x <= 0.75 and -4.2 <= z <= 1.8:
            continue
        if any((x - ax) ** 2 + (z - az) ** 2 < min_d2 for ax, az, *_ in chosen):
            continue
        # 3-tier ecological height stratification: tall inner core -> medium ring -> short young skirt
        tier = 1.05 if r < 0.45 else (0.72 if r < 0.78 else 0.42)
        h_tuft = (h_min + (h_max - h_min) * (0.28 + 0.72 * rng_grass.random())) * tier
        chosen.append((x, z, float(s_val), h_tuft, blades_per_tuft, r))
        if len(chosen) >= target_n:
            break
    assert len(chosen) >= max(12, target_n - 6), f'Meadow patch ({cx},{cz}) sparse: {len(chosen)}/{target_n}'
    meadow_anchors.extend(chosen)

# Build slender curved blades (11 verts, 9 tris per blade)
stations = [(0.00, 1.00), (0.20, 0.96), (0.42, 0.84), (0.65, 0.64), (0.85, 0.36)]
blade_quad_tris = np.array([
    [0, 1, 3], [0, 3, 2],
    [2, 3, 5], [2, 5, 4],
    [4, 5, 7], [4, 7, 6],
    [6, 7, 9], [6, 9, 8],
    [8, 9, 10],
], dtype=np.int64)

mb_pos, mb_tri, mb_rgb, mb_h = [], [], [], []
v_cursor = 0
blade_count = 0
for tx, tz, surf, h_tuft, n_blades, rad_r in meadow_anchors:
    base_y = surf - 0.045
    for _ in range(n_blades):
        # Tight rhizome tuft cluster (~4cm spread) leaning with current (+X/-Z)
        bx = tx + rng_grass.uniform(-0.042, 0.042)
        bz = tz + rng_grass.uniform(-0.042, 0.042)
        bh = h_tuft * rng_grass.uniform(0.76, 1.24)
        bw = rng_grass.uniform(0.013, 0.022)
        flow_ang = -0.45 + rng_grass.uniform(-0.55, 0.55)
        twist_ang = flow_ang + rng_grass.uniform(-0.9, 0.9)
        arch = bh * rng_grass.uniform(0.42, 0.78)
        fx, fz = math.cos(flow_ang), math.sin(flow_ang)
        sx_dir, sz_dir = -math.sin(twist_ang), math.cos(twist_ang)
        tint = rng_grass.uniform(0.84, 1.16) * (1.06 if rad_r < 0.45 else (0.94 if rad_r < 0.78 else 0.80))

        verts = np.zeros((11, 3), dtype=np.float32)
        cols = np.zeros((11, 3), dtype=np.float32)
        hs = np.zeros(11, dtype=np.float32)
        root_col = np.array([0.036, 0.068, 0.032], dtype=np.float32) * tint
        tip_col = np.array([0.215, 0.255, 0.072], dtype=np.float32) * tint

        for si, (u, w_fac) in enumerate(stations):
            lean = arch * (u ** 1.45)
            rise = bh * u * (1.0 - 0.16 * u)
            cx_s = bx + fx * lean
            cy_s = base_y + rise
            cz_s = bz + fz * lean
            hw = 0.5 * bw * w_fac
            verts[2 * si] = [cx_s - sx_dir * hw, cy_s, cz_s - sz_dir * hw]
            verts[2 * si + 1] = [cx_s + sx_dir * hw, cy_s, cz_s + sz_dir * hw]
            c_u = root_col * (1.0 - u) + tip_col * u
            cols[2 * si] = c_u
            cols[2 * si + 1] = c_u
            hs[2 * si] = u
            hs[2 * si + 1] = u

        tip_lean = arch * 1.05
        tip_rise = bh * 0.84
        verts[10] = [bx + fx * tip_lean, base_y + tip_rise, bz + fz * tip_lean]
        cols[10] = tip_col
        hs[10] = 1.0

        mb_pos.append(verts)
        mb_rgb.append(cols)
        mb_h.append(hs)
        mb_tri.append(blade_quad_tris + v_cursor)
        v_cursor += 11
        blade_count += 1

solo_grass_ref = root / '01_PICO_App/Current_Runtime_R28/app-proj/app/src/main/assets/models/v3_seagrass_solo.glb'
seal_flora(
    'meadow_beds', solo_grass_ref,
    np.vstack(mb_pos), np.vstack(mb_tri), np.vstack(mb_rgb), 5.0, np.concatenate(mb_h),
    f'{blade_count} slender current-swept fine-ribbon seagrass blades in {len(meadow_anchors)} grounded sand tufts'
)


# ---------------------------------------------------------------------------
# 2. Shadowed Left-Wall Kelp Curtain ONLY (s03_kelp_groves.glb, tagS 8.0..8.86)
#    Removes the jarring lone mid-shelf kelp clump; keeps basalt wall frame lush
# ---------------------------------------------------------------------------
kelp_file = assets / '11_Kelp/Procedural_V03/Kelp_Current.glb'
_, _, kelp_parts = load_all_primitives(kelp_file)
_, k_pos, k_tri, k_col, _ = kelp_parts[0]
k_pos = k_pos.copy()
k_pos[:, 1] -= float(k_pos[:, 1].min())
low = np.clip(k_pos[:, 1] / 0.28, 0.0, 1.0)
radial_shrink = 0.48 + 0.52 * (low * low * (3.0 - 2.0 * low))
k_pos[:, 0] *= radial_shrink
k_pos[:, 2] *= radial_shrink
k_h = np.clip(k_pos[:, 1] / max(1e-4, float(k_pos[:, 1].max())), 0.0, 1.0).astype(np.float32)

kelp_wall_spots = [
    (-2.05, -2.65, 0.84,  24.0),
    (-2.18, -2.92, 0.72,  76.0),
    (-2.30, -3.22, 0.60, 134.0),
    (-2.22, -3.52, 0.46,  92.0),
]

k_pts = np.array([[x, 0.0, z] for x, z, _, _ in kelp_wall_spots], dtype=np.float32)
k_sy, k_ry = tops(k_pts, 'sand'), tops(k_pts, 'schist')
kg_pos, kg_tri, kg_rgb, kg_h = [], [], [], []
nv_k = len(k_pos)
kelp_anchors = []
for idx, ((x, z, sc, yaw), s_val, r_val) in enumerate(zip(kelp_wall_spots, k_sy, k_ry)):
    assert r_val > -50.0 and r_val > s_val + 0.12, f'kelp must anchor on rock: ({x},{z}) sand={s_val} rock={r_val}'
    px, rz = rock_slope_tilt(x, z)
    R = euler_yxz_matrix(px, yaw, rz)
    y = float(r_val) - 0.15
    vp = (k_pos * sc) @ R.T + np.array([x, y, z], dtype=np.float32)
    kg_pos.append(vp.astype(np.float32))
    kg_tri.append(k_tri + idx * nv_k)
    tint = 0.88 + 0.22 * ((idx * 0.37) % 1.0)
    kg_rgb.append((k_col * tint).astype(np.float32))
    kg_h.append(k_h)
    kelp_anchors.append(dict(x=round(x, 3), y=round(y, 4), z=round(z, 3), scale=sc, pitchX=px, yawDeg=yaw, rollZ=rz, substrate='rock', surfaceY=round(float(r_val), 4)))

seal_flora(
    'kelp_groves', kelp_file,
    np.vstack(kg_pos), np.vstack(kg_tri), np.vstack(kg_rgb), 8.0, np.concatenate(kg_h),
    '4 shadowed left basalt-wall Kelp_Current stalks (<32k verts)'
)


# ---------------------------------------------------------------------------
# 3. Muted Crevice-Clustered Corals & Drop-Off Sea Fans
# ---------------------------------------------------------------------------
coral_file = assets / '07_Staghorn_Coral/Procedural_V03/Coral_V03.glb'
_, _, coral_parts = load_all_primitives(coral_file)
c_pos_list, c_tri_list, c_col_list = [], [], []
v_off = 0
for _, p_pos, p_tri, p_col, _ in coral_parts:
    c_pos_list.append(p_pos)
    c_tri_list.append(p_tri + v_off)
    if p_col is not None:
        c_col_list.append(np.clip(p_col * np.array([0.58, 0.54, 0.52], dtype=np.float32), 0.0, 1.0))
    else:
        c_col_list.append(np.tile(np.array([0.20, 0.18, 0.17], dtype=np.float32), (len(p_pos), 1)))
    v_off += len(p_pos)
c_pos = np.vstack(c_pos_list); c_tri = np.vstack(c_tri_list); c_col = np.vstack(c_col_list)
c_pos[:, 1] -= float(c_pos[:, 1].min())
c_h = (c_pos[:, 1] / max(1e-4, float(c_pos[:, 1].max()))).astype(np.float32)
seal_flora('coral', coral_file, c_pos, c_tri, c_col, 6.0, c_h, 'Procedural_V03 Coral_V03 muted mineral reef prototype')

fan_file = assets / '08_Sea_Fan/H35_V01/Animation_V01/SeaFan_Motion.glb'
fg, fdata, fan_parts = load_all_primitives(fan_file)
_, f_pos, f_tri, _, f_uv0 = fan_parts[0]
f_pos = f_pos.copy(); f_pos[:, 1] -= float(f_pos[:, 1].min())
imix = fg['textures'][fg['materials'][0]['pbrMetallicRoughness']['baseColorTexture']['index']]['source']
im = np.asarray(Image.open(io.BytesIO(fdata(fg['images'][imix]['bufferView']))).convert('RGB'))
H, W = im.shape[:2]
st = f_uv0 * np.array([W, H], dtype=np.float32) - 0.5
ii = np.floor(st).astype(int); fr = st - ii
f_rgb = np.zeros_like(f_pos)
for a, b in [(0, 0), (0, 1), (1, 0), (1, 1)]:
    w = (a * fr[:, 0] + (1 - a) * (1.0 - fr[:, 0])) * (b * fr[:, 1] + (1 - b) * (1.0 - fr[:, 1]))
    col = im[(ii[:, 1] + b) % H, (ii[:, 0] + a) % W].astype(np.float32) / 255.0
    f_rgb += w[:, None] * np.where(col < 0.04045, col / 12.92, ((col + 0.055) / 1.055) ** 2.4)
f_h = (f_pos[:, 1] / max(1e-4, float(f_pos[:, 1].max()))).astype(np.float32)
seal_flora('fan_ledge', fan_file, f_pos, f_tri, f_rgb, 7.0, f_h, 'H35_V01 SeaFan_Motion clustered drop-off prototype')

rng_reef = random.Random(1522)

def sample_guild_bed(name, cx, cz, radius, count, min_dist, sc_parent, sc_sat_lo, sc_sat_hi, yaw_range, keepout=None, bury=0.075):
    cands = []
    for rad in np.linspace(0.0, radius, 10):
        n_ang = 1 if rad == 0.0 else 14
        for ai in range(n_ang):
            ang = ai * math.tau / n_ang + rng_reef.uniform(-0.16, 0.16)
            x = cx + float(rad) * math.cos(ang)
            z = cz + float(rad) * math.sin(ang)
            cands.append((float(rad), float(x), float(z)))
    grid = np.array([[x, 0.0, z] for _, x, z in cands], dtype=np.float32)
    sy, ry = tops(grid, 'sand'), tops(grid, 'schist')
    valid = []
    for (rad, x, z), s_val, r_val in zip(cands, sy, ry):
        if r_val < 0.45 or r_val <= s_val + 0.10:
            continue
        if -0.75 <= x <= 0.75 and -4.2 <= z <= 1.8:
            continue
        if keepout is not None and (x - keepout[0]) ** 2 + (z - keepout[1]) ** 2 < keepout[2] ** 2:
            continue
        valid.append((rad, float(x), float(z), float(r_val)))
    valid.sort(key=lambda item: item[0])
    chosen = []
    for rad, x, z, surf in valid:
        if any((x - it['x']) ** 2 + (z - it['z']) ** 2 < min_dist ** 2 for it in chosen):
            continue
        sc = round(sc_parent if len(chosen) < 2 else (rng_reef.uniform(sc_sat_lo, sc_sat_hi) if rad < radius * 0.65 else rng_reef.uniform(0.18, sc_sat_lo + 0.04)), 2)
        px, rz = rock_slope_tilt(x, z)
        yaw = round(rng_reef.uniform(*yaw_range), 1)
        chosen.append(dict(
            mesh=name, x=round(x, 3), y=round(surf - bury, 4), z=round(z, 3),
            scale=sc, pitchX=px, yawDeg=yaw, rollZ=rz, substrate='rock', surfaceY=round(surf, 4),
        ))
        if len(chosen) >= count:
            break
    assert len(chosen) == count, f'{name} guild ({cx},{cz}) only placed {len(chosen)}/{count}'
    return chosen

coral_anchors = (
    sample_guild_bed('s03_coral', -1.42, -3.98, 0.44, 9, 0.11, 0.62, 0.34, 0.48, (-180.0, 180.0), keepout=(-1.37, -3.94, 0.21))
    + sample_guild_bed('s03_coral', -0.44, -5.68, 0.46, 8, 0.11, 0.60, 0.32, 0.46, (-180.0, 180.0))
    + sample_guild_bed('s03_coral',  0.58, -6.92, 0.48, 7, 0.12, 0.58, 0.30, 0.44, (-180.0, 180.0))
)
fan_anchors = (
    sample_guild_bed('s03_fan_ledge', -0.18, -5.78, 0.36, 2, 0.18, 0.92, 0.68, 0.78, (38.0, 54.0), bury=0.075)
    + sample_guild_bed('s03_fan_ledge', 0.76, -7.08, 0.38, 2, 0.18, 0.98, 0.70, 0.82, (38.0, 54.0), bury=0.075)
)

anchors = {
    'meadow': [dict(x=round(x, 3), y=round(surf - 0.045, 4), z=round(z, 3), scale=round(h_tuft, 3), pitchX=0.0, yawDeg=0.0, rollZ=0.0, substrate='sand', surfaceY=round(surf, 4)) for x, z, surf, h_tuft, _, _ in meadow_anchors],
    'kelp': kelp_anchors,
    'coral': coral_anchors,
    'fan_ledge': fan_anchors,
}
(qa / 'botany-anchors.json').write_text(json.dumps(anchors, indent=2))
(qa / 'botany-source.json').write_text(json.dumps(records, indent=1))

kt_lines = [
    'package com.yidianmofa.starpool.underwater.v3',
    '',
    '/** Auto-generated by botany15.py — strictly substrate-checked against s03_sand & s03_schist. */',
    'internal object FloraLayout15 {',
    '    data class FloraSpec(',
    '        val mesh: String,',
    '        val x: Float, val y: Float, val z: Float,',
    '        val scale: Float,',
    '        val pitchX: Float, val yawDeg: Float, val rollZ: Float,',
    '    )',
    '',
    '    val worldBedMeshes = listOf("s03_meadow_beds", "s03_kelp_groves")',
    '',
    '    val clusteredSpecs = listOf(',
]
for item in coral_anchors + fan_anchors:
    kt_lines.append(
        f'        FloraSpec("{item["mesh"]}", {item["x"]:+.3f}f, {item["y"]:+.4f}f, {item["z"]:+.3f}f, '
        f'{item["scale"]:.2f}f, {item["pitchX"]:+.2f}f, {item["yawDeg"]:+.1f}f, {item["rollZ"]:+.2f}f),'
    )
kt_lines.extend(['    )', '}', ''])
(p / 'FloraLayout15.kt').write_text('\n'.join(kt_lines))
print(f'BOTANY READY: meadow_blades={blade_count}({len(meadow_anchors)} tufts), kelp_stalks={len(kelp_anchors)}, corals={len(coral_anchors)}, fans={len(fan_anchors)}')
