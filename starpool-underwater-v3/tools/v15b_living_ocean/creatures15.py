"""Build hero pelagic & reef wildlife GLBs (turtle, manta, shark, humpback whale)
aligned to +X forward, +Y up, +Z right with linear albedo baked into UV channels."""
from read07 import *
import math, sys
import numpy as np

sys.argv = ['geo_check.py', 'v15b_living_ocean']
exec((p / 'geo_check.py').read_text().split('grass,_')[0])
out = asset
exec((p / 'geology.py').read_text().split('rocks=Mesh()')[0])
out = asset

records = []


def sample_linear_albedo(path):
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
        arr = np.frombuffer(data(a['bufferView']), dt).reshape(-1, n).copy()
        if a.get('normalized'):
            arr = arr.astype(np.float32) / np.iinfo(dt).max
        return arr

    prim = g['meshes'][0]['primitives'][0]
    uv = acc(prim['attributes']['TEXCOORD_0'])
    imix = g['textures'][g['materials'][0]['pbrMetallicRoughness']['baseColorTexture']['index']]['source']
    im = np.asarray(Image.open(io.BytesIO(data(g['images'][imix]['bufferView']))).convert('RGB'))
    H, W = im.shape[:2]
    st = uv * np.array([W, H], dtype=np.float32) - 0.5
    ii = np.floor(st).astype(int)
    fr = st - ii
    rgb = np.zeros((len(uv), 3), dtype=np.float32)
    for a, b in [(0, 0), (0, 1), (1, 0), (1, 1)]:
        w = (a * fr[:, 0] + (1 - a) * (1.0 - fr[:, 0])) * (b * fr[:, 1] + (1 - b) * (1.0 - fr[:, 1]))
        col = im[(ii[:, 1] + b) % H, (ii[:, 0] + a) % W].astype(np.float32) / 255.0
        rgb += w[:, None] * np.where(col < 0.04045, col / 12.92, ((col + 0.055) / 1.055) ** 2.4)
    return rgb, W, H


def seal_creature(name, src_file, pos, tri, rgb, tag_base, mask, notes):
    fc = pos[tri]
    area = np.linalg.norm(np.cross(fc[:, 1] - fc[:, 0], fc[:, 2] - fc[:, 0]), axis=1)
    tri = tri[area > 1e-10]
    rgb = np.clip(rgb, 0.0, 1.0)
    mask = np.clip(mask, 0.0, 1.0)
    channels = np.column_stack((rgb[:, 0], rgb[:, 1], rgb[:, 2], tag_base + 0.86 * mask))
    assert np.isfinite(pos).all() and np.isfinite(channels).all() and len(pos) < 65536
    mesh = Mesh()
    mesh.v.extend(np.column_stack((pos, channels)).tolist())
    mesh.t.extend(tri.tolist())
    mesh.save(name)
    ver, indices = load(name)
    assert (tri == indices).all() and np.max(np.abs(ver - pos)) < 1e-5
    rec = dict(
        source=str(src_file.relative_to(assets)),
        destination='s03_' + name + '.glb',
        source_sha=hashlib.sha256(src_file.read_bytes()).hexdigest(),
        runtime_sha=hashlib.sha256((asset / ('s03_' + name + '.glb')).read_bytes()).hexdigest(),
        triangles=int(len(tri)),
        vertices=int(len(pos)),
        bounds=[pos.min(0).tolist(), pos.max(0).tolist()],
        notes=notes,
    )
    records.append(rec)
    print('SEAL CREATURE', rec['destination'], rec['vertices'], 'verts', rec['triangles'], 'tris')


# 1. Green Sea Turtle (tag09 in 8.0 .. 8.86)
turtle_file = assets / '05_Green_Turtle/H35_V01/Animation_V01/Turtle_Cruise.glb'
tv, _, tf, _, tmorphs = read(turtle_file)
trgb, tw, th = sample_linear_albedo(turtle_file)
tmid = (tv.min(0) + tv.max(0)) * 0.5
tpos = (tv - tmid)[:, [2, 1, 0]] * np.array([-1.0, 1.0, 1.0], dtype=np.float32)
flip_disp = np.linalg.norm(tmorphs[0], axis=1) + np.linalg.norm(tmorphs[2], axis=1)
tmask = np.clip(flip_disp / max(1e-4, float(np.percentile(flip_disp, 99))), 0.0, 1.0)
seal_creature('turtle', turtle_file, tpos, tf, trgb, 8.0, tmask, f'{tw}x{th} turtle +X forward, tag09=8.0+0.86*w')

