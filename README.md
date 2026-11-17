# StoryModEngine

A storytelling and gameplay engine for Minecraft Forge 1.20.1. It turns Minecraft into a place where you
build stories: NPCs with models and behaviour, dialogues, quests, cutscenes, visual effects and the logic
that ties them together, all made in an editor that runs inside the game.

StoryModEngine is an engine layer, not a content mod. On its own it adds no story to your world; it gives
you and other mods the tools to make one.

> **Early access (0.1.0-ea).** The engine is usable and tested, but it is not a finished 1.0 release yet:
> features, editor layouts and file formats may still change between versions. Keep a copy of your
> `SME Project` folder before updating.

## What is inside

- **In-game editor** (F7): place actors, edit assets, browse content, undo/redo, prefabs.
- **Models**: glTF/GLB with PBR materials, skeletal animation, GPU instancing.
- **NPCs**: templates made in the NPC Editor, navigation, equipment, inventories.
- **SME scripting language**: event-driven story logic with a built-in code editor, completion and live reload.
- **Dialogues, quests, triggers** described declaratively and compiled to one execution graph.
- **Cutscenes**: timeline with camera, actors, curves, depth of field and video.
- **VFX**: particle effects with an emitter/sub-emitter editor, soft particles, GPU simulation where available.
- **UI**: custom OpenGL UI toolkit and a UI Designer (F8) for vanilla screens and the HUD.
- **Replays**: record gameplay (F9) and reuse takes in cutscenes.

## Installation

1. Install **Minecraft Forge 1.20.1** (47.x).
2. Put `storymodengine-0.1.0-ea-all.jar` into the `mods` folder.

That is all. Kotlin and the other libraries the engine uses are bundled in the jar, so
**Kotlin for Forge is not required** (it can stay installed if other mods need it). Oculus/Iris shader
support is built in and switches on by itself when Oculus is installed.

The engine is needed on both the client and the server.

### Network access

Video playback uses FFmpeg. To keep the jar small, the FFmpeg libraries for your system (about 20–30 MB)
are **downloaded once, the first time a video is played**, from Maven Central
(`repo1.maven.org`), checked against a SHA-256 checksum, and cached in `sme_cache/natives/ffmpeg`.
Nothing else is downloaded and no data is sent anywhere. You can turn the download off in
*Engine settings → Video*; videos then stay unavailable until FFmpeg is installed.

## Quick start

1. Open a world (creative, operator rights) and press **F7** to open the editor.
2. Your work is saved into the `SME Project` resource pack inside the game folder
   (`resourcepacks/SME Project`), so a story can be shared as an ordinary resource/data pack.
3. Create an NPC template in the NPC Editor, place it with *Place Actors*, then add logic in a
   `.sme` script (`data/<namespace>/storymodengine/stories/`):

```sme
story village {
    var player.has_met_guard = false

    npc "storymodengine:guard" {
        on interact {
            if player.has("emerald", 5) {
                player.take("emerald", 5)
                self.say("Welcome, {player.name}.")
                start quest village_trial
            } else {
                self.say("Bring five emeralds.")
            }
        }
        on near 6 when not player.has_met_guard {
            player.has_met_guard = true
            self.say("Halt! Who goes there?")
        }
    }

    quest village_trial {
        title "The guard's trial"
        description "Defeat three zombies at the gate."
        objective kill zombie 3
        reward {
            item emerald 3
            xp 100
        }
    }
}
```

Commands live under `/sme` and need operator rights (permission level 2).

Test, self-test and demo commands (`/sme eventtest`, `/sme script test`, `/sme async stresstest` and similar) are
hidden in release builds. To enable them, create `config/storymodengine/dev.json` with `{"devCommands": true}`
or start the game with `-Dstorymodengine.devCommands=true`, then restart.

## For mod developers

Other mods can add story commands and script members from Java. First hook the engine into your mod once,
from the mod constructor, so it scans your jar for its annotations:

```java
@Mod("mymod")
public class MyMod {
    public MyMod() {
        EngineBootstrap.init(FMLJavaModLoadingContext.get().getModEventBus());
    }
}
```

`EngineBootstrap` is in `com.dimalab.storymodengine.common.core`. Then annotate static methods:

```java
@StoryCommand("heal")
public static void heal(ServerPlayer player, int amount) { player.heal(amount); }

@SmeMember(on = "player", value = "mana", property = true)
public static long mana(FlowContext fc, ServerPlayer self) { return Mana.of(self); }
```

Use the Java-facing API. The engine's Kotlin runtime is relocated inside the jar, so Kotlin types in
engine signatures are not meant to be shared with other mods.

## Building from source

Requires JDK 17.

```bash
./gradlew compileJava --rerun build -x test
```

The release jar is `build/libs/storymodengine-0.1.0-ea-all.jar`. Close the game before running Gradle, and do not
use `clean` builds (they break the Mixin refmap remapping in this setup).

## Known limitations

- The editor interface is in Russian in this early access build; an English translation is planned for a later version.
- Parallax occlusion mapping is not supported under shader packs.

## License

MIT, see [LICENSE.txt](LICENSE.txt). Third-party notices are in
`src/main/resources/META-INF/licenses/THIRD-PARTY-NOTICES.txt`.

The player models `player_model.gltf` and `player_model_slim.gltf` are not covered by the MIT License. They come
from [HollowEngine](https://github.com/BMProjects-Development/HollowEngine) by HollowHorizon and are licensed under
[CC BY-NC-SA 4.0](https://creativecommons.org/licenses/by-nc-sa/4.0/): no commercial use, and adapted versions must
be shared under the same license.
