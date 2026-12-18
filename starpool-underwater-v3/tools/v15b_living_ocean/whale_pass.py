"""Bake the deep reef opening and a 20-second swim on the existing 12-bone rig.
Pass the original Sea03 model directory followed by the output directory.
"""
import hashlib
import json
from pathlib import Path
import struct
import sys

import numpy as np
from whale_skin import REST, PARENTS, build_skin_weights


class Model:
    def __init__(self, path, digest):
        self.name = path.name
        raw = path.read_bytes()
        assert hashlib.sha256(raw).hexdigest() == digest
        end = 20 + struct.unpack_from("<I", raw, 12)[0]
        self.doc = json.loads(raw[20:end])
        self.data = bytearray(raw[end + 8:])

    def floats(self, index):
        a = self.doc["accessors"][index]
        v = self.doc["bufferViews"][a["bufferView"]]
        assert a["componentType"] == 5126 and "byteStride" not in v
        return np.frombuffer(self.data, dtype="<f4", offset=v["byteOffset"],
                             count=v["byteLength"]//4).reshape(a["count"], -1)

    def bounds(self, index):
        a = self.doc["accessors"][index]
        x = self.floats(index)
        a.update(min=x.min(0).tolist(), max=x.max(0).tolist())

    def write(self, directory):
        meta = json.dumps(self.doc, separators=(",", ":")).encode()
        meta += b" " * (-len(meta) % 4)
        header = struct.pack("<4sIII4s", b"glTF", 2, 28+len(meta)+len(self.data), len(meta), b"JSON")
        binary = struct.pack("<I4s", len(self.data), b"BIN\0")
        (directory / self.name).write_bytes(header + meta + binary + self.data)


def smooth(u):
    v = np.clip(u, 0, 1)
    return v*v*(3-2*v)


def lower_reef(src, out):
    reef = Model(src/"s03_schist.glb","da6dbf7046f0e33b4237720799a0aa9dcb23edabc97f9d8107ccb45d5bdbeaa7")
    x,y,z = reef.floats(0).T
    # Leave the planted ledges and the foreground untouched.
    def drop(x,z):
        return 6.1*smooth((-z-6.2)/6.1)*smooth((6-x)/9)
    n = reef.floats(1)
    n[:,0] += n[:,1]*(drop(x+.01,z)-drop(x-.01,z))/.02
    n[:,2] += n[:,1]*(drop(x,z+.01)-drop(x,z-.01))/.02
    n /= np.maximum(1e-8,np.linalg.norm(n,axis=1,keepdims=True))
    y -= drop(x,z)
    reef.bounds(0)
    reef.write(out)


def swim(src,out):
    whale = Model(src/"s03_whale_rigged.glb","6d4017103e8922d26d7e31e7fb0e217f8f57b9bdbe523ee8074d4fd34dcb5ee1")
    # Replace the cached binding as well as the clip, keeping the mesh and texture intact.
    ids, weights = build_skin_weights(whale.floats(1))
    view = whale.doc["bufferViews"][whale.doc["accessors"][4]["bufferView"]]
    assert view["byteLength"] == ids.nbytes
    start = view["byteOffset"]
    whale.data[start:start+ids.nbytes] = ids.tobytes()
    whale.floats(5)[:] = weights
    ibm = whale.floats(6).reshape(-1,4,4)
    for k, parent in enumerate(PARENTS):
        local = REST[k] if parent < 0 else REST[k]-REST[parent]
        whale.doc["nodes"][k+2]["translation"] = local.tolist()
        ibm[k,3,:3] = -REST[k]
    times = whale.floats(7)[:,0]
    times[:] = np.linspace(0,20,len(times))
    whale.bounds(7)
    u = np.linspace(0,2*np.pi,len(times))
    sin,cos = np.sin,np.cos
    # Three uneven strokes followed by a long, low-amplitude glide.
    phase = 3*u + .82*sin(u-.8) + .22*sin(2*u-.3)
    effort = .27 + .73*smooth(.63+.61*cos(u-1.35))
    root = whale.floats(8)
    root[:,1] = .005*effort*sin(phase+.4) + .006*sin(u)
    root[:,2] = .004*sin(u+.35)
    whale.bounds(8)

    def rotate(bone,x=0,y=0,z=0):
        a,b,c = [np.deg2rad(v)*.5 for v in (x,y,z)]
        q = whale.floats(9+bone)
        q[:,0] = sin(a)*cos(b)*cos(c)-cos(a)*sin(b)*sin(c)
        q[:,1] = cos(a)*sin(b)*cos(c)+sin(a)*cos(b)*sin(c)
        q[:,2] = cos(a)*cos(b)*sin(c)-sin(a)*sin(b)*cos(c)
        q[:,3] = cos(a)*cos(b)*cos(c)+sin(a)*sin(b)*sin(c)
        q[-1] = q[0]
        assert np.allclose(np.linalg.norm(q,axis=1),1)

    # Angles accumulate along the hierarchy. Pass a delayed wave down the
    # spine, then feather the whole fluke instead of bending its two tips.
    rotate(0,x=.7*sin(u+.2),z=-.8*effort*sin(phase+.4))
    rotate(1,z=-.18*effort*sin(phase+.8))
    for i,amp in enumerate((1.8,4.2,5.9,6.1,4.4)):
        delayed = phase - .45*(i+1)
        rotate(i+2,z=amp*effort*(sin(delayed)+.06*sin(2*delayed+.5)))
    rotate(7,z=effort*(9*sin(phase-2.86)-6*sin(phase-1.25)))
    for bone,side in ((8,1),(10,-1)):
        t = u + side*.23
        rotate(bone,x=-side*(5*sin(t)+2.6*effort*sin(phase-.45)),
               y=-side*3*cos(t),z=1.4*sin(t-.2))
        rotate(bone+1,x=-side*(3*sin(t-.5)+1.6*effort*sin(phase-1.2)))
    whale.write(out)


if __name__=="__main__":
    source,output = map(Path,sys.argv[1:3])
    if sys.argv[3:] != ["--whale-only"]:
        lower_reef(source,output)
    swim(source,output)
