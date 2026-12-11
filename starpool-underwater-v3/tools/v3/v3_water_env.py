"""
TASK 04 — Ocean Surface, Atmospheric God-Rays & Seamless Sky Dome Mesh Generator.
Generates:
  - v3_ocean_surface.glb (high-density concentric mesh for multi-scale Gerstner waves)
  - v3_godrays.glb (soft volumetric shafts aligned strictly to unified sunDir)
  - v3_sky_dome.glb (seamless 360 underwater scattering dome)
"""
import math
import os
import sys
import bpy
import bmesh

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from v3_common import (
    WATER_SURFACE_Y,
    clear_scene,
    create_placeholder_mat,
    export_glb,
    world_to_blender,
)


def build_ocean_surface():
    clear_scene()
    mesh = bpy.data.meshes.new("V3OceanSurfaceMesh")
    obj = bpy.data.objects.new("V3OceanSurface", mesh)
    bpy.context.collection.objects.link(obj)
    bm = bmesh.new()
    uv_layer = bm.loops.layers.uv.new("UVMap")

    rings = 64
    segs = 128
    max_r = 25.0

    center_v = bm.verts.new(world_to_blender(0.0, WATER_SURFACE_Y, 0.0))
    ring_verts = []
    for ir in range(1, rings + 1):
        t = ir / float(rings)
        r = max_r * (0.30 * t + 0.70 * (t ** 1.75))
        row = []
        for iseg in range(segs):
            ang = (iseg / float(segs)) * 2.0 * math.pi
            wx = r * math.cos(ang)
            wz = r * math.sin(ang)
            row.append(bm.verts.new(world_to_blender(wx, WATER_SURFACE_Y, wz)))
        ring_verts.append(row)

    # Downward normals (viewed from underwater looking upward)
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

    obj.data.materials.append(create_placeholder_mat("V3OceanSurfMat"))
    export_glb([obj], "v3_ocean_surface.glb")


def build_godrays():
    """
    Soft diagonal shafts aligned strictly to unified uwSunDir() = normalize(-0.52, 0.80, -0.30).
    """
    clear_scene()
    mesh = bpy.data.meshes.new("V3GodRaysMesh")
    obj = bpy.data.objects.new("V3GodRays", mesh)
    bpy.context.collection.objects.link(obj)
    bm = bmesh.new()
    uv_layer = bm.loops.layers.uv.new("UVMap")

    y_top = WATER_SURFACE_Y - 0.08
    y_bot = -0.85
    dy = y_top - y_bot
    # Match uwSunDir() = normalize(-0.52, 0.80, -0.30) -> descending along -sunDir shifts (+0.52/0.80, -1, +0.30/0.80)
    shift_x = (0.52 / 0.80) * dy
    shift_z = (0.30 / 0.80) * dy

    # Subtle layered shafts descending from upper-left across open sunlit water column
    shafts = [
        (-4.2, -4.6, 1.8, 2.9, 10.0),
        (-3.0, -5.8, 2.2, 3.5, -15.0),
        (-1.8, -5.0, 2.0, 3.2, 22.0),
        (-0.7, -6.5, 2.4, 3.8, -10.0),
        (-3.4, -7.8, 2.2, 3.4, 28.0),
        (0.5, -5.8, 1.8, 2.8, -18.0),
        (-2.2, -8.8, 2.6, 4.0, 12.0),
        (1.4, -7.8, 1.9, 3.0, -8.0),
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

    obj.data.materials.append(create_placeholder_mat("V3GodRaysMat"))
    export_glb([obj], "v3_godrays.glb")


def build_sky_dome():
    clear_scene()
    mesh = bpy.data.meshes.new("V3SkyDomeMesh")
    obj = bpy.data.objects.new("V3SkyDome", mesh)
    bpy.context.collection.objects.link(obj)
    bm = bmesh.new()
    uv_layer = bm.loops.layers.uv.new("UVMap")

    rings = 24
    segs = 48
    radius = 26.0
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

    obj.data.materials.append(create_placeholder_mat("V3SkyMat"))
    export_glb([obj], "v3_sky_dome.glb")


if __name__ == "__main__":
    build_ocean_surface()
    build_godrays()
    build_sky_dome()
