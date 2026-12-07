# Creatures

A Paper plugin with legged creatures animated by code. Each foot stays planted until the body has moved too far from it, then steps on an arc to a new spot on the real terrain, and every leg bends to reach its foot. There is one creature type, the hexbot. It rides an invisible vanilla mob and is drawn with display entities.

It uses only the Paper API, so it runs on Paper and Purpur. Creatures are not saved: they disappear on restart, and with their driver when it dies or its chunk unloads. Hitting a creature hits its driver, which drops nothing.

## Build and install

Build with `./gradlew build` in the [repository's root](../..). Copy `build/libs/creatures-<version>.jar` into the server's `plugins/` folder and restart.

## Commands

All commands need the permission `creatures.admin`, which operators have by default.

| Command | What it does |
|---|---|
| `/creature spawn <type> [count]` | Spawns where you stand |
| `/creature come` | Every creature walks to you through vanilla pathfinding |
| `/creature clear` | Removes every creature |
| `/creature reload` | Re-reads `config.yml`. Creatures already spawned keep their old settings. |

## Config

`config.yml` is documented line by line. The main keys:

| Key | What it does |
|---|---|
| `renderer` | `blocks` draws every model piece as a block display. `items` draws each body part as one item display and writes a resource pack that players need. |
| `straighten-skewed` | With `items`, draws skewed pieces straight: fewer displays, but those plates come out flat. |
| `update-interval` | Ticks between display updates. The client interpolates in between. |
| `look-culling` | Skips body part updates while nobody is near or looking at a creature. |
| `types` | One section per creature type: driver mob, speed, body height, models, stepping and legs. |

Models are BDEngine `/summon` commands in `models/NAME.txt`. A file with the same name in `plugins/Creatures/models/` replaces the bundled one. A new type is a new section under `types`.

## How it works

- **Driver.** An invisible, silent vanilla mob carries the hitbox, health, damage and pathfinding. With `driver-ai: false` its goals are removed so it only moves when told to.
- **Rig** (`core/Rig.java`). The body follows the driver, eases to its heading, rests at a set height above the planted feet and tilts with them. A foot steps when it drifts past the trigger radius, but only while no leg of the other gait group is in the air. Landing spots come from a downward ray cast. Each leg is solved with FABRIK.
- **Renderer** (`DisplayRenderer.java`). Every display rides one invisible root display at the body. Only displays whose transformation changed send an update, so a standing creature is silent.
- **Resource pack** (`core/ItemModelPack.java`, only with `renderer: items`). At startup and on reload the plugin writes `plugins/Creatures/resource-pack.zip` and logs its SHA-1. Players need these files or they see missing models. Everything sits under the `creatures` namespace, so the files merge into another pack.

The classes in `core/` are plain Java without server calls, so the tests in `src/test/java` run without a server. The rest is the Paper side: the plugin class, the command, the listener, the creature types from config and the display renderer. To profile, use the spark profiler that Paper bundles.

## Cost

With `renderer: blocks`, the default, a hexbot is 130 block displays on one root, updated every 2 ticks. A walking hexbot costs about 0.4 ms of main thread per tick and 1,330 packets (73 KB) per second for each player in range. With look culling, a viewer turned away from 4 walking hexbots gets 1.2 KiB/s instead of 284.

With `renderer: items`, each model file becomes one item built from vanilla block models, and the pieces it cannot draw exactly (skewed plates, the lit eye) stay block displays, so a hexbot is 25 item displays and 24 block displays. Ten walking hexbots without look culling then send one viewer 257 KB/s instead of 733, for 1.8 ms of tick time instead of 4.3; with `straighten-skewed: true`, 26 displays, 112 KB/s and 0.85 ms. To switch it on, add the pack's files to the network's resource pack, then set `renderer: items`.

## Next

In order: view the item renderer in the [test client](../../tools/test-client/); rebuild the hexbot's 8 skewed plates from unskewed pieces in BDEngine, since pieces inside an item cost no entities (26 displays with the curves kept); move the root only every few blocks; chains, such as snakes and tentacles; and an API so game modes spawn and steer creatures. The spider's animated eye and light colours come later. One oddity to check: `/creature clear` found no creatures right after a console spawn with no player online, likely because the driver unloaded with its chunk.

## Traps

- Display entities cost per moving piece per viewer: about 39 bytes per changed part per update, to every player within 128 blocks. So pieces stay few, ride one root entity, and update every 2 ticks with interpolation; frames of 3 ticks made planted feet slide.
- Entities cost server time even unseen, about 0.7 µs each per tick, and spawning 4,000 at once caused a tick of 136 ms, so large groups spawn over several ticks.
- A teleport carries the passengers along, and the server repositions each of them, so moving the roots took 20% of the main thread's time; move them as rarely as possible.
- Call `setInterpolationDelay(0)` on every update, and give transforms as parts, not as a matrix. A new display is invisible on its first tick, so set everything in the spawn consumer.
- A culling box of 0, the default, means never culled. Clients draw displays to 64 blocks by default, while the server tracks them to 128.
- In 26.3 a block display's `block_state` is a string such as `"minecraft:observer[facing=south]"`; the `{Name:...}` form fails. Teleport and transformation interpolation drift apart ([MC-295859](https://bugs.mojang.com/browse/MC/issues/MC-295859)), which setting both durations to 1 works around.
- The Paper API cannot send different metadata to different players, so the look check works per creature. Display transforms cannot skew, and item model names must be lowercase.

## Credits

The hexbot models (torso, base, femur, tibia and tip) and the stepping approach come from [minecraft-spider](https://github.com/TheCymaera/minecraft-spider) by TheCymaera. Its license allows commercial and non commercial use, asks no attribution (appreciated) and forbids reselling without substantial changes. The code here is new.
