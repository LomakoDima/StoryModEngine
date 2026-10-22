import math

PI = math.pi


def build(Clip, van, clips, by_name):
    swim = by_name["swim"]
    for i in range(0, 105):
        f5 = i * 0.25
        t = f5 / 26.0
        if f5 < 14.0:
            bend = 12.0
        elif f5 < 22.0:
            bend = 12.0 + 95.0 * math.sin((f5 - 14.0) / 8.0 * PI * 0.5)
        else:
            bend = 12.0 + 95.0 * (1.0 - (f5 - 22.0) / 4.0)
        swim.rot("RightHand", t, bend, 0.0, 0.0)
        swim.rot("LeftHand", t, bend, 0.0, 0.0)

    legs = by_name["swim_legs"]
    for i in range(0, 37):
        t = i / 36.0
        theta = t * 2 * PI
        legs.rot("RightStep", t, -(8.0 + 22.0 * max(0.0, math.sin(theta))), 0.0, 0.0)
        legs.rot("LeftStep", t, -(8.0 + 22.0 * max(0.0, math.sin(theta + PI))), 0.0, 0.0)

    run = Clip("loco_run", 0.7, True)
    for i in range(0, 29):
        t = i / 28.0 * 0.7
        theta = i / 28.0 * 2 * PI
        s = math.sin(theta)
        run.rot("RightLeg", t, 38.0 * s, 0.0, 0.0)
        run.rot("LeftLeg", t, -38.0 * s, 0.0, 0.0)
        run.rot("RightStep", t, -(12.0 + 78.0 * max(0.0, math.cos(theta)) ** 2), 0.0, 0.0)
        run.rot("LeftStep", t, -(12.0 + 78.0 * max(0.0, math.cos(theta + PI)) ** 2), 0.0, 0.0)
        run.rot("RightArm", t, -28.0 * s, 0.0, 4.0)
        run.rot("LeftArm", t, 28.0 * s, 0.0, -4.0)
        run.rot("RightHand", t, 28.0 + 14.0 * max(0.0, -s), 0.0, 0.0)
        run.rot("LeftHand", t, 28.0 + 14.0 * max(0.0, s), 0.0, 0.0)
        run.rot("Body", t, -7.0, 5.0 * s, 0.0)
        run.rot("Head", t, 5.0, -5.0 * s, 0.0)
        run.pos("Model", t, 0.0, -0.035 + 0.035 * abs(math.cos(theta)), 0.0)
    clips.append(run)

    walk = Clip("loco_walk", 0.9, True)
    for i in range(0, 37):
        t = i / 36.0 * 0.9
        theta = i / 36.0 * 2 * PI
        s = math.sin(theta)
        walk.rot("RightLeg", t, 24.0 * s, 0.0, 0.0)
        walk.rot("LeftLeg", t, -24.0 * s, 0.0, 0.0)
        walk.rot("RightStep", t, -(4.0 + 40.0 * max(0.0, math.cos(theta)) ** 2), 0.0, 0.0)
        walk.rot("LeftStep", t, -(4.0 + 40.0 * max(0.0, math.cos(theta + PI)) ** 2), 0.0, 0.0)
        walk.rot("RightArm", t, -16.0 * s, 0.0, 3.0)
        walk.rot("LeftArm", t, 16.0 * s, 0.0, -3.0)
        walk.rot("RightHand", t, 8.0 + 8.0 * max(0.0, -s), 0.0, 0.0)
        walk.rot("LeftHand", t, 8.0 + 8.0 * max(0.0, s), 0.0, 0.0)
        walk.rot("Body", t, 0.0, 3.0 * s, 0.0)
        walk.pos("Model", t, 0.0, -0.015 + 0.015 * abs(math.cos(theta)), 0.0)
    clips.append(walk)

    air = Clip("loco_air", 2.0, True)
    for i in range(0, 17):
        t = i / 16.0 * 2.0
        drift = math.sin(i / 16.0 * 2 * PI)
        air.rot("RightArm", t, 6.0 + 3.0 * drift, 0.0, 10.0 + 2.0 * drift)
        air.rot("LeftArm", t, 6.0 - 3.0 * drift, 0.0, -10.0 - 2.0 * drift)
        air.rot("RightHand", t, 14.0, 0.0, 0.0)
        air.rot("LeftHand", t, 14.0, 0.0, 0.0)
        air.rot("RightLeg", t, 10.0 + 2.0 * drift, 0.0, 2.0)
        air.rot("LeftLeg", t, -4.0 - 2.0 * drift, 0.0, -2.0)
        air.rot("RightStep", t, -24.0, 0.0, 0.0)
        air.rot("LeftStep", t, -10.0, 0.0, 0.0)
    clips.append(air)

    for side, arm, hand, other_arm, other_hand, sign in (
            ("right", "RightArm", "RightHand", "LeftArm", "LeftHand", 1.0),
            ("left", "LeftArm", "LeftHand", "RightArm", "RightHand", -1.0)):
        charge = Clip("trident_charge_" + side, 1.0)
        for i in range(0, 11):
            t = i / 10.0
            charge.rot(arm, t, 150.0 + 45.0 * t, 0.0, 12.0 * sign)
            charge.rot(hand, t, 25.0 + 30.0 * t, 0.0, 0.0)
            charge.rot(other_arm, t, 25.0 + 10.0 * t, -10.0 * sign, -6.0 * sign)
            charge.rot(other_hand, t, 20.0, 0.0, 0.0)
            charge.rot("Body", t, 0.0, -18.0 * t * sign, 0.0)
            charge.rot("BodyUp", t, 6.0 * t, 0.0, 0.0)
        clips.append(charge)

    spin = Clip("spin_attack", 1.0, True)
    for t in (0.0, 1.0):
        spin.rot("RightArm", t, 172.0, 0.0, 8.0)
        spin.rot("LeftArm", t, 172.0, 0.0, -8.0)
        spin.rot("RightHand", t, 6.0, 0.0, 0.0)
        spin.rot("LeftHand", t, 6.0, 0.0, 0.0)
        spin.rot("RightLeg", t, -4.0, 0.0, 2.0)
        spin.rot("LeftLeg", t, -4.0, 0.0, -2.0)
        spin.rot("RightStep", t, -6.0, 0.0, 0.0)
        spin.rot("LeftStep", t, -6.0, 0.0, 0.0)
    clips.append(spin)

    for side, arm, hand, out in (("right", "RightArm", "RightHand", 1.0), ("left", "LeftArm", "LeftHand", -1.0)):
        row = Clip("row_" + side, 1.0, True)
        for i in range(0, 25):
            t = i / 24.0
            f = t * 2 * PI
            reach = (math.sin(-f + 1.0) + 1.0) / 2.0
            lift = (math.sin(-f) + 1.0) / 2.0
            row.rot(arm, t, 28.0 + 40.0 * reach + 10.0 * lift, -18.0 * out * (1.0 - reach), 10.0 * out)
            row.rot(hand, t, 70.0 - 40.0 * reach, 0.0, 0.0)
        clips.append(row)


