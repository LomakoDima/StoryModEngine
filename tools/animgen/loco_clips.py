import json
import math
import os
import sys

HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.join(HERE, "..", "..")
ANIMATIONS = os.path.join(ROOT, "src/main/resources/assets/storymodengine/storymodengine/animations")
VANILLA = os.path.join(ANIMATIONS, "player_vanilla.smeanim")

SCALE = 0.9375
HIP_X = 0.125
HIP_Y = 0.75
UPPER = 0.375
LOWER = 0.375
REACH = 0.97 * (UPPER + LOWER)
CROUCH_GROUND = 0.125 / SCALE
SHIN_HALF = 0.125
CROSSOVER = 60.0
KNEE_LIFT = 0.4
SWING_CONTINUITY = 0.85
SWING_LIFT_GAIN = 1.15
CROSSOVER_CHEST = 0.85
RATE = 120.0
FAST_RATE = 240.0

WALK_SPEED = 2.16
RUN_SPEED = 4.32
SPRINT_SPEED = 5.61
CROUCH_SPEED = 1.3

MC_FRICTION = 0.6 * 0.91


def add(a, b):
    return (a[0] + b[0], a[1] + b[1], a[2] + b[2])


def sub(a, b):
    return (a[0] - b[0], a[1] - b[1], a[2] - b[2])


def mul(a, s):
    return (a[0] * s, a[1] * s, a[2] * s)


def dot(a, b):
    return a[0] * b[0] + a[1] * b[1] + a[2] * b[2]


def cross(a, b):
    return (a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0])


def length(a):
    return math.sqrt(dot(a, a))


def norm(a):
    n = length(a)
    return (0.0, 0.0, 0.0) if n < 1e-9 else mul(a, 1.0 / n)


def smooth(t):
    t = max(0.0, min(1.0, t))
    return t * t * t * (t * (t * 6 - 15) + 10)


def ease(t):
    t = max(0.0, min(1.0, t))
    return t * t * (3 - 2 * t)


def lerp(a, b, t):
    return a + (b - a) * t


def euler_from_columns(x, y, z):
    r20 = x[2]
    r21 = y[2]
    r22 = z[2]
    r10 = x[1]
    r00 = x[0]
    ry = math.asin(max(-1.0, min(1.0, -r20)))
    rx = math.atan2(r21, r22)
    rz = math.atan2(r10, r00)
    return (math.degrees(rx), math.degrees(ry), math.degrees(rz))


def rot_x(v, deg):
    a = math.radians(deg)
    c, s = math.cos(a), math.sin(a)
    return (v[0], v[1] * c - v[2] * s, v[1] * s + v[2] * c)


def rot_y(v, deg):
    a = math.radians(deg)
    c, s = math.cos(a), math.sin(a)
    return (v[0] * c + v[2] * s, v[1], -v[0] * s + v[2] * c)


def rot_z(v, deg):
    a = math.radians(deg)
    c, s = math.cos(a), math.sin(a)
    return (v[0] * c - v[1] * s, v[0] * s + v[1] * c, v[2])


def apply_euler(v, e):
    return rot_z(rot_y(rot_x(v, e[0]), e[1]), e[2])


def leg_ik(hip, foot, pole=(0.0, 0.0, -1.0)):
    d = sub(foot, hip)
    dist = length(d)
    if dist < 1e-6:
        d = (0.0, -1.0, 0.0)
        dist = 1e-6
    u = mul(d, 1.0 / dist)
    dist = max(abs(UPPER - LOWER) + 1e-4, min(REACH, dist))
    w = sub(pole, mul(u, dot(pole, u)))
    if length(w) < 1e-6:
        w = pole
    w = norm(w)
    cos_a = (UPPER * UPPER + dist * dist - LOWER * LOWER) / (2 * UPPER * dist)
    cos_a = max(-1.0, min(1.0, cos_a))
    sin_a = math.sqrt(1 - cos_a * cos_a)
    knee = add(hip, add(mul(u, UPPER * cos_a), mul(w, UPPER * sin_a)))
    sole = add(hip, mul(u, dist))
    bone = norm(sub(knee, hip))
    y_axis = mul(bone, -1.0)
    shin = norm(sub(sole, knee))
    perp = sub(shin, mul(bone, dot(shin, bone)))
    if length(perp) < 1e-6:
        back = mul(pole, -1.0)
        perp = sub(back, mul(y_axis, dot(back, y_axis)))
    z_axis = norm(perp)
    x_axis = cross(y_axis, z_axis)
    bend = math.degrees(math.acos(max(-1.0, min(1.0, dot(bone, shin)))))
    return (x_axis, y_axis, z_axis), -bend


def leg_sole(hip, thigh, knee_x):
    knee = add(hip, apply_euler((0.0, -UPPER, 0.0), thigh))
    shin = apply_euler(rot_x((0.0, -LOWER, 0.0), knee_x), thigh)
    return add(knee, shin)


class Clip:

    def __init__(self, name, duration, loop=False):
        self.name = name
        self.duration = duration
        self.loop = loop
        self.frames = []
        self.meta = {}
        self.curves = {}

    def frame(self, t, pose, curves=None):
        self.frames.append((t, pose))
        for key, value in (curves or {}).items():
            self.curves.setdefault(key, []).append((t, value))

    def json(self):
        bones = {}
        channels = {}
        previous = {}
        for t, pose in self.frames:
            for bone, (rot, pos) in pose.items():
                if rot is not None:
                    rot = continuous_euler(previous.get(bone), rot)
                    previous[bone] = rot
                    for axis, value in zip("xyz", rot):
                        channels.setdefault((bone, "rotation", axis), []).append((t, value))
                if pos is not None:
                    for axis, value in zip("xyz", pos):
                        channels.setdefault((bone, "translation", axis), []).append((t, value))
        for (bone, kind, axis), keys in channels.items():
            tolerance = 0.05 if kind == "rotation" else 0.0015
            if kind == "rotation":
                keys = unwrap(keys)
            bones.setdefault(bone, {}).setdefault(kind, {})[axis] = [key(t, v) for t, v in simplify(keys, tolerance)]
        out = {"duration": round(self.duration, 4), "loop": self.loop, "bones": bones}
        meta = dict(self.meta)
        if self.curves:
            meta["curves"] = {name: [key(t, v) for t, v in simplify(keys, 0.002)] for name, keys in self.curves.items()}
        if meta:
            out["meta"] = meta
        return out


