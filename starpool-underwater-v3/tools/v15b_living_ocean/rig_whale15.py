"""Build a 12-bone glTF 2.0 rigged + skinned Humpback Whale (`s03_whale_rigged.glb`)
with phase-delayed cetacean dorsoventral spine wave, hydrofoil fluke feathering,
counter-oscillating head/chest & underwater-flight pectorals, plus 4-phase LBS visual QA."""
import io
import json
import math
import struct
from pathlib import Path
import numpy as np
from PIL import Image, ImageDraw

ROOT = Path(__file__).resolve().parents[2]
EXP = Path(__file__).resolve().parent
RAW_WHALE = ROOT / "03_3D_Assets/01_Humpback_Whale/H35_V01/Animation_V01/Whale_Cruise.glb"
OUT_DIR = EXP / "models_cache"
OUT_DIR.mkdir(parents=True, exist_ok=True)
OUT_GLB = OUT_DIR / "s03_whale_rigged.glb"
QA_IMG = ROOT / "06_QA/Sea03/v15b_living_ocean/whale-rig-check.png"


def load_raw_whale(path: Path):
    raw = path.read_bytes()
    sz = struct.unpack_from("<I", raw, 12)[0]
    g = json.loads(raw[20:20 + sz])
    buf = raw[28 + sz:]

    def acc(i):
        a = g["accessors"][i]
        bv = g["bufferViews"][a["bufferView"]]
        dt = {5126: "<f4", 5125: "<u4", 5123: "<u2", 5121: "u1"}[a["componentType"]]
        n = {"SCALAR": 1, "VEC2": 2, "VEC3": 3, "VEC4": 4}[a["type"]]
        off = bv.get("byteOffset", 0) + a.get("byteOffset", 0)
        return np.frombuffer(buf[off:off + a["count"] * n * np.dtype(dt).itemsize], dt).reshape(-1, n).copy()

    prim = g["meshes"][0]["primitives"][0]
    pos = acc(prim["attributes"]["POSITION"]).astype(np.float64)
    uv = acc(prim["attributes"]["TEXCOORD_0"]).astype(np.float32)
    tri = acc(prim["indices"]).reshape(-1, 3).astype(np.uint32)
    imix = g["textures"][g["materials"][0]["pbrMetallicRoughness"]["baseColorTexture"]["index"]]["source"]
    bv_im = g["bufferViews"][g["images"][imix]["bufferView"]]
    im_bytes = buf[bv_im.get("byteOffset", 0):bv_im.get("byteOffset", 0) + bv_im["byteLength"]]
    img = Image.open(io.BytesIO(im_bytes)).convert("RGB")
    return pos, uv, tri, img


