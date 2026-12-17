import math
import os
import random
import bpy
import bmesh
from mathutils import Vector

# Import exact shared terrain height function from Stage 1 environment generator
import sys
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from generate_v2_environment import terrain_height_world, world_to_blender, clear_scene, create_placeholder_mat, export_glb, SEED


# ==============================================================================
# 1. SEAGRASS SYSTEM (Section 04): Cubic Bezier Ribbon Mesh + Poisson Disk Forest
# ==============================================================================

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
        return Vector((0.0, 0.0, 1.0))
    return d.normalized()


def add_bezier_blade(bm, uv_layer, root_world, height, max_width, lean_dir_angle, lean_dist, twist_rad, rng):
    """
    Build one high-craft 3D curved ribbon blade along a Cubic Bezier spline:
    - 16 vertical segments x 3 lateral segments (4 verts across width with curved camber)
    - Nonlinear width curve: narrow root -> fuller lower-mid -> organic edge -> tapered tip
    - Height-varying twist
    """
    segs_v = 16
    segs_u = 3  # 4 vertices across width -> curved cross-section!

    rx, ry, rz = root_world
    lx = math.cos(lean_dir_angle)
    lz = math.sin(lean_dir_angle)

    # Control points in glTF world space (+Y up, +X right, -Z forward)
    p0 = Vector((rx, ry - 0.04, rz))
    p1 = Vector((rx + lx * lean_dist * 0.16, ry + height * 0.34, rz + lz * lean_dist * 0.16))
    # Subtle S-curve mid bend
    perp_x, perp_z = -lz, lx
    s_bend = rng.uniform(-0.10, 0.10) * height
    p2 = Vector((
        rx + lx * lean_dist * 0.58 + perp_x * s_bend,
        ry + height * 0.72,
        rz + lz * lean_dist * 0.58 + perp_z * s_bend,
    ))
    p3 = Vector((
        rx + lx * lean_dist,
        ry + height * (0.96 - 0.08 * min(1.0, lean_dist / max(height, 0.3))),
        rz + lz * lean_dist,
    ))

    edge_phase = rng.uniform(0.0, 6.283)
    rows = []
    for iv in range(segs_v + 1):
        t = iv / float(segs_v)
        center = eval_cubic_bezier(p0, p1, p2, p3, t)
        tang = eval_cubic_bezier_tangent(p0, p1, p2, p3, t)

        # Build stable Frenet-like frame with progressive twist
        ref = Vector((math.cos(lean_dir_angle + 1.5708), 0.0, math.sin(lean_dir_angle + 1.5708)))
        side = tang.cross(ref)
        if side.length < 1e-5:
            side = Vector((1.0, 0.0, 0.0))
        else:
            side.normalize()
        normal_b = side.cross(tang).normalized()

        tw = twist_rad * t
        ct, st = math.cos(tw), math.sin(tw)
        side_tw = (side * ct + normal_b * st).normalized()
        norm_tw = (normal_b * ct - side * st).normalized()

        # Nonlinear organic blade width curve (narrow base, fuller mid, tapering gracefully to tip)
        width_profile = (0.48 + 0.65 * math.sin(min(1.0, t * 1.12) * math.pi)) * (1.0 - t ** 2.15)
        edge_irreg = 1.0 + 0.08 * math.sin(t * 14.0 + edge_phase)
        w = max(0.0012, max_width * width_profile * edge_irreg) if t < 0.99 else 0.0004
        camber_depth = w * 0.14  # gentle concave cross-section

        row_verts = []
        for iu in range(segs_u + 1):
            u = iu / float(segs_u)
            s_off = (u - 0.5) * w
            # Parabolic cross-section arc
            c_off = camber_depth * (1.0 - (2.0 * u - 1.0) ** 2)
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
            for loop, uv in zip(f.loops, [(u00, t00), (u01, t01), (u11, t11), (u10, t10)]):
                loop[uv_layer].uv = uv


