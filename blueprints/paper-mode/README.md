# Paper mode template

The template for a [new mode](../README.md#a-new-mode) on Paper, and the network's test mode on demand. It does the least a mode does: one round per instance.

- **Platform:** Paper 26.3 build 264, pinned in `blueprint.toml`, on the network's JDK from the panel.
- **On demand:** the blueprint is fresh (`kept = false`), so each instance starts from a new copy and its component runs on demand.
- **Port:** the next free one of its machine's range, on the address where Velocity dials it.
- **Our plugins:** Base, [Chunkfleet's base](https://github.com/FF0E/chunkfleet/blob/main/base/README.md#on-paper-and-purpur), and PaperMode, built from [src/](src/). A round starts with the first player, after which the server takes no one new, and lasts the component's `round-length` setting, 60 seconds by default, which the base hands over live. Then the plugin calls `done()`: the base moves the players to the lobby, and the panel deletes the instance. The mode's menu entry is "Paper mode" with an iron sword.
- **Mojang's server:** Paper's jar patches it at every start, and a fresh instance starts from an empty folder, so `blueprint.toml` pins it as a download at `cache/mojang_26.3.jar`, where Paper looks for it by its SHA-256, and the agent's cache keeps it. A Paper upgrade may change its name, address and SHA-256: read them from `META-INF/download-context` in the new `paper.jar`.
- **EULA:** deploying it means accepting the [Minecraft EULA](https://aka.ms/MinecraftEULA), because `eula.txt` says `eula=true`.

## Renaming a copy

Rename a copy in three places: the blueprint's `name`; the plugin's name in `src/main/resources/plugin.yml`, its jar in `build.gradle.kts` and the jar's `[[build]]` in `blueprint.toml`; and the Java package and class.

## Changes from the defaults

The same as the [SMP](../smp/README.md#changes-from-the-defaults) makes to these files:

| Setting | Default → ours | Why |
|---|---|---|
| `server.properties` `online-mode` | `true` → `false` | The proxy checks accounts, and Paper trusts Velocity's forwarding |
| `server.properties` `server-ip` and `server-port` | empty and `25565` → `{{address}}` and `{{port}}` | The address where Velocity dials the instance, and its port from its machine's range |
| `server.properties` `white-list` | `true` → `false` | Paper 26.3 turns the whitelist on in a new file, which would refuse every player |
| `bukkit.yml` `connection-throttle` | `4000` → `-1` | Every login comes from Velocity's address, and waiting players arrive together ([every Paper mode](../README.md#every-paper-mode)) |
| `config/paper-global.yml` `proxies.velocity.enabled` and `secret` | `false` and `''` → `true` and `'{{forwarding-secret}}'` | Velocity modern forwarding, with the proxy's forwarding secret from the panel |
| `config/paper-global.yml` `update-checker.enabled` | `true` → `false` | Versions are pinned in `blueprint.toml` |
| `plugins/bStats/config.yml` `enabled` | `true` → `false` | No metrics. The install ID is stored as zeros |
| `eula.txt` `eula` | `false` → `true` | Paper starts only with the EULA accepted |
