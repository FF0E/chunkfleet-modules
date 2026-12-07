# Pumpkin lobby

Where every player lands: a void world with a small stone platform and a compass that opens a menu of the game modes. There is no fallback server, so while the lobby is down nobody can join.

- **Platform:** Pumpkin 0.2.2+26.3-26.60, the plain x86-64 build `pumpkin-X64-Linux`, pinned in `blueprint.toml`. It runs on every x86-64 CPU and needs glibc, but no Java. It accepts Minecraft 26.3 clients only.
- **Port:** the next free one of its machine's range, on the address where Velocity dials it, so only Velocity reaches it.

## Changes from the defaults

| Setting | Default → ours | Why |
|---|---|---|
| `[networking.java] address` | `0.0.0.0:25565` → `{{bind}}` | The panel fills in the address where Velocity dials the lobby and its port, so only Velocity reaches it |
| `[networking.proxy] enabled` and `[networking.proxy.velocity] enabled` | `false` → `true` | Velocity modern forwarding |
| `[networking.proxy.velocity] secret` | `""` → `"{{forwarding-secret}}"` | The proxy's forwarding secret from the panel. While it is empty, Pumpkin refuses every login |
| `[networking.bedrock] enabled` | `true` → `false` | UDP 19132 and LAN discovery on 7551 would let Bedrock players skip the proxy |
| `view_distance` and `simulation_distance` | `16` and `10` → `2` and `2` | The minimum, so each player loads 25 chunks instead of 1,089 |
| `allow_nether` and `allow_end` | `true` → `false` | Two unused worlds are not loaded |
| `[world] lighting` | `"default"` → `"full"` | Skips the light engine; always bright |
| `[player_data] save_player_data` | `true` → `false` | No disk writes, and every join starts at spawn with the compass |
| `[advancement] save_advancements` | `true` → `false` | No advancement files |
| `[recipe] send_recipes` | `true` → `false` | No recipe book on join |
| `default_gamemode` | `"Survival"` → `"Adventure"` | No block breaking or placing, without plugin code |
| `[pvp] enabled` | `true` → `false` | No fighting in the lobby |
| `[telemetry] enabled` | `true` → `false` | No heartbeat to pumpkinmc.org every 5 minutes |
| `[update_checker] enabled` | `true` → `false` | Versions are pinned in the repository |
| `[server_links] enabled` | `true` → `false` | The default puts Pumpkin's GitHub bug report link in the pause menu |
| `[plugins.overrides.lobby] allowed_permissions` | none → the shared base's `http.outbound`, `sys.env.AGENT_URL` and `sys.env.AGENT_TOKEN` | Pumpkin started without a terminal, as under the agent, skips a plugin whose permissions nobody approved |

## The lobby plugin

`plugins/lobby.wasm` makes the void world with its 17 by 17 platform and runs the compass menu. It is built from the Rust source in this folder, so it is not in git, and the blueprint packs it from the build. It compiles in [Chunkfleet's base](https://github.com/FF0E/chunkfleet/blob/main/base/README.md#on-pumpkin), so the instances page shows the lobby's status and players and its console page takes console lines. On a stop the base reports 0 players at once, since the lobby has nowhere to send them.

The menu lists the game modes of the panel's [menu view](https://github.com/FF0E/chunkfleet/blob/main/docs/local-api.md#the-menu-view) as it is when the player opens it: one chest row, so the first nine, by their `menu-order`, then name. Each shows its `menu-icon` (paper when it has none), its `menu-label`, and its state and players. A click sends the player to the mode's component through Velocity, which picks the instance.

## Blueprint

[blueprint.toml](blueprint.toml) holds the pinned binary as a download marked executable, `plugins/lobby.wasm` from the Rust build, and `./pumpkin` as the start line. It declares no settings of its own: `pumpkin.toml` gets `{{bind}}` and the proxy's `{{forwarding-secret}}`, so without a proxy component the lobby does not start. The plugin takes the blueprint's version, 0.3.1.

## Traps

- Pumpkin's plugin API is marked very early and may change, so every Pumpkin upgrade means rebuilding and testing the plugin. The menu opens on `PlayerItemConsumeEvent`, which 0.2.2 fires once per right click with any item; check that after an upgrade.
- On a config error Pumpkin falls back to full defaults: it listens on 0.0.0.0:25565 with the proxy off, which on one machine is Velocity's public port. Test every change to `pumpkin.toml` on a test machine first.
- Pumpkin rewrites `pumpkin.toml` only when keys are missing, so our file, and the secret the agent writes into it, stay as they are. There is no `--init-settings`: a first start writes the defaults, whose random `seed` our file keeps as `"0"`.
- `default_difficulty` never reaches the world, so use `/difficulty`. Pumpkin downloads every joining player's skin for Bedrock, even with Bedrock off.
- `/tick freeze` also stops plugin tasks, and with them the base: the server shows as not responding after 30 s, console lines no longer run, so `tick unfreeze` cannot come from the console page, and a stop waits the whole 30 s. Restart the server instead.
- `say` sends its message to the players but prints nothing on the server's console, so on the console page a `say` line shows only the agent's note.
