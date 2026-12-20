# Velocity proxy

The network's front door. Every player connects here, and Velocity sends them on to the lobby and the game modes.

- **Platform:** Velocity 4.3.1 build 45, pinned in `module.toml`.
- **Port:** its `bind` setting, 0.0.0.0:25565 by default, the only public port.
- **Online mode:** on, from its `online-mode` setting, so Velocity checks every account with Mojang. Only a test network sets it to false, for the offline [test client](../../tools/test-client/), since without it anyone could join as anyone.
- **Our plugin:** Proxy, built from [src/](src/) with the Velocity layer of [Chunkfleet's base](https://github.com/FF0E/chunkfleet/blob/main/base/README.md#on-velocity), and packed as `plugins/Proxy.jar`. It routes the players, reports Velocity's players to the panel, runs console lines, and raises a notice when Velocity cannot connect to a server or a server refuses a login. It takes the module's version, and its id is `proxy`, since Velocity registers itself as the plugin `velocity`.
- **Other plugins:** LuckPerms 5.5.93 for ranks and LibertyBans 1.2.0-M1 for bans and mutes, pinned in `module.toml`, with their data in the [database](../../README.md#2-the-database). Velocity drops a muted player's message before it reaches a server, and since real accounts sign their messages, it also disconnects the player.

## Routing

The plugin takes Velocity's servers from the panel's [registry view](https://github.com/FF0E/chunkfleet/blob/main/docs/local-api.md#the-registry-view), so `velocity.toml` lists none. Each lobby and mode component is a server name, such as `lobby` or `smp`, and so is each running instance, such as `smp-1`. A player sent to a component, by the lobby menu or `/server`, goes to one of its instances that takes players: the fullest for a mode, the emptiest for a lobby, by Velocity's own player counts. The name `lobby` stands for every lobby, whatever its component is called: a player sent there, as the bases send theirs before a stop, goes to the emptiest instance of any lobby.

A player sent to a mode without such an instance waits where they are while one starts, when the mode is `starting`, or `open` for a mode on demand: the plugin tells the panel with a `demand` event, repeated every 5 s while players wait, and moves them as soon as an instance takes players, or gives up after 60 s. A mode that is `full` says so. Players join in the lobby, `/lobby` takes them there, and a player whose server stops or fails goes there too. With no instance that takes players and none to wait for, Velocity says it has no available servers. At its start the plugin waits up to 5 s for the view before Velocity opens its port, and the agent keeps the last view, so this works while the panel is away.

## Changes from the defaults

| Setting | Default → ours | Why |
|---|---|---|
| `bind` | `"0.0.0.0:25565"` → `"{{bind}}"` | The component's bind setting, 0.0.0.0:25565 by default |
| `online-mode` | `true` → `{{online-mode}}` | The component's online-mode setting, true by default, since the agent writes the file afresh at every start and a test network needs false |
| `player-info-forwarding-mode` | `"NONE"` → `"modern"` | Secure forwarding of each player's IP, UUID and skin to the backends |
| `[servers]` | example servers removed | Our plugin registers the servers from the registry view |
| `try` | `["lobby"]` → `[]` | Velocity refuses a `try` entry that `[servers]` does not list; our plugin picks the lobby instead |
| `[forced-hosts]` | examples removed | Velocity rejects forced hosts that point at removed servers |
| `kick-existing-players` | `false` → `true` | A player whose connection drops can rejoin at once |
| `plugins/bStats/config.txt` `enabled` | `true` → `false` | No metrics. The install ID is stored as zeros |
| `plugins/luckperms/config.yml` `storage-method` | `h2` → `mariadb` | Every server shares one database, so a change made anywhere reaches all of them |
| `plugins/luckperms/config.yml` `data.address`, `database`, `username` | `localhost`, `minecraft`, `root` → `'{{db-address}}'`, `luckperms`, `'{{db-user}}'` | The game database's address from the panel, LuckPerms' own database, and this component's own database user |
| `plugins/luckperms/config.yml` `data.password` | `''` → `'{{db-password}}'` | The component's secret setting |
| `plugins/luckperms/config.yml` `auto-install-translations` | `true` → `false` | It downloads and updates translation files without a pin, 35 of them at the first start. Messages stay in English |
| `plugins/libertybans/sql.yml` `rdms-vendor` | `'HSQLDB'` → `'MARIADB'` | Punishments in the shared database instead of a local file |
| `plugins/libertybans/sql.yml` `auth-details` `host`, `database`, `user` | `'localhost'`, `'bans'`, `'defaultuser'` → `'{{db-address}}'`, `'libertybans'`, `'{{db-user}}'` | As for LuckPerms |
| `plugins/libertybans/sql.yml` `auth-details` `password` | `'defaultpass'` → `'{{db-password}}'` | The component's secret setting |

## Module

[module.toml](module.toml) holds the pinned jars as downloads, our plugin as a build, and Velocity's JVM flags as the start line, with the heap from the memory setting (1024 MB by default) and without pre touch. The panel's forwarding secret goes in the `VELOCITY_FORWARDING_SECRET` environment variable, which Velocity reads before `forwarding-secret-file`, so it writes no `forwarding.secret` file. Its settings `bind`, `online-mode`, `forwarding-secret`, which the panel makes, and the database user and password each fill a placeholder, so each applies at the next start. Two more, `backend-network` and `backend-addresses`, fill none: the panel reads them to choose the [address](https://github.com/FF0E/chunkfleet/blob/main/docs/architecture.md#53-the-registry-velocity-and-the-lobby) Velocity dials for the servers on each machine, so a change needs no restart of Velocity. On their first start, LuckPerms and LibertyBans download a few libraries of their own, checked against checksums they carry, so a fresh instance needs internet once.

## Traps

- The lobby menu and the bases' drains send BungeeCord's `Connect` message, so `bungee-plugin-message-channel` stays on. Velocity silently drops a `Connect` to a server name it has not registered.
- The plugin moves the players of a server that fails to the lobby, which needs `failover-on-unexpected-server-disconnect`, on by default.
- Velocity 4 moved to Adventure 5, so some plugins written for Velocity 3 break.
- Modern forwarding needs Paper, Purpur or Pumpkin behind Velocity: a vanilla server cannot take its players.
- LibertyBans' default ban screen shows placeholder appeal lines, left as they are until the network has a name.