def ease(t):
    return t * t * (3.0 - 2.0 * t)


def build_more(Clip, clips):
    crouch = Clip("crouch_idle", 1.0, True)
    for t in (0.0, 1.0):
        crouch.pos("Model", t, 0.0, 0.03, 0.0)
        crouch.rot("Body", t, -16.0, 0.0, 0.0)
        crouch.rot("BodyUp", t, -6.0, 0.0, 0.0)
        crouch.rot("Head", t, 20.0, 0.0, 0.0)
        for leg, step, z in (("RightLeg", "RightStep", 3.0), ("LeftLeg", "LeftStep", -3.0)):
            crouch.rot(leg, t, 35.0, 0.0, z)
            crouch.rot(step, t, -62.0, 0.0, 0.0)
        crouch.rot("RightArm", t, 14.0, 0.0, 6.0)
        crouch.rot("LeftArm", t, 14.0, 0.0, -6.0)
        crouch.rot("RightHand", t, 22.0, 0.0, 0.0)
        crouch.rot("LeftHand", t, 22.0, 0.0, 0.0)
    clips.append(crouch)

    sneak_walk = Clip("crouch_walk", 1.0, True)
    for i in range(0, 25):
        t = i / 24.0
        theta = t * 2 * PI
        s = math.sin(theta)
        sneak_walk.rot("RightLeg", t, 20.0 * s, 0.0, 0.0)
        sneak_walk.rot("LeftLeg", t, -20.0 * s, 0.0, 0.0)
        sneak_walk.rot("RightStep", t, -18.0 * max(0.0, math.cos(theta)) ** 2, 0.0, 0.0)
        sneak_walk.rot("LeftStep", t, -18.0 * max(0.0, math.cos(theta + PI)) ** 2, 0.0, 0.0)
        sneak_walk.rot("RightArm", t, -9.0 * s, 0.0, 0.0)
        sneak_walk.rot("LeftArm", t, 9.0 * s, 0.0, 0.0)
        sneak_walk.rot("Body", t, 0.0, 3.0 * s, 0.0)
    clips.append(sneak_walk)

    death = Clip("death_fall", 1.0)
    for i in range(0, 61):
        t = i / 60.0
        buckle = ease(min(1.0, t / 0.35))
        fall = ease(max(0.0, min(1.0, (t - 0.2) / 0.65)))
        land = max(0.0, (t - 0.85) / 0.15)
        settle = math.sin(min(1.0, land) * PI) * 4.0
        death.rot("Model", t, 90.0 * fall + settle * 0.5, 0.0, 6.0 * fall)
        death.pos("Model", t, 0.0, -0.9375 * fall - 0.12 * buckle * (1.0 - fall), 0.75 * fall)
        for leg, step, z in (("RightLeg", "RightStep", 6.0), ("LeftLeg", "LeftStep", -8.0)):
            death.rot(leg, t, 40.0 * buckle * (1.0 - fall) + 12.0 * fall, 0.0, z * fall)
            death.rot(step, t, -70.0 * buckle * (1.0 - fall) - 18.0 * fall, 0.0, 0.0)
        death.rot("Body", t, -14.0 * buckle * (1.0 - fall), 0.0, 0.0)
        death.rot("Head", t, 25.0 * buckle * (1.0 - fall) - 10.0 * fall, 15.0 * fall, 0.0)
        death.rot("RightArm", t, 30.0 * buckle * (1.0 - fall) + 8.0 * fall, 0.0, 10.0 + 45.0 * fall)
        death.rot("LeftArm", t, 30.0 * buckle * (1.0 - fall) + 4.0 * fall, 0.0, -10.0 - 55.0 * fall)
        death.rot("RightHand", t, 20.0 + 10.0 * fall, 0.0, 0.0)
        death.rot("LeftHand", t, 20.0 + 25.0 * fall, 0.0, 0.0)
    clips.append(death)

    rise = Clip("respawn_rise", 1.6)
    for i in range(0, 65):
        p = i / 64.0
        t = p * 1.6
        k = 1.0 - ease(p)
        rise.pos("Model", t, 0.0, -0.40 * k, 0.05 * k)
        rise.rot("RightLeg", t, 85.0 * k, 0.0, 0.0)
        rise.rot("RightStep", t, -95.0 * k, 0.0, 0.0)
        rise.rot("LeftLeg", t, -5.0 * k, 0.0, 0.0)
        rise.rot("LeftStep", t, -100.0 * k, 0.0, 0.0)
        rise.rot("Body", t, -25.0 * k, 0.0, 0.0)
        rise.rot("Head", t, 30.0 * k, 0.0, 0.0)
        rise.rot("RightArm", t, 20.0 * k, 0.0, 8.0 * k)
        rise.rot("LeftArm", t, 10.0 * k, 0.0, -8.0 * k)
        rise.rot("RightHand", t, 35.0 * k, 0.0, 0.0)
        rise.rot("LeftHand", t, 20.0 * k, 0.0, 0.0)
    clips.append(rise)

    for side, arm, hand, other_arm, sign in (("right", "RightArm", "RightHand", "LeftArm", 1.0), ("left", "LeftArm", "LeftHand", "RightArm", -1.0)):
        throw = Clip("trident_throw_" + side, 0.5)
        for i in range(0, 21):
            p = i / 20.0
            t = p * 0.5
            whip = ease(min(1.0, p / 0.35))
            recover = ease(max(0.0, (p - 0.45) / 0.55))
            arm_x = 195.0 - 175.0 * whip
            arm_x = arm_x + (8.0 - arm_x) * recover
            throw.rot(arm, t, arm_x, 0.0, 12.0 * sign * (1.0 - whip))
            throw.rot(hand, t, (55.0 - 45.0 * whip) * (1.0 - recover) + 8.0 * recover, 0.0, 0.0)
            throw.rot(other_arm, t, (35.0 - 45.0 * whip) * (1.0 - recover), 0.0, -6.0 * sign * (1.0 - recover))
            twist = (-18.0 + 40.0 * whip) * (1.0 - recover)
            throw.rot("Body", t, -10.0 * whip * (1.0 - recover), twist * sign, 0.0)
            throw.rot("BodyUp", t, 6.0 * (1.0 - whip) - 8.0 * whip * (1.0 - recover), 0.0, 0.0)
        clips.append(throw)


