import math
import os
import random
import bpy
import bmesh
from mathutils import Vector, Euler

OUT_DIR = "/Users/simon/WorkBuddy/spaces/2026_11_23_23-04-04/starpool-underwater-v2/app-proj/app/src/main/assets/models"
os.makedirs(OUT_DIR, exist_ok=True)

SEED = 202612
SEABED_BASE_Y = -1.55
WATER_SURFACE_Y = 4.35


def hash12(x, y):
    p3x = (x * 0.1031) % 1.0
    p3y = (y * 0.1031) % 1.0
    p3z = (x * 0.1031) % 1.0
    d = p3x * (p3y + 33.33) + p3y * (p3z + 33.33) + p3z * (p3x + 33.33)
    p3x += d
    p3y += d
    p3z += d
    return ((p3x + p3y) * p3z) % 1.0


def noise2d(x, y):
    ix, iy = math.floor(x), math.floor(y)
    fx, fy = x - ix, y - iy
    ux = fx * fx * (3.0 - 2.0 * fx)
    uy = fy * fy * (3.0 - 2.0 * fy)
    a = hash12(ix, iy)
    b = hash12(ix + 1, iy)
    c = hash12(ix, iy + 1)
    d = hash12(ix + 1, iy + 1)
    return (a * (1 - ux) + b * ux) * (1 - uy) + (c * (1 - ux) + d * ux) * uy


def fbm2d(x, y, octaves=4):
    v = 0.0
    amp = 0.5
    for _ in range(octaves):
        v += amp * noise2d(x, y)
        nx = 0.80 * x + 0.60 * y
        ny = -0.60 * x + 0.80 * y
        x = nx * 2.03 + 17.1
        y = ny * 2.03 + 31.7
        amp *= 0.5
    return v


def terrain_height_world(wx, wz):
    """
    Exact world-space seabed Y height (glTF Y-up coordinates: +X right, -Z forward).
    Shared across TerrainGenerator, RockGenerator, and SeagrassGenerator!
    """
    r = math.hypot(wx, wz)
    # Layer 1: Macro rolling dunes (FBM + gentle basin)
    macro = (fbm2d(wx * 0.14 + 4.2, wz * 0.14 - 2.8, 3) - 0.5) * 0.52
    # Gentle central valley clearing in front of viewer (wx=0, wz=-4.5)
    d_clear = math.hypot(wx * 0.8, wz + 4.5)
    valley = -0.18 * math.exp(-(d_clear / 4.8) ** 2)
    # Subtle outer undulation (never sharp walls)
    outer_swell = 0.35 * max(0.0, (r - 12.0) / 22.0) ** 1.3 * (0.6 + 0.4 * math.sin(math.atan2(wz, wx) * 3.0))

    # Layer 2: Real geometric directional domain-warped sand ripples (matches GLSL seabedSandFrag!)
    warp1 = fbm2d(wx * 0.32 + 3.1, wz * 0.32 + 7.4, 3)
    warp2 = noise2d(wx * 0.85 - 4.2, wz * 0.85 - 1.9)
    ripple_coord = (wz * 0.92 + wx * 0.28) * 3.8 + warp1 * 3.2 + warp2 * 0.85
    ripple_fade = math.exp(-r * 0.05)
    ripple_h = (0.068 * math.sin(ripple_coord) + 0.015 * math.sin(ripple_coord * 2.1 + warp2 * 2.0)) * ripple_fade

    return SEABED_BASE_Y + macro + valley + outer_swell + ripple_h


def clear_scene():
    bpy.ops.wm.read_factory_settings(use_empty=True)


def create_placeholder_mat(name):
    mat = bpy.data.materials.new(name=name)
    mat.use_nodes = True
    return mat


def export_glb(objs, filename):
    bpy.ops.object.select_all(action='DESELECT')
    for o in objs:
        o.select_set(True)
    bpy.context.view_layer.objects.active = objs[0]
    path = os.path.join(OUT_DIR, filename)
    bpy.ops.export_scene.gltf(
        filepath=path,
        use_selection=True,
        export_format='GLB',
        export_apply=True,
        export_normals=True,
        export_texcoords=True,
        export_yup=True,
    )
    print(f"Exported {path}")


def world_to_blender(wx, wy, wz):
    # Blender Z-up -> glTF Y-up mapping: glTF (X, Y, Z) comes from Blender (X, -Z, Y)
    return (wx, -wz, wy)


