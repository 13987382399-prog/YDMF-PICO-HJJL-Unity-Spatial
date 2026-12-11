"""
Underwater World V3 — Shared Procedural Math, Terrain Heightfield, Rock Layout & Export Helpers.
Deterministic coordinates in glTF Y-up space (+X right, +Y up, -Z forward).
Mirrored 1:1 in v3_common.glsl and Kotlin WorldCoreV3.kt.
"""
import math
import os
import bpy
from mathutils import Vector

OUT_DIR = "/Users/simon/WorkBuddy/spaces/2026_11_23_23-04-04/starpool-underwater-v2/app-proj/app/src/main/assets/models"
os.makedirs(OUT_DIR, exist_ok=True)

SEED = 202613
SEABED_BASE_Y = -1.55
WATER_SURFACE_Y = 4.35


def fract(v: float) -> float:
    return v - math.floor(v)


def hash12(x: float, y: float) -> float:
    p3x = fract(x * 0.1031)
    p3y = fract(y * 0.1031)
    p3z = fract(x * 0.1031)
    d = p3x * (p3y + 33.33) + p3y * (p3z + 33.33) + p3z * (p3x + 33.33)
    p3x += d
    p3y += d
    p3z += d
    return fract((p3x + p3y) * p3z)


def hash13(x: float, y: float, z: float) -> float:
    p3x = fract(x * 0.1031)
    p3y = fract(y * 0.1031)
    p3z = fract(z * 0.1031)
    d = p3x * (p3z + 31.32) + p3y * (p3y + 31.32) + p3z * (p3x + 31.32)
    p3x += d
    p3y += d
    p3z += d
    return fract((p3x + p3y) * p3z)


def hash33(ix: int, iy: int, iz: int):
    return (
        hash13(ix + 0.17, iy + 1.31, iz + 2.73),
        hash13(ix + 5.41, iy + 0.89, iz + 4.19),
        hash13(ix + 9.13, iy + 6.77, iz + 1.53),
    )


def noise2d(x: float, y: float) -> float:
    ix, iy = math.floor(x), math.floor(y)
    fx, fy = x - ix, y - iy
    ux = fx * fx * (3.0 - 2.0 * fx)
    uy = fy * fy * (3.0 - 2.0 * fy)
    a = hash12(ix, iy)
    b = hash12(ix + 1, iy)
    c = hash12(ix, iy + 1)
    d = hash12(ix + 1, iy + 1)
    return (a * (1.0 - ux) + b * ux) * (1.0 - uy) + (c * (1.0 - ux) + d * ux) * uy


def noise3d(x: float, y: float, z: float) -> float:
    ix, iy, iz = math.floor(x), math.floor(y), math.floor(z)
    fx, fy, fz = x - ix, y - iy, z - iz
    ux = fx * fx * (3.0 - 2.0 * fx)
    uy = fy * fy * (3.0 - 2.0 * fy)
    uz = fz * fz * (3.0 - 2.0 * fz)
    n000 = hash13(ix, iy, iz)
    n100 = hash13(ix + 1, iy, iz)
    n010 = hash13(ix, iy + 1, iz)
    n110 = hash13(ix + 1, iy + 1, iz)
    n001 = hash13(ix, iy, iz + 1)
    n101 = hash13(ix + 1, iy, iz + 1)
    n011 = hash13(ix, iy + 1, iz + 1)
    n111 = hash13(ix + 1, iy + 1, iz + 1)
    nx00 = n000 * (1.0 - ux) + n100 * ux
    nx10 = n010 * (1.0 - ux) + n110 * ux
    nx01 = n001 * (1.0 - ux) + n101 * ux
    nx11 = n011 * (1.0 - ux) + n111 * ux
    nxy0 = nx00 * (1.0 - uy) + nx10 * uy
    nxy1 = nx01 * (1.0 - uy) + nx11 * uy
    return nxy0 * (1.0 - uz) + nxy1 * uz


def fbm2d(x: float, y: float, octaves: int = 4) -> float:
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