# 2. Manta Ray (tag09 in 10.0 .. 10.86)
manta_file = assets / '03_Manta_Ray/H35_V01/Animation_Lab_V01/Export/Manta_Animated.glb'
mv, _, mf, _, _ = read(manta_file)
mrgb, mw, mh = sample_linear_albedo(manta_file)
# Find yaw angle where wingtips sit symmetrically on +/-Z and wide cephalic disc faces +X (thin tail faces -X)
best_score, best_ang = -1e9, 0.0
for deg in range(0, 360, 1):
    a = math.radians(deg)
    ca, sa = math.cos(-a), math.sin(-a)
    rx_t = mv[:, 0] * ca - mv[:, 2] * sa
    rz_t = mv[:, 0] * sa + mv[:, 2] * ca
    tail_spread = float(np.std(rz_t[rx_t < -0.32])) if np.any(rx_t < -0.32) else 9.9
    front_span = float(np.ptp(rz_t[(rx_t > 0.0) & (rx_t < 0.35)])) if np.any(rx_t > 0.0) else 0.0
    tip_sym = abs(float(rx_t[np.argmax(rz_t)] - rx_t[np.argmin(rz_t)]))
    if front_span > 0.72 and tail_spread < 0.14:
        score = -2.0 * tip_sym - tail_spread
        if score > best_score:
            best_score, best_ang = score, -a
c, s = math.cos(best_ang), math.sin(best_ang)
mpos = np.column_stack((mv[:, 0] * c - mv[:, 2] * s, mv[:, 1], mv[:, 0] * s + mv[:, 2] * c)).astype(np.float32)
mpos -= (mpos.min(0) + mpos.max(0)) * 0.5
# Fine-align directly on front cephalic lobes so nose points dead straight +X
head_pts = mpos[mpos[:, 0] > 0.24]
if len(head_pts) > 20:
    hx, hz = float(head_pts[:, 0].mean()), float(head_pts[:, 2].mean())
    ha = -math.atan2(hz, hx)
    ch, sh_ = math.cos(ha), math.sin(ha)
    mpos = np.column_stack((mpos[:, 0] * ch - mpos[:, 2] * sh_, mpos[:, 1], mpos[:, 0] * sh_ + mpos[:, 2] * ch)).astype(np.float32)
    mpos -= (mpos.min(0) + mpos.max(0)) * 0.5
# Roll-level across wings & pitch-level along central disc so rest pose is flat and symmetrical
wing_band = (mpos[:, 0] > -0.18) & (np.abs(mpos[:, 2]) > 0.14)
roll_slope = float(np.polyfit(mpos[wing_band, 2], mpos[wing_band, 1], 1)[0])
roll_ang = -math.atan(roll_slope)
cr, sr = math.cos(roll_ang), math.sin(roll_ang)
mpos = np.column_stack((mpos[:, 0], mpos[:, 1] * cr - mpos[:, 2] * sr, mpos[:, 1] * sr + mpos[:, 2] * cr)).astype(np.float32)
spine_band = (np.abs(mpos[:, 2]) < 0.14) & (mpos[:, 0] > -0.22)
pitch_slope = float(np.polyfit(mpos[spine_band, 0], mpos[spine_band, 1], 1)[0])
pitch_ang = -math.atan(pitch_slope)
cp, sp_ = math.cos(pitch_ang), math.sin(pitch_ang)
mpos = np.column_stack((mpos[:, 0] * cp - mpos[:, 1] * sp_, mpos[:, 0] * sp_ + mpos[:, 1] * cp, mpos[:, 2])).astype(np.float32)
# Remove static antisymmetric wing curl (odd poly in z) without compressing fin volume
curl_band = (mpos[:, 0] > -0.22) & (np.abs(mpos[:, 2]) > 0.08)
zc_m = mpos[curl_band, 2]
yc_m = mpos[curl_band, 1]
A_odd = np.column_stack((zc_m, zc_m ** 3))
coef_odd, *_ = np.linalg.lstsq(A_odd, yc_m, rcond=None)
odd_lift = coef_odd[0] * mpos[:, 2] + coef_odd[1] * (mpos[:, 2] ** 3)
u_front = np.clip((mpos[:, 0] + 0.25) / 0.14, 0.0, 1.0)
u_wing_lat = np.clip((np.abs(mpos[:, 2]) - 0.06) / 0.14, 0.0, 1.0)
mpos[:, 1] -= odd_lift * (u_front * u_front * (3.0 - 2.0 * u_front)) * (u_wing_lat * u_wing_lat * (3.0 - 2.0 * u_wing_lat))
mpos -= (mpos.min(0) + mpos.max(0)) * 0.5
half_span = max(0.25, float(np.max(np.abs(mpos[:, 2]))))
u_span = np.clip((np.abs(mpos[:, 2]) - 0.09) / (half_span - 0.09), 0.0, 1.0)
wing_w = (u_span * u_span * (3.0 - 2.0 * u_span)) * np.clip((mpos[:, 0] + 0.28) / 0.14, 0.0, 1.0)
seal_creature('manta', manta_file, mpos, mf, mrgb, 10.0, wing_w, f'{mw}x{mh} manta leveled +X forward, tag09=10.0+0.86*w')

