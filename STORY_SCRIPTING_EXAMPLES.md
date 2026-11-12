# SME — Story Scripting Examples

A cookbook for SME 2, one construct at a time, then a full story walked through.

SME describes **logic**: what happens when the player does something. What an NPC or an item *is* — model,
stats, behaviour, equipment — is set in the visual editors; a script only reacts to events.

Old scripts keep working. Forms marked *old* still compile and produce a warning that shows the new spelling.

## Story and variables

```sme
story my_story {
    var village.reputation = 0        // shared by everyone in the world
    var player.has_met_guard = false  // names starting with "player." are stored per player
}
```

Story variables are saved with the world. Assign them directly:

```sme
village.reputation += 1
player.has_met_guard = true
```

`set village.reputation += 1` is the old spelling of the same thing.

Inside a handler, `let` makes a temporary value that lives until the handler ends:

```sme
let power = 2 + player.level / 10
```

## Expressions

Arithmetic `+ - * / %`, comparisons `== != > < >= <=`, logic `and or not` (also `&& || !`), parentheses.

```sme
if player.health < 10 and not player.sneaking { ... }
let total = (base + bonus) * 2
```

- `7 / 2` is `3.5`, `8 / 2` is `4` — division never silently drops the fraction.
- `"text" + 5` joins into `"text5"`.
- Durations are numbers of ticks: `2s` is `40`, `1m` is `1200`.

Braces inside a string insert a value:

```sme
player.message("У тебя {player.count("emerald")} изумрудов, репутация {village.reputation}")
```

Write `\{` for a literal brace.

## Objects

Handlers receive the things they are about:

| Name | What it is | Where it exists |
|---|---|---|
| `player` | the player the script runs for | everywhere |
| `self` | this NPC | `npc` handlers |
| `attacker` | who hit or killed the NPC | npc `on hit`, `on death` |
| `item` | the item being used | `item` handlers |
| `target` | who was hit | item `on hit` |
| `world` | time, day, weather | everywhere |

Properties are read without parentheses, actions are called with them:

```sme
if player.has("emerald", 5) {
    player.take("emerald", 5)
    self.say("Проходи, {player.name}.")
}
target.ignite(3)
item.damage(1)
```

In the code editor, typing a dot after the name lists everything the object can do, with parameters.
Every `npc_…` command is available as a method of an NPC: `npc_move_to "guard" 1 2 3` is `self.move_to(pos(1, 2, 3))`.

Useful functions: `npc("name")`, `waypoint("id")`, `pos(x, y, z)`, `random(1, 6)`, `chance(25)`,
`nearest("zombie", 16)`, `distance(a, b)`, `quest_done("id")`, `quest_active("id")`, `min max abs floor round`.

## Control flow

```sme
if village.reputation >= 50 {
    start dialogue friendly_guard
} else if village.reputation >= 0 {
    start dialogue neutral_guard
} else {
    start dialogue hostile_guard
}

repeat 3 {
    player.play_sound("minecraft:block.note_block.bell")
    wait 10
}

while self.distance_to(player) > 3 {
    wait 1s
}
```

Parentheses around the condition and `elseif` are still accepted.

A loop that never waits is stopped after 10 000 turns with an error in the log, so it cannot freeze the game.

## Waiting

```sme
wait 2s                              // pause
wait until player.has("key", 1)      // pause until the condition becomes true
wait event quest.completed           // pause until an engine event
await self.move_to(waypoint("gate")) // start an action and wait for it to finish
```

Without `await` the action starts and the script goes on immediately. Only long actions can be awaited
(`move_to`, `move_to_waypoint`, `break_block`); the editor marks them.

## NPC logic

The NPC itself is made in the NPC Editor. The script adds reactions:

```sme
npc "storymodengine:guard" {
    on interact {
        if player.has("emerald", 5) {
            player.take("emerald", 5)
            await self.move_to(waypoint("gate"))
            start quest village_trial
        } else {
            start dialogue guard_poor
        }
    }
    on shift_interact { self.look_at_player() }
    on hit            { self.attack(attacker) }
    on death          { village.reputation -= 10 }
    on near 6         { self.say("Стой! Кто идёт?") }
}
```

- `on interact` runs when the NPC's right-click action in the editor is «Ничего»; a quick action chosen
  there (dialogue, shop…) takes priority.