def add_seagrass_clump(bm, uv_layer, cx, cz, blade_count, h_min, h_max, clump_radius, rng):
    """Build a natural clump of 8–20 distinct Bezier blades rooted on exact seabed terrain."""
    # Dominant gentle current bias (+X, +0.2Z) + individual blade spread
    for _ in range(blade_count):
        ang = rng.uniform(0.0, 6.283)
        rad = clump_radius * math.sqrt(rng.random())
        wx = cx + math.cos(ang) * rad
        wz = cz + math.sin(ang) * rad
        wy = terrain_height_world(wx, wz)

        h = rng.uniform(h_min, h_max)
        w = rng.uniform(0.028, 0.072) * (0.75 + 0.35 * (h / max(h_max, 0.5)))
        # Mix outward splay from clump center with gentle current drift
        lean_ang = math.atan2(math.sin(ang) * 0.55 + 0.20, math.cos(ang) * 0.55 + 0.45) + rng.uniform(-0.45, 0.45)
        lean_dist = h * rng.uniform(0.18, 0.44)
        twist = rng.uniform(-1.35, 1.35)
        add_bezier_blade(bm, uv_layer, (wx, wy, wz), h, w, lean_ang, lean_dist, twist, rng)


def build_seagrass_forest():
    clear_scene()
    rng = random.Random(SEED + 404)
    mesh = bpy.data.meshes.new("V2SeagrassForestMesh")
    obj = bpy.data.objects.new("V2SeagrassForest", mesh)
    bpy.context.collection.objects.link(obj)
    bm = bmesh.new()
    uv_layer = bm.loops.layers.uv.new("UVMap")

    # Known major boulder footprints (wx, wz, exclude_r) so seagrass hugs edges rather than piercing rock centers!
    rock_exclusions = [
        (-2.15, -2.95, 0.62),
        (-2.85, -4.15, 0.90),
        (1.95,  -2.55, 0.58),
        (2.75,  -3.50, 0.50),
        (-3.55, -6.20, 0.95),
        (-1.65, -6.85, 0.65),
        (1.85,  -5.60, 0.45),
        (3.45,  -6.40, 0.90),
    ]

    def clear_of_rocks(wx, wz):
        return all(math.hypot(wx - rx, wz - rz) > rr for rx, rz, rr in rock_exclusions)

    # 1. Foreground framing groves (lush tall curved seagrass framing left & right edges like reference image!)
    curated_clumps = [
        # Far-left foreground tall sweeping ribbons
        (-1.72, -1.55, 18, 1.85, 3.05, 0.26),
        (-2.25, -1.95, 18, 2.05, 3.30, 0.30),
        (-2.85, -2.65, 16, 1.75, 2.85, 0.32),
        (-1.42, -2.25, 12, 0.95, 1.75, 0.20),
        # Far-right foreground tall sweeping ribbons
        (1.62,  -1.48, 18, 1.95, 3.20, 0.26),
        (2.22,  -1.85, 18, 2.15, 3.40, 0.30),
        (2.85,  -2.55, 16, 1.70, 2.80, 0.32),
        (1.28,  -2.15, 11, 0.85, 1.55, 0.18),
        # Sparse delicate low tufts emerging on sunlit sand clearing (matches reference!)
        (-1.12, -3.35, 9,  0.42, 0.88, 0.16),
        (-0.68, -4.15, 10, 0.45, 0.98, 0.18),
        (0.95,  -4.05, 10, 0.42, 0.92, 0.16),
        # Midground rock-edge & clearing-framing clusters (hugging rock perimeters cleanly!)
        (-3.25, -5.05, 15, 1.25, 2.35, 0.30),
        (-1.45, -5.55, 14, 1.05, 1.95, 0.24),
        (-0.25, -6.35, 14, 1.00, 1.90, 0.26),
        (0.75,  -5.75, 12, 0.72, 1.45, 0.22),
        (2.52,  -5.05, 15, 1.15, 2.25, 0.28),
        (3.55,  -5.35, 16, 1.35, 2.55, 0.32),
        # Deeper depth silhouettes dissolving into emerald fog
        (-3.80, -7.80, 14, 1.30, 2.50, 0.40),
        (-2.10, -8.50, 13, 1.15, 2.20, 0.36),
        (0.25,  -8.90, 14, 1.20, 2.30, 0.38),
        (2.45,  -8.20, 14, 1.25, 2.35, 0.38),
        (4.10,  -7.60, 15, 1.35, 2.55, 0.40),
    ]

    placed = [(c[0], c[1]) for c in curated_clumps]
    for cx, cz, n_b, hmin, hmax, rad in curated_clumps:
        add_seagrass_clump(bm, uv_layer, cx, cz, n_b, hmin, hmax, rad, rng)

    # 2. Poisson Disk Sampling + density noise for natural 360 VR surround (keeping central sand clearing & rocks clear!)
    min_dist = 1.65
    for _ in range(180):
        ang = rng.uniform(0.0, 6.283)
        r = rng.uniform(3.2, 13.5)
        wx = r * math.cos(ang)
        wz = r * math.sin(ang)
        if abs(wx) < 1.35 and -5.4 < wz < -1.4:
            continue
        if not clear_of_rocks(wx, wz):
            continue
        # Check Poisson minimum distance
        if any(math.hypot(wx - px, wz - pz) < min_dist for px, pz in placed):
            continue
        # Density noise field so seagrass forms natural groves & open patches
        dens = 0.5 + 0.5 * math.sin(wx * 0.45 + 1.2) * math.cos(wz * 0.42 - 0.8)
        if rng.random() > dens * 0.82:
            continue
        placed.append((wx, wz))
        n_b = rng.randint(8, 14)
        h_lo = rng.uniform(0.45, 0.85)
        h_hi = h_lo + rng.uniform(0.45, 1.10)
        add_seagrass_clump(bm, uv_layer, wx, wz, n_b, h_lo, h_hi, rng.uniform(0.18, 0.34), rng)
        if len(placed) >= 48:
            break

    bm.normal_update()
    bm.to_mesh(mesh)
    bm.free()

    obj.data.materials.append(create_placeholder_mat("SeagrassMat"))
    export_glb([obj], "v2_seagrass_forest.glb")
    print(f"Total seagrass clumps generated: {len(placed)}")

    # Export single hero seagrass clump at origin for Stage 2 asset showcase
    clear_scene()
    mesh2 = bpy.data.meshes.new("SeagrassSoloMesh")
    obj2 = bpy.data.objects.new("SeagrassSolo", mesh2)
    bpy.context.collection.objects.link(obj2)
    bm2 = bmesh.new()
    uv2 = bm2.loops.layers.uv.new("UVMap")
    rng_s = random.Random(SEED + 99)
    # Plant at y=0 for standalone turntable
    for _ in range(14):
        ang = rng_s.uniform(0.0, 6.283)
        rad = 0.16 * math.sqrt(rng_s.random())
        h = rng_s.uniform(0.55, 1.25)
        w = rng_s.uniform(0.032, 0.068)
        add_bezier_blade(bm2, uv2, (math.cos(ang)*rad, 0.0, math.sin(ang)*rad), h, w, ang, h*rng_s.uniform(0.2, 0.42), rng_s.uniform(-1.2, 1.2), rng_s)
    bm2.normal_update()
    bm2.to_mesh(mesh2)
    bm2.free()
    obj2.data.materials.append(create_placeholder_mat("SeagrassSoloMat"))
    export_glb([obj2], "v2_seagrass_solo.glb")


