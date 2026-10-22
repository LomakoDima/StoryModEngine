import json
import math
import os
import sys

import ground
from ground import Model, euler, quat_mul, rotate

LIB = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "..",
                   "src/main/resources/assets/storymodengine/storymodengine/animations/player_vanilla.smeanim")


def load_clip(name):
    return json.load(open(LIB, encoding="utf-8"))["clips"][name]


def value_at(keys, t):
    if not keys:
        return 0.0
    if t <= keys[0]["t"]:
        return keys[0]["v"]
    for a, b in zip(keys, keys[1:]):
        if a["t"] <= t <= b["t"]:
            span = b["t"] - a["t"]
            f = 0 if span <= 0 else (t - a["t"]) / span
            return a["v"] + (b["v"] - a["v"]) * f
    return keys[-1]["v"]


def clip_pose(clip, t):
    out = {}
    for bone, ch in clip["bones"].items():
        rot = ch.get("rotation")
        if rot:
            out[bone] = tuple(value_at(rot.get(a, []), t) for a in "xyz")
    return out


class FK(Model):
    def world(self, layers, node_name, local):
        target = [None]

        def walk(i, pt, pr):
            n = self.nodes[i]
            name = n.get("name")
            t = list(n.get("translation", (0, 0, 0)))
            r = tuple(n.get("rotation", (0, 0, 0, 1)))
            for pose in layers:
                if name in pose:
                    r = quat_mul(r, euler(*pose[name]))
            wt = tuple(a + b for a, b in zip(pt, rotate(pr, t)))
            wr = quat_mul(pr, r)
            if name == node_name:
                p = rotate(wr, local)
                target[0] = (wt[0] + p[0], wt[1] + p[1], wt[2] + p[2])
            for c in self.children[i]:
                walk(c, wt, wr)

        for root in self.roots:
            walk(root, (0, 0, 0), (0, 0, 0, 1))
        return target[0]


def dist(a, b):
    return math.sqrt(sum((x - y) ** 2 for x, y in zip(a, b)))


if __name__ == "__main__":
    fk = FK()
    base = clip_pose(load_clip("bow_right"), 0.5)
    add = clip_pose(load_clip("bow_draw_right"), 1.0)
    print("python draw fist p=1", [round(v, 3) for v in fk.world([base, add], "LeftHand", (0, -0.45, 0))])