- `on near 6` fires each time a player comes within 6 blocks.
- `on death` runs for the killer; if the NPC died some other way, for every player within 64 blocks.
- A condition can be attached: `on interact when player.sneaking { ... }`.

*Old:* `onInteract { }`, `onShiftInteract { }`, and `model` / `pos` / `behavior` lines inside the block.

## Item logic

```sme
item storymodengine:ring {
    cooldown 1s
    on use {
        player.heal(4)
        item.damage(1)
    }
    on hit {
        target.ignite(3)
        target.knockback(1.5)
    }
}
```

Events: `use`, `hit`, `mine`, `eat`, `tick` (`tick 20` sets how often `on tick` runs).
*Old:* `onUse { }`, `onHit { }` and so on.

## Story events

```sme
on player enters "village_gate" once {
    start dialogue guard_intro
}

on time 18000 {
    player.message("Наступает ночь.")
}

on quest.completed when quest_done("village_trial") {
    village.reputation += 5
}
```

Add `once` to fire a single time per player, `persistent` to remember that across restarts.

The named form is still there for when a trigger needs an id:

```sme
trigger village_entry {
    when player enters "village_gate"
    once
    run { start dialogue guard_intro }
}
```

## Dialogue

```sme
dialogue guard_intro {
    Guard: "Стой, {player.name}! Что тебе нужно в деревне?"

    choice {
        "Я пришёл с миром." {
            village.reputation += 1
            jump welcome
        }
        "Не твоё дело." when village.reputation < 10 {
            end
        }
    }

    node welcome
    gate village.reputation >= 0
    Guard: "Тогда добро пожаловать."
    end
}
```

- `Speaker: "line"` is a line; `{…}` inside inserts values.
- A choice body is ordinary statements and may end in `jump <node>` or `end`.
- `node <id>` starts a labelled part; `gate <condition>` ends the dialogue if the condition fails.
- A bare `{ ... }` block runs actions at that point.
- A dialogue runs in one step, so `wait`, `await` and `call` are not allowed inside it — start a sequence
  after the dialogue instead.

## Quest

```sme
quest village_trial {
    title "Испытание стража"
    description "Докажи, что достоин."
    prerequisite met_the_guard

    objective kill zombie 3
    objective collect emerald 5
    objective talk_to elder
    objective find_entity wolf 10       // the number is a search radius

    reward {
        item emerald 3
        xp 100
        unlock_quest next_chapter
    }
}
```

## Sequence

A reusable piece of script, started with `call`:

```sme
sequence patrol_round {
    let guard = npc("guard")
    if guard {
        await guard.move_to(waypoint("tower"))
        wait 3s
        await guard.move_to(waypoint("gate"))
    }
}
```

## Commands

Every engine command can be written as a function, with values and expressions as arguments:

```sme
give("emerald", bonus * 2)
vfx_play("storymodengine:sparks")
```

The old form with spaces takes plain values only: `give emerald 3`.

Your own mod adds commands and object members from Java:

```java
@StoryCommand("heal")
public static void heal(ServerPlayer player, int amount) { player.heal(amount); }

@SmeMember(on = "player", value = "mana", property = true)
public static long mana(FlowContext fc, ServerPlayer self) { return Mana.of(self); }
```

## A full story

```sme
story village {

    var village.reputation = 0
    var player.has_met_guard = false

    npc "storymodengine:guard" {
        on near 6 {
            if not player.has_met_guard {
                player.has_met_guard = true
                start dialogue guard_intro
            }
        }
        on interact {
            if quest_done("village_trial") {
                self.say("Рад тебя видеть, {player.name}.")
            } else {
                start dialogue guard_intro
            }
        }
        on hit {
            village.reputation -= 1
            self.attack(attacker)
        }
    }

    dialogue guard_intro {
        Guard: "Стой! Что тебе нужно в нашей деревне?"
        choice {
            "Я пришёл с миром." when village.reputation >= 0 {
                village.reputation += 1
                start quest village_trial
                jump farewell
            }
            "Не твоё дело." {
                village.reputation -= 1
                end
            }
        }
        node farewell
        Guard: "Тогда докажи это делом."
        end
    }

    quest village_trial {
        title "Испытание стража"
        description "Убей трёх зомби у ворот."
        objective kill zombie 3
        reward {
            item emerald 3
            xp 100
        }
    }

    on quest.completed when quest_done("village_trial") {
        village.reputation += 5
        wait 3s
        player.message("Репутация в деревне: {village.reputation}")
    }
}
```