def fbm3d(x: float, y: float, z: float, octaves: int = 4) -> float:
    v = 0.0
    amp = 0.5
    for _ in range(octaves):
        v += amp * noise3d(x, y, z)
        x = x * 2.04 + 13.7
        y = y * 2.04 + 29.3
        z = z * 2.04 + 19.1
        amp *= 0.5
    return v


def ridged3d(x: float, y: float, z: float, octaves: int = 4) -> float:
    v = 0.0
    amp = 0.52
    weight = 1.0
    for _ in range(octaves):
        n = 1.0 - abs(noise3d(x, y, z) * 2.0 - 1.0)
        n = n * n * weight
        weight = max(0.25, min(1.0, n * 1.8))
        v += n * amp
        x = x * 2.11 + 7.3
        y = y * 2.11 + 19.9
        z = z * 2.11 + 11.7
        amp *= 0.48
    return v


def voronoi3d_f2_f1(x: float, y: float, z: float):
    """Returns (f1, f2 - f1) for 3D cellular rock fracture planes."""
    ix, iy, iz = math.floor(x), math.floor(y), math.floor(z)
    fx, fy, fz = x - ix, y - iy, z - iz
    d1 = 99.0
    d2 = 99.0
    for dz in (-1, 0, 1):
        for dy in (-1, 0, 1):
            for dx in (-1, 0, 1):
                ox, oy, oz = hash33(ix + dx, iy + dy, iz + dz)
                rx = dx + ox - fx
                ry = dy + oy - fy
                rz = dz + oz - fz
                d = rx * rx + ry * ry + rz * rz
                if d < d1:
                    d2 = d1
                    d1 = d
                elif d < d2:
                    d2 = d
    s1 = math.sqrt(d1)
    s2 = math.sqrt(d2)
    return s1, s2 - s1


# Curated TASK 06 Framing Rock Layout (NOT evenly distributed!)
# Tuple: (wx, wz, sx, sy_height, sz, rock_type, bury_ratio, yaw_deg)
HERO_ROCKS = [
    # Lower-left foreground spatial framing cluster (anchor + stepped ledge)
    (-2.30, -2.55, 0.88, 0.48, 0.72, "boulder", 0.34, 24.0),
    (-1.62, -2.18, 0.42, 0.20, 0.35, "slab", 0.36, -18.0),
    (-3.35, -4.45, 1.18, 0.64, 0.94, "boulder", 0.30, 58.0),
    # Lower-right foreground spatial framing cluster
    (2.25, -2.42, 0.82, 0.42, 0.66, "boulder", 0.34, -36.0),
    (1.58, -2.95, 0.52, 0.22, 0.44, "slab", 0.36, 15.0),
    (3.45, -5.05, 1.12, 0.56, 0.88, "boulder", 0.30, 112.0),
    # Subtle midground side anchors (leaving center sand corridor open for negative space!)
    (-2.95, -7.25, 1.05, 0.48, 0.86, "slab", 0.32, 42.0),
    (2.85, -7.60, 0.98, 0.46, 0.82, "boulder", 0.32, -68.0),
    # Distant silhouette reefs dissolving into cool teal water scatter
    (-4.80, -10.80, 1.65, 0.82, 1.35, "boulder", 0.28, 12.0),
    (0.35, -11.90, 1.25, 0.54, 1.05, "slab", 0.30, 76.0),
    (4.60, -10.50, 1.55, 0.78, 1.28, "boulder", 0.28, -45.0),
    # Peripheral 360 VR grounding rocks (off-axis left/right/rear)
    (-6.20, -2.80, 1.30, 0.64, 1.05, "boulder", 0.30, 88.0),
    (6.10, -3.10, 1.25, 0.60, 1.00, "boulder", 0.30, -95.0),
    (-3.10, 4.10, 1.15, 0.56, 0.92, "boulder", 0.30, 140.0),
    (2.80, 4.30, 1.02, 0.48, 0.84, "slab", 0.30, -155.0),
]

# Small scattered accent stones inside/along edge of sunlit corridor (natural scale hierarchy)
CORRIDOR_ACCENT_PEBBLES = [
    (-1.05, -2.85, 0.16, 0.085, 0.13, "pebble", 0.38, 19.0),
    (-0.78, -3.15, 0.10, 0.055, 0.09, "pebble", 0.40, 74.0),
    (1.18, -2.25, 0.15, 0.078, 0.12, "pebble", 0.38, -44.0),
    (0.92, -3.85, 0.13, 0.068, 0.11, "pebble", 0.40, 122.0),
]


