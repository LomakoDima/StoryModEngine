import json
import math

from bow_fit import FK, clip_pose, load_clip, dist

fk = FK()
base = clip_pose(load_clip("bow_right"), 0.5)
TWIST_DEG = 0.30 * 180.0 / math.pi
ANCHOR = (-0.10, 1.52, -0.17)


def twist_for(p):
    return TWIST_DEG * (0.35 + 0.65 * p)


def layers(params, p):
    ty = twist_for(p)
    arm = params[0:3]
    elbow = params[3]
    bow_x = params[4]
    pose = {
        "Body": (0.0, ty, 0.0),
        "Head": (0.0, -ty, 0.0),
        "RightArm": (bow_x, -ty, 0.0),
        "LeftArm": (arm[0], arm[1] - ty, arm[2]),
        "LeftHand": (elbow, 0.0, 0.0),
    }
    return [base, pose]


def fist(params, p, bone="LeftHand"):
    return fk.world(layers(params, p), bone, (0, -0.45, 0))


def bow_fist(params, p):
    return fist(params, p, "RightHand")


def solve_bow(p, target_y):
    best, best_x = 1e9, 0.0
    for i in range(-40, 41):
        x = i * 0.5
        y = bow_fist([0, 0, 0, 0, x], p)[1]
        if abs(y - target_y) < best:
            best, best_x = abs(y - target_y), x
    return best_x


def solve(target, p, start, spans, fixed_bow):
    params = list(start)
    params[4] = fixed_bow

    def score(v):
        return dist(fist(v, p), target) + 0.0006 * sum(abs(x) for x in v[:4])

    best = score(params)
    step = 16.0
    while step > 0.25:
        improved = False
        for i in range(4):
            for sign in (-1, 1):
                trial = list(params)
                trial[i] += sign * step
                if not spans[i][0] <= trial[i] <= spans[i][1]:
                    continue
                s = score(trial)
                if s < best - 1e-7:
                    best, params, improved = s, trial, True
        if not improved:
            step /= 2.0
    return params


spans = [(-70, 70), (-100, 100), (-100, 100), (-100, 40)]

steps = 8
keys = []
prev = [0.0, -78.0, 0.0, -78.0, 0.0]
nock_bow = solve_bow(0.0, 1.43)
anchor_bow = solve_bow(1.0, ANCHOR[1] - 0.02)
print("bow arm x nock", nock_bow, "anchor", anchor_bow)

start_fist = None
for i in range(steps + 1):
    p = i / steps
    bow_x = nock_bow + (anchor_bow - nock_bow) * (p * p * (3 - 2 * p))
    bf = bow_fist([0, 0, 0, 0, bow_x], p)
    if i == 0:
        target = (bf[0] - 0.07, bf[1] + 0.03, bf[2] + 0.13)
        params = solve(target, p, prev, spans, bow_x)
        start_fist = fist(params, p)
    else:
        e = p * p * (3 - 2 * p)
        lift = 0.06 * math.sin(p * math.pi)
        target = tuple(start_fist[k] + (ANCHOR[k] - start_fist[k]) * e for k in range(3))
        target = (target[0], target[1] + lift, target[2])
        params = solve(target, p, prev, spans, bow_x)
    prev = params
    f = fist(params, p)
    bf = bow_fist(params, p)
    elbow_pos = fk.world(layers(params, p), "LeftHand", (0, 0, 0))
    print("p=%.3f params %s" % (p, [round(v, 1) for v in params]))
    print("      fist %s bowFist %s elbow %s" % ([round(v, 3) for v in f], [round(v, 3) for v in bf], [round(v, 3) for v in elbow_pos]))
    keys.append([round(p, 4)] + [round(v, 2) for v in params])

json.dump(keys, open("bow_keys.json", "w"))
print("max step per component:", [round(max(abs(keys[i + 1][c] - keys[i][c]) for i in range(len(keys) - 1)), 1) for c in range(1, 6)])
