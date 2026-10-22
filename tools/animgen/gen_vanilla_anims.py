import json
import math
import os
import sys

REPO = os.path.normpath(os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", ".."))
OUT = sys.argv[1] if len(sys.argv) > 1 else os.path.join(REPO, "src/main/resources/assets/storymodengine/storymodengine/animations")
DEG = 180.0 / math.pi
PI = math.pi

K = 0.9375
SHOULDER = (0.28, -0.54, -0.30)
HAND_OFFSET = {1: (0.0625, -0.25, 0.0), -1: (-0.0625, -0.25, 0.0)}
ITEM_OFFSET = {1: (-0.03125, -0.28125, -0.0625), -1: (0.03125, -0.28125, -0.0625)}


def key(t, v):
    return {"t": round(t, 4), "v": round(v, 3), "i": "linear"}


class Clip:
    def __init__(self, name, duration=1.0, loop=False):
        self.name = name
        self.duration = duration
        self.loop = loop
        self.bones = {}

    def put(self, bone, channel, axis, t, value):
        b = self.bones.setdefault(bone, {})
        c = b.setdefault(channel, {})
        c.setdefault(axis, []).append(key(t, value))

    def rot(self, bone, t, x=None, y=None, z=None):
        for axis, v in (("x", x), ("y", y), ("z", z)):
            if v is not None:
                self.put(bone, "rotation", axis, t, v)

    def pos(self, bone, t, x=None, y=None, z=None):
        for axis, v in (("x", x), ("y", y), ("z", z)):
            if v is not None:
                self.put(bone, "translation", axis, t, v)

    def json(self):
        bones = {}
        for bone, channels in self.bones.items():
            out = {}
            for channel, axes in channels.items():
                tolerance = 0.002 if channel == "translation" else 0.05
                out[channel] = {axis: simplify(keys, tolerance) for axis, keys in axes.items()}
            bones[bone] = out
        return {"duration": self.duration, "loop": self.loop, "bones": bones}


def simplify(keys, tolerance=0.05):
    if len(keys) <= 2:
        return keys
    out = [keys[0]]
    start = 0
    end = 2
    while end < len(keys):
        a = keys[start]
        c = keys[end]
        ok = True
        for k in keys[start + 1:end]:
            if c["t"] == a["t"]:
                ok = False
                break
            expected = a["v"] + (c["v"] - a["v"]) * (k["t"] - a["t"]) / (c["t"] - a["t"])
            if abs(expected - k["v"]) > tolerance:
                ok = False
                break
        if ok:
            end += 1
        else:
            out.append(keys[end - 1])
            start = end - 1
            end = start + 2
    out.append(keys[-1])
    return out


def van(x=None, y=None, z=None):
    return (None if x is None else -x * DEG, None if y is None else -y * DEG, None if z is None else z * DEG)


def lerp(a, b, t):
    return a + (b - a) * t


def clamp(v, lo, hi):
    return max(lo, min(hi, v))


def pitch_samples():
    points = set(range(-90, 91, 5))
    return sorted(points)


def pitch_phase(p):
    return (p + 90.0) / 180.0


clips = []


def static_clip(name, poses):
    clip = Clip(name, 1.0)
    for t in (0.0, 1.0):
        for bone, (x, y, z) in poses.items():
            clip.rot(bone, t, x, y, z)
    clips.append(clip)


for side, bone, ysign in ((1, "RightArm", 1), (-1, "LeftArm", -1)):
    suffix = "right" if side == 1 else "left"
    static_clip("hold_item_" + suffix, {bone: van(x=-PI / 10)})
    static_clip("block_" + suffix, {bone: van(x=-0.9424779, y=-PI / 6 * ysign)})
    static_clip("spear_" + suffix, {bone: van(x=-PI)})
    static_clip("brush_" + suffix, {bone: van(x=-PI / 5)})

    spy = Clip("spyglass_" + suffix, 1.0)
    horn = Clip("horn_" + suffix, 1.0)
    for p in sorted(set(pitch_samples()) | {-28, -27, -69, 69}):
        hx = p / DEG
        t = pitch_phase(p)
        spy.rot(bone, t, *van(x=clamp(hx - 1.9198622, -2.4, 3.3), y=-0.2617994 * ysign, z=0.0))
        horn.rot(bone, t, *van(x=clamp(hx, -1.2, 1.2) - 1.4835298, y=-PI / 6 * ysign, z=0.0))
    clips += [spy, horn]


def two_hand_pitch_clip(name, right_fn, left_fn):
    clip = Clip(name, 1.0)
    for p in pitch_samples():
        hx = p / DEG
        t = pitch_phase(p)
        rx, ry = right_fn(hx)
        lx, ly = left_fn(hx)
        clip.rot("RightArm", t, *van(x=rx, y=ry, z=0.0))
        clip.rot("LeftArm", t, *van(x=lx, y=ly, z=0.0))
    clips.append(clip)


two_hand_pitch_clip("bow_right", lambda hx: (-PI / 2 + hx, -0.1), lambda hx: (-PI / 2 + hx, 0.1 + 0.4))
two_hand_pitch_clip("bow_left", lambda hx: (-PI / 2 + hx, -0.1 - 0.4), lambda hx: (-PI / 2 + hx, 0.1))
two_hand_pitch_clip("crossbow_hold_right", lambda hx: (-PI / 2 + hx + 0.1, -0.3), lambda hx: (-1.5 + hx, 0.6))
two_hand_pitch_clip("crossbow_hold_left", lambda hx: (-1.5 + hx, -0.6), lambda hx: (-PI / 2 + hx + 0.1, 0.3))

for right_handed in (True, False):
    clip = Clip("crossbow_charge_" + ("right" if right_handed else "left"), 1.0)
    main, other = ("RightArm", "LeftArm") if right_handed else ("LeftArm", "RightArm")
    sign = 1 if right_handed else -1
    for i in range(0, 11):
        f = i / 10.0
        clip.rot(main, f, *van(x=-0.97079635, y=-0.8 * sign, z=0.0))
        clip.rot(other, f, *van(x=lerp(-0.97079635, -PI / 2, f), y=lerp(0.4, 0.85, f) * sign, z=0.0))
    clips.append(clip)

for left in (False, True):
    clip = Clip("swing_" + ("left" if left else "right"), 1.0)
    arm = "LeftArm" if left else "RightArm"
    for i in range(0, 41):
        t = i / 40.0
        body_y = math.sin(math.sqrt(t) * PI * 2) * 0.2 * (-1 if left else 1)
        f = 1.0 - (1.0 - t) ** 4
        f1 = math.sin(f * PI)
        f2 = math.sin(t * PI) * 0.7 * 0.75
        clip.rot("Body", t, *van(x=0.0, y=body_y, z=0.0))
        ax = -(f1 * 1.2 + f2)
        az = math.sin(t * PI) * -0.4
        if left:
            clip.rot("LeftArm", t, *van(x=ax + body_y, y=body_y * 2.0, z=az))
            clip.rot("RightArm", t, 0.0, 0.0, 0.0)
        else:
            clip.rot("RightArm", t, *van(x=ax, y=body_y * 2.0, z=az))
            clip.rot("LeftArm", t, *van(x=body_y, y=0.0, z=0.0))
    clips.append(clip)


def quadratic(v):
    return -65.0 * v + v * v


swim = Clip("swim", 1.0, True)
for i in range(0, 105):
    f5 = i * 0.25
    t = f5 / 26.0
    if f5 < 14.0:
        q = quadratic(f5) / quadratic(14.0)
        left = (0.0, PI, PI + 1.8707964 * q)
        right = (0.0, PI, PI - 1.8707964 * q)
    elif f5 < 22.0:
        f6 = (f5 - 14.0) / 8.0
        left = (PI / 2 * f6, PI, 5.012389 - 1.8707964 * f6)
        right = (PI / 2 * f6, PI, 1.2707963 + 1.8707964 * f6)
    else:
        f3 = (f5 - 22.0) / 4.0
        left = (PI / 2 - PI / 2 * f3, PI, PI)
        right = (PI / 2 - PI / 2 * f3, PI, PI)
    swim.rot("Head", t, *van(x=-PI / 4, y=0.0, z=0.0))
    swim.rot("LeftArm", t, *van(x=left[0], y=left[1], z=left[2]))
    swim.rot("RightArm", t, *van(x=right[0], y=right[1], z=right[2]))
clips.append(swim)

swim_legs = Clip("swim_legs", 1.0, True)
for i in range(0, 37):
    t = i / 36.0
    theta = t * 2 * PI
    swim_legs.rot("LeftLeg", t, *van(x=0.3 * math.cos(theta + PI), y=0.0, z=0.0))
    swim_legs.rot("RightLeg", t, *van(x=0.3 * math.cos(theta), y=0.0, z=0.0))
clips.append(swim_legs)

flying = Clip("fall_flying", 1.0, True)
for t in (0.0, 1.0):
    flying.rot("Head", t, *van(x=-PI / 4, y=0.0, z=0.0))
    for bone in ("RightArm", "LeftArm", "RightLeg", "LeftLeg", "Body", "BodyUp"):
        flying.rot(bone, t, 0.0, 0.0, 0.0)
clips.append(flying)

climb = Clip("climb", 1.0, True)
for i in range(0, 25):
    t = i / 24.0
    s = math.sin(t * 2 * PI)
    climb.rot("RightArm", t, *van(x=-2.6 + 0.35 * s, y=0.0, z=0.1))
    climb.rot("LeftArm", t, *van(x=-2.6 - 0.35 * s, y=0.0, z=-0.1))
    climb.rot("RightLeg", t, *van(x=-0.7 * (0.5 + 0.5 * s), y=0.0, z=0.0))
    climb.rot("LeftLeg", t, *van(x=-0.7 * (0.5 - 0.5 * s), y=0.0, z=0.0))
clips.append(climb)

sneak = Clip("sneak", 1.0, True)
for t in (0.0, 1.0):
    sneak.rot("Body", t, *van(x=0.5, y=0.0, z=0.0))
    sneak.rot("Head", t, *van(x=-0.5, y=0.0, z=0.0))
    sneak.rot("RightArm", t, *van(x=0.4 - 0.5, y=0.0, z=0.0))
    sneak.rot("LeftArm", t, *van(x=0.4 - 0.5, y=0.0, z=0.0))
    sneak.pos("Model", t, 0.0, -0.0625, 0.0)
clips.append(sneak)

by_name = {c.name: c for c in clips}


def elbow(name, bone, fn):
    clip = by_name[name]
    times = sorted({k["t"] for axes in clip.bones.values() for ch in axes.values() for keys in ch.values() for k in keys})
    for t in times:
        clip.rot(bone, t, fn(t), 0.0, 0.0)


for side, hand in (("right", "RightHand"), ("left", "LeftHand")):
    other = "LeftHand" if side == "right" else "RightHand"
    elbow("hold_item_" + side, hand, lambda t: 15.0)
    elbow("block_" + side, hand, lambda t: 55.0)
    elbow("spear_" + side, hand, lambda t: 30.0)
    elbow("brush_" + side, hand, lambda t: 35.0)
    elbow("horn_" + side, hand, lambda t: 50.0)
    elbow("spyglass_" + side, hand, lambda t: 10.0)
    elbow("bow_" + side, other, lambda t: 100.0)
    elbow("bow_" + side, hand, lambda t: 5.0)
    elbow("crossbow_hold_" + side, hand, lambda t: 25.0)
    elbow("crossbow_hold_" + side, other, lambda t: 25.0)
    elbow("crossbow_charge_" + side, hand, lambda t: 20.0)
    elbow("crossbow_charge_" + side, other, lambda t: 40.0 + 60.0 * t)
    elbow("swing_" + side, hand, lambda t: 30.0 * math.sin(t * PI))

import skeletal_clips
skeletal_clips.build(Clip, van, clips, by_name)
skeletal_clips.build_more(Clip, clips)
skeletal_clips.build_dodge(Clip, clips)
import bow_clips
bow_clips.build(Clip, van, clips)

import ground
_ground_model = ground.Model()
for _clip in clips:
    if _clip.name in ("dodge_forward", "dodge_back", "dodge_left", "dodge_right", "death_fall", "respawn_rise"):
        ground.ground(_ground_model, _clip, 0.0)
    elif _clip.name == "crouch_idle":
        ground.ground(_ground_model, _clip, 0.125 / 0.9375)

vanilla = {"format": 1, "clips": {c.name: c.json() for c in clips}}


os.makedirs(OUT, exist_ok=True)
with open(os.path.join(OUT, "player_vanilla.smeanim"), "w", encoding="utf-8") as f:
    json.dump(vanilla, f, indent=1)
print("vanilla clips", len(clips))