def terrain_height_world(wx: float, wz: float) -> float:
    """
    TASK 01 Layer 1 (Meter-scale dunes) + Layer 2 (Centimeter-scale asymmetric sand ripples)
    + subtle sand collar accumulation around foreground framing rocks.
    """
    r = math.hypot(wx, wz)

    # Layer 1: Meter-scale rolling dunes (wavelength ~6-8m)
    dune_primary = 0.24 * math.sin(wx * 0.48 + wz * 0.62 + fbm2d(wx * 0.16 + 2.1, wz * 0.16 - 1.4, 3) * 2.4)
    macro_fbm = (fbm2d(wx * 0.15 + 4.2, wz * 0.15 - 2.8, 3) - 0.5) * 0.42

    # Gentle central sunlit channel (wx ~ 0, wz ~ -4.5) flanked by slightly raised foreground banks
    d_clear = math.hypot(wx * 0.72, (wz + 4.6) * 0.85)
    channel = -0.22 * math.exp(-((d_clear / 4.2) ** 2))
    side_banks = 0.16 * (1.0 - math.exp(-((abs(wx) / 3.4) ** 2))) * math.exp(-(((wz + 3.2) / 5.5) ** 2))

    # Gentle outer undulation so seabed dissolves smoothly into far scatter
    outer_swell = 0.28 * (max(0.0, (r - 13.0) / 14.0) ** 1.35) * (0.65 + 0.35 * math.sin(math.atan2(wz, wx) * 3.0))

    # Layer 2: Real geometric centimeter-scale asymmetric current ripples (~36cm wavelength)
    # Steep lee face + gentle sunlit stoss face via 2nd harmonic phase shift
    w1 = fbm2d(wx * 0.36 + 3.1, wz * 0.36 + 7.4, 3)
    w2 = noise2d(wx * 1.15 - 4.2, wz * 1.15 - 1.9)
    ripple_phase = (wz * 0.90 + wx * 0.44) * 5.2 + w1 * 3.6 + w2 * 0.75
    ripple_fade = math.exp(-r * 0.075)
    asym_wave = math.sin(ripple_phase) + 0.30 * math.sin(2.0 * ripple_phase - 0.65)
    ripple_h = 0.044 * asym_wave * ripple_fade

    # Subtle sand-collar drift mound around hero framing boulders so burial feels physical
    rock_mound = 0.0
    for rx, rz, sx, sy, sz, _, _, _ in HERO_ROCKS[:8]:
        rad_eff = max(sx, sz) * 1.25
        d2 = ((wx - rx) ** 2 + (wz - rz) ** 2) / max(rad_eff * rad_eff, 0.05)
        if d2 < 4.0:
            rock_mound += 0.08 * sy * math.exp(-d2 * 1.1)

    return SEABED_BASE_Y + dune_primary + macro_fbm + channel + side_banks + outer_swell + ripple_h + rock_mound


def clear_scene():
    bpy.ops.wm.read_factory_settings(use_empty=True)


def create_placeholder_mat(name: str):
    mat = bpy.data.materials.new(name=name)
    mat.use_nodes = True
    return mat


def world_to_blender(wx: float, wy: float, wz: float):
    """glTF Y-up (+X right, +Y up, -Z forward) -> Blender Z-up (+X right, +Y forward, +Z up)."""
    return (wx, -wz, wy)


def export_glb(objs, filename: str):
    bpy.ops.object.select_all(action="DESELECT")
    for o in objs:
        o.select_set(True)
    bpy.context.view_layer.objects.active = objs[0]
    path = os.path.join(OUT_DIR, filename)
    bpy.ops.export_scene.gltf(
        filepath=path,
        use_selection=True,
        export_format="GLB",
        export_apply=True,
        export_normals=True,
        export_texcoords=True,
        export_yup=True,
    )
    print(f"[V3] Exported {path} ({os.path.getsize(path)} bytes)")
