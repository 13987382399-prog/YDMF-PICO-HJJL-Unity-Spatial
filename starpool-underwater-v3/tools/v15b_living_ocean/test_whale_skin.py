"""Check the shipped whale, including the cached-input animation rebake."""
import json
from pathlib import Path
import struct
import unittest

import numpy as np
from whale_skin import REST, build_skin_weights


class WhaleSkinTest(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        root = Path(__file__).resolve().parents[2]
        raw = (root / "app-proj/app/src/main/assets/models/s03_whale_rigged.glb").read_bytes()
        end = 20 + struct.unpack_from("<I", raw, 12)[0]
        doc = json.loads(raw[20:end])

        def read(index):
            acc = doc["accessors"][index]
            view = doc["bufferViews"][acc["bufferView"]]
            start = end + 8 + view.get("byteOffset", 0)
            dtype = {5121: "u1", 5126: "<f4"}[acc["componentType"]]
            return np.frombuffer(raw[start:start + view["byteLength"]], dtype).reshape(acc["count"], -1)

        mesh = doc["meshes"][0]["primitives"][0]["attributes"]
        cls.pos = read(mesh["POSITION"])
        cls.ids = read(mesh["JOINTS_0"])
        cls.weights = read(mesh["WEIGHTS_0"])
        cls.inverse = read(doc["skins"][0]["inverseBindMatrices"]).reshape(-1,4,4)
        cls.curves = [read(s["output"]) for s in doc["animations"][0]["samplers"]]

    def test_cached_binding_matches_generator(self):
        ids, weights = build_skin_weights(self.pos)
        np.testing.assert_array_equal(self.ids, ids)
        np.testing.assert_allclose(self.weights, weights, atol=1e-6)
        np.testing.assert_allclose(self.weights.sum(1), 1, atol=1e-6)
        np.testing.assert_allclose(self.inverse[:,3,:3], -REST, atol=1e-6)

    def test_flukes_cannot_pull_the_head_or_pectoral_fins(self):
        tail = ((self.ids == 7) * self.weights).sum(1)
        x = self.pos[:,0]
        self.assertEqual(tail[x > -.30].max(), 0.)
        self.assertGreater(tail[x < -.49].min(), .99)

    def test_loop_has_no_jump(self):
        for curve in self.curves:
            np.testing.assert_allclose(curve[0], curve[-1], atol=1e-6)


if __name__ == "__main__":
    unittest.main()