def calibrate_rest_pose(wv: np.ndarray, tri: np.ndarray):
    # Match exact verified +X snout, +Y dorsal up, +Z right orientation & cruising rest geometry
    wpos = (wv - (wv.min(0) + wv.max(0)) * 0.5)[:, [2, 1, 0]] * np.array([1.0, 1.0, -1.0])

    # Level anterior trunk (x > -0.08, midline) in pitch & yaw
    front = (np.abs(wpos[:, 2]) < 0.14) & (wpos[:, 0] > -0.08)
    pa = -math.atan(float(np.polyfit(wpos[front, 0], wpos[front, 1], 1)[0]))
    cpw, spw = math.cos(pa), math.sin(pa)
    wpos = np.column_stack((wpos[:, 0] * cpw - wpos[:, 1] * spw, wpos[:, 0] * spw + wpos[:, 1] * cpw, wpos[:, 2]))

    ya = -math.atan(float(np.polyfit(wpos[front, 0], wpos[front, 2], 1)[0]))
    cyw, syw = math.cos(ya), math.sin(ya)
    wpos = np.column_stack((wpos[:, 0] * cyw - wpos[:, 2] * syw, wpos[:, 1], wpos[:, 0] * syw + wpos[:, 2] * cyw))

    # Dense 1D S-curve spine centerline removal behind x_hinge = -0.02 (fixes lateral S-kink in peduncle)
    x_hinge = -0.02
    x_ped_end = -0.40
    y0_h = float(np.median(wpos[(np.abs(wpos[:, 2]) < 0.14) & (wpos[:, 0] > -0.06) & (wpos[:, 0] < 0.06), 1]))
    z0_h = float(np.median(wpos[(np.abs(wpos[:, 2]) < 0.14) & (wpos[:, 0] > -0.06) & (wpos[:, 0] < 0.06), 2]))
    xs_grid = np.linspace(x_hinge, x_ped_end, 18)
    valid_x, valid_cy, valid_cz = [x_hinge], [0.0], [0.0]
    for xi in xs_grid[1:]:
        mb = (np.abs(wpos[:, 0] - xi) < 0.028)
        if np.count_nonzero(mb) >= 12:
            # Exclude wide fluke blades by clipping IQR
            ys_b, zs_b = wpos[mb, 1], wpos[mb, 2]
            ym = float(np.median(ys_b))
            zm = float(np.median(zs_b))
            valid_x.append(float(xi))
            valid_cy.append(ym - y0_h)
            valid_cz.append(zm - z0_h)
    vx = np.asarray(valid_x[::-1], dtype=np.float64)
    vcy = np.asarray(valid_cy[::-1], dtype=np.float64)
    vcz = np.asarray(valid_cz[::-1], dtype=np.float64)
    # 5-point degree-3 polynomial fit (d = x_hinge - x) preserves smooth C2 tangents without noise
    vd = np.maximum(0.0, x_hinge - vx)
    A_w = np.column_stack((vd ** 4, vd ** 3, vd ** 2, vd))
    cy_coef = np.linalg.lstsq(A_w, vcy, rcond=None)[0]
    cz_coef = np.linalg.lstsq(A_w, vcz, rcond=None)[0]
    # Softly decay tangent slope behind x_ped_end (-0.40) so fluke doesn't shoot away
    d_v = np.maximum(0.0, x_hinge - wpos[:, 0])
    d_clamped = np.minimum(d_v, x_hinge - x_ped_end)
    d_tail_ext = np.maximum(0.0, d_v - (x_hinge - x_ped_end))
    rd = np.clip(d_v / 0.10, 0.0, 1.0)
    rs = rd * rd * (3.0 - 2.0 * rd)
    cy_at_end = sum(cy_coef[k] * ((x_hinge - x_ped_end) ** (4 - k)) for k in range(4))
    dcy_at_end = sum((4 - k) * cy_coef[k] * ((x_hinge - x_ped_end) ** (3 - k)) for k in range(4))
    cz_at_end = sum(cz_coef[k] * ((x_hinge - x_ped_end) ** (4 - k)) for k in range(4))
    dcz_at_end = sum((4 - k) * cz_coef[k] * ((x_hinge - x_ped_end) ** (3 - k)) for k in range(4))
    cy_fit = np.where(
        d_v <= (x_hinge - x_ped_end),
        cy_coef[0] * (d_clamped ** 4) + cy_coef[1] * (d_clamped ** 3) + cy_coef[2] * (d_clamped ** 2) + cy_coef[3] * d_clamped,
        cy_at_end + dcy_at_end * d_tail_ext * 0.45,
    )
    cz_fit = np.where(
        d_v <= (x_hinge - x_ped_end),
        cz_coef[0] * (d_clamped ** 4) + cz_coef[1] * (d_clamped ** 3) + cz_coef[2] * (d_clamped ** 2) + cz_coef[3] * d_clamped,
        cz_at_end + dcz_at_end * d_tail_ext * 0.35,
    )
    slope_y = -(4 * cy_coef[0] * (d_clamped ** 3) + 3 * cy_coef[1] * (d_clamped ** 2) + 2 * cy_coef[2] * d_clamped + cy_coef[3])
    ang_y = -np.arctan(slope_y) * 0.65 * rs
    ca_y, sa_y = np.cos(ang_y), np.sin(ang_y)
    y_rel = wpos[:, 1] - (y0_h + cy_fit)
    wpos = np.column_stack((
        np.where(d_v > 0.0, wpos[:, 0] - y_rel * sa_y, wpos[:, 0]),
        np.where(d_v > 0.0, (y0_h + cy_fit) + y_rel * ca_y - cy_fit * rs, wpos[:, 1]),
        np.where(d_v > 0.0, wpos[:, 2] - cz_fit * rs, wpos[:, 2]),
    ))

    # Un-roll twisted caudal fluke around its OWN centroid (y_fc, z_fc) so un-rolling causes zero lateral swing,
    # then smoothly align every rear peduncle/fluke cross-section onto the Z=0 midline.
    fluke_pts = wpos[wpos[:, 0] < -0.36]
    _, evec2_f = np.linalg.eigh(np.cov(fluke_pts[:, [1, 2]].T))
    maj = evec2_f[:, 1].copy()
    if maj[1] < 0.0:
        maj = -maj
    fluke_roll = math.atan2(float(maj[0]), float(maj[1]))
    y_fc, z_fc = float(np.median(fluke_pts[:, 1])), float(np.median(fluke_pts[:, 2]))
    u_r = np.clip((-0.16 - wpos[:, 0]) / 0.22, 0.0, 1.0)
    s_r = u_r * u_r * (3.0 - 2.0 * u_r)
    cr_f, sr_f = np.cos(fluke_roll * s_r), np.sin(fluke_roll * s_r)
    dy_f, dz_f = wpos[:, 1] - y_fc, wpos[:, 2] - z_fc
    wpos[:, 1] = y_fc + dy_f * cr_f - dz_f * sr_f
    wpos[:, 2] = z_fc + dy_f * sr_f + dz_f * cr_f

    # Smooth piecewise-linear centerline removal in Z so rear torso + peduncle + fluke sit symmetrically on Z=0
    sx_pts = [-0.04, -0.14, -0.24, -0.34, -0.44, -0.60]
    sz_pts = [0.0]
    for xi in sx_pts[1:-1]:
        mb = np.abs(wpos[:, 0] - xi) < 0.045
        sz_pts.append(float(np.median(wpos[mb, 2])) - z0_h if np.any(mb) else sz_pts[-1])
    flk_m = wpos[:, 0] < -0.42
    z_flk_ctr = 0.5 * (float(wpos[flk_m, 2].min()) + float(wpos[flk_m, 2].max())) - z0_h if np.any(flk_m) else sz_pts[-1]
    sz_pts.append(z_flk_ctr)
    # np.interp expects increasing xp -> pass reversed arrays
    z_shift = np.interp(wpos[:, 0], sx_pts[::-1], sz_pts[::-1])
    wpos[:, 2] -= z_shift * np.where(wpos[:, 0] < -0.04, 1.0, 0.0)

    # Lift & abduct pectoral wings into natural cruising dihedral
    for side_s in (1.0, -1.0):
        x_sh, y_sh, z_sh = 0.28, 0.00, side_s * 0.11
        u_lat = np.clip((side_s * wpos[:, 2] - 0.09) / 0.08, 0.0, 1.0)
        u_x = np.clip((wpos[:, 0] + 0.02) / 0.10, 0.0, 1.0) * (1.0 - np.clip((wpos[:, 0] - 0.36) / 0.08, 0.0, 1.0))
        u_y = 1.0 - np.clip((wpos[:, 1] - 0.01) / 0.07, 0.0, 1.0)
        w_pec = (u_lat * u_lat * (3.0 - 2.0 * u_lat)) * (u_x * u_x * (3.0 - 2.0 * u_x)) * (u_y * u_y * (3.0 - 2.0 * u_y))
        lift = math.radians(34.0) * w_pec
        cl, sl = np.cos(lift), np.sin(lift)
        dy_p, dz_o = wpos[:, 1] - y_sh, side_s * (wpos[:, 2] - z_sh)
        wpos[:, 1] = np.where(w_pec > 0.0, y_sh + dy_p * cl + dz_o * sl, wpos[:, 1])
        wpos[:, 2] = np.where(w_pec > 0.0, z_sh + side_s * (-dy_p * sl + dz_o * cl), wpos[:, 2])

    # Clean degenerate triangles & center bbox
    fc = wpos[tri]
    area = np.linalg.norm(np.cross(fc[:, 1] - fc[:, 0], fc[:, 2] - fc[:, 0]), axis=1)
    tri = tri[area > 1e-10]
    wpos -= (wpos.min(0) + wpos.max(0)) * 0.5

    # Smooth area-weighted vertex normals
    normals = np.zeros_like(wpos, dtype=np.float64)
    p0, p1, p2 = wpos[tri[:, 0]], wpos[tri[:, 1]], wpos[tri[:, 2]]
    fn = np.cross(p1 - p0, p2 - p0)
    np.add.at(normals, tri[:, 0], fn)
    np.add.at(normals, tri[:, 1], fn)
    np.add.at(normals, tri[:, 2], fn)
    nlen = np.linalg.norm(normals, axis=1, keepdims=True)
    normals = np.where(nlen > 1e-8, normals / np.maximum(nlen, 1e-8), np.array([[0.0, 1.0, 0.0]]))
    return wpos.astype(np.float32), normals.astype(np.float32), tri


