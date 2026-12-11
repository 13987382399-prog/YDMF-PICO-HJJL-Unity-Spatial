"""
TASK 02 (V3.1) — Bézier Curve + Ribbon Mesh Seagrass / Kelp Generator.
Fixes from Visual QA Test 4:
  - Stronger graceful S-curves, arched concave cross-sections & pronounced helical twist (110°–230°)
    so BOTH front and side views look like flowing underwater kelp ribbons (zero stiff sword-like blades!)
  - Smooth rounded root sheaths recessed cleanly into seabed
  - Curated TASK 06 foreground framing groves + open central sunlit sand corridor
"""
import math
import os
import random
import sys
import bpy
import bmesh
from mathutils import Vector

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from v3_common import (
    SEED,
    clear_scene,
    create_placeholder_mat,
    export_glb,
    terrain_height_world,
    world_to_blender,
)


def eval_cubic_bezier(p0, p1, p2, p3, t):
    u = 1.0 - t
    return (
        p0 * (u * u * u)
        + p1 * (3.0 * u * u * t)
        + p2 * (3.0 * u * t * t)
        + p3 * (t * t * t)
    )


def eval_cubic_bezier_tangent(p0, p1, p2, p3, t):
    u = 1.0 - t
    d = (
        (p1 - p0) * (3.0 * u * u)
        + (p2 - p1) * (6.0 * u * t)
        + (p3 - p2) * (3.0 * t * t)
    )
    if d.length < 1e-6:
        return Vector((0.0, 1.0, 0.0))
    return d.normalized()


def add_bezier_ribbon_blade(
    bm,
    uv0,
    uv1,
    root_world,
    height,
    max_width,
    lean_angle,
    lean_dist,
    twist_rad,
    s_curve_amp,
    rng,
):
    """
    24 vertical segments x 4 lateral segments (5 verts across width) along an organic S-curved Cubic Bézier spline.
    Pronounced arched cross-section, central midrib, helical ribbon twist & gracefully ruffled margins.
    """
    segs_v = 24
    segs_u = 4

    rx, ry, rz = root_world
    lx = math.cos(lean_angle)
    lz = math.sin(lean_angle)
    perp_x, perp_z = -lz, lx

    # Root recessed 6cm below sand surface so no flat rectangular base edge is ever exposed
    p0 = Vector((rx, ry - 0.06, rz))
    p1 = Vector((
        rx + lx * lean_dist * 0.16 + perp_x * s_curve_amp * 0.55,
        ry + height * 0.36,
        rz + lz * lean_dist * 0.16 + perp_z * s_curve_amp * 0.55,
    ))
    p2 = Vector((
        rx + lx * lean_dist * 0.58 - perp_x * s_curve_amp * 0.72,
        ry + height * 0.74,
        rz + lz * lean_dist * 0.58 - perp_z * s_curve_amp * 0.72,
    ))
    drop_factor = min(0.36, 0.26 * (lean_dist / max(height, 0.35)))
    p3 = Vector((
        rx + lx * lean_dist + perp_x * s_curve_amp * 0.35,
        ry + height * (0.92 - drop_factor),
        rz + lz * lean_dist + perp_z * s_curve_amp * 0.35,
    ))

    edge_phase = rng.uniform(0.0, 6.283)
    blade_seed = rng.random()
    len_norm = max(0.25, min(1.0, height / 2.5))
    start_twist = rng.uniform(0.0, 6.283)

    rows = []
    for iv in range(segs_v + 1):
        t = iv / float(segs_v)
        center = eval_cubic_bezier(p0, p1, p2, p3, t)
        tang = eval_cubic_bezier_tangent(p0, p1, p2, p3, t)

        ref = Vector((perp_x, 0.06, perp_z)).normalized()
        side = tang.cross(ref)
        if side.length < 1e-4:
            side = Vector((1.0, 0.0, 0.0))
        else:
            side.normalize()
        normal_b = side.cross(tang).normalized()

        # Strong progressive helical twist so every angle catches graceful light-and-shadow ribbon turns!
        tw = start_twist + twist_rad * (t ** 1.08)
        ct, st = math.cos(tw), math.sin(tw)
        side_tw = (side * ct + normal_b * st).normalized()
        norm_tw = (normal_b * ct - side * st).normalized()

        # Tapered root stem -> broad lush mid ribbon -> soft rounded taper tip
        base_swell = 0.36 + 0.64 * math.sin(min(1.0, t / 0.24) * math.pi * 0.5)
        tip_taper = 1.0 - max(0.0, (t - 0.52) / 0.48) ** 1.85
        ruffle_w = 1.0 + 0.12 * math.sin(t * 12.0 + edge_phase)
        w = max(0.004, max_width * base_swell * tip_taper * ruffle_w) if t < 0.995 else 0.0025

        # Deep concave cup cross-section + raised central midrib + flowing ruffled margin
        camber_depth = w * 0.24
        margin_ruffle = w * 0.11 * math.sin(t * 15.0 + edge_phase) * math.sin(t * math.pi)

        row_verts = []
        for iu in range(segs_u + 1):
            u = iu / float(segs_u)
            u_centered = 2.0 * u - 1.0
            s_off = (u - 0.5) * w
            midrib = 0.0042 * max(0.0, 1.0 - abs(u_centered) * 3.0) * (1.0 - 0.60 * t)
            c_off = camber_depth * (1.0 - u_centered * u_centered) + midrib + margin_ruffle * (u_centered * u_centered) * (1.0 if u > 0.5 else -1.0)
            wp = center + side_tw * s_off + norm_tw * c_off
            v_vert = bm.verts.new(world_to_blender(wp.x, wp.y, wp.z))
            row_verts.append((v_vert, u, t))
        rows.append(row_verts)

    for iv in range(segs_v):
        r0 = rows[iv]
        r1 = rows[iv + 1]
        for iu in range(segs_u):
            v00, u00, t00 = r0[iu]
            v01, u01, t01 = r0[iu + 1]
            v11, u11, t11 = r1[iu + 1]
            v10, u10, t10 = r1[iu]
            f = bm.faces.new((v00, v01, v11, v10))
            f.smooth = True
            for loop, uv_a in zip(f.loops, [(u00, t00), (u01, t01), (u11, t11), (u10, t10)]):
                loop[uv0].uv = uv_a
                loop[uv1].uv = (blade_seed, len_norm)