def wrap_near(value, reference):
    while value - reference > 180:
        value -= 360
    while value - reference < -180:
        value += 360
    return value


def continuous_euler(previous, rot):
    if previous is None:
        return rot
    alternative = (rot[0] + 180.0, 180.0 - rot[1], rot[2] + 180.0)
    best = None
    best_cost = None
    for candidate in (rot, alternative):
        fitted = tuple(wrap_near(v, r) for v, r in zip(candidate, previous))
        cost = sum(abs(v - r) for v, r in zip(fitted, previous))
        if best_cost is None or cost < best_cost:
            best = fitted
            best_cost = cost
    return best


def unwrap(keys):
    out = []
    previous = None
    for t, v in keys:
        if previous is not None:
            while v - previous > 180:
                v -= 360
            while v - previous < -180:
                v += 360
        out.append((t, v))
        previous = v
    return out


def key(t, v):
    return {"t": round(t, 4), "v": round(v, 4), "i": "linear"}


def simplify(keys, tolerance):
    if len(keys) <= 2:
        return keys
    out = [keys[0]]
    start = 0
    end = 2
    while end < len(keys):
        t0, v0 = keys[start]
        t1, v1 = keys[end]
        ok = True
        for k in range(start + 1, end):
            t, v = keys[k]
            f = (t - t0) / (t1 - t0) if t1 > t0 else 0
            if abs(v0 + (v1 - v0) * f - v) > tolerance:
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


def samples(duration, rate=None):
    n = max(2, int(math.ceil(duration * (rate or RATE))))
    return [duration * i / n for i in range(n + 1)]


def load_crouch():
    clip = json.load(open(VANILLA, encoding="utf-8"))["clips"]["crouch_idle"]
    pose = {}
    for bone, channels in clip["bones"].items():
        rot = channels.get("rotation")
        pos = channels.get("translation")
        r = tuple(rot[a][0]["v"] for a in "xyz") if rot else None
        p = tuple(pos[a][0]["v"] for a in "xyz") if pos else None
        pose[bone] = (r, p)
    return pose


CROUCH = load_crouch()


class Style:

    def __init__(self, lean, arm, elbow, elbow_swing, arm_out, twist, head, crouch=False):
        self.lean = lean
        self.arm = arm
        self.elbow = elbow
        self.elbow_swing = elbow_swing
        self.arm_out = arm_out
        self.twist = twist
        self.head = head
        self.crouch = crouch


WALK_STYLE = Style(-3.0, 18.0, 10.0, 8.0, 3.0, 3.0, 2.0)
RUN_STYLE = Style(-8.0, 30.0, 40.0, 14.0, 4.0, 5.0, 6.0)
SPRINT_STYLE = Style(-13.0, 42.0, 62.0, 14.0, 5.0, 6.0, 10.0)
CROUCH_STYLE = Style(-16.0, 9.0, 22.0, 4.0, 6.0, 2.0, 20.0, crouch=True)
STAND_STYLE = Style(0.0, 0.0, 6.0, 0.0, 3.0, 0.0, 0.0)


def upper_body(style, swing_left, swing_right, lean_extra=0.0, side_lean=0.0, arm_scale=1.0, body_yaw=0.0):
    pose = {}
    lean = style.lean + lean_extra
    twist = style.twist * (swing_left - swing_right) * 0.5
    head_yaw = -twist + body_yaw * (1.0 - CROSSOVER_CHEST) / CROSSOVER_CHEST
    if style.crouch:
        body = CROUCH["Body"][0]
        pose["Body"] = ((body[0] + lean_extra, twist + body_yaw, side_lean), None)
        pose["BodyUp"] = (CROUCH["BodyUp"][0], None)
        pose["Head"] = ((CROUCH["Head"][0][0] - lean_extra * 0.8, head_yaw, 0.0), None)
        base_arm = CROUCH["RightArm"][0][0]
    else:
        pose["Body"] = ((lean, twist + body_yaw, side_lean), None)
        pose["BodyUp"] = ((0.0, 0.0, 0.0), None)
        pose["Head"] = ((style.head - lean_extra * 0.8, head_yaw, -side_lean * 0.5), None)
        base_arm = 0.0
    amp = style.arm * arm_scale
    right_arm = base_arm + amp * swing_left
    left_arm = base_arm + amp * swing_right
    pose["RightArm"] = ((right_arm, 0.0, style.arm_out), None)
    pose["LeftArm"] = ((left_arm, 0.0, -style.arm_out), None)
    pose["RightHand"] = ((style.elbow + style.elbow_swing * max(0.0, swing_left), 0.0, 0.0), None)
    pose["LeftHand"] = ((style.elbow + style.elbow_swing * max(0.0, swing_right), 0.0, 0.0), None)
    return pose


def shin_dip(hip, thigh, knee_x):
    knee = add(hip, apply_euler((0.0, -UPPER, 0.0), thigh))
    sole = leg_sole(hip, thigh, knee_x)
    lowest = sole[1]
    for cx in (-SHIN_HALF, SHIN_HALF):
        for cz in (-SHIN_HALF, SHIN_HALF):
            corner = add(knee, apply_euler(rot_x((cx, -LOWER, cz), knee_x), thigh))
            lowest = min(lowest, corner[1])
    return sole[1] - lowest