# 3. Blacktip Reef Shark (tag09 in 12.0 .. 12.86)
shark_file = assets / '02_Blacktip_Reef_Shark/H35_V01/Animation_V01/Shark_Cruise.glb'
sv, _, sf, _, _ = read(shark_file)
srgb, sw, sh = sample_linear_albedo(shark_file)
spos = (sv - (sv.min(0) + sv.max(0)) * 0.5)[:, [2, 1, 0]] * np.array([-1.0, 1.0, 1.0], dtype=np.float32)
shark_u = np.clip((float(spos[:, 0].max()) - spos[:, 0]) / max(1e-4, float(np.ptp(spos[:, 0]))) - 0.24, 0.0, 0.76) / 0.76
seal_creature('shark', shark_file, spos, sf, srgb, 12.0, shark_u, f'{sw}x{sh} shark +X forward, tag09=12.0+0.86*u')

# 4. Humpback Whale (tag09 in 13.0 .. 13.86)
# Source: +Z is head/pectorals, -Z is fluke, +Y is up -> map (z, y, -x), level head/trunk pitch & yaw,
# smoothly straighten the rear spine centerline (removing both downward arch & lateral curl) with no stretch.
whale_file = assets / '01_Humpback_Whale/H35_V01/Animation_V01/Whale_Cruise.glb'
wv, _, wf, _, _ = read(whale_file)
wrgb, ww, wh = sample_linear_albedo(whale_file)
wpos = (wv - (wv.min(0) + wv.max(0)) * 0.5)[:, [2, 1, 0]] * np.array([1.0, 1.0, -1.0], dtype=np.float32)

# Level anterior trunk (x > -0.08, near midline) in pitch (XY) and yaw (XZ)
front_trunk = (np.abs(wpos[:, 2]) < 0.14) & (wpos[:, 0] > -0.08)
p_slope = float(np.polyfit(wpos[front_trunk, 0], wpos[front_trunk, 1], 1)[0])
pa = -math.atan(p_slope)
cpw, spw = math.cos(pa), math.sin(pa)
wpos = np.column_stack((wpos[:, 0] * cpw - wpos[:, 1] * spw, wpos[:, 0] * spw + wpos[:, 1] * cpw, wpos[:, 2])).astype(np.float32)

y_slope_w = float(np.polyfit(wpos[front_trunk, 0], wpos[front_trunk, 2], 1)[0])
ya = -math.atan(y_slope_w)
cyw, syw = math.cos(ya), math.sin(ya)
wpos = np.column_stack((wpos[:, 0] * cyw - wpos[:, 2] * syw, wpos[:, 1], wpos[:, 0] * syw + wpos[:, 2] * cyw)).astype(np.float32)