# ==============================================================================
# 2. FISH PROCEDURAL ANATOMICAL MODELING (Section 07 & 08)
# ==============================================================================

def build_procedural_fish():
    """
    Parametric anatomical cross-section lofted fish (facing +X in glTF world space, length ~0.26m):
    - Streamlined snout, distinct gill operculum ridge, bulging torso, sleek caudal peduncle
    - Curved thin dorsal, pelvic, anal, pectoral & forked caudal fins
    - Sculpted 3D eyes on both sides
    - UV0 = (s_along_body [0..1], h_vertical [0..1])
    - UV1 = (anim_region: 0=body, 0.5=gill, 1.0=pectoral; mat_zone: 0=scales, 0.5=fin, 1.0=eye)
    """
    clear_scene()
    mesh = bpy.data.meshes.new("V2FishMesh")
    obj = bpy.data.objects.new("V2Fish", mesh)
    bpy.context.collection.objects.link(obj)
    bm = bmesh.new()
    uv0 = bm.loops.layers.uv.new("UVMap")
    uv1 = bm.loops.layers.uv.new("UVMap_1")

    length = 0.26  # 26cm graceful reef fish (matching reference golden schoolers!)

    # Longitudinal stations from snout (s=0.0) to tail peduncle base (s=0.76)
    stations = [
        # (s, half_width, half_height_top, half_height_bot, is_gill)
        (0.00, 0.002, 0.003, 0.003, 0.0),
        (0.03, 0.008, 0.011, 0.009, 0.0),
        (0.08, 0.015, 0.020, 0.016, 0.0),
        (0.14, 0.020, 0.028, 0.022, 0.0),
        (0.20, 0.024, 0.034, 0.027, 0.5),  # gill operculum anterior
        (0.25, 0.027, 0.037, 0.030, 0.5),  # gill operculum flare ridge!
        (0.28, 0.025, 0.038, 0.031, 0.5),  # gill rear notch
        (0.35, 0.025, 0.040, 0.033, 0.0),  # peak torso
        (0.44, 0.023, 0.038, 0.031, 0.0),
        (0.54, 0.018, 0.031, 0.025, 0.0),
        (0.64, 0.012, 0.021, 0.017, 0.0),
        (0.72, 0.007, 0.013, 0.011, 0.0),
        (0.78, 0.004, 0.011, 0.010, 0.0),  # caudal peduncle
    ]

    rad_segs = 16
    rings = []
    # Nose tip vertex (at +X = +length*0.5, tail toward -X = -length*0.5 -> fish faces +X!)
    nose_x = length * 0.5
    nose_v = bm.verts.new(world_to_blender(nose_x, 0.0, 0.0))

    for s, hw, ht, hb, gill_flag in stations[1:]:
        wx = nose_x - s * length
        ring = []
        for ir in range(rad_segs):
            ang = (ir / float(rad_segs)) * 2.0 * math.pi  # 0 = top dorsal, pi/2 = right (+Z), pi = belly, 3pi/2 = left (-Z)
            cy = math.cos(ang)
            sz = math.sin(ang)
            # Slightly sharper dorsal/ventral keel
            wy = (ht if cy >= 0 else hb) * (abs(cy) ** 0.88) * (1.0 if cy >= 0 else -1.0)
            wz = hw * (abs(sz) ** 0.92) * (1.0 if sz >= 0 else -1.0)
            # Subtle sculpted operculum flare on lateral gill area
            is_gill_vert = gill_flag if (abs(sz) > 0.45 and -0.45 < cy < 0.55) else 0.0
            if is_gill_vert > 0.25 and abs(s - 0.25) < 0.02:
                wz *= 1.07
            v_vert = bm.verts.new(world_to_blender(wx, wy, wz))
            h_uv = 0.5 + 0.5 * cy
            ring.append((v_vert, s, h_uv, is_gill_vert))
        rings.append(ring)

    # Nose cap fan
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

    # Loft body rings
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

    # Tail base cap
    last = rings[-1]
    tail_base_v = bm.verts.new(world_to_blender(nose_x - 0.78 * length, 0.0, 0.0))
    for ir in range(rad_segs):
        nir = (ir + 1) % rad_segs
        v1, s1, h1, _ = last[ir]
        v2, s2, h2, _ = last[nir]
        f = bm.faces.new((tail_base_v, v2, v1))
        f.smooth = True
        for loop, u0 in zip(f.loops, [(0.78, 0.5), (s2, h2), (s1, h1)]):
            loop[uv0].uv = u0
            loop[uv1].uv = (0.0, 0.0)

    def add_thin_fin(grid_pts, anim_region=0.0):
        """Add a slightly curved double-sided fin sheet from a 2D grid of (wx, wy, wz, s_uv, h_uv)."""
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
                for quad, uvs in [((a, b, d, e), [(sa, ha), (sb, hb), (sd, hd), (se, he)]),
                                  ((a, e, d, b), [(sa, ha), (se, he), (sd, hd), (sb, hb)])]:
                    try:
                        f = bm.faces.new(quad)
                        f.smooth = True
                        for loop, u0 in zip(f.loops, uvs):
                            loop[uv0].uv = u0
                            loop[uv1].uv = (anim_region, 0.5)
                    except ValueError:
                        pass

    # 2. Forked Crescent Caudal (Tail) Fin (s = 0.77 .. 1.00)
    tail_grid = []
    for ic in range(5):
        tc = ic / 4.0  # 0 at base -> 1 at trailing edge
        row = []
        for iv in range(7):
            tv = iv / 6.0  # 0 bottom lobe -> 0.5 fork notch -> 1 top lobe
            y_norm = (tv - 0.5) * 2.0  # -1..1
            # Fork indentation in middle at trailing edge
            fork_pull = (1.0 - abs(y_norm)) * 0.024 * tc
            s_cur = 0.77 + (0.23 * tc) - (fork_pull / length)
            wx = nose_x - s_cur * length
            span_h = 0.010 + 0.036 * (tc ** 0.85)
            wy = y_norm * span_h
            # Subtle graceful curve in Z
            wz = 0.002 * math.sin(tv * 3.14159) * tc
            row.append((wx, wy, wz, s_cur, 0.5 + 0.45 * y_norm))
        tail_grid.append(row)
    add_thin_fin(tail_grid, anim_region=0.0)

    # 3. Swept Dorsal Fin (s = 0.34 .. 0.62)
    dorsal_grid = []
    for ih in range(4):
        th = ih / 3.0
        row = []
        for iseg in range(5):
            ts = iseg / 4.0
            s_cur = 0.34 + ts * 0.25 + th * 0.09
            wx = nose_x - s_cur * length
            base_y = 0.038 * (1.0 - ts * 0.45)
            fin_h = 0.026 * math.sin(min(1.0, (0.18 + ts * 0.82)) * math.pi) * (1.0 - ts * 0.25)
            wy = base_y + fin_h * th
            wz = 0.0018 * th * math.sin(ts * 3.14159)
            row.append((wx, wy, wz, s_cur, 0.85 + 0.15 * th))
        dorsal_grid.append(row)
    add_thin_fin(dorsal_grid, anim_region=0.0)

    # 4. Anal Fin (s = 0.52 .. 0.70)
    anal_grid = []
    for ih in range(3):
        th = ih / 2.0
        row = []
        for iseg in range(4):
            ts = iseg / 3.0
            s_cur = 0.52 + ts * 0.16 + th * 0.05
            wx = nose_x - s_cur * length
            base_y = -0.024 * (1.0 - ts * 0.42)
            wy = base_y - 0.015 * math.sin((0.2 + ts * 0.8) * math.pi) * th
            row.append((wx, wy, 0.0, s_cur, 0.12))
        anal_grid.append(row)
    add_thin_fin(anal_grid, anim_region=0.0)

    # 5. Left & Right Curved Pectoral Fins (anim_region = 1.0 for independent rowing!)
    for side in (-1.0, 1.0):
        pec_grid = []
        for it in range(4):
            tt = it / 3.0  # root -> fin tip
            row = []
            for iw in range(4):
                tw = iw / 3.0  # leading -> trailing edge
                s_cur = 0.27 + tt * 0.13 + tw * 0.04
                wx = nose_x - s_cur * length
                wy = -0.010 - tw * 0.014 - tt * 0.008
                wz = side * (0.021 + tt * 0.032) + side * 0.004 * math.sin(tw * 3.14159) * tt
                row.append((wx, wy, wz, s_cur, 0.35))
            pec_grid.append(row)
        add_thin_fin(pec_grid, anim_region=1.0)

    # 6. Left & Right Sculpted 3D Eyes (mat_zone = 1.0)
    for side in (-1.0, 1.0):
        eye_bm = bmesh.new()
        bmesh.ops.create_icosphere(eye_bm, subdivisions=2, radius=0.0062)
        ex = nose_x - 0.125 * length
        ey = 0.0085
        ez = side * 0.0165
        for v in eye_bm.verts:
            v.co = Vector(world_to_blender(ex + v.co.x, ey + v.co.z, ez + v.co.y * 0.65))
        # Copy into main bm
        vmap = {v: bm.verts.new(v.co) for v in eye_bm.verts}
        for ef in eye_bm.faces:
            nf = bm.faces.new([vmap[v] for v in ef.verts])
            nf.smooth = True
            for loop in nf.loops:
                loop[uv0].uv = (0.125, 0.65)
                loop[uv1].uv = (0.0, 1.0)
        eye_bm.free()

    bm.normal_update()
    bm.to_mesh(mesh)
    bm.free()

    obj.data.materials.append(create_placeholder_mat("FishMat"))
    export_glb([obj], "v2_fish_hero.glb")