def add_ribbon_clump(
    bm, uv0, uv1, cx, cz, blade_count, h_min, h_max, w_min, w_max, clump_radius, drift_angle_rad, rng, ground_y=None
):
    for bi in range(blade_count):
        ang = (bi / float(max(1, blade_count))) * 6.283 + rng.uniform(-0.32, 0.32)
        rad = clump_radius * (0.20 + 0.80 * math.sqrt(rng.random()))
        wx = cx + math.cos(ang) * rad
        wz = cz + math.sin(ang) * rad
        wy = terrain_height_world(wx, wz) if ground_y is None else ground_y

        h = rng.uniform(h_min, h_max)
        w = rng.uniform(w_min, w_max) * (0.85 + 0.25 * (h / max(h_max, 0.5)))

        dx = math.cos(drift_angle_rad) * 0.72 + math.cos(ang) * 0.28
        dz = math.sin(drift_angle_rad) * 0.72 + math.sin(ang) * 0.28
        lean_ang = math.atan2(dz, dx) + rng.uniform(-0.30, 0.30)
        lean_dist = h * rng.uniform(0.45, 0.76)
        twist = rng.choice([-1.0, 1.0]) * rng.uniform(2.0, 3.8)
        s_amp = rng.choice([-1.0, 1.0]) * rng.uniform(0.11, 0.20) * h

        add_bezier_ribbon_blade(bm, uv0, uv1, (wx, wy, wz), h, w, lean_ang, lean_dist, twist, s_amp, rng)


