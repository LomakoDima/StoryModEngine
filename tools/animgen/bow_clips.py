import math

PI = math.pi

TWIST_DEG = 0.30 * 180.0 / PI
STANCE = 5.0

KEYS = [
    (0.0, 1.5, -73.5, 1.0, -80.5, 2.0),
    (0.125, 3.0, -64.5, 1.0, -79.0, 2.3),
    (0.25, -6.5, -56.5, 1.0, -60.0, 3.1),
    (0.375, -19.5, -50.5, 1.0, -36.0, 4.2),
    (0.5, -31.0, -46.0, 1.0, -15.5, 5.5),
    (0.625, -40.0, -42.5, 1.0, 0.5, 6.8),
    (0.75, -47.0, -40.0, 1.0, 12.5, 7.9),
    (0.875, -55.0, -40.5, 1.0, 22.5, 8.7),
    (1.0, -61.0, -44.5, 0.5, 27.5, 9.0),
]


def smooth(t):
    t = max(0.0, min(1.0, t))
    return t * t * (3.0 - 2.0 * t)


def sample(p):
    p = max(0.0, min(1.0, p))
    for a, b in zip(KEYS, KEYS[1:]):
        if a[0] <= p <= b[0]:
            f = (p - a[0]) / (b[0] - a[0])
            return [a[i] + (b[i] - a[i]) * f for i in range(1, 6)]
    return list(KEYS[-1][1:])


def twist_for(p):
    return TWIST_DEG * (0.35 + 0.65 * p)


def sides(right_bow):
    if right_bow:
        return "RightArm", "RightHand", "LeftArm", "LeftHand", 1.0
    return "LeftArm", "LeftHand", "RightArm", "RightHand", -1.0


def draw_pose(p, right_bow):
    bow_arm, bow_hand, draw_arm, draw_hand, s = sides(right_bow)
    ax, ay, az, elbow, bow_x = sample(p)
    ty = twist_for(p)
    pose = {
        "Body": (0.0, ty * s, 0.0),
        "Head": (0.0, -ty * s, 0.0),
        bow_arm: (bow_x, -ty * s, 0.0),
        draw_arm: (ax, (ay - ty) * s, az * s),
    }
    return pose, {draw_hand: elbow, bow_hand: 0.0}


def stance(amount):
    spread = STANCE * amount
    return {"RightLeg": spread, "LeftLeg": -spread}


def build(Clip, van, clips):
    for right_bow in (True, False):
        suffix = "right" if right_bow else "left"
        bow_arm, bow_hand, draw_arm, draw_hand, s = sides(right_bow)

        draw = Clip("bow_draw_" + suffix, 1.0)
        for i in range(0, 21):
            p = i / 20.0
            pose, elbows = draw_pose(p, right_bow)
            for bone, (x, y, z) in pose.items():
                draw.rot(bone, p, x, y, z)
            for bone, x in elbows.items():
                draw.rot(bone, p, x, 0.0, 0.0)
            for bone, z in stance(min(1.0, p * 3.0)).items():
                draw.rot(bone, p, 0.0, 0.0, z)
        clips.append(draw)

        release = Clip("bow_release_" + suffix, 1.0)
        full, full_elbows = draw_pose(1.0, right_bow)
        for i in range(0, 25):
            r = i / 24.0
            hold = 1.0 - smooth(r * 1.15)
            snap = math.sin(min(1.0, r * 2.4) * PI) * (1.0 - r)
            kick = math.sin(min(1.0, r * 3.0) * PI) * (1.0 - r)
            for bone, (x, y, z) in full.items():
                x2, y2, z2 = x * hold, y * hold, z * hold
                if bone == draw_arm:
                    y2 += -s * 14.0 * snap
                    x2 += 8.0 * snap
                if bone == bow_arm:
                    x2 += 7.0 * kick
                release.rot(bone, r, x2, y2, z2)
            elbows = dict(full_elbows)
            elbows[draw_hand] = elbows[draw_hand] * hold - 24.0 * snap
            for bone, x in elbows.items():
                release.rot(bone, r, x, 0.0, 0.0)
            for bone, z in stance(1.0).items():
                release.rot(bone, r, 0.0, 0.0, z * hold)
        clips.append(release)
