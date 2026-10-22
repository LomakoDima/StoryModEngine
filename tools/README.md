# tools

## animgen

Generates `src/main/resources/assets/storymodengine/storymodengine/animations/player_vanilla.smeanim`.

- `gen_vanilla_anims.py` is the entry point. It builds the vanilla-equivalent clips and imports the other modules.
- `skeletal_clips.py` holds locomotion, swim, trident, rowing, crouch, death, respawn and dodge clips.
- `bow_clips.py` holds the bow draw clips.
- `ground.py` grounds clips against the real mesh of `player_model_slim.gltf`.
- `bow_fit.py` and `bow_solve2.py` are the forward-kinematics helpers that solved the keys in `bow_clips.py`. The generator does not need them.

Regenerate the shipped library in place:

```bash
python tools/animgen/gen_vanilla_anims.py
```

Write to another directory, for example to diff against the shipped file:

```bash
python tools/animgen/gen_vanilla_anims.py build/animgen
```

Run `bow_solve2.py` from `tools/animgen`. It writes `bow_keys.json` there.

### Locomotion clips

`loco_clips.py` generates `player_locomotion.smeanim`, the clip library of the ALS humanoid preset (`storymodengine:als_humanoid`):
- directional walk, run, sprint and crouch cycles;
- starts, stops and pivots;
- turns in place, air, landing and mantle clips.

It does not need the other modules.

Leg poses are solved by two-bone IK from planned foot positions. Planted feet stay fixed in the world, and shin corners are kept on the floor. Each clip carries `meta`:
- `speed` and `stride`;
- `footL_down` and `footR_down` markers;
- `footLockL`, `footLockR` and `distance` curves.

```bash
python tools/animgen/loco_clips.py
```

## animcheck

Offline Java checks that run against the compiled engine classes without a jar or a game client.

Compile the engine first. Do not run Gradle while the Minecraft dev client is open.

```bash
./gradlew compileKotlin compileJava processResources --offline
```

`AnimLibCheck` checks the clip library against both player models:

```bash
python tools/animcheck/run_nojar.py AnimLibCheck
```

`GroundCheck` samples each named clip at 49 phases on `player_model_slim`, prints the lowest mesh point every fourth phase and prints `GROUND OK` when every sample stays between -0.12 and +0.15:

```bash
python tools/animcheck/run_nojar.py GroundCheck dodge_forward dodge_back dodge_left dodge_right death_fall respawn_rise crouch_idle
```

`LocoCheck` checks the ALS preset and `player_locomotion.smeanim`:
- blend-space weights;
- that every state, sample and expression resolves on both player models;
- humanoid roles and sync markers;
- planted-foot slide on the Java forward kinematics;
- distance-matching round trips;
- `TwoBoneIk` against the old first-person formula, plus knee direction;
- inertialization decay;
- mantle paths.

It prints `LOCO OK` when all checks pass:

```bash
python tools/animcheck/run_nojar.py LocoCheck
```

`IkCheck` runs the real `LegIk` with the ALS preset over synthetic terrain, once with foot IK and once without.

Scenarios:
- idle;
- walk;
- run forward, sideways and backward;
- stair blocks and deep terraces;
- one foot on a slab;
- standing on an edge;
- start and stop.

For each scenario it reports:
- knee and thigh jerk (second difference per frame);
- planted feet hanging above or sinking into their support;
- planted-foot slide.

Pass a scenario name with `+` or `-` (for example `walk_stairs+`) to print a per-frame trace of that run:

```bash
python tools/animcheck/run_nojar.py IkCheck
```

`run_nojar.py` uses `JAVA_HOME` when set, otherwise `C:/Program Files/Java/jdk-17`. It reads the classpath from `build/classpath/runClient_minecraftClasspath.txt` and the Gradle cache, and compiles each check into `tools/animcheck/out`.