def hip_position(side, hip_offset, yaw=0.0):
    local = rot_y((side * HIP_X, 0.0, 0.0), yaw)
    return (local[0] + hip_offset[0], HIP_Y + hip_offset[1], local[2] + hip_offset[2])


def legs_pose(hip_offset, left_foot, right_foot, yaw=0.0):
    pose = {"Model": ((0.0, yaw, 0.0), hip_offset)}
    pole = norm(rot_y((0.0, KNEE_LIFT, -1.0), yaw))
    for name, step, side, foot in (("LeftLeg", "LeftStep", -1.0, left_foot), ("RightLeg", "RightStep", 1.0, right_foot)):
        hip = hip_position(side, hip_offset, yaw)
        target = foot
        axes, knee = leg_ik(hip, target, pole)
        for _ in range(8):
            dip = shin_dip(hip, euler_from_columns(*axes), knee)
            target = (foot[0], foot[1] + dip, foot[2])
            axes, knee = leg_ik(hip, target, pole)
        local = tuple(rot_y(axis, -yaw) for axis in axes)
        pose[name] = (euler_from_columns(*local), None)
        pose[step] = ((knee, 0.0, 0.0), None)
    return pose


def required_drop(hip_offset_xz, feet, locks=(1.0, 1.0), yaw=0.0):
    worst = 0.0
    for side, foot, lock in ((-1.0, feet[0], locks[0]), (1.0, feet[1], locks[1])):
        if lock < 0.5:
            continue
        hip = hip_position(side, (hip_offset_xz[0], 0.0, hip_offset_xz[1]), yaw)
        horizontal = math.hypot(foot[0] - hip[0], foot[2] - hip[2])
        horizontal = min(horizontal, REACH - 1e-3)
        allowed = foot[1] + math.sqrt(REACH * REACH - horizontal * horizontal) - HIP_Y
        worst = min(worst, allowed)
    return worst