def build_seabed_terrain():
    clear_scene()
    mesh = bpy.data.meshes.new("V2SeabedMesh")
    obj = bpy.data.objects.new("V2Seabed", mesh)
    bpy.context.collection.objects.link(obj)
    bm = bmesh.new()
    uv_layer = bm.loops.layers.uv.new("UVMap")

    # Concentric non-linear radial mesh: very dense near viewer (0..12m) for real 3D sand ripples,
    # stretching smoothly out to 36m so no seabed edge is ever visible!
    rings = 72
    segs = 112
    max_r = 23.5

    center_v = bm.verts.new(world_to_blender(0.0, terrain_height_world(0.0, 0.0), 0.0))
    ring_verts = []
    for ir in range(1, rings + 1):
        t = ir / float(rings)
        r = max_r * (t ** 1.65)
        row = []
        for iseg in range(segs):
            ang = (iseg / float(segs)) * 2.0 * math.pi
            wx = r * math.cos(ang)
            wz = r * math.sin(ang)
            wy = terrain_height_world(wx, wz)
            row.append(bm.verts.new(world_to_blender(wx, wy, wz)))
        ring_verts.append(row)

    first = ring_verts[0]
    for iseg in range(segs):
        nseg = (iseg + 1) % segs
        f = bm.faces.new((center_v, first[nseg], first[iseg]))
        f.smooth = True

    for ir in range(rings - 1):
        r1 = ring_verts[ir]
        r2 = ring_verts[ir + 1]
        for iseg in range(segs):
            nseg = (iseg + 1) % segs
            f = bm.faces.new((r1[iseg], r1[nseg], r2[nseg], r2[iseg]))
            f.smooth = True

    for f in bm.faces:
        for loop in f.loops:
            co = loop.vert.co
            loop[uv_layer].uv = (co.x * 0.25, -co.y * 0.25)

    bm.normal_update()
    bm.to_mesh(mesh)
    bm.free()

    obj.data.materials.append(create_placeholder_mat("SandMat"))
    export_glb([obj], "v2_seabed.glb")


def build_eroded_rock_bmesh(bm, sx, sy, sz, rock_type, rng):
    """
    Section 05: Multi-scale displaced Icosphere with erosion flattening & organic irregularity.
    rock_type: 'boulder', 'slab', 'pebble', 'gravel'
    """
    subdiv = 4 if rock_type in ('boulder', 'slab') else 3
    bmesh.ops.create_icosphere(bm, subdivisions=subdiv, radius=1.0)
    uv_layer = bm.loops.layers.uv.new("UVMap")

    p1 = rng.uniform(0, 100.0)
    p2 = rng.uniform(0, 100.0)
    p3 = rng.uniform(0, 100.0)
    # Random erosion plane normal for natural cleaved/water-worn facet
    ang_e = rng.uniform(0, 6.283)
    erode_dir = Vector((math.cos(ang_e) * 0.45, math.sin(ang_e) * 0.45, 0.85)).normalized()

    for v in bm.verts:
        nx, ny, nz = v.co.x, v.co.y, v.co.z
        # 1. Low-frequency overall silhouette deformation
        n_low = (
            math.sin(nx * 2.1 + p1) * math.cos(ny * 1.9 + p2) * 0.18
            + math.cos(nz * 2.3 - nx * 1.5 + p3) * 0.14
        )
        # 2. Mid-frequency organic lumps & water-worn flutes
        n_mid = (
            math.sin(nx * 4.7 + nz * 3.1 + p2) * 0.065
            + math.cos(ny * 5.2 - nx * 3.8 + p1) * 0.055
        )
        # 3. High-frequency subtle surface roughness
        n_hi = math.sin(nx * 11.3 + ny * 9.7 + nz * 8.9 + p3) * 0.018

        disp = 1.0 + n_low + n_mid + n_hi
        px, py, pz = nx * disp, ny * disp, nz * disp

        # 4. Type-specific water erosion & sedimentary flattening
        if rock_type == 'slab':
            # Flattened sedimentary bedding planes
            pz *= 0.52
            if pz > 0.35:
                pz = 0.35 + (pz - 0.35) * 0.38
        elif rock_type == 'boulder':
            # Eroded top bevel + wide stable base
            proj = Vector((px, py, pz)).dot(erode_dir)
            if proj > 0.62:
                excess = proj - 0.62
                px -= erode_dir.x * excess * 0.42
                py -= erode_dir.y * excess * 0.42
                pz -= erode_dir.z * excess * 0.42
            if pz < -0.1:
                pz *= 0.65
        else:
            # Smooth water-tumbled pebble / gravel
            if pz < 0.0:
                pz *= 0.55

        # Scale into Blender coords (sx -> X, sz -> Y depth, sy -> Z height)
        v.co = Vector((px * sx, py * sz, pz * sy))

    for f in bm.faces:
        f.smooth = True
        for loop in f.loops:
            co = loop.vert.co
            loop[uv_layer].uv = (co.x * 0.5 + 0.5, co.y * 0.5 + 0.5)

    bm.normal_update()


