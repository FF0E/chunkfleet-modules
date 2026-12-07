# Blueprints

One folder per server, each a blueprint whose `role` says what it is for: `proxy`, `lobby` or `mode`.

- [velocity/](velocity/): the Velocity proxy.
- [lobby/](lobby/): the Pumpkin lobby.
- [smp/](smp/): the Paper SMP, a kept survival world.
- [paper-mode/](paper-mode/) and [pumpkin-mode/](pumpkin-mode/): templates to copy for a new mode on Paper or Pumpkin. Each is also a minimal mode, one round per instance, which serves as the network's test mode on demand.

The game modes are the blueprints with the role `mode`, which the lobby's menu lists by the settings `menu-label`, `menu-icon` and `menu-order`.

## A new mode

1. Copy the template of its platform to `blueprints/<mode>/`, such as `blueprints/bedwars/`, and rename it as the template's README says.
2. Write the mode's rules in the plugin, and give the blueprint its settings and menu entry. Set the version to 1.0.0 once it is a real mode.
3. Build and import it as the [deploy runbook](../docs/deploy.md#upgrades) says, then create its component.

A fresh mode (`kept = false`) runs on demand: its component's `ready` sets how many instances wait for players, 0 by default, and `instances` the most at once, 1 by default ([modes on demand](https://github.com/FF0E/chunkfleet/blob/main/docs/panel.md#modes-on-demand)). A fresh Paper instance takes about 22 s to start, since it patches Mojang's server and makes a new world, and a Pumpkin one 3 to 5 s, so a mode whose players should not wait keeps one ready.

## Choosing the platform

Paper and Purpur run every Paper plugin, LuckPerms and Grim included. Pumpkin starts in seconds and needs far less memory, but runs none of those, has op levels only, and takes plugins written for it in Rust. Its world format is its own, so a world does not move between Pumpkin and Paper or Purpur as it is.

## Every Paper mode

- **No connection throttle:** `bukkit.yml`'s `connection-throttle` is `-1`. Behind Velocity every login comes from Velocity's address, and Paper refuses a second login from one address within 4 s unless it is a loopback address, so on another machine than Velocity players who arrive together are refused.
- **Nothing in a dimension's folder:** Paper 26.3 refuses to start when the nether's folder exists before Paper makes the nether, and the agent writes a blueprint's files before every start, the first included. World settings go in `config/paper-world-defaults.yml`, for every world.
- **LuckPerms with few connections:** a pool of 2 to 4 instead of its 10, so many instances do not exhaust the database.
- **Mojang's server pinned** in a fresh mode, as the [Paper mode template](paper-mode/) does, since a fresh instance would otherwise fetch it from Mojang at every start.