def color_grade_texture(img: Image.Image) -> bytes:
    # Resize 2K -> 1K for fast GLB decode & low VRAM, and harmonize cool deep-pelagic palette
    if max(img.size) > 1024:
        img = img.resize((1024, 1024), Image.LANCZOS)
    arr = np.asarray(img, dtype=np.float32) / 255.0
    arr[..., 0] = np.clip(arr[..., 0] * 0.62, 0.0, 1.0)
    arr[..., 1] = np.clip(arr[..., 1] * 0.78, 0.0, 1.0)
    arr[..., 2] = np.clip(arr[..., 2] * 0.92, 0.0, 1.0)
    out_im = Image.fromarray(np.round(arr * 255.0).astype(np.uint8))
    buf = io.BytesIO()
    out_im.save(buf, format="PNG", optimize=True)
    return buf.getvalue()


def smoothstep(edge0, edge1, x):
    t = np.clip((x - edge0) / max(1e-6, edge1 - edge0), 0.0, 1.0)
    return t * t * (3.0 - 2.0 * t)


def build_skin_weights(pos: np.ndarray, joint_pos: np.ndarray):
    # 12 joints:
    # 0:Root, 1:Head, 2:Spine1, 3:Spine2, 4:Spine3, 5:Peduncle1, 6:Peduncle2, 7:Fluke,
    # 8:Pec_L_Upper, 9:Pec_L_Tip, 10:Pec_R_Upper, 11:Pec_R_Tip
    n_v = len(pos)
    raw_w = np.zeros((n_v, 12), dtype=np.float64)

    x, y, z = pos[:, 0], pos[:, 1], pos[:, 2]

    # Axial chain joints along X (indices 1, 0, 2..7 sorted by X: Head(+0.36) .. Fluke(-0.57))
    spine_ids = [1, 0, 2, 3, 4, 5, 6, 7]
    spine_xs = joint_pos[spine_ids, 0]
    sigma_spine = np.array([0.13, 0.12, 0.105, 0.105, 0.10, 0.09, 0.08, 0.085])

    for k, jid in enumerate(spine_ids):
        raw_w[:, jid] = np.exp(-0.5 * ((x - spine_xs[k]) / sigma_spine[k]) ** 2)
    # Clamp ahead of Head to Head, behind Fluke to Fluke
    raw_w[:, 1] += smoothstep(spine_xs[0], spine_xs[0] + 0.15, x) * 1.5
    raw_w[:, 7] += smoothstep(spine_xs[-1], spine_xs[-1] - 0.10, x) * 1.5

    # Pectoral wing weights (mask strictly on laterally flaring flippers)
    for side_s, j_up, j_tip in ((1.0, 8, 9), (-1.0, 10, 11)):
        az = side_s * z
        m_wing = (
            smoothstep(0.11, 0.19, az)
            * smoothstep(-0.02, 0.08, x)
            * (1.0 - smoothstep(0.36, 0.44, x))
            * (1.0 - smoothstep(0.01, 0.08, y))
        )
        u_span = np.clip((az - 0.12) / 0.27, 0.0, 1.0)
        w_up = m_wing * (1.0 - smoothstep(0.30, 0.85, u_span))
        w_tip = m_wing * smoothstep(0.25, 0.88, u_span)
        # Attenuate spine dominance proportionally where wing owns the vertex
        keep = 1.0 - 0.94 * m_wing
        raw_w[:, :8] *= keep[:, None]
        raw_w[:, j_up] = w_up
        raw_w[:, j_tip] = w_tip

    # Keep top-4 weights per vertex and normalize to exact sum 1.0
    top4_idx = np.argsort(-raw_w, axis=1)[:, :4]
    top4_w = np.take_along_axis(raw_w, top4_idx, axis=1)
    sums = np.sum(top4_w, axis=1, keepdims=True)
    top4_w = np.where(sums > 1e-8, top4_w / np.maximum(sums, 1e-8), np.array([[1.0, 0.0, 0.0, 0.0]]))
    top4_idx = np.where(sums > 1e-8, top4_idx, 0)
    return top4_idx.astype(np.uint8), top4_w.astype(np.float32)