# Sample rear torso/tail spine centerline behind x_hinge = -0.04 and fit smooth C0/C1 quadratic curves in (y, z)
x_hinge = -0.04
x_min_w = float(wpos[:, 0].min())
edges_w = np.linspace(x_hinge, x_min_w, 7)
d_bins, cy_bins, cz_bins = [], [], []
y0_hinge = float(np.median(wpos[(np.abs(wpos[:, 2]) < 0.14) & (wpos[:, 0] > -0.08) & (wpos[:, 0] < 0.04), 1]))
z0_hinge = float(np.median(wpos[(np.abs(wpos[:, 2]) < 0.14) & (wpos[:, 0] > -0.08) & (wpos[:, 0] < 0.04), 2]))
for lo_x, hi_x in zip(edges_w[1:], edges_w[:-1]):
    mask_b = (np.abs(wpos[:, 2] - z0_hinge) < 0.24) & (wpos[:, 0] >= lo_x) & (wpos[:, 0] <= hi_x)
    if np.count_nonzero(mask_b) >= 12:
        xc_b = float(np.median(wpos[mask_b, 0]))
        d_bins.append(max(0.0, x_hinge - xc_b))
        cy_bins.append(float(np.median(wpos[mask_b, 1])) - y0_hinge)
        cz_bins.append(float(np.median(wpos[mask_b, 2])) - z0_hinge)

d_arr = np.asarray(d_bins, dtype=np.float64)
cy_arr = np.asarray(cy_bins, dtype=np.float64)
cz_arr = np.asarray(cz_bins, dtype=np.float64)
A_w = np.column_stack((d_arr ** 2, d_arr))
ay_w, by_w = np.linalg.lstsq(A_w, cy_arr, rcond=None)[0]
az_w, bz_w = np.linalg.lstsq(A_w, cz_arr, rcond=None)[0]

d_v = np.maximum(0.0, x_hinge - wpos[:, 0]).astype(np.float64)
ramp_d = np.clip(d_v / 0.12, 0.0, 1.0)
ramp_s = ramp_d * ramp_d * (3.0 - 2.0 * ramp_d)
cy_fit = ay_w * (d_v ** 2) + by_w * d_v
cz_fit = az_w * (d_v ** 2) + bz_w * d_v
slope_y = -(2.0 * ay_w * d_v + by_w)
ang_y = -np.arctan(slope_y) * 0.72 * ramp_s
ca_y, sa_y = np.cos(ang_y), np.sin(ang_y)
y_rel = wpos[:, 1] - (y0_hinge + cy_fit)
dx_loc = np.zeros_like(y_rel)
x_out = np.where(d_v > 0.0, wpos[:, 0] + dx_loc * ca_y - y_rel * sa_y, wpos[:, 0])
y_out = np.where(d_v > 0.0, (y0_hinge + cy_fit) + dx_loc * sa_y + y_rel * ca_y - cy_fit * ramp_s, wpos[:, 1])
z_out = np.where(d_v > 0.0, wpos[:, 2] - cz_fit * ramp_s, wpos[:, 2])
wpos = np.column_stack((x_out, y_out, z_out)).astype(np.float32)

# Un-roll twisted caudal fluke back to flat horizontal (+-Z) around the peduncle axis
fluke_pts = wpos[wpos[:, 0] < -0.36]
_, evec2_f = np.linalg.eigh(np.cov(fluke_pts[:, [1, 2]].T))
major_yz = evec2_f[:, 1].copy()
if major_yz[1] < 0.0:
    major_yz = -major_yz
fluke_roll = math.atan2(float(major_yz[0]), float(major_yz[1]))
ped_pts = wpos[(wpos[:, 0] < -0.22) & (wpos[:, 0] > -0.38)]
y_ped = float(np.median(ped_pts[:, 1]))
z_ped = float(np.median(ped_pts[:, 2]))
u_roll = np.clip((-0.14 - wpos[:, 0]) / 0.24, 0.0, 1.0)
s_roll = u_roll * u_roll * (3.0 - 2.0 * u_roll)
ang_roll = fluke_roll * s_roll
cr_f, sr_f = np.cos(ang_roll), np.sin(ang_roll)
dy_f = wpos[:, 1] - y_ped
dz_f = wpos[:, 2] - z_ped
wpos[:, 1] = y_ped + dy_f * cr_f - dz_f * sr_f
wpos[:, 2] = z_ped + dy_f * sr_f + dz_f * cr_f
# Re-center the un-rolled fluke onto the spine midline (z=z_ped) without disturbing anterior torso
z_fluke_mid = 0.5 * (float(wpos[wpos[:, 0] < -0.36, 2].min()) + float(wpos[wpos[:, 0] < -0.36, 2].max()))
wpos[:, 2] -= (z_fluke_mid - z_ped) * s_roll