def build_rocks():
    clear_scene()
    rng = random.Random(SEED + 501)
    mat = create_placeholder_mat("RockMat")
    objs = []

    # Hand-tuned hero framing boulders + procedurally scattered rock groups & gravel
    # Coordinates in glTF world (wx, wz), radii (sx, sy_height, sz), rock_type, bury_ratio (0.18..0.35)
    hero_rocks = [
        # Bottom-left foreground eroded mossy boulder cluster (matches reference image!)
        (-2.15, -2.95, 0.72, 0.38, 0.58, 'boulder', 0.28),
        (-2.85, -4.15, 1.05, 0.58, 0.85, 'boulder', 0.26),
        (-1.55, -2.55, 0.26, 0.13, 0.22, 'pebble', 0.30),
        (-2.55, -2.40, 0.20, 0.11, 0.17, 'pebble', 0.32),
        # Bottom-right foreground rounded stone & slab (matches reference image!)
        (1.95, -2.55, 0.68, 0.34, 0.56, 'boulder', 0.30),
        (2.75, -3.50, 0.58, 0.26, 0.48, 'slab', 0.28),
        (1.35, -2.35, 0.22, 0.11, 0.19, 'pebble', 0.32),
        # Midground reef stones framing clearing depth
        (-3.55, -6.20, 1.15, 0.55, 0.92, 'boulder', 0.25),
        (-1.65, -6.85, 0.78, 0.36, 0.65, 'slab', 0.28),
        (1.85, -5.60, 0.52, 0.24, 0.44, 'pebble', 0.28),
        (3.45, -6.40, 1.08, 0.52, 0.88, 'boulder', 0.25),
        # Distant depth silhouettes dissolving into deep ocean fog
        (-4.80, -9.80, 1.55, 0.85, 1.30, 'boulder', 0.24),
        (-0.85, -10.80, 1.10, 0.52, 0.95, 'slab', 0.26),
        (3.90, -10.20, 1.45, 0.78, 1.25, 'boulder', 0.24),
        (-6.20, -4.50, 1.25, 0.65, 1.05, 'boulder', 0.26),
        (5.80, -4.20, 1.20, 0.62, 1.00, 'boulder', 0.26),
        # Rear perimeter rocks (for 360 VR turning)
        (-3.20, 3.80, 1.10, 0.55, 0.90, 'boulder', 0.26),
        (2.90, 4.20, 0.95, 0.48, 0.82, 'boulder', 0.26),
    ]

    # Add companion gravel / small stones clustered around each hero rock
    all_rocks = list(hero_rocks)
    for wx, wz, sx, sy, sz, rtype, _ in hero_rocks[:11]:
        n_gravel = rng.randint(2, 4)
        for _ in range(n_gravel):
            ang = rng.uniform(0, 6.283)
            dist = max(sx, sz) * rng.uniform(0.85, 1.55)
            gx = wx + math.cos(ang) * dist
            gz = wz + math.sin(ang) * dist
            gs = rng.uniform(0.08, 0.20)
            all_rocks.append((gx, gz, gs * rng.uniform(0.9, 1.3), gs * rng.uniform(0.45, 0.7), gs * rng.uniform(0.85, 1.2), 'gravel', rng.uniform(0.28, 0.36)))

    for idx, (wx, wz, sx, sy, sz, rtype, bury) in enumerate(all_rocks):
        mesh = bpy.data.meshes.new(f"V2RockMesh_{idx}")
        obj = bpy.data.objects.new(f"V2Rock_{idx}", mesh)
        bpy.context.collection.objects.link(obj)
        bm = bmesh.new()
        build_eroded_rock_bmesh(bm, sx, sy, sz, rtype, rng)
        bm.to_mesh(mesh)
        bm.free()

        # Embed 18%–35% below exact local terrain height
        sand_y = terrain_height_world(wx, wz)
        wy = sand_y + sy * (0.55 - bury)
        obj.location = world_to_blender(wx, wy, wz)
        obj.rotation_euler = Euler((rng.uniform(-0.10, 0.10), rng.uniform(-0.10, 0.10), rng.uniform(0, 6.283)))
        obj.data.materials.append(mat)
        objs.append(obj)

    export_glb(objs, "v2_rocks.glb")

    # Also export a single standalone hero rock for Stage 2 asset close-up showcase
    clear_scene()
    mesh = bpy.data.meshes.new("HeroRockSoloMesh")
    obj = bpy.data.objects.new("HeroRockSolo", mesh)
    bpy.context.collection.objects.link(obj)
    bm = bmesh.new()
    build_eroded_rock_bmesh(bm, 0.65, 0.38, 0.55, 'boulder', random.Random(SEED + 77))
    bm.to_mesh(mesh)
    bm.free()
    obj.data.materials.append(create_placeholder_mat("RockSoloMat"))
    export_glb([obj], "v2_rock_solo.glb")