def quat_axis_angle(axis, angle):
    ha = 0.5 * angle
    s = np.sin(ha)
    return np.column_stack((axis[0] * s, axis[1] * s, axis[2] * s, np.cos(ha))).astype(np.float32)


def quat_to_mat4(q):
    x, y, z, w = float(q[0]), float(q[1]), float(q[2]), float(q[3])
    xx, yy, zz = x * x, y * y, z * z
    xy, xz, yz = x * y, x * z, y * z
    wx, wy, wz = w * x, w * y, w * z
    return np.array([
        [1 - 2 * (yy + zz), 2 * (xy - wz), 2 * (xz + wy), 0.0],
        [2 * (xy + wz), 1 - 2 * (xx + zz), 2 * (yz - wx), 0.0],
        [2 * (xz - wy), 2 * (yz + wx), 1 - 2 * (xx + yy), 0.0],
        [0.0, 0.0, 0.0, 1.0],
    ], dtype=np.float64)


def verify_and_render_lbs(pos, tri, joint_pos, parents, joints_idx, joints_w, anim_t, anim_rot, anim_root_t):
    # Compute exact inverseBindMatrices (column-major matrices) & run forward Linear-Blend Skinning
    n_j = len(joint_pos)
    ibm_rowmajor = np.zeros((n_j, 4, 4), dtype=np.float64)
    local_rest = np.zeros((n_j, 3), dtype=np.float64)
    for j in range(n_j):
        ibm_rowmajor[j] = np.eye(4)
        ibm_rowmajor[j, :3, 3] = -joint_pos[j]
        p = parents[j]
        local_rest[j] = joint_pos[j] if p < 0 else (joint_pos[j] - joint_pos[p])

    def skin_at_frame(fi):
        G = np.zeros((n_j, 4, 4), dtype=np.float64)
        for j in range(n_j):
            T = np.eye(4)
            T[:3, 3] = anim_root_t[fi] if j == 0 else local_rest[j]
            R = quat_to_mat4(anim_rot[j][fi])
            L = T @ R
            p = parents[j]
            G[j] = L if p < 0 else (G[p] @ L)
        M_skin = np.array([G[j] @ ibm_rowmajor[j] for j in range(n_j)])  # (12, 4, 4)
        # Deform vertices
        v_h = np.column_stack((pos, np.ones(len(pos), dtype=np.float64)))
        out = np.zeros((len(pos), 3), dtype=np.float64)
        for k in range(4):
            jk = joints_idx[:, k]
            wk = joints_w[:, k:k + 1]
            Mk = M_skin[jk]  # (V, 4, 4)
            deformed = np.einsum("vij,vj->vi", Mk[:, :3, :], v_h)
            out += wk * deformed
        return out

    # Render 4-panel orthographic shaded contact sheet (0%, 25%, 50%, 75%)
    frames = [0, 37, 75, 112]
    panel_w, panel_h = 480, 320
    sheet = Image.new("RGB", (panel_w * 2, panel_h * 2), (10, 32, 54))
    dr = ImageDraw.Draw(sheet)

    for idx_f, fi in enumerate(frames):
        vp = skin_at_frame(fi)
        px0 = (idx_f % 2) * panel_w
        py0 = (idx_f // 2) * panel_h

        # Top view (upper third of panel, X horizontal, Z vertical) + Side view (lower two-thirds, X horizontal, Y vertical)
        scale_px = 315.0
        for mode, cy_off in (("side", py0 + 215.0), ("top", py0 + 78.0)):
            tri_v = vp[tri]
            if mode == "side":
                depth = tri_v[:, :, 2].mean(axis=1)
                n_dir = np.cross(tri_v[:, 1] - tri_v[:, 0], tri_v[:, 2] - tri_v[:, 0])
                n_dir /= np.maximum(1e-8, np.linalg.norm(n_dir, axis=1, keepdims=True))
                vis = n_dir[:, 2] > -0.15
                ux = tri_v[:, :, 0]
                uy = -tri_v[:, :, 1]
                light = np.clip(0.35 + 0.65 * (n_dir[:, 1] * 0.72 + n_dir[:, 2] * 0.55), 0.15, 1.0)
            else:
                depth = tri_v[:, :, 1].mean(axis=1)
                n_dir = np.cross(tri_v[:, 1] - tri_v[:, 0], tri_v[:, 2] - tri_v[:, 0])
                n_dir /= np.maximum(1e-8, np.linalg.norm(n_dir, axis=1, keepdims=True))
                vis = n_dir[:, 1] > -0.15
                ux = tri_v[:, :, 0]
                uy = tri_v[:, :, 2] * 0.62
                light = np.clip(0.35 + 0.65 * n_dir[:, 1], 0.15, 1.0)

            order = np.argsort(depth)
            for ti in order:
                if not vis[ti]:
                    continue
                pts = [(px0 + panel_w * 0.5 + float(ux[ti, c]) * scale_px, cy_off + float(uy[ti, c]) * scale_px) for c in range(3)]
                l_val = float(light[ti])
                col = (int(42 + 88 * l_val), int(105 + 102 * l_val), int(146 + 88 * l_val))
                dr.polygon(pts, fill=col)

        dr.text((px0 + 14, py0 + 10), f"Phase {int(fi / 150.0 * 100)}% (t={anim_t[fi]:.2f}s) top+side", fill=(195, 232, 246))

    QA_IMG.parent.mkdir(parents=True, exist_ok=True)
    sheet.save(QA_IMG)
    print("Wrote skeletal QA contact sheet:", QA_IMG)


def export_glb():
    wv, uv, tri, img = load_raw_whale(RAW_WHALE)
    pos, norm, tri = calibrate_rest_pose(wv, tri)
    png_bytes = color_grade_texture(img)

    # 12-Bone Hierarchy
    joint_names = [
        "Root", "Head", "Spine1", "Spine2", "Spine3",
        "Peduncle1", "Peduncle2", "Fluke",
        "Pec_L_Upper", "Pec_L_Tip", "Pec_R_Upper", "Pec_R_Tip",
    ]
    parents = [-1, 0, 0, 2, 3, 4, 5, 6, 0, 8, 0, 10]
    joint_pos = np.array([
        [0.08, 0.00, 0.00],   # 0 Root (mid-chest)
        [0.36, 0.00, 0.00],   # 1 Head
        [-0.06, 0.03, 0.00],  # 2 Spine1
        [-0.18, 0.06, 0.00],  # 3 Spine2
        [-0.30, 0.08, 0.00],  # 4 Spine3
        [-0.41, 0.09, 0.00],  # 5 Peduncle1
        [-0.50, 0.09, 0.00],  # 6 Peduncle2
        [-0.57, 0.09, 0.00],  # 7 Fluke
        [0.22, -0.02, 0.13],  # 8 Pec_L_Upper
        [0.16, -0.10, 0.30],  # 9 Pec_L_Tip
        [0.22, -0.02, -0.13], # 10 Pec_R_Upper
        [0.16, -0.10, -0.30], # 11 Pec_R_Tip
    ], dtype=np.float64)

    joints_idx, joints_w = build_skin_weights(pos, joint_pos)

    # Seamless 150-frame @ 30fps (5.0s) cetacean swim loop
    n_frames = 151
    times = np.linspace(0.0, 5.0, n_frames, dtype=np.float32)
    phi = np.linspace(0.0, 2.0 * math.pi, n_frames, dtype=np.float64)

    anim_root_t = np.zeros((n_frames, 3), dtype=np.float32)
    anim_root_t[:, 0] = float(joint_pos[0, 0])
    anim_root_t[:, 1] = float(joint_pos[0, 1]) + 0.022 * np.sin(phi + 0.40)
    anim_root_t[:, 2] = float(joint_pos[0, 2])

    anim_rot = [None] * 12
    z_axis = np.array([0.0, 0.0, 1.0])
    x_axis = np.array([1.0, 0.0, 0.0])

    # Root pitch counter-balance & Head nod
    anim_rot[0] = quat_axis_angle(z_axis, np.radians(-1.8) * np.sin(phi + 0.30))
    anim_rot[1] = quat_axis_angle(z_axis, np.radians(-2.5) * np.sin(phi + 0.50))

    # Spine1..Peduncle2 progressive phase-delayed dorsoventral wave (~42 deg lag per vertebra)
    spine_amps_deg = [2.5, 5.0, 8.0, 11.5, 14.5]
    for s_idx, jid in enumerate([2, 3, 4, 5, 6]):
        lag = math.radians(42.0) * (s_idx + 1)
        ang = np.radians(spine_amps_deg[s_idx]) * np.sin(phi - lag)
        anim_rot[jid] = quat_axis_angle(z_axis, ang)

    # Fluke: primary drive + ~85 deg hydrofoil pitch feathering
    fluke_lag = math.radians(42.0) * 6.0
    ang_fluke = (
        np.radians(16.5) * np.sin(phi - fluke_lag)
        + np.radians(13.0) * np.sin(phi - fluke_lag - math.radians(85.0))
    )
    anim_rot[7] = quat_axis_angle(z_axis, ang_fluke)

    # Underwater-flight pectorals (Right-hand rule around +X: negative X-rot lifts +Z left up; positive X-rot lifts -Z right up)
    anim_rot[8] = quat_axis_angle(x_axis, np.radians(-6.0) * np.sin(phi - 0.5))
    anim_rot[9] = quat_axis_angle(x_axis, np.radians(-10.0) * np.sin(phi - 0.5 - math.radians(60.0)))
    anim_rot[10] = quat_axis_angle(x_axis, np.radians(6.0) * np.sin(phi - 0.5))
    anim_rot[11] = quat_axis_angle(x_axis, np.radians(10.0) * np.sin(phi - 0.5 - math.radians(60.0)))

    # Enforce shortest-arc quaternion hemisphere continuity across animation curve
    for j in range(12):
        qs = anim_rot[j]
        for f in range(1, n_frames):
            if np.dot(qs[f - 1], qs[f]) < 0.0:
                qs[f] = -qs[f]

    verify_and_render_lbs(pos, tri, joint_pos, parents, joints_idx, joints_w, times, anim_rot, anim_root_t)

    # InverseBindMatrices in glTF column-major float32 layout
    ibm_gl = np.zeros((12, 16), dtype=np.float32)
    for j in range(12):
        M = np.eye(4, dtype=np.float64)
        M[:3, 3] = -joint_pos[j]
        ibm_gl[j] = M.T.astype(np.float32).ravel()

    # Build GLB binary buffer & bufferViews
    buf = bytearray()
    bvs = []
    accs = []

    def add_bv(data: bytes, target=None):
        while len(buf) % 4 != 0:
            buf.append(0)
        off = len(buf)
        buf.extend(data)
        bv = {"buffer": 0, "byteOffset": off, "byteLength": len(data)}
        if target is not None:
            bv["target"] = target
        bvs.append(bv)
        return len(bvs) - 1

    def add_acc(bv_id, comp_type, count, typ, mn=None, mx=None):
        a = {"bufferView": bv_id, "componentType": comp_type, "count": int(count), "type": typ}
        if mn is not None:
            a["min"] = [float(v) for v in mn]
        if mx is not None:
            a["max"] = [float(v) for v in mx]
        accs.append(a)
        return len(accs) - 1

    # Vertex & index data (note uint32 indices because len(tri)*3 ~ 60k)
    idx_flat = tri.ravel().astype(np.uint32)
    bv_idx = add_bv(idx_flat.tobytes(), 34963)
    acc_idx = add_acc(bv_idx, 5125, len(idx_flat), "SCALAR")

    bv_pos = add_bv(pos.tobytes(), 34962)
    acc_pos = add_acc(bv_pos, 5126, len(pos), "VEC3", pos.min(0), pos.max(0))

    bv_norm = add_bv(norm.tobytes(), 34962)
    acc_norm = add_acc(bv_norm, 5126, len(norm), "VEC3")

    bv_uv = add_bv(uv.tobytes(), 34962)
    acc_uv = add_acc(bv_uv, 5126, len(uv), "VEC2")

    bv_j = add_bv(joints_idx.tobytes(), 34962)
    acc_j = add_acc(bv_j, 5121, len(joints_idx), "VEC4")

    bv_w = add_bv(joints_w.tobytes(), 34962)
    acc_w = add_acc(bv_w, 5126, len(joints_w), "VEC4")

    bv_ibm = add_bv(ibm_gl.tobytes())
    acc_ibm = add_acc(bv_ibm, 5126, 12, "MAT4")

    bv_img = add_bv(png_bytes)

    # Animation accessors: 1 shared time accessor, 1 root translation accessor, 12 joint rotation accessors
    bv_time = add_bv(times.tobytes())
    acc_time = add_acc(bv_time, 5126, n_frames, "SCALAR", [float(times[0])], [float(times[-1])])

    bv_root_t = add_bv(anim_root_t.tobytes())
    acc_root_t = add_acc(bv_root_t, 5126, n_frames, "VEC3")

    acc_rots = []
    for j in range(12):
        bv_r = add_bv(anim_rot[j].tobytes())
        acc_rots.append(add_acc(bv_r, 5126, n_frames, "VEC4"))

    while len(buf) % 4 != 0:
        buf.append(0)

    # Build nodes: 0=WhaleRoot, 1=WhaleMesh, 2..13=12 Joints
    children_map = {j: [] for j in range(12)}
    for j, p in enumerate(parents):
        if p >= 0:
            children_map[p].append(2 + j)

    nodes = [
        {"name": "WhaleRoot", "children": [1, 2]},
        {"name": "WhaleMesh", "mesh": 0, "skin": 0},
    ]
    for j in range(12):
        p = parents[j]
        tr = joint_pos[j] if p < 0 else (joint_pos[j] - joint_pos[p])
        node = {
            "name": joint_names[j],
            "translation": [round(float(v), 6) for v in tr],
            "rotation": [0.0, 0.0, 0.0, 1.0],
            "scale": [1.0, 1.0, 1.0],
        }
        if children_map[j]:
            node["children"] = children_map[j]
        nodes.append(node)

    samplers = [{"input": acc_time, "interpolation": "LINEAR", "output": acc_root_t}]
    channels = [{"sampler": 0, "target": {"node": 2, "path": "translation"}}]
    for j in range(12):
        s_id = len(samplers)
        samplers.append({"input": acc_time, "interpolation": "LINEAR", "output": acc_rots[j]})
        channels.append({"sampler": s_id, "target": {"node": 2 + j, "path": "rotation"}})

    gltf = {
        "asset": {"version": "2.0", "generator": "StarPool-rig_whale15"},
        "scene": 0,
        "scenes": [{"name": "WhaleScene", "nodes": [0]}],
        "nodes": nodes,
        "meshes": [{
            "name": "HumpbackWhale",
            "primitives": [{
                "attributes": {
                    "POSITION": acc_pos,
                    "NORMAL": acc_norm,
                    "TEXCOORD_0": acc_uv,
                    "JOINTS_0": acc_j,
                    "WEIGHTS_0": acc_w,
                },
                "indices": acc_idx,
                "material": 0,
            }],
        }],
        "skins": [{
            "name": "WhaleArmature",
            "skeleton": 2,
            "joints": [2 + j for j in range(12)],
            "inverseBindMatrices": acc_ibm,
        }],
        "animations": [{
            "name": "Whale_Swim",
            "samplers": samplers,
            "channels": channels,
        }],
        "materials": [{
            "name": "Whale_PBR",
            "doubleSided": True,
            "pbrMetallicRoughness": {
                "baseColorTexture": {"index": 0},
                "metallicFactor": 0.0,
                "roughnessFactor": 0.78,
            },
        }],
        "textures": [{"sampler": 0, "source": 0}],
        "images": [{"mimeType": "image/png", "bufferView": bv_img}],
        "samplers": [{"magFilter": 9729, "minFilter": 9987, "wrapS": 10497, "wrapT": 10497}],
        "accessors": accs,
        "bufferViews": bvs,
        "buffers": [{"byteLength": len(buf)}],
    }

    j_bytes = json.dumps(gltf, separators=(",", ":")).encode("utf-8")
    while len(j_bytes) % 4 != 0:
        j_bytes += b" "

    total_len = 12 + 8 + len(j_bytes) + 8 + len(buf)
    with OUT_GLB.open("wb") as f:
        f.write(struct.pack("<III", 0x46546C67, 2, total_len))
        f.write(struct.pack("<II", len(j_bytes), 0x4E4F534A))
        f.write(j_bytes)
        f.write(struct.pack("<II", len(buf), 0x004E4942))
        f.write(buf)

    print(f"RIGGED WHALE READY: {OUT_GLB} ({total_len} bytes, verts={len(pos)}, tris={len(tri)}, joints=12, frames={n_frames})")


if __name__ == "__main__":
    export_glb()