# Abduct/lift steeply drooping pectoral flippers into a natural ~15-deg gliding dihedral
for side_s in (1.0, -1.0):
    x_sh, y_sh, z_sh = 0.28, 0.00, side_s * 0.11
    u_lat = np.clip((side_s * wpos[:, 2] - 0.09) / 0.08, 0.0, 1.0)
    u_x = np.clip((wpos[:, 0] + 0.02) / 0.10, 0.0, 1.0) * (1.0 - np.clip((wpos[:, 0] - 0.36) / 0.08, 0.0, 1.0))
    u_y = 1.0 - np.clip((wpos[:, 1] - 0.01) / 0.07, 0.0, 1.0)
    s_lat = u_lat * u_lat * (3.0 - 2.0 * u_lat)
    s_x = u_x * u_x * (3.0 - 2.0 * u_x)
    s_y = u_y * u_y * (3.0 - 2.0 * u_y)
    w_pec = s_lat * s_x * s_y
    lift_ang = math.radians(34.0) * w_pec
    cl_p, sl_p = np.cos(lift_ang), np.sin(lift_ang)
    dy_p = wpos[:, 1] - y_sh
    dz_out = side_s * (wpos[:, 2] - z_sh)
    wpos[:, 1] = np.where(w_pec > 0.0, y_sh + dy_p * cl_p + dz_out * sl_p, wpos[:, 1])
    wpos[:, 2] = np.where(w_pec > 0.0, z_sh + side_s * (-dy_p * sl_p + dz_out * cl_p), wpos[:, 2])

wpos -= (wpos.min(0) + wpos.max(0)) * 0.5
fluke_post = wpos[wpos[:, 0] < -0.36]
_, evec2_p = np.linalg.eigh(np.cov(fluke_post[:, [1, 2]].T))
maj_post = evec2_p[:, 1].copy()
if maj_post[1] < 0.0:
    maj_post = -maj_post
fluke_deg_post = math.degrees(math.atan2(float(maj_post[0]), float(maj_post[1])))
print('WHALE leveled bounds:', wpos.min(0).round(3), wpos.max(0).round(3), 'span:', np.ptp(wpos, 0).round(3))
print(f'  fluke_post: spanY={np.ptp(fluke_post[:,1]):.3f} spanZ={np.ptp(fluke_post[:,2]):.3f} roll_deg={fluke_deg_post:+.1f} (was {math.degrees(fluke_roll):+.1f})')
for side_s, lbl_s in ((1.0, 'LEFT'), (-1.0, 'RIGHT')):
    pv_p = wpos[(wpos[:, 0] > -0.02) & (wpos[:, 0] < 0.36) & (wpos[:, 1] < 0.08) & (side_s * wpos[:, 2] > 0.09)]
    sh_p = pv_p[np.argmax(pv_p[:, 1])]; tip_p = pv_p[np.argmax(side_s * pv_p[:, 2])]
    drop_p = math.degrees(math.atan2(float(sh_p[1] - tip_p[1]), abs(float(tip_p[2] - sh_p[2]))))
    print(f'  pec_{lbl_s}_post: |z|max={np.abs(pv_p[:,2]).max():.3f} y=[{pv_p[:,1].min():.3f},{pv_p[:,1].max():.3f}] drop_deg={drop_p:.1f}')
for bx0, bx1 in zip(np.linspace(wpos[:, 0].min(), wpos[:, 0].max(), 7)[:-1], np.linspace(wpos[:, 0].min(), wpos[:, 0].max(), 7)[1:]):
    mb = (wpos[:, 0] >= bx0) & (wpos[:, 0] <= bx1)
    if np.any(mb):
        print(f'  whale x=[{bx0:+.2f},{bx1:+.2f}] n={int(np.count_nonzero(mb)):4d} y=[{wpos[mb,1].min():+.2f},{wpos[mb,1].max():+.2f}] z=[{wpos[mb,2].min():+.2f},{wpos[mb,2].max():+.2f}]')

x_max_w = float(wpos[:, 0].max())
x_len_w = max(1e-4, float(np.ptp(wpos[:, 0])))
whale_u = np.clip((x_max_w - wpos[:, 0]) / x_len_w, 0.0, 1.0)
seal_creature('whale', whale_file, wpos, wf, wrgb, 13.0, whale_u, f'{ww}x{wh} whale leveled & spine-straightened +X forward, tag09=13.0+0.86*u')

(qa / 'creatures-source.json').write_text(json.dumps(records, indent=1))
print('Wrote creatures-source.json')
