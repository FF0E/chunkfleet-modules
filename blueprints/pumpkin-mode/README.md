# Pumpkin mode template

The template for a [new mode](../README.md#a-new-mode) on Pumpkin, and the network's test mode on demand. It does the least a mode does: one round per instance.

- **Platform:** Pumpkin 0.2.2+26.3-26.60, the plain x86-64 build, pinned in `blueprint.toml` as for the [lobby](../lobby/). It accepts Minecraft 26.3 clients only.
- **On demand:** the blueprint is fresh (`kept = false`), so each instance starts from a new copy and its component runs on demand.
- **Port:** the next free one of its machine's range, on the address where Velocity dials it.
- **Memory:** 512 MB. With one test player it held about 200 MB of its own memory and 75 MB of its program, but the test client's view distance of 6 chunks loads less than most players do, since Pumpkin follows each client's own setting up to the server's.
- **The plugin:** `plugins/pumpkin-mode.wasm`, built from the Rust source in this folder with [Chunkfleet's base](https://github.com/FF0E/chunkfleet/blob/main/base/README.md#on-pumpkin) compiled in, so it is not in git. A round starts with the first player, after which the server takes no one new, and lasts the component's `round-length` setting, 60 seconds by default, which the base hands over live. Then the plugin calls `done()`: the base moves the players to the lobby, and the panel deletes the instance. The mode's menu entry is "Pumpkin mode" with a carved pumpkin.

## Renaming a copy

Rename a copy in three places: the blueprint's `name`; the crate's name in `Cargo.toml` and `Cargo.lock`, with the `[[build]]` paths in `blueprint.toml`; and the plugin's name in `src/lib.rs`, with its `[plugins.overrides.<name>]` in `files/pumpkin.toml`, which approves the base's permissions, since Pumpkin started without a terminal skips a plugin whose permissions nobody approved.

## Changes from the defaults

Only what every mode needs; the game settings keep Pumpkin's defaults, for each mode to choose:

| Setting | Default → ours | Why |
|---|---|---|
| `[networking.java] address` | `0.0.0.0:25565` → `{{bind}}` | The address where Velocity dials the instance, and its port, so only Velocity reaches it |
| `[networking.proxy] enabled` and `[networking.proxy.velocity] enabled` | `false` → `true` | Velocity modern forwarding |
| `[networking.proxy.velocity] secret` | `""` → `"{{forwarding-secret}}"` | The proxy's forwarding secret from the panel |
| `[networking.bedrock] enabled` | `true` → `false` | UDP 19132 and LAN discovery on 7551 would let Bedrock players skip the proxy |
| `[server_links] enabled` | `true` → `false` | The default puts Pumpkin's GitHub bug report link in the pause menu |
| `[plugins.overrides.pumpkin-mode] allowed_permissions` | none → the shared base's `http.outbound`, `sys.env.AGENT_URL` and `sys.env.AGENT_TOKEN` | Pumpkin started without a terminal, as under the agent, skips a plugin whose permissions nobody approved |
| `[update_checker] enabled` | `true` → `false` | Versions are pinned in the repository |
| `[telemetry] enabled` | `true` → `false` | No heartbeat to pumpkinmc.org every 5 minutes |
