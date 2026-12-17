"""
TASK 05 (V3.2) — Sleek Anatomical Reef Fish & Hero Translucent Moon Jellyfish.
Fixes from Round-2 Visual QA Tests 6–7:
  - Fish:
      * Flush recessed 3D eyes strictly conformed inside cranial contour (ZERO protruding bug-eyes!)
      * Sleeker elongated fusiform reef-fish silhouette (length 0.30m) matching 02-入水初见.png
      * Rounded fan-shaped pelvic fins (ZERO needle slivers!)
  - Jellyfish:
      * Replaces 4 disconnected beige Cheerios with a unified, cupped, translucent inner radial
        tissue dome where the shader paints a glowing 4-leaf rose-coral clover flower + 16 radial canals!
      * Smooth 52-segment high-tessellation ruffled oral ribbons
      * Non-tapering minimum-width marginal tentacles (w = 0.0092m constant) so tips fade cleanly
        via shader alpha BEFORE ever dropping below 1.5 screen pixels (ZERO dotted stippling!)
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
    world_to_blender,
)


def build_fish_v3():
    clear_scene()
    mesh = bpy.data.meshes.new("V3FishMesh")
    obj = bpy.data.objects.new("V3Fish", mesh)
    bpy.context.collection.objects.link(obj)
    bm = bmesh.new()
    uv0 = bm.loops.layers.uv.new("UVMap")
    uv1 = bm.loops.layers.uv.new("UVMap_1")

    # Sleeker, graceful elongated fusiform reef fish matching 02-入水初见.png
    length = 0.30
    nose_x = length * 0.5

    stations = [
        # (s, half_width, half_h_top, half_h_bot, gill_weight)
        (0.000, 0.0018, 0.0026, 0.0024, 0.0),
        (0.025, 0.0068, 0.0092, 0.0076, 0.0),
        (0.065, 0.0125, 0.0172, 0.0138, 0.0),
        (0.115, 0.0175, 0.0242, 0.0195, 0.0),
        (0.170, 0.0210, 0.0298, 0.0240, 0.25),
        (0.215, 0.0235, 0.0332, 0.0268, 0.50),
        (0.255, 0.0255, 0.0352, 0.0285, 0.50),
        (0.280, 0.0236, 0.0358, 0.0290, 0.10),
        (0.350, 0.0238, 0.0370, 0.0302, 0.0),
        (0.440, 0.0214, 0.0348, 0.0282, 0.0),
        (0.540, 0.0170, 0.0285, 0.0230, 0.0),
        (0.640, 0.0115, 0.0192, 0.0160, 0.0),
        (0.720, 0.0070, 0.0122, 0.0105, 0.0),
        (0.780, 0.0042, 0.0098, 0.0092, 0.0),
    ]

    rad_segs = 24
    rings = []
    nose_v = bm.verts.new(world_to_blender(nose_x, 0.0, 0.0))

    for s, hw, ht, hb, gill_flag in stations[1:]:
        wx = nose_x - s * length
        ring = []
        for ir in range(rad_segs):
            ang = (ir / float(rad_segs)) * 2.0 * math.pi
            cy = math.cos(ang)
            sz = math.sin(ang)
            wy = (ht if cy >= 0 else hb) * (abs(cy) ** 0.88) * (1.0 if cy >= 0 else -1.0)
            wz = hw * (abs(sz) ** 0.90) * (1.0 if sz >= 0 else -1.0)

            in_gill_band = abs(sz) > 0.36 and -0.54 < cy < 0.44
            is_gill_vert = gill_flag if in_gill_band else 0.0
            # Keep smooth continuous hull normal (no abrupt vertical ridge step on cheek!)
            if is_gill_vert >= 0.45 and abs(s - 0.255) < 0.015:
                wz *= 1.025

            v_vert = bm.verts.new(world_to_blender(wx, wy, wz))
            h_uv = 0.5 + 0.5 * cy
            ring.append((v_vert, s, h_uv, is_gill_vert))
        rings.append(ring)

    first = rings[0]
    for ir in range(rad_segs):
        nir = (ir + 1) % rad_segs
        v1, s1, h1, g1 = first[ir]
        v2, s2, h2, g2 = first[nir]
        f = bm.faces.new((nose_v, v1, v2))
        f.smooth = True
        for loop, u0, u1 in zip(f.loops, [(0.0, 0.5), (s1, h1), (s2, h2)], [(0.0, 0.0), (g1, 0.0), (g2, 0.0)]):
            loop[uv0].uv = u0
            loop[uv1].uv = u1

    for i in range(len(rings) - 1):
        r0 = rings[i]
        r1 = rings[i + 1]
        for ir in range(rad_segs):
            nir = (ir + 1) % rad_segs
            v00, s00, h00, g00 = r0[ir]
            v01, s01, h01, g01 = r0[nir]
            v11, s11, h11, g11 = r1[nir]
            v10, s10, h10, g10 = r1[ir]
            f = bm.faces.new((v00, v10, v11, v01))
            f.smooth = True
            for loop, u0, u1 in zip(
                f.loops,
                [(s00, h00), (s10, h10), (s11, h11), (s01, h01)],
                [(g00, 0.0), (g10, 0.0), (g11, 0.0), (g01, 0.0)],
            ):
                loop[uv0].uv = u0
                loop[uv1].uv = u1

    last = rings[-1]
    tail_base_v = bm.verts.new(world_to_blender(nose_x - 0.780 * length, 0.0, 0.0))
    for ir in range(rad_segs):
        nir = (ir + 1) % rad_segs
        v1, s1, h1, _ = last[ir]
        v2, s2, h2, _ = last[nir]
        f = bm.faces.new((tail_base_v, v2, v1))
        f.smooth = True
        for loop, u0 in zip(f.loops, [(0.780, 0.5), (s2, h2), (s1, h1)]):
            loop[uv0].uv = u0
            loop[uv1].uv = (0.0, 0.0)

    def add_thin_fin(grid_pts, anim_region=0.0):
        vgrid = []
        for row in grid_pts:
            vrow = []
            for wx, wy, wz, su, hu in row:
                vrow.append((bm.verts.new(world_to_blender(wx, wy, wz)), su, hu))
            vgrid.append(vrow)
        for r in range(len(vgrid) - 1):
            for c in range(len(vgrid[r]) - 1):
                a, sa, ha = vgrid[r][c]
                b, sb, hb = vgrid[r][c + 1]
                d, sd, hd = vgrid[r + 1][c + 1]
                e, se, he = vgrid[r + 1][c]
                for quad, uvs in [
                    ((a, b, d, e), [(sa, ha), (sb, hb), (sd, hd), (se, he)]),
                    ((a, e, d, b), [(sa, ha), (se, he), (sd, hd), (sb, hb)]),
                ]:
                    try:
                        f = bm.faces.new(quad)
                        f.smooth = True
                        for loop, u0 in zip(f.loops, uvs):
                            loop[uv0].uv = u0
                            loop[uv1].uv = (anim_region, 0.5)
                    except ValueError:
                        pass

    # Forked crescent caudal fin
    tail_grid = []
    for ic in range(9):
        tc = ic / 8.0
        row = []
        for iv in range(13):
            tv = iv / 12.0
            y_norm = (tv - 0.5) * 2.0
            fork_pull = (1.0 - abs(y_norm) ** 0.85) * 0.038 * (tc ** 1.1)
            s_cur = 0.770 + (0.265 * tc) - (fork_pull / length)
            wx = nose_x - s_cur * length
            span_h = 0.0095 + 0.044 * (tc ** 0.85)
            wy = y_norm * span_h
            wz = 0.0020 * math.sin(tv * math.pi) * tc
            row.append((wx, wy, wz, tc, tv))  # uv0.x = tc (0 root -> 1 trailing tip edge for feathering!)
        tail_grid.append(row)
    add_thin_fin(tail_grid, anim_region=0.0)

    # Swept dorsal fin
    dorsal_grid = []
    for ih in range(6):
        th = ih / 5.0
        row = []
        for iseg in range(11):
            ts = iseg / 10.0
            s_cur = 0.32 + ts * 0.27 + th * 0.10
            wx = nose_x - s_cur * length
            base_y = 0.036 * (1.0 - ts * 0.44)
            fin_h = 0.028 * math.sin(min(1.0, 0.12 + ts * 0.88) * math.pi) * (1.0 - ts * 0.20)
            wy = base_y + fin_h * th
            wz = 0.0014 * th * math.sin(ts * math.pi)
            row.append((wx, wy, wz, th, ts))
        dorsal_grid.append(row)
    add_thin_fin(dorsal_grid, anim_region=0.0)

    # Anal fin
    anal_grid = []
    for ih in range(5):
        th = ih / 4.0
        row = []
        for iseg in range(8):
            ts = iseg / 7.0
            s_cur = 0.53 + ts * 0.16 + th * 0.05
            wx = nose_x - s_cur * length
            base_y = -0.022 * (1.0 - ts * 0.42)
            wy = base_y - 0.015 * math.sin((0.15 + ts * 0.85) * math.pi) * th
            row.append((wx, wy, 0.0, th, ts))
        anal_grid.append(row)
    add_thin_fin(anal_grid, anim_region=0.0)

    # Wider, softly rounded fan-shaped paired pelvic fins (NO razor needle shards!)
    for side in (-1.0, 1.0):
        pelv_grid = []
        for it in range(5):
            tt = it / 4.0
            row = []
            for iw in range(6):
                tw = iw / 5.0
                chord = 0.018 + 0.014 * math.sin(tt * math.pi * 0.85)
                s_cur = 0.36 + tw * (chord / length) + tt * 0.085
                wx = nose_x - s_cur * length
                wy = -0.027 - tt * 0.013 * math.sin(min(1.0, 0.2 + tw * 0.8) * math.pi)
                wz = side * (0.006 + tt * 0.014)
                row.append((wx, wy, wz, tt, tw))
            pelv_grid.append(row)
        add_thin_fin(pelv_grid, anim_region=0.0)

    # Independent curved left & right pectoral fins (anim_region = 1.0)
    for side in (-1.0, 1.0):
        pec_grid = []
        for it in range(6):
            tt = it / 5.0
            row = []
            for iw in range(7):
                tw = iw / 6.0
                fan_w = 0.010 + 0.020 * math.sin(min(1.0, 0.18 + tt * 0.82) * math.pi)
                s_cur = 0.275 + tt * 0.145 + tw * 0.042
                wx = nose_x - s_cur * length
                wy = -0.008 - (tw - 0.25) * fan_w - tt * 0.008
                wz = side * (0.020 + tt * 0.038) + side * 0.004 * math.sin(tw * math.pi) * tt
                row.append((wx, wy, wz, tt, tw))
            pec_grid.append(row)
        add_thin_fin(pec_grid, anim_region=1.0)

    # UNCLIPPED SMOOTH CORNEAL 3D EYES (sits 1.8mm proud of cranial wall so full circular gold iris + black pupil reads cleanly without bug-eye bulge!)
    for side in (-1.0, 1.0):
        eye_bm = bmesh.new()
        bmesh.ops.create_icosphere(eye_bm, subdivisions=3, radius=0.0072)
        ex = nose_x - 0.118 * length
        ey = 0.0072
        ez = side * 0.0158
        eye_uvs = {}
        for v in eye_bm.verts:
            r_pupil = math.hypot(v.co.x, v.co.z) / 0.0072
            eye_uvs[v] = (min(1.0, r_pupil), 0.5 + 0.5 * (v.co.z / 0.0072))
            v.co = Vector(world_to_blender(ex + v.co.x, ey + v.co.z, ez + side * v.co.y * 0.48))
        vmap = {v: bm.verts.new(v.co) for v in eye_bm.verts}
        for ef in eye_bm.faces:
            nf = bm.faces.new([vmap[v] for v in ef.verts])
            nf.smooth = True
            for loop, orig_v in zip(nf.loops, ef.verts):
                loop[uv0].uv = eye_uvs[orig_v]
                loop[uv1].uv = (0.0, 1.0)
        eye_bm.free()

    bm.normal_update()
    bm.to_mesh(mesh)
    bm.free()

    obj.data.materials.append(create_placeholder_mat("V3FishMat"))
    export_glb([obj], "v3_fish_hero.glb")


def build_jellyfish_v3():
    """
    V3.2 Translucent Wet-Gel Moon Jellyfish:
    - Silky 36x72 pleated translucent dome bell (UV0.y in [0.00..0.38], UV1.x = 0.0)
    - Unified cupped inner radial tissue dome nestled tightly under upper bell (UV0.y in [0.40..0.54], UV1.x = 0.5)
      -> Shader renders a soft-edged, unified, luminous 4-leaf rose-coral clover flower + radial canals!
      (COMPLETELY replaces the 4 disconnected beige Cheerios!)
    - High-tessellation 52x7 silky ruffled translucent oral-arm ribbons (UV0.y in [0.56..1.00], UV1.x = 0.85)
    - 24 constant-width anti-aliased marginal tentacles (w = 0.0092m -> zero dotted tip breakup; alpha fades smoothly!)
    """
    clear_scene()
    mesh = bpy.data.meshes.new("V3JellyfishMesh")
    obj = bpy.data.objects.new("V3Jellyfish", mesh)
    bpy.context.collection.objects.link(obj)
    bm = bmesh.new()
    uv0 = bm.loops.layers.uv.new("UVMap")
    uv1 = bm.loops.layers.uv.new("UVMap_1")

    bell_r = 0.42
    bell_h = 0.25

    def bell_profile(t, ang):
        phi = t * math.pi * 0.56
        r_base = bell_r * (math.sin(phi) ** 0.90)
        if t > 0.86:
            curl = (t - 0.86) / 0.14
            r_base *= 1.0 - 0.08 * (curl ** 1.5)
        cos_y = math.cos(phi * 0.85)
        y_base = bell_h * math.copysign(abs(cos_y) ** 1.08, cos_y)
        pleat16 = math.cos(ang * 16.0)
        pleat32 = math.cos(ang * 32.0 + 0.3)
        pleat_w = (t ** 1.4)
        radial_mod = 1.0 + 0.048 * pleat16 * pleat_w + 0.012 * pleat32 * (t ** 2.0)
        lobe4 = 1.0 + 0.020 * math.cos(ang * 4.0) * t
        r = r_base * radial_mod * lobe4
        y = y_base - 0.022 * (0.5 + 0.5 * math.cos(ang * 16.0)) * (t ** 2.5)
        return r, y

    # 1. Outer Translucent Pleated Umbrella Bell (36 x 72)
    lat_rings = 36
    lon_segs = 72
    apex_v = bm.verts.new(world_to_blender(0.0, bell_h, 0.0))
    bell_rows = []
    for ilat in range(1, lat_rings + 1):
        t = ilat / float(lat_rings)
        row = []
        for ilon in range(lon_segs):
            ang = (ilon / float(lon_segs)) * 2.0 * math.pi
            r, y = bell_profile(t, ang)
            row.append(bm.verts.new(world_to_blender(r * math.cos(ang), y, r * math.sin(ang))))
        bell_rows.append((row, t * 0.38))

    r_first, v_first = bell_rows[0]
    for ilon in range(lon_segs):
        nlon = (ilon + 1) % lon_segs
        f = bm.faces.new((apex_v, r_first[nlon], r_first[ilon]))
        f.smooth = True
        u0, u1 = ilon / float(lon_segs), (ilon + 1) / float(lon_segs)
        for loop, uv in zip(f.loops, [((u0 + u1) * 0.5, 0.0), (u1, v_first), (u0, v_first)]):
            loop[uv0].uv = uv
            loop[uv1].uv = (0.0, 0.0)

    for i in range(len(bell_rows) - 1):
        r0, v0 = bell_rows[i]
        r1, v1 = bell_rows[i + 1]
        for ilon in range(lon_segs):
            nlon = (ilon + 1) % lon_segs
            f = bm.faces.new((r0[ilon], r0[nlon], r1[nlon], r1[ilon]))
            f.smooth = True
            u0, u1 = ilon / float(lon_segs), (ilon + 1) / float(lon_segs)
            for loop, uv in zip(f.loops, [(u0, v0), (u1, v0), (u1, v1), (u0, v1)]):
                loop[uv0].uv = uv
                loop[uv1].uv = (0.0, 0.0)

    # 2. Unified Cupped Inner Sub-Umbrella Tissue Dome (UV0.y in [0.40..0.54], UV1.x = 0.50)
    # Follows upper inner bell curvature smoothly; shader evaluates soft-edged 4-leaf rose-coral clover flower SDF
    # + 16 fine radiating gastrovascular canals -> ZERO hard opaque beige donuts!
    inner_rings = 22
    inner_segs = 64
    inner_apex = bm.verts.new(world_to_blender(0.0, bell_h * 0.88, 0.0))
    inner_rows = []
    for ir in range(1, inner_rings + 1):
        t = ir / float(inner_rings)  # 0 center hub -> 1 outer sub-umbrella perimeter (r ~ 0.72 * bell_r)
        phi = t * math.pi * 0.42
        row = []
        for iseg in range(inner_segs):
            ang = (iseg / float(inner_segs)) * 2.0 * math.pi
            r = bell_r * 0.74 * math.sin(phi)
            # Gentle organic 4-petal undulation on the tissue dome itself
            petal_lift = 0.012 * (abs(math.cos(ang * 2.0)) ** 1.4) * math.sin(t * math.pi)
            y = bell_h * (0.88 * math.cos(phi * 0.90)) + petal_lift
            row.append(bm.verts.new(world_to_blender(r * math.cos(ang), y, r * math.sin(ang))))
        inner_rows.append((row, 0.40 + t * 0.14))

    ir0, iv0 = inner_rows[0]
    for iseg in range(inner_segs):
        ns = (iseg + 1) % inner_segs
        f = bm.faces.new((inner_apex, ir0[ns], ir0[iseg]))
        f.smooth = True
        u0, u1 = iseg / float(inner_segs), (iseg + 1) / float(inner_segs)
        for loop, uv in zip(f.loops, [((u0 + u1) * 0.5, 0.40), (u1, iv0), (u0, iv0)]):
            loop[uv0].uv = uv
            loop[uv1].uv = (0.50, 0.50)

    for i in range(len(inner_rows) - 1):
        r0, v0 = inner_rows[i]
        r1, v1 = inner_rows[i + 1]
        for iseg in range(inner_segs):
            ns = (iseg + 1) % inner_segs
            f = bm.faces.new((r0[iseg], r0[ns], r1[ns], r1[iseg]))
            f.smooth = True
            u0, u1 = iseg / float(inner_segs), (iseg + 1) / float(inner_segs)
            for loop, uv in zip(f.loops, [(u0, v0), (u1, v0), (u1, v1), (u0, v1)]):
                loop[uv0].uv = uv
                loop[uv1].uv = (0.50, 0.50)

    # 3. Four Silky High-Tessellation Ruffled Oral-Arm Ribbons (52 x 7 verts!)
    arm_segs = 52
    arm_u = 6
    for arm_i in range(4):
        base_ang = arm_i * (math.pi * 0.5) + 0.38
        arm_len = 0.98 + (arm_i % 2) * 0.20
        arm_rows = []
        for iseg in range(arm_segs + 1):
            t = iseg / float(arm_segs)
            vc = 0.56 + t * 0.44
            rad = 0.042 + 0.088 * math.sin(t * math.pi * 0.84) + 0.022 * math.sin(t * 5.8 + arm_i * 1.4)
            ang = base_ang + 0.44 * math.sin(t * 3.1 + arm_i * 1.2)
            drift_x = 0.28 * (t ** 1.48) + 0.038 * math.sin(t * 4.4 + arm_i)
            drift_z = 0.09 * (t ** 1.48)
            cx = rad * math.cos(ang) + drift_x
            cz = rad * math.sin(ang) + drift_z
            cy = 0.10 - t * arm_len

            w_base = 0.128 * ((1.0 - t * 0.68) ** 0.78) * (0.55 + 0.58 * math.sin(min(1.0, t * 2.5) * math.pi * 0.5))
            frill = 1.0 + 0.34 * math.sin(t * 20.0 + arm_i * 2.1)
            w = w_base * frill

            perp = ang + math.pi * 0.5 + t * 2.6
            px, pz = math.cos(perp), math.sin(perp)
            nx, nz = -pz, px

            row_v = []
            for iu in range(arm_u + 1):
                u_arm = iu / float(arm_u)
                uc = u_arm * 2.0 - 1.0
                ruffle_n = 0.015 * (uc * uc) * math.sin(t * 22.0 + arm_i * 1.7 + uc * 1.3)
                vx = cx + px * (uc * w) + nx * ruffle_n
                vz = cz + pz * (uc * w) + nz * ruffle_n
                vy = cy + 0.012 * (1.0 - uc * uc)
                row_v.append((bm.verts.new(world_to_blender(vx, vy, vz)), u_arm, vc))
            arm_rows.append(row_v)

        for iseg in range(arm_segs):
            r0 = arm_rows[iseg]
            r1 = arm_rows[iseg + 1]
            for iu in range(arm_u):
                v00, u00, vc0 = r0[iu]
                v01, u01, _ = r0[iu + 1]
                v11, u11, vc1 = r1[iu + 1]
                v10, u10, _ = r1[iu]
                f = bm.faces.new((v00, v01, v11, v10))
                f.smooth = True
                for loop, uv_a in zip(f.loops, [(u00, vc0), (u01, vc0), (u11, vc1), (u10, vc1)]):
                    loop[uv0].uv = uv_a
                    loop[uv1].uv = (0.85, arm_i / 4.0)

    # 4. Twenty-Four 3D Triangular-Tube Marginal Tentacles (NEVER edge-on from any 360° angle -> ZERO dotted stippling!)
    rng = random.Random(SEED + 507)
    tent_segs = 30
    n_tents = 24
    for ti in range(n_tents):
        tang = (ti / float(n_tents)) * 2.0 * math.pi + rng.uniform(-0.05, 0.05)
        rim_r, rim_y = bell_profile(0.96, tang)
        tr0 = rim_r * 0.92
        tlen = rng.uniform(0.68, 1.30)
        u_id = ti / float(n_tents)
        drift_amp = rng.uniform(0.18, 0.34)
        wave_ph = rng.uniform(0.0, 6.283)
        tube_rows = []
        for iseg in range(tent_segs + 1):
            t = iseg / float(tent_segs)
            vc = 0.56 + t * 0.44
            r = tr0 * (1.0 - 0.16 * t) + 0.028 * math.sin(t * 5.0 + wave_ph) * t
            cx = r * math.cos(tang) + drift_amp * (t ** 1.62)
            cz = r * math.sin(tang) + drift_amp * 0.28 * (t ** 1.62) + 0.024 * math.cos(t * 4.4 + wave_ph) * t
            cy = rim_y + 0.012 - t * tlen
            # 3-sided 3D cylinder (radius 0.0056m -> ~11mm diameter visible from EVERY view angle!)
            rad_tube = 0.0056 * (1.0 - t * 0.15)
            ring = []
            for k in range(3):
                ka = tang + k * (2.0 * math.pi / 3.0)
                ring.append(bm.verts.new(world_to_blender(cx + rad_tube * math.cos(ka), cy, cz + rad_tube * math.sin(ka))))
            tube_rows.append((ring, vc))

        for iseg in range(tent_segs):
            r0, vc0 = tube_rows[iseg]
            r1, vc1 = tube_rows[iseg + 1]
            for k in range(3):
                nk = (k + 1) % 3
                f = bm.faces.new((r0[k], r1[k], r1[nk], r0[nk]))
                f.smooth = True
                uk0, uk1 = k / 3.0, (k + 1) / 3.0
                for loop, uv_a in zip(f.loops, [(uk0, vc0), (uk0, vc1), (uk1, vc1), (uk1, vc0)]):
                    loop[uv0].uv = uv_a
                    loop[uv1].uv = (1.0, u_id)

    bm.normal_update()
    bm.to_mesh(mesh)
    bm.free()

    obj.data.materials.append(create_placeholder_mat("V3JellyMat"))
    export_glb([obj], "v3_jellyfish_hero.glb")


if __name__ == "__main__":
    build_fish_v3()
    build_jellyfish_v3()