# ==============================================================================
# 3. JELLYFISH MULTI-LAYER PROCEDURAL MODELING (Section 09)
# ==============================================================================

def build_procedural_jellyfish():
    """
    Multi-layer wet-gel moon jellyfish matching reference image silhouette:
    - Outer translucent scalloped bell with distinctive raised crown + 16 marginal lappets (UV0.y in [0.0..0.40])
    - Inner translucent sub-umbrella & 4-lobed radial gonad organ dome (UV0.y in [0.42..0.55])
    - 4 ruffled, frilled central oral arms (UV0.y in [0.58..1.00])
    - 18 varying-length slender trailing marginal tentacles (UV0.y in [0.58..1.00])
    """
    clear_scene()
    mesh = bpy.data.meshes.new("V2JellyfishMesh")
    obj = bpy.data.objects.new("V2Jellyfish", mesh)
    bpy.context.collection.objects.link(obj)
    bm = bmesh.new()
    uv_layer = bm.loops.layers.uv.new("UVMap")

    bell_r = 0.36
    bell_h = 0.26

    # 1. Outer Scalloped Dome Bell (UV.y: 0.00 -> 0.40)
    lat_rings = 20
    lon_segs = 48
    apex_v = bm.verts.new(world_to_blender(0.0, bell_h * 1.12, 0.0))
    bell_rows = []
    for ilat in range(1, lat_rings + 1):
        t = ilat / float(lat_rings)  # 0 apex -> 1 tucked margin
        # Distinctive layered crown cap (matches reference image's delicate double-tiered translucent bell!)
        if t < 0.28:
            tc = t / 0.28
            r_base = bell_r * 0.44 * math.sin(tc * math.pi * 0.52)
            y_base = bell_h * (0.86 + 0.26 * math.cos(tc * math.pi * 0.5))
        else:
            tm = (t - 0.28) / 0.72
            phi = tm * math.pi * 0.62
            r_base = bell_r * (0.44 + 0.56 * math.sin(phi * 0.88))
            # Tuck inward slightly at very bottom margin
            if tm > 0.84:
                r_base *= (1.0 - (tm - 0.84) * 0.55)
            y_base = bell_h * (0.86 * math.cos(phi * 0.84))

        row = []
        for ilon in range(lon_segs):
            ang = (ilon / float(lon_segs)) * 2.0 * math.pi
            # 16 natural radial ribs + scalloped marginal lappets
            rib = 1.0 + 0.048 * math.cos(ang * 16.0) * (t ** 1.6)
            lobe = 1.0 + 0.025 * math.cos(ang * 4.0) * t
            r = r_base * rib * lobe
            y = y_base - 0.022 * abs(math.sin(ang * 8.0)) * (t ** 2.8)
            row.append(bm.verts.new(world_to_blender(r * math.cos(ang), y, r * math.sin(ang))))
        bell_rows.append((row, t * 0.40))

    r_first, v_first = bell_rows[0]
    for ilon in range(lon_segs):
        nlon = (ilon + 1) % lon_segs
        f = bm.faces.new((apex_v, r_first[nlon], r_first[ilon]))
        f.smooth = True
        u0 = ilon / float(lon_segs)
        u1 = (ilon + 1) / float(lon_segs)
        for loop, uv in zip(f.loops, [((u0 + u1) * 0.5, 0.0), (u1, v_first), (u0, v_first)]):
            loop[uv_layer].uv = uv

    for i in range(len(bell_rows) - 1):
        r0, v0 = bell_rows[i]
        r1, v1 = bell_rows[i + 1]
        for ilon in range(lon_segs):
            nlon = (ilon + 1) % lon_segs
            f = bm.faces.new((r0[ilon], r0[nlon], r1[nlon], r1[ilon]))
            f.smooth = True
            u0 = ilon / float(lon_segs)
            u1 = (ilon + 1) / float(lon_segs)
            for loop, uv in zip(f.loops, [(u0, v0), (u1, v0), (u1, v1), (u0, v1)]):
                loop[uv_layer].uv = uv

    # 2. Inner Translucent Sub-Umbrella & 4-Lobed Radial Organ Structure (UV.y: 0.42 -> 0.55)
    inner_rings = 10
    inner_segs = 32
    inner_apex = bm.verts.new(world_to_blender(0.0, bell_h * 0.72, 0.0))
    inner_rows = []
    for ir in range(1, inner_rings + 1):
        t = ir / float(inner_rings)
        phi = t * math.pi * 0.54
        row = []
        for iseg in range(inner_segs):
            ang = (iseg / float(inner_segs)) * 2.0 * math.pi
            # Distinct 4-petal radial clover organ contour inside bell
            clover = 0.78 + 0.24 * abs(math.cos(ang * 2.0))
            r = bell_r * 0.62 * math.sin(phi) * clover
            y = bell_h * 0.72 * math.cos(phi * 0.92) - 0.02
            row.append(bm.verts.new(world_to_blender(r * math.cos(ang), y, r * math.sin(ang))))
        inner_rows.append((row, 0.42 + t * 0.13))

    ir0, iv0 = inner_rows[0]
    for iseg in range(inner_segs):
        ns = (iseg + 1) % inner_segs
        f = bm.faces.new((inner_apex, ir0[ns], ir0[iseg]))
        f.smooth = True
        u0, u1 = iseg / float(inner_segs), (iseg + 1) / float(inner_segs)
        for loop, uv in zip(f.loops, [((u0 + u1) * 0.5, 0.42), (u1, iv0), (u0, iv0)]):
            loop[uv_layer].uv = uv
    for i in range(len(inner_rows) - 1):
        r0, v0 = inner_rows[i]
        r1, v1 = inner_rows[i + 1]
        for iseg in range(inner_segs):
            ns = (iseg + 1) % inner_segs
            f = bm.faces.new((r0[iseg], r0[ns], r1[ns], r1[iseg]))
            f.smooth = True
            u0, u1 = iseg / float(inner_segs), (iseg + 1) / float(inner_segs)
            for loop, uv in zip(f.loops, [(u0, v0), (u1, v0), (u1, v1), (u0, v1)]):
                loop[uv_layer].uv = uv

    # 3. Four Ruffled Translucent Central Oral Arms (UV.y: 0.58 -> 1.00)
    arm_segs = 22
    for arm_i in range(4):
        base_ang = arm_i * (math.pi * 0.5) + 0.4
        arm_rows = []
        arm_len = 0.78 + (arm_i % 2) * 0.14
        for iseg in range(arm_segs + 1):
            t = iseg / float(arm_segs)
            vc = 0.58 + t * 0.42
            rad = 0.045 + 0.085 * t + 0.025 * math.sin(t * 7.5 + arm_i)
            ang = base_ang + 0.42 * math.sin(t * 4.2 + arm_i)
            cx = rad * math.cos(ang)
            cz = rad * math.sin(ang)
            cy = 0.06 - t * arm_len
            # Frilled ruffled edge modulation
            w = (0.062 * (1.0 - t * 0.76)) * (1.0 + 0.42 * math.sin(t * 18.0 + arm_i))
            perp = ang + math.pi * 0.5 + t * 2.8
            px, pz = math.cos(perp) * w, math.sin(perp) * w
            vl = bm.verts.new(world_to_blender(cx - px, cy, cz - pz))
            vm = bm.verts.new(world_to_blender(cx, cy + 0.008, cz))
            vr = bm.verts.new(world_to_blender(cx + px, cy, cz + pz))
            arm_rows.append((vl, vm, vr, vc))

        for iseg in range(arm_segs):
            l0, m0, r0, vc0 = arm_rows[iseg]
            l1, m1, r1, vc1 = arm_rows[iseg + 1]
            for quad, uvs in [((l0, m0, m1, l1), [(0.0, vc0), (0.5, vc0), (0.5, vc1), (0.0, vc1)]),
                              ((m0, r0, r1, m1), [(0.5, vc0), (1.0, vc0), (1.0, vc1), (0.5, vc1)])]:
                f = bm.faces.new(quad)
                f.smooth = True
                for loop, uv in zip(f.loops, uvs):
                    loop[uv_layer].uv = uv

    # 4. Eighteen Varying-Length Slender Trailing Marginal Tentacles (UV.y: 0.58 -> 1.00)
    rng = random.Random(SEED + 909)
    tent_segs = 18
    for ti in range(18):
        tang = (ti / 18.0) * 2.0 * math.pi + rng.uniform(-0.08, 0.08)
        tr0 = bell_r * rng.uniform(0.82, 0.93)
        tlen = rng.uniform(0.58, 1.25)
        t_rows = []
        u_id = ti / 18.0
        drift_a = rng.uniform(-0.14, 0.14)
        for iseg in range(tent_segs + 1):
            t = iseg / float(tent_segs)
            vc = 0.58 + t * 0.42
            r = tr0 * (1.0 - 0.18 * t) + 0.045 * math.sin(t * 5.2 + ti)
            cx = r * math.cos(tang + drift_a * t) + 0.06 * (t ** 1.6)
            cz = r * math.sin(tang + drift_a * t)
            cy = 0.01 - t * tlen
            w = 0.0055 * (1.0 - t * 0.65)
            perp = tang + math.pi * 0.5
            vl = bm.verts.new(world_to_blender(cx - math.cos(perp) * w, cy, cz - math.sin(perp) * w))
            vr = bm.verts.new(world_to_blender(cx + math.cos(perp) * w, cy, cz + math.sin(perp) * w))
            t_rows.append((vl, vr, vc))

        for iseg in range(tent_segs):
            l0, r0, vc0 = t_rows[iseg]
            l1, r1, vc1 = t_rows[iseg + 1]
            f = bm.faces.new((l0, l1, r1, r0))
            f.smooth = True
            for loop, uv in zip(f.loops, [(u_id, vc0), (u_id, vc1), (u_id, vc1), (u_id, vc0)]):
                loop[uv_layer].uv = uv

    bm.normal_update()
    bm.to_mesh(mesh)
    bm.free()

    obj.data.materials.append(create_placeholder_mat("JellyMat"))
    export_glb([obj], "v2_jellyfish_v2.glb")


if __name__ == "__main__":
    build_seagrass_forest()
    build_procedural_fish()
    build_procedural_jellyfish()
    print("Stage 2 procedural creature & seagrass assets generated successfully.")