DODGE_DIVE = 0.18
DODGE_ROLL_END = 0.78


def dodge_phases(p):
    dive = ease(min(1.0, p / DODGE_DIVE))
    roll = ease(max(0.0, min(1.0, (p - DODGE_DIVE) / (DODGE_ROLL_END - DODGE_DIVE))))
    rise = ease(max(0.0, (p - DODGE_ROLL_END) / (1.0 - DODGE_ROLL_END)))
    tuck = math.sin(roll * PI) if p < DODGE_ROLL_END else 0.0
    crouch = dive * (1.0 - rise)
    return dive, roll, rise, tuck, crouch


def build_dodge(Clip, clips):
    for name, axis, sign in (("dodge_forward", "x", -1.0), ("dodge_back", "x", 1.0),
                             ("dodge_left", "z", 1.0), ("dodge_right", "z", -1.0)):
        clip = Clip(name, 0.6)
        for i in range(0, 97):
            p = i / 96.0
            t = p * 0.6
            dive, roll, rise, tuck, crouch = dodge_phases(p)
            spin = 360.0 * roll * sign if p < DODGE_ROLL_END else 360.0 * sign
            drop = -0.42 * crouch - 0.2 * tuck
            if axis == "x":
                clip.rot("Model", t, spin, 0.0, 12.0 * tuck * sign)
                lean = -30.0 * crouch if sign < 0 else 18.0 * crouch
                clip.rot("Body", t, lean - 25.0 * tuck, 0.0, 0.0)
            else:
                clip.rot("Model", t, -10.0 * tuck, 0.0, spin)
                clip.rot("Body", t, -20.0 * crouch - 25.0 * tuck, 0.0, 0.0)
            clip.pos("Model", t, 0.0, drop, 0.0)
            clip.rot("Head", t, -15.0 * crouch - 30.0 * tuck, 0.0, 0.0)
            clip.rot("BodyUp", t, -10.0 * tuck, 0.0, 0.0)
            thigh = 45.0 * crouch + 70.0 * tuck
            knee = -(55.0 * crouch + 75.0 * tuck)
            clip.rot("RightLeg", t, thigh, 0.0, 4.0 * crouch)
            clip.rot("LeftLeg", t, thigh, 0.0, -4.0 * crouch)
            clip.rot("RightStep", t, knee, 0.0, 0.0)
            clip.rot("LeftStep", t, knee, 0.0, 0.0)
            reach = 55.0 * dive * (1.0 - roll) if sign < 0 or axis == "z" else 25.0 * dive * (1.0 - roll)
            arm = reach + 45.0 * tuck + 10.0 * crouch * roll
            clip.rot("RightArm", t, arm, -15.0 * tuck, 8.0 + 10.0 * tuck)
            clip.rot("LeftArm", t, arm, 15.0 * tuck, -8.0 - 10.0 * tuck)
            clip.rot("RightHand", t, 20.0 * crouch + 80.0 * tuck, 0.0, 0.0)
            clip.rot("LeftHand", t, 20.0 * crouch + 80.0 * tuck, 0.0, 0.0)
        clips.append(clip)
