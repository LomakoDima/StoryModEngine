import base64
import json
import math
import os
import struct

MODEL = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "..",
                     "src/main/resources/assets/storymodengine/storymodengine/models/player_model_slim.gltf")


def quat_mul(a, b):
    ax, ay, az, aw = a
    bx, by, bz, bw = b
    return (aw * bx + ax * bw + ay * bz - az * by,
            aw * by - ax * bz + ay * bw + az * bx,
            aw * bz + ax * by - ay * bx + az * bw,
            aw * bw - ax * bx - ay * by - az * bz)


def quat_axis(axis, degrees):
    h = math.radians(degrees) / 2.0
    s = math.sin(h)
    return (axis[0] * s, axis[1] * s, axis[2] * s, math.cos(h))


def euler(x, y, z):
    return quat_mul(quat_mul(quat_axis((0, 0, 1), z), quat_axis((0, 1, 0), y)), quat_axis((1, 0, 0), x))


def rotate(q, v):
    x, y, z, w = q
    vx, vy, vz = v
    tx = 2 * (y * vz - z * vy)
    ty = 2 * (z * vx - x * vz)
    tz = 2 * (x * vy - y * vx)
    return (vx + w * tx + (y * tz - z * ty), vy + w * ty + (z * tx - x * tz), vz + w * tz + (x * ty - y * tx))


class Model:
    def __init__(self, path=MODEL):
        d = json.load(open(path, encoding="utf-8"))
        bufs = [base64.b64decode(b["uri"].split(",", 1)[1]) for b in d["buffers"]]

        def acc(i):
            a = d["accessors"][i]
            bv = d["bufferViews"][a["bufferView"]]
            n = {"SCALAR": 1, "VEC2": 2, "VEC3": 3, "VEC4": 4}[a["type"]]
            off = bv.get("byteOffset", 0) + a.get("byteOffset", 0)
            st = bv.get("byteStride", 4 * n)
            return [struct.unpack_from("<%df" % n, bufs[bv["buffer"]], off + k * st) for k in range(a["count"])]

        self.nodes = d["nodes"]
        self.children = {i: n.get("children", []) for i, n in enumerate(self.nodes)}
        self.roots = d["scenes"][0]["nodes"]
        self.verts = {}
        for i, n in enumerate(self.nodes):
            if "mesh" in n:
                pts = []
                for prim in d["meshes"][n["mesh"]]["primitives"]:
                    pts += acc(prim["attributes"]["POSITION"])
                self.verts[i] = pts

    def min_y(self, pose):
        best = [float("inf")]

        def walk(i, pt, pr):
            n = self.nodes[i]
            name = n.get("name")
            t = list(n.get("translation", (0, 0, 0)))
            r = tuple(n.get("rotation", (0, 0, 0, 1)))
            if name in pose:
                rot, off = pose[name]
                if off is not None:
                    t = [t[0] + off[0], t[1] + off[1], t[2] + off[2]]
                if rot is not None:
                    r = quat_mul(r, euler(*rot))
            wt = tuple(a + b for a, b in zip(pt, rotate(pr, t)))
            wr = quat_mul(pr, r)
            for v in self.verts.get(i, []):
                p = rotate(wr, v)
                best[0] = min(best[0], wt[1] + p[1])
            for c in self.children[i]:
                walk(c, wt, wr)

        for root in self.roots:
            walk(root, (0, 0, 0), (0, 0, 0, 1))
        return best[0]


def value_at(keys, t):
    if not keys:
        return None
    if t <= keys[0]["t"]:
        return keys[0]["v"]
    for a, b in zip(keys, keys[1:]):
        if a["t"] <= t <= b["t"]:
            span = b["t"] - a["t"]
            f = 0 if span <= 0 else (t - a["t"]) / span
            return a["v"] + (b["v"] - a["v"]) * f
    return keys[-1]["v"]


def pose_at(clip, t):
    pose = {}
    for bone, channels in clip.bones.items():
        rot = channels.get("rotation")
        pos = channels.get("translation")
        r = tuple(value_at(rot.get(a, []), t) or 0.0 for a in "xyz") if rot else None
        p = tuple(value_at(pos.get(a, []), t) or 0.0 for a in "xyz") if pos else None
        pose[bone] = (r, p)
    return pose


def ground(model, clip, target, times=None):
    rest = model.min_y({})
    goal = rest + target
    model_pos = clip.bones.setdefault("Model", {}).setdefault("translation", {})
    for axis in "xz":
        model_pos.setdefault(axis, [])
    ys = model_pos.setdefault("y", [])
    stamps = sorted({k["t"] for ch in clip.bones.values() for axes in ch.values() for keys in axes.values() for k in keys})
    fixed = []
    for t in stamps:
        pose = pose_at(clip, t)
        current = pose.get("Model", (None, (0, 0, 0)))[1] or (0, 0, 0)
        low = model.min_y(pose)
        fixed.append({"t": round(t, 4), "v": round(current[1] + goal - low, 4), "i": "linear"})
    model_pos["y"] = fixed
    for axis in "xz":
        if not model_pos[axis]:
            model_pos[axis] = [{"t": stamps[0], "v": 0.0, "i": "linear"}, {"t": stamps[-1], "v": 0.0, "i": "linear"}]
