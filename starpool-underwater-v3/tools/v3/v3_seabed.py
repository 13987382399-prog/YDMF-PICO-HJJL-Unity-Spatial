"""
TASK 01 — Seabed Mesh Generator (v3_seabed.glb)
High-resolution concentric radial seabed with:
  - Meter-scale rolling dunes + sunlit central channel
  - Real geometric centimeter-scale asymmetric sand ripples in near/mid field
  - Smooth sand collar mounds around framing rocks
"""
import math
import os
import sys
import bpy
import bmesh

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from v3_common import (
    clear_scene,
    create_placeholder_mat,
    export_glb,
    terrain_height_world,
    world_to_blender,
)


def build_seabed():
    clear_scene()
    mesh = bpy.data.meshes.new("V3SeabedMesh")
    obj = bpy.data.objects.new("V3Seabed", mesh)
    bpy.context.collection.objects.link(obj)
    bm = bmesh.new()
    uv_layer = bm.loops.layers.uv.new("UVMap")

    # Dense near/mid rings (~4-6cm spacing in foreground 0..7m) so cm-scale asymmetric ripples read geometrically
    rings = 104
    segs = 144
    max_r = 25.0

    center_v = bm.verts.new(world_to_blender(0.0, terrain_height_world(0.0, 0.0), 0.0))
    ring_verts = []
    for ir in range(1, rings + 1):
        t = ir / float(rings)
        # Non-linear concentration near camera/foreground
        r = max_r * (0.28 * t + 0.72 * (t ** 2.15))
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

    obj.data.materials.append(create_placeholder_mat("V3SandMat"))
    export_glb([obj], "v3_seabed.glb")


if __name__ == "__main__":
    build_seabed()