def hip_curve(needs, dt, window=0.08):
    reach = max(1, int(round(window / dt)))
    eroded = [min(needs[max(0, i - reach):i + reach + 1]) for i in range(len(needs))]
    half = max(1, reach // 2)
    out = []
    for i in range(len(eroded)):
        part = eroded[max(0, i - half):i + half + 1]
        out.append(min(sum(part) / len(part), -0.004))
    return out


def swing_amount(foot, hip_z, half):
    return max(-1.0, min(1.0, -(foot[2] - hip_z) / half)) if half > 1e-6 else 0.0


def swing_along(s, stride, stance):
    tangent = -stride * (1 - stance) / stance * SWING_CONTINUITY
    h00 = 2 * s ** 3 - 3 * s ** 2 + 1
    h10 = s ** 3 - 2 * s ** 2 + s
    h01 = -2 * s ** 3 + 3 * s ** 2
    h11 = s ** 3 - s ** 2
    return h00 * (-stride / 2) + h10 * tangent + h01 * (stride / 2) + h11 * tangent


def swing_height(s, lift):
    return SWING_LIFT_GAIN * lift / SCALE * math.sin(math.pi * s) ** 2


def cycle(name, speed, direction, period, stance, lift, style, bob, ground=0.0, hip_y=None):
    clip = Clip(name, period, loop=True)
    stance_time = stance * period
    stride = speed * stance_time / SCALE
    dx, dz = direction
    lateral = abs(dx) > 0.5
    yaw = -CROSSOVER * dx if lateral else 0.0
    leg_forward = rot_y((0.0, 0.0, -1.0), yaw)
    times = samples(period)
    frames = []
    for t in times:
        phase = t / period
        feet = []
        locks = []
        for side, offset in ((-1.0, 0.0), (1.0, 0.5)):
            p = (phase - offset) % 1.0
            base = rot_y((side * HIP_X, 0.0, 0.0), yaw)
            if p < stance:
                u = p / stance
                along = stride / 2 - stride * u
                foot = (base[0] + dx * along, ground, base[2] + dz * along)
                locks.append(1.0 if 0.04 < u < 0.92 else 0.0)
            else:
                s = (p - stance) / (1 - stance)
                along = swing_along(s, stride, stance)
                foot = (base[0] + dx * along, ground + swing_height(s, lift), base[2] + dz * along)
                locks.append(0.0)
            feet.append(foot)
        frames.append((t, feet, locks))

    def sway_at(phase):
        return (0.012 if not lateral else 0.0) * math.sin(2 * math.pi * phase)

    needs = [required_drop((sway_at(t / period), 0.0), feet, locks, yaw) for t, feet, locks in frames]
    count = len(needs) - 1
    tripled = needs[:count] * 3 + [needs[0]]
    smoothed = hip_curve(tripled, period / count)[count:2 * count + 1]
    lowest = min(smoothed)
    half = max(stride / 2, 1e-6)
    for index, (t, feet, locks) in enumerate(frames):
        phase = t / period
        need = smoothed[index]
        target_y = hip_y if hip_y is not None else lowest + bob * (1 - math.cos(4 * math.pi * phase)) / 2
        offset_y = min(need, target_y)
        hip = (sway_at(phase), offset_y, 0.0)
        pose = legs_pose(hip, feet[0], feet[1], yaw)
        swings = []
        for side, foot in ((-1.0, feet[0]), (1.0, feet[1])):
            base = rot_y((side * HIP_X, 0.0, 0.0), yaw)
            forwardness = dot((foot[0] - base[0], 0.0, foot[2] - base[2]), leg_forward) / half
            swings.append(max(-1.0, min(1.0, forwardness)))
        swing_l, swing_r = swings
        if dz > 0.5:
            swing_l, swing_r = -swing_l, -swing_r
        pose.update(upper_body(style, swing_l, swing_r, lean_extra=(4.0 if dz > 0.5 else 0.0),
                               side_lean=-dx * 3.0, arm_scale=0.6 if lateral else 1.0,
                               body_yaw=-yaw * CROSSOVER_CHEST))
        clip.frame(t, pose, {"footLockL": locks[0], "footLockR": locks[1]})
    clip.meta = {"stride": round(speed * period, 4), "speed": speed, "markers": {"footL_down": 0.0, "footR_down": 0.5}}
    return clip


def mc_velocity(start, target, ticks):
    out = [start]
    v = start
    for _ in range(ticks):
        v = v * MC_FRICTION + target * (1 - MC_FRICTION)
        out.append(v)
    return out


def velocity_at(profile, t):
    x = t * 20.0
    i = int(math.floor(x))
    if i >= len(profile) - 1:
        return profile[-1]
    return lerp(profile[i], profile[i + 1], x - i)


def integrate(profile, duration):
    times = samples(duration)
    distance = [0.0]
    for a, b in zip(times, times[1:]):
        distance.append(distance[-1] + (velocity_at(profile, a) + velocity_at(profile, b)) * 0.5 * (b - a))
    return times, distance


class Planner:

    def __init__(self, duration, profile, ground=0.0, base_x=HIP_X):
        self.duration = duration
        self.times, self.distance = integrate(profile, duration)
        self.ground = ground
        self.base_x = base_x
        self.plants = {-1.0: [], 1.0: []}

    def at(self, t):
        for i in range(len(self.times) - 1):
            if t <= self.times[i + 1]:
                f = (t - self.times[i]) / max(1e-9, self.times[i + 1] - self.times[i])
                return lerp(self.distance[i], self.distance[i + 1], f)
        return self.distance[-1]

    def plant(self, side, start_pos, steps):
        self.plants[side] = (start_pos, steps)

    def foot(self, side, t, lift):
        start_pos, steps = self.plants[side]
        pinned = start_pos
        for lift_t, contact_t, lead in steps:
            target = self.at(contact_t) + lead
            if t < lift_t:
                break
            if t < contact_t:
                s = (t - lift_t) / (contact_t - lift_t)
                world = lerp(pinned, target, smooth(s))
                return world, lift / SCALE * math.sin(math.pi * s), 0.0
            pinned = target
        return pinned, 0.0, 1.0

    def frames(self, lift, direction=(0.0, -1.0)):
        dx, dz = direction
        out = []
        for t in self.times:
            hip_world = self.at(t)
            feet = []
            locks = []
            for side in (-1.0, 1.0):
                world, height, lock = self.foot(side, t, lift)
                along = (world - hip_world) / SCALE
                feet.append((side * self.base_x + dx * along, self.ground + height, dz * along))
                locks.append(lock)
            out.append((t, feet, locks))
        return out


def planned_clip(name, planner, lift, style, curve, lean=None, direction=(0.0, -1.0)):
    clip = Clip(name, planner.duration)
    frames = planner.frames(lift, direction)
    drops = hip_curve([required_drop((0.0, 0.0), feet, locks) for _, feet, locks in frames], 1.0 / RATE)
    for index, (t, feet, locks) in enumerate(frames):
        hip = (0.0, drops[index], 0.0)
        pose = legs_pose(hip, feet[0], feet[1])
        half = 0.35
        swing_l = swing_amount(feet[0], 0.0, half)
        swing_r = swing_amount(feet[1], 0.0, half)
        extra = lean(t) if lean else 0.0
        pose.update(upper_body(style, swing_l, swing_r, lean_extra=extra))
        clip.frame(t, pose, {"footLockL": locks[0], "footLockR": locks[1], "distance": curve(index)})
    return clip


def start_clip(name, speed, style, lift, duration, steps):
    profile = mc_velocity(0.0, speed, 12)
    planner = Planner(duration, profile)
    right = [step for i, step in enumerate(steps) if i % 2 == 0]
    left = [step for i, step in enumerate(steps) if i % 2 == 1]
    planner.plant(1.0, 0.0, right)
    planner.plant(-1.0, 0.0, left)
    distance = planner.distance
    clip = planned_clip(name, planner, lift, style, lambda i: distance[i],
                        lean=lambda t: -4.0 * math.sin(math.pi * min(1.0, t / duration)))
    clip.meta = {"speed": speed}
    return clip


def stop_clip(name, speed, style, lift, planted):
    duration = 0.6
    profile = mc_velocity(speed, 0.0, 14)
    planner = Planner(duration, profile)
    total = planner.distance[-1]
    moving = -planted
    planner.plant(planted, 0.0, [(0.22, 0.42, 0.0)])
    planner.plant(moving, -speed * 0.12, [(0.0, 0.18, 0.0)])
    remaining = [total - d for d in planner.distance]
    clip = planned_clip(name, planner, lift, style, lambda i: remaining[i],
                        lean=lambda t: 6.0 * math.sin(math.pi * min(1.0, t / 0.35)))
    clip.meta = {"speed": speed}
    return clip


def pivot_clip(name, speed, style, lift, planted):
    duration = 0.4
    ticks = int(duration * 20) + 1
    profile = [speed * math.cos(math.pi * min(1.0, i / 20.0 / duration)) for i in range(ticks + 1)]
    planner = Planner(duration, profile)
    moving = -planted
    turnaround = planner.at(duration / 2)
    planner.plant(planted, -speed * 0.1, [(0.0, 0.12, turnaround - planner.at(0.12) + 0.04),
                                          (0.28, 0.42, -speed * 0.06)])
    planner.plant(moving, 0.0, [(0.1, 0.3, -speed * 0.05)])
    distance = planner.distance
    clip = planned_clip(name, planner, lift, style, lambda i: distance[i],
                        lean=lambda t: 12.0 * math.sin(math.pi * min(1.0, t / duration)))
    clip.meta = {"speed": speed}
    return clip


def turn_clip(name, angle, duration, style, ground=0.0, crouch_hip=None):
    clip = Clip(name, duration)
    lead = 1.0 if angle > 0 else -1.0
    first = (0.08, 0.48)
    second = (0.42, 0.85)
    if abs(angle) < 1e-6:
        return clip
    rest = {-1.0: (-HIP_X, ground, 0.0), 1.0: (HIP_X, ground, 0.0)}
    frames = []
    for t in samples(duration):
        p = t / duration
        theta = angle * smooth(p)
        feet = []
        locks = []
        for side in (-1.0, 1.0):
            w0, w1 = first if side == lead else second
            if p < w0:
                foot = rot_y(rest[side], theta)
                lock = 1.0
            elif p < w1:
                s = (p - w0) / (w1 - w0)
                a = rot_y(rest[side], angle * smooth(w0))
                b = rot_y(rest[side], angle * smooth(w1) - angle)
                foot = (lerp(a[0], b[0], smooth(s)), ground + 0.07 / SCALE * math.sin(math.pi * s), lerp(a[2], b[2], smooth(s)))
                lock = 0.0
            else:
                foot = rot_y(rest[side], theta - angle)
                lock = 1.0
            feet.append(foot)
            locks.append(lock)
        frames.append((t, p, feet, locks))
    drops = hip_curve([required_drop((0.0, 0.0), feet, locks) for _, _, feet, locks in frames], 1.0 / RATE)
    for index, (t, p, feet, locks) in enumerate(frames):
        hip_y = crouch_hip if crouch_hip is not None else drops[index]
        pose = legs_pose((0.0, hip_y, 0.0), feet[0], feet[1])
        pose.update(upper_body(style, 0.0, 0.0, arm_scale=0.0))
        pose["Body"] = ((pose["Body"][0][0], -angle * 0.12 * math.sin(math.pi * p), 0.0), None)
        clip.frame(t, pose, {"footLockL": locks[0], "footLockR": locks[1]})
    return clip


def keyed_clip(name, duration, keys, loop=False):
    clip = Clip(name, duration, loop)
    bones = sorted({bone for _, pose in keys for bone in pose})
    for t in samples(duration):
        p = t / duration
        pose = {}
        for bone in bones:
            rot = interpolate_keys(keys, bone, 0, p)
            pos = interpolate_keys(keys, bone, 1, p)
            pose[bone] = (rot, pos)
        clip.frame(t, pose)
    return clip


def interpolate_keys(keys, bone, slot, p):
    present = [(k, pose[bone][slot]) for k, pose in keys if bone in pose and pose[bone][slot] is not None]
    if not present:
        return None
    if p <= present[0][0]:
        return present[0][1]
    for (a, va), (b, vb) in zip(present, present[1:]):
        if a <= p <= b:
            f = ease((p - a) / (b - a)) if b > a else 1.0
            return tuple(lerp(x, y, f) for x, y in zip(va, vb))
    return present[-1][1]


def stand(arm=0.0, elbow=6.0):
    return {
        "Model": ((0.0, 0.0, 0.0), (0.0, 0.0, 0.0)),
        "Body": ((0.0, 0.0, 0.0), None), "Head": ((0.0, 0.0, 0.0), None),
        "LeftLeg": ((0.0, 0.0, 0.0), None), "RightLeg": ((0.0, 0.0, 0.0), None),
        "LeftStep": ((0.0, 0.0, 0.0), None), "RightStep": ((0.0, 0.0, 0.0), None),
        "LeftArm": ((arm, 0.0, -3.0), None), "RightArm": ((arm, 0.0, 3.0), None),
        "LeftHand": ((elbow, 0.0, 0.0), None), "RightHand": ((elbow, 0.0, 0.0), None),
    }


def pose_with(base, **changes):
    out = dict(base)
    for bone, value in changes.items():
        out[bone] = value
    return out


def air_clips():
    s = stand()
    air_stand = keyed_clip("air_stand", 0.5, [
        (0.0, pose_with(s, Model=((0, 0, 0), (0, -0.06, 0)), LeftLeg=((22, 0, -2), None), RightLeg=((22, 0, 2), None),
                        LeftStep=((-40, 0, 0), None), RightStep=((-40, 0, 0), None), Body=((-8, 0, 0), None),
                        LeftArm=((-20, 0, -8), None), RightArm=((-20, 0, 8), None))),
        (0.3, pose_with(s, LeftLeg=((8, 0, -3), None), RightLeg=((8, 0, 3), None), LeftStep=((-6, 0, 0), None),
                        RightStep=((-6, 0, 0), None), LeftArm=((40, 0, -14), None), RightArm=((40, 0, 14), None),
                        LeftHand=((20, 0, 0), None), RightHand=((20, 0, 0), None))),
        (1.0, pose_with(s, LeftLeg=((24, 0, -4), None), RightLeg=((14, 0, 4), None), LeftStep=((-38, 0, 0), None),
                        RightStep=((-26, 0, 0), None), LeftArm=((22, 0, -18), None), RightArm=((22, 0, 18), None),
                        LeftHand=((24, 0, 0), None), RightHand=((24, 0, 0), None), Body=((-4, 0, 0), None))),
    ])
    air_move = keyed_clip("air_move", 0.5, [
        (0.0, pose_with(s, LeftLeg=((-20, 0, -2), None), RightLeg=((38, 0, 2), None), LeftStep=((-30, 0, 0), None),
                        RightStep=((-60, 0, 0), None), Body=((-10, 0, 0), None), LeftArm=((30, 0, -6), None),
                        RightArm=((-26, 0, 6), None), LeftHand=((30, 0, 0), None), RightHand=((30, 0, 0), None))),
        (0.4, pose_with(s, LeftLeg=((-14, 0, -2), None), RightLeg=((50, 0, 2), None), LeftStep=((-55, 0, 0), None),
                        RightStep=((-78, 0, 0), None), Body=((-6, 0, 0), None), LeftArm=((38, 0, -12), None),
                        RightArm=((-18, 0, 12), None), LeftHand=((36, 0, 0), None), RightHand=((36, 0, 0), None))),
        (1.0, pose_with(s, LeftLeg=((6, 0, -3), None), RightLeg=((30, 0, 3), None), LeftStep=((-40, 0, 0), None),
                        RightStep=((-50, 0, 0), None), Body=((-4, 0, 0), None), LeftArm=((20, 0, -16), None),
                        RightArm=((10, 0, 16), None), LeftHand=((28, 0, 0), None), RightHand=((28, 0, 0), None))),
    ])
    return [air_stand, air_move]


def land_clip(name, depth, knee, lean):
    zero = {
        "Model": ((0, 0, 0), (0, 0, 0)), "Body": ((0, 0, 0), None), "Head": ((0, 0, 0), None),
        "LeftLeg": ((0, 0, 0), None), "RightLeg": ((0, 0, 0), None),
        "LeftStep": ((0, 0, 0), None), "RightStep": ((0, 0, 0), None),
        "LeftArm": ((0, 0, 0), None), "RightArm": ((0, 0, 0), None),
    }
    hit = {
        "Model": ((0, 0, 0), (0, -depth, 0)), "Body": ((lean, 0, 0), None), "Head": ((-lean * 0.7, 0, 0), None),
        "LeftLeg": ((knee * 0.5, 0, 0), None), "RightLeg": ((knee * 0.5, 0, 0), None),
        "LeftStep": ((-knee, 0, 0), None), "RightStep": ((-knee, 0, 0), None),
        "LeftArm": ((knee * 0.3, 0, -knee * 0.2), None), "RightArm": ((knee * 0.3, 0, knee * 0.2), None),
    }
    return keyed_clip(name, 0.4, [(0.0, zero), (0.22, hit), (1.0, zero)])


MANTLE_FORWARD = 1.0
VAULT_LANDING = 2.0
MAX_MANTLE_DROP = -0.25


def mantle_entity(kind, height, p):
    if kind == "vault":
        points = [(0.0, 0.0), (0.0, height + 0.05), (VAULT_LANDING, height + 0.05), (VAULT_LANDING, 0.0)]
        marks = [0.0, 0.3, 0.75, 1.0]
    else:
        points = [(0.0, 0.0), (0.0, height + 0.02), (MANTLE_FORWARD, height + 0.02)]
        marks = [0.0, 0.55 if kind == "low" else 0.6, 1.0]
    p = max(0.0, min(1.0, p))
    if kind != "vault":
        p = 4 * p ** 3 if p < 0.5 else 1 - (-2 * p + 2) ** 3 / 2
    for i in range(len(points) - 1):
        if p <= marks[i + 1]:
            f = (p - marks[i]) / (marks[i + 1] - marks[i])
            return (lerp(points[i][0], points[i + 1][0], f), lerp(points[i][1], points[i + 1][1], f))
    return points[-1]


def mantle_foot(steps, p):
    pinned = (0.0, 0.0)
    pinned_kind = "ground"
    for lift, contact, fwd, up, kind in steps:
        if p < lift:
            break
        if p < contact:
            s = (p - lift) / (contact - lift)
            forward = lerp(pinned[0], fwd, smooth(max(0.0, (s - 0.25) / 0.75)))
            crest = max(up, pinned[1]) + 0.15
            if s < 0.6:
                height = lerp(pinned[1], crest, ease(s / 0.6))
            else:
                height = lerp(crest, up, ease((s - 0.6) / 0.4))
            return (forward, height), 0.0, 0.0, 0.0
        pinned = (fwd, up)
        pinned_kind = kind
    lock = 1.0 if pinned_kind in ("ground", "ledge") else 0.0
    ledge = 1.0 if pinned_kind == "ledge" else 0.0
    wall = 1.0 if pinned_kind == "wall" else 0.0
    return pinned, lock, ledge, wall


def vault_foot(side, p, height):
    lift, tuck_end, land_lift, contact = (0.06, 0.3, 0.75, 0.92) if side < 0 else (0.1, 0.32, 0.78, 0.98)
    tuck = (0.05, 0.12, 0.15) if side < 0 else (0.15, 0.05, 0.3)
    landing = (VAULT_LANDING - 0.05 if side < 0 else VAULT_LANDING + 0.05, 0.0)
    entity = mantle_entity("vault", height, p)
    held = (entity[0] + tuck[0], entity[1] + tuck[1])
    if p < lift:
        return (0.0, 0.0), 0.0, 1.0
    if p < tuck_end:
        s = smooth((p - lift) / (tuck_end - lift))
        return (lerp(0.0, held[0], s), lerp(0.0, held[1], s)), tuck[2] * s, 0.0
    if p < land_lift:
        return held, tuck[2], 0.0
    if p < contact:
        start = mantle_entity("vault", height, land_lift)
        origin = (start[0] + tuck[0], start[1] + tuck[1])
        s = ease((p - land_lift) / (contact - land_lift))
        return (lerp(origin[0], landing[0], s), lerp(origin[1], landing[1], s)), tuck[2] * (1 - s), 0.0
    return landing, 0.0, 1.0


def track_at(tracks, p):
    pose = {}
    for bone, keys in tracks.items():
        if p <= keys[0][0]:
            value = keys[0][1]
        elif p >= keys[-1][0]:
            value = keys[-1][1]
        else:
            value = keys[-1][1]
            for (a, va), (b, vb) in zip(keys, keys[1:]):
                if a <= p <= b:
                    f = ease((p - a) / (b - a)) if b > a else 1.0
                    value = tuple(lerp(x, y, f) for x, y in zip(va, vb))
                    break
        pose[bone] = (value, None)
    return pose


def mirror_arms(tracks, bone, keys):
    tracks["Left" + bone] = [(p, (x, y, -z)) for p, (x, y, z) in keys]
    tracks["Right" + bone] = keys


def mantle_clip(name, kind, height, duration, steps_l, steps_r, tracks):
    clip = Clip(name, duration)
    frames = []
    for t in samples(duration, FAST_RATE):
        p = t / duration
        entity = mantle_entity(kind, height, p)
        feet = []
        locks = []
        ledges = []
        walls = []
        for side, steps in ((-1.0, steps_l), (1.0, steps_r)):
            (fwd, up), lock, ledge, wall = mantle_foot(steps, p)
            feet.append((side * HIP_X, (up - entity[1]) / SCALE, -(fwd - entity[0]) / SCALE))
            locks.append(lock)
            ledges.append(ledge)
            walls.append(wall)
        frames.append((t, p, feet, locks, ledges, walls))
    drops = hip_curve([required_drop((0.0, 0.0), feet, locks) for _, _, feet, locks, _, _ in frames], 1.0 / FAST_RATE)
    for index, (t, p, feet, locks, ledges, walls) in enumerate(frames):
        hip = (0.0, max(MAX_MANTLE_DROP, drops[index]), 0.0)
        pose = legs_pose(hip, feet[0], feet[1])
        pose.update(track_at(tracks, p))
        clip.frame(t, pose, {"footLockL": locks[0], "footLockR": locks[1], "footLedgeL": ledges[0], "footLedgeR": ledges[1],
                             "footWallL": walls[0], "footWallR": walls[1]})
    clip.meta = {"height": height}
    return clip


def vault_clip(name, height, duration, tracks):
    clip = Clip(name, duration)
    for t in samples(duration):
        p = t / duration
        entity = mantle_entity("vault", height, p)
        feet = []
        locks = []
        for side in (-1.0, 1.0):
            (fwd, up), lateral, lock = vault_foot(side, p, height)
            feet.append((side * HIP_X + lateral / SCALE, (up - entity[1]) / SCALE, -(fwd - entity[0]) / SCALE))
            locks.append(lock)
        pose = legs_pose((0.0, -0.02, 0.0), feet[0], feet[1])
        pose.update(track_at(tracks, p))
        clip.frame(t, pose, {"footLockL": locks[0], "footLockR": locks[1], "footLedgeL": 0.0, "footLedgeR": 0.0})
    clip.meta = {"height": height}
    return clip


def climb_tracks(high):
    tracks = {}
    if high:
        tracks["Body"] = [(0.0, (-4.0, 0.0, 0.0)), (0.45, (-12.0, 0.0, 0.0)), (0.62, (-36.0, 0.0, 0.0)), (0.82, (-16.0, 0.0, 0.0)), (1.0, (0.0, 0.0, 0.0))]
        tracks["Head"] = [(0.0, (25.0, 0.0, 0.0)), (0.5, (10.0, 0.0, 0.0)), (0.7, (0.0, 0.0, 0.0))]
        mirror_arms(tracks, "Arm", [(0.0, (170.0, 0.0, 12.0)), (0.45, (150.0, 0.0, 16.0)), (0.62, (45.0, 0.0, 22.0)),
                                    (0.85, (12.0, 0.0, 6.0)), (1.0, (4.0, 0.0, 3.0))])
        mirror_arms(tracks, "Hand", [(0.0, (10.0, 0.0, 0.0)), (0.45, (85.0, 0.0, 0.0)), (0.62, (40.0, 0.0, 0.0)), (1.0, (6.0, 0.0, 0.0))])
    else:
        tracks["Body"] = [(0.0, (-8.0, 0.0, 0.0)), (0.35, (-26.0, 0.0, 0.0)), (0.55, (-32.0, 0.0, 0.0)), (0.8, (-12.0, 0.0, 0.0)), (1.0, (0.0, 0.0, 0.0))]
        tracks["Head"] = [(0.0, (18.0, 0.0, 0.0)), (0.5, (5.0, 0.0, 0.0)), (1.0, (0.0, 0.0, 0.0))]
        mirror_arms(tracks, "Arm", [(0.0, (150.0, 0.0, 10.0)), (0.3, (120.0, 0.0, 14.0)), (0.55, (40.0, 0.0, 20.0)),
                                    (0.8, (12.0, 0.0, 6.0)), (1.0, (4.0, 0.0, 3.0))])
        mirror_arms(tracks, "Hand", [(0.0, (20.0, 0.0, 0.0)), (0.3, (70.0, 0.0, 0.0)), (0.55, (35.0, 0.0, 0.0)), (1.0, (6.0, 0.0, 0.0))])
    return tracks


def vault_tracks():
    return {
        "Body": [(0.0, (-12.0, 0.0, 0.0)), (0.3, (-24.0, -18.0, 14.0)), (0.6, (-18.0, -14.0, 16.0)), (0.85, (-8.0, 0.0, 4.0)), (1.0, (0.0, 0.0, 0.0))],
        "Head": [(0.0, (10.0, 0.0, 0.0)), (0.35, (14.0, 14.0, 0.0)), (0.65, (8.0, 10.0, 0.0)), (1.0, (0.0, 0.0, 0.0))],
        "LeftArm": [(0.0, (70.0, 0.0, -8.0)), (0.3, (110.0, 0.0, -6.0)), (0.6, (100.0, 0.0, -4.0)), (0.85, (30.0, 0.0, -4.0)), (1.0, (4.0, 0.0, -3.0))],
        "RightArm": [(0.0, (40.0, 0.0, 6.0)), (0.3, (60.0, 0.0, 40.0)), (0.6, (50.0, 0.0, 45.0)), (0.85, (20.0, 0.0, 15.0)), (1.0, (4.0, 0.0, 3.0))],
        "LeftHand": [(0.0, (20.0, 0.0, 0.0)), (0.3, (15.0, 0.0, 0.0)), (1.0, (6.0, 0.0, 0.0))],
        "RightHand": [(0.0, (30.0, 0.0, 0.0)), (0.5, (40.0, 0.0, 0.0)), (1.0, (6.0, 0.0, 0.0))],
    }


def mantle_clips():
    low = mantle_clip("mantle_low", "low", 1.0, 0.65,
                      [(0.08, 0.40, 0.22, 0.35, "wall"), (0.46, 0.76, 0.80, 1.0, "ledge")],
                      [(0.04, 0.38, 0.55, 1.0, "ledge"), (0.68, 0.95, 1.05, 1.0, "ledge")],
                      climb_tracks(False))
    mid = mantle_clip("mantle_mid", "high", 1.5, 0.8,
                      [(0.06, 0.30, 0.22, 0.40, "wall"), (0.52, 0.80, 0.80, 1.5, "ledge")],
                      [(0.03, 0.22, 0.24, 0.60, "wall"), (0.26, 0.50, 0.55, 1.5, "ledge"), (0.80, 0.97, 1.05, 1.5, "ledge")],
                      climb_tracks(True))
    high = mantle_clip("mantle_high", "high", 2.0, 0.95,
                       [(0.05, 0.28, 0.22, 0.50, "wall"), (0.56, 0.82, 0.80, 2.0, "ledge")],
                       [(0.03, 0.20, 0.24, 0.70, "wall"), (0.28, 0.52, 0.55, 2.0, "ledge"), (0.80, 0.97, 1.05, 2.0, "ledge")],
                       climb_tracks(True))
    vault = vault_clip("vault", 1.0, 0.55, vault_tracks())
    return [low, mid, high, vault]


def crouch_hip():
    left = (-HIP_X, HIP_Y + CROUCH["Model"][1][1], 0.0)
    sole = leg_sole(left, CROUCH["LeftLeg"][0], CROUCH["LeftStep"][0][0])
    return CROUCH["Model"][1][1] + (CROUCH_GROUND - sole[1])


def build():
    clips = []
    directions = {"f": (0.0, -1.0), "b": (0.0, 1.0), "l": (-1.0, 0.0), "r": (1.0, 0.0)}
    for suffix, direction in directions.items():
        clips.append(cycle("walk_" + suffix, WALK_SPEED, direction, 0.66, 0.6, 0.12, WALK_STYLE, 0.01))
        clips.append(cycle("run_" + suffix, RUN_SPEED, direction, 0.48, 0.32, 0.26, RUN_STYLE, 0.035))
        clips.append(cycle("crouch_walk_" + suffix, CROUCH_SPEED, direction, 0.8, 0.65, 0.1, CROUCH_STYLE, 0.0,
                           ground=CROUCH_GROUND, hip_y=crouch_hip()))
    clips.append(cycle("sprint_f", SPRINT_SPEED, (0.0, -1.0), 0.44, 0.28, 0.3, SPRINT_STYLE, 0.04))

    clips.append(start_clip("start_walk", WALK_SPEED, WALK_STYLE, 0.1, 0.5,
                            [(0.02, 0.24, 0.22), (0.22, 0.46, 0.3), (0.44, 0.62, 0.3)]))
    clips.append(start_clip("start_run", RUN_SPEED, RUN_STYLE, 0.18, 0.45,
                            [(0.02, 0.17, 0.25), (0.13, 0.28, 0.32), (0.26, 0.4, 0.33), (0.38, 0.52, 0.33)]))
    clips.append(stop_clip("stop_walk_l", WALK_SPEED, WALK_STYLE, 0.08, -1.0))
    clips.append(stop_clip("stop_walk_r", WALK_SPEED, WALK_STYLE, 0.08, 1.0))
    clips.append(stop_clip("stop_run_l", RUN_SPEED, RUN_STYLE, 0.12, -1.0))
    clips.append(stop_clip("stop_run_r", RUN_SPEED, RUN_STYLE, 0.12, 1.0))
    clips.append(pivot_clip("pivot_l", RUN_SPEED, RUN_STYLE, 0.14, -1.0))
    clips.append(pivot_clip("pivot_r", RUN_SPEED, RUN_STYLE, 0.14, 1.0))

    turn_90 = 12 / 20.0
    turn_180 = 18 / 20.0
    clips.append(turn_clip("turn_l90", -90.0, turn_90, STAND_STYLE))
    clips.append(turn_clip("turn_r90", 90.0, turn_90, STAND_STYLE))
    clips.append(turn_clip("turn_l180", -180.0, turn_180, STAND_STYLE))
    clips.append(turn_clip("turn_r180", 180.0, turn_180, STAND_STYLE))
    hip = crouch_hip()
    clips.append(turn_clip("crouch_turn_l90", -90.0, turn_90, CROUCH_STYLE, ground=CROUCH_GROUND, crouch_hip=hip))
    clips.append(turn_clip("crouch_turn_r90", 90.0, turn_90, CROUCH_STYLE, ground=CROUCH_GROUND, crouch_hip=hip))

    clips.extend(air_clips())
    clips.append(land_clip("land_light", 0.05, 22.0, -6.0))
    clips.append(land_clip("land_heavy", 0.14, 55.0, -16.0))
    clips.extend(mantle_clips())
    return clips


def main():
    out_dir = sys.argv[1] if len(sys.argv) > 1 else ANIMATIONS
    clips = build()
    library = {"format": 1, "clips": {clip.name: clip.json() for clip in clips}}
    os.makedirs(out_dir, exist_ok=True)
    path = os.path.join(out_dir, "player_locomotion.smeanim")
    with open(path, "w", encoding="utf-8", newline="\n") as f:
        json.dump(library, f, indent=1)
        f.write("\n")
    print("wrote", path, len(clips), "clips")


if __name__ == "__main__":
    main()