def build_ocean_surface():
    clear_scene()
    mesh = bpy.data.meshes.new("V2OceanSurfaceMesh")
    obj = bpy.data.objects.new("V2OceanSurface", mesh)
    bpy.context.collection.objects.link(obj)
    bm = bmesh.new()
    uv_layer = bm.loops.layers.uv.new("UVMap")

    rings = 48
    segs = 96
    max_r = 23.5

    center_v = bm.verts.new(world_to_blender(0.0, WATER_SURFACE_Y, 0.0))
    ring_verts = []
    for ir in range(1, rings + 1):
        t = ir / float(rings)
        r = max_r * (t ** 1.45)
        row = []
        for iseg in range(segs):
            ang = (iseg / float(segs)) * 2.0 * math.pi
            wx = r * math.cos(ang)
            wz = r * math.sin(ang)
            row.append(bm.verts.new(world_to_blender(wx, WATER_SURFACE_Y, wz)))
        ring_verts.append(row)

    # Downward facing normals (viewed from underwater looking up)
    first = ring_verts[0]
    for iseg in range(segs):
        nseg = (iseg + 1) % segs
        f = bm.faces.new((center_v, first[iseg], first[nseg]))
        f.smooth = True

    for ir in range(rings - 1):
        r1 = ring_verts[ir]
        r2 = ring_verts[ir + 1]
        for iseg in range(segs):
            nseg = (iseg + 1) % segs
            f = bm.faces.new((r1[iseg], r2[iseg], r2[nseg], r1[nseg]))
            f.smooth = True

    for f in bm.faces:
        for loop in f.loops:
            co = loop.vert.co
            loop[uv_layer].uv = (co.x / (max_r * 2.0) + 0.5, -co.y / (max_r * 2.0) + 0.5)

    bm.normal_update()
    bm.to_mesh(mesh)
    bm.free()

    obj.data.materials.append(create_placeholder_mat("OceanSurfMat"))
    export_glb([obj], "v2_ocean_surface.glb")