def build_seagrass():
    clear_scene()
    rng = random.Random(SEED + 204)
    mesh = bpy.data.meshes.new("V3SeagrassForestMesh")
    obj = bpy.data.objects.new("V3SeagrassForest", mesh)
    bpy.context.collection.objects.link(obj)
    bm = bmesh.new()
    uv0 = bm.loops.layers.uv.new("UVMap")
    uv1 = bm.loops.layers.uv.new("UVMap_1")

    curated_groves = [
        # FOREGROUND LEFT FRAMING GROVE (sweeping gracefully right-inward like reference!)
        (-1.82, -1.55, 9,  1.65, 2.75, 0.090, 0.138, 0.24,  18.0),
        (-2.38, -1.92, 10, 1.95, 3.15, 0.095, 0.145, 0.28,  12.0),
        (-2.95, -2.55, 9,  1.60, 2.70, 0.086, 0.130, 0.30,  22.0),
        (-1.45, -1.92, 6,  0.75, 1.35, 0.072, 0.108, 0.18,  26.0),
        # FOREGROUND RIGHT FRAMING GROVE
        (1.75,  -1.50, 9,  1.55, 2.65, 0.088, 0.134, 0.24,  15.0),
        (2.35,  -1.88, 10, 1.85, 2.95, 0.092, 0.142, 0.28,  25.0),
        (2.92,  -2.48, 8,  1.45, 2.45, 0.084, 0.126, 0.30,  10.0),
        (1.42,  -2.08, 5,  0.65, 1.15, 0.068, 0.100, 0.16,  -12.0),
        # MIDGROUND FLANKING CLUSTERS (hugging boulder bases, keeping center wide open!)
        (-2.95, -3.55, 8,  1.15, 2.05, 0.076, 0.116, 0.26,  20.0),
        (-3.65, -5.45, 9,  1.30, 2.35, 0.078, 0.118, 0.32,  16.0),
        (-1.95, -5.85, 7,  0.85, 1.55, 0.068, 0.102, 0.24,  24.0),
        (2.65,  -3.95, 8,  1.05, 1.95, 0.074, 0.112, 0.26,  14.0),
        (3.75,  -5.95, 9,  1.25, 2.25, 0.078, 0.118, 0.32,  18.0),
        (1.95,  -6.25, 7,  0.80, 1.48, 0.066, 0.098, 0.24,  12.0),
        # FAR DISSOLVING SILHOUETTES
        (-3.40, -8.50, 8,  1.35, 2.35, 0.082, 0.122, 0.38,  16.0),
        (-0.85, -8.90, 7,  0.95, 1.75, 0.072, 0.108, 0.34,  18.0),
        (2.15,  -8.70, 8,  1.15, 2.10, 0.078, 0.118, 0.36,  15.0),
        (4.10,  -8.20, 8,  1.35, 2.35, 0.082, 0.122, 0.38,  20.0),
        # 360 VR PERIPHERAL / REAR GROVES
        (-5.20, -1.80, 8,  1.40, 2.40, 0.082, 0.122, 0.35,  15.0),
        (5.10,  -2.00, 8,  1.40, 2.40, 0.082, 0.122, 0.35,  18.0),
        (-2.60,  3.20, 8,  1.30, 2.25, 0.080, 0.120, 0.34,  20.0),
        (2.50,   3.50, 8,  1.30, 2.25, 0.080, 0.120, 0.34,  16.0),
    ]

    for cx, cz, n_b, hmin, hmax, wmin, wmax, rad, ddeg in curated_groves:
        add_ribbon_clump(bm, uv0, uv1, cx, cz, n_b, hmin, hmax, wmin, wmax, rad, math.radians(ddeg), rng)

    bm.normal_update()
    bm.to_mesh(mesh)
    bm.free()

    obj.data.materials.append(create_placeholder_mat("V3SeagrassMat"))
    export_glb([obj], "v3_seagrass_forest.glb")

    # LookDev Test 4 Solo Hero Clump — every blade has strong graceful S-curve & helical twist (no stiff swords!)
    clear_scene()
    mesh2 = bpy.data.meshes.new("V3SeagrassSoloMesh")
    obj2 = bpy.data.objects.new("V3SeagrassSolo", mesh2)
    bpy.context.collection.objects.link(obj2)
    bm2 = bmesh.new()
    uv0_s = bm2.loops.layers.uv.new("UVMap")
    uv1_s = bm2.loops.layers.uv.new("UVMap_1")
    rng_s = random.Random(SEED + 405)

    solo_blades = [
        # (rx, rz, height, max_width, lean_deg, lean_ratio, twist_rad, s_amp_ratio)
        ( 0.00,  0.00, 1.18, 0.118,  22.0, 0.62,  3.10,  0.16),
        (-0.06,  0.04, 1.08, 0.108,  48.0, 0.66, -2.85, -0.17),
        ( 0.07, -0.03, 0.98, 0.104, -14.0, 0.58,  3.25,  0.15),
        (-0.04, -0.07, 0.88, 0.098, 128.0, 0.56, -2.65,  0.18),
        ( 0.05,  0.06, 0.82, 0.094, -38.0, 0.62,  2.75, -0.15),
        (-0.08, -0.02, 0.72, 0.088,  72.0, 0.58,  2.40,  0.14),
        ( 0.08,  0.04, 0.64, 0.084, -62.0, 0.55, -2.50, -0.15),
    ]
    for rx, rz, h, w, ldeg, lrat, tw, samp in solo_blades:
        add_bezier_ribbon_blade(
            bm2, uv0_s, uv1_s, (rx, 0.0, rz), h, w, math.radians(ldeg), h * lrat, tw, h * samp, rng_s
        )

    bm2.normal_update()
    bm2.to_mesh(mesh2)
    bm2.free()

    obj2.data.materials.append(create_placeholder_mat("V3SeagrassSoloMat"))
    export_glb([obj2], "v3_seagrass_solo.glb")


if __name__ == "__main__":
    build_seagrass()