def build_godrays():
    """
    Volumetric diagonal god-ray curtains descending from UPPER-LEFT (matching sunDir = normalize(-0.62, 0.72, -0.32)).
    """
    clear_scene()
    mesh = bpy.data.meshes.new("V2GodRaysMesh")
    obj = bpy.data.objects.new("V2GodRays", mesh)
    bpy.context.collection.objects.link(obj)
    bm = bmesh.new()
    uv_layer = bm.loops.layers.uv.new("UVMap")

    # Sun ray vector going DOWN-RIGHT from upper-left water surface:
    # From top (tx, y_top, tz) to bottom (bx, y_bot, bz) -> delta = (+2.8, -5.2, +1.2)
    y_top = WATER_SURFACE_Y - 0.05
    y_bot = -0.95  # fades gently above seabed (never hard-clips floor!)
    dy = y_top - y_bot
    # Match uwSunDir() = normalize(-0.62, 0.72, -0.32) -> going down along -sunDir adds (+0.62/0.72, -1, +0.32/0.72)
    shift_x = (0.62 / 0.72) * dy
    shift_z = (0.32 / 0.72) * dy

    # Curated shafts strongest in upper-left & mid-left, tapering across center (like reference image)
    shafts = [
        # (top_x, top_z, width_top, width_bot, yaw_deg)
        (-4.6, -4.2, 1.6, 2.5, 12.0),
        (-3.4, -5.4, 2.2, 3.4, -18.0),
        (-2.2, -4.6, 1.8, 2.9, 28.0),
        (-1.2, -6.2, 2.4, 3.6, -8.0),
        (-3.8, -7.2, 2.0, 3.2, 35.0),
        (-0.2, -5.0, 1.5, 2.4, -22.0),
        (-2.6, -8.5, 2.6, 3.8, 15.0),
        (1.0,  -7.4, 1.8, 2.8, -12.0),
        (-5.2, -6.0, 2.0, 3.0, -30.0),
        (-1.8, -3.4, 1.4, 2.1, 20.0),
    ]

    for tx, tz, wt, wb, yaw_deg in shafts:
        bx = tx + shift_x
        bz = tz + shift_z
        yaw = math.radians(yaw_deg)
        ux = math.cos(yaw)
        uz = math.sin(yaw)

        v0 = bm.verts.new(world_to_blender(bx - ux * wb * 0.5, y_bot, bz - uz * wb * 0.5))
        v1 = bm.verts.new(world_to_blender(bx + ux * wb * 0.5, y_bot, bz + uz * wb * 0.5))
        v2 = bm.verts.new(world_to_blender(tx + ux * wt * 0.5, y_top, tz + uz * wt * 0.5))
        v3 = bm.verts.new(world_to_blender(tx - ux * wt * 0.5, y_top, tz - uz * wt * 0.5))
        f = bm.faces.new((v0, v1, v2, v3))
        f.smooth = True
        for loop, uv in zip(f.loops, [(0.0, 0.0), (1.0, 0.0), (1.0, 1.0), (0.0, 1.0)]):
            loop[uv_layer].uv = uv

    bm.normal_update()
    bm.to_mesh(mesh)
    bm.free()

    obj.data.materials.append(create_placeholder_mat("GodRaysMat"))
    export_glb([obj], "v2_godrays.glb")


def build_sky_dome():
    clear_scene()
    mesh = bpy.data.meshes.new("V2SkyDomeMesh")
    obj = bpy.data.objects.new("V2SkyDome", mesh)
    bpy.context.collection.objects.link(obj)
    bm = bmesh.new()
    uv_layer = bm.loops.layers.uv.new("UVMap")

    rings = 24
    segs = 48
    radius = 24.5
    grid = []
    for ir in range(rings + 1):
        vf = ir / float(rings)
        phi = vf * math.pi
        row = []
        for iseg in range(segs + 1):
            uf = iseg / float(segs)
            theta = uf * 2.0 * math.pi
            wx = radius * math.sin(phi) * math.cos(theta)
            wy = radius * math.cos(phi)
            wz = radius * math.sin(phi) * math.sin(theta)
            row.append((bm.verts.new(world_to_blender(wx, wy, wz)), uf, 1.0 - vf))
        grid.append(row)

    for ir in range(rings):
        for iseg in range(segs):
            v00, u00, w00 = grid[ir][iseg]
            v10, u10, w10 = grid[ir + 1][iseg]
            v11, u11, w11 = grid[ir + 1][iseg + 1]
            v01, u01, w01 = grid[ir][iseg + 1]
            f = bm.faces.new((v00, v10, v11, v01))
            f.smooth = True
            for loop, uv in zip(f.loops, [(u00, w00), (u10, w10), (u11, w11), (u01, w01)]):
                loop[uv_layer].uv = uv

    bm.normal_update()
    bm.to_mesh(mesh)
    bm.free()
    obj.data.materials.append(create_placeholder_mat("SkyMat"))
    export_glb([obj], "v2_sky_dome.glb")


if __name__ == "__main__":
    build_seabed_terrain()
    build_rocks()
    build_ocean_surface()
    build_godrays()
    build_sky_dome()
    print("Stage 1 V2 environment meshes generated successfully.")
