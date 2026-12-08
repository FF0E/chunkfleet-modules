# Paper SMP

A plain survival world behind the proxy, the network's first game mode, which players reach through the SMP entry of the lobby menu.

- **Platform:** Paper 26.3 build 264, pinned in `module.toml`, on the network's JDK from the panel.
- **Port:** the next free one of its machine's range, on the address where Velocity dials it, so only Velocity reaches it.
- **Our plugin:** Smp, built from [src/](src/) and packed as `plugins/Smp.jar`. For now it only starts [Chunkfleet's base](https://github.com/FF0E/chunkfleet/blob/main/base/README.md#on-paper-and-purpur), which reports the SMP's status, sets its player limit live, runs console lines, and sends the players to the lobby before a stop.
- **Other plugins:** LuckPerms 5.5.93 for ranks, with its data in the [database](../../README.md#2-the-database), and Grim 2.3.75-f319e16 for anti cheat, pinned in `module.toml`.
- **EULA:** deploying this server means accepting the [Minecraft EULA](https://aka.ms/MinecraftEULA), because `eula.txt` says `eula=true`. Paper does not start otherwise.

## Changes from the defaults

| Setting | Default → ours | Why |
|---|---|---|
| `server.properties` `online-mode` | `true` → `false` | The proxy checks accounts, and Paper trusts Velocity's forwarding |
| `server.properties` `server-ip` | empty → `{{address}}` | The panel fills in the address where Velocity dials the SMP, so only Velocity reaches it |
| `server.properties` `server-port` | `25565` → `{{port}}` | The SMP's own port from its machine's range |
| `server.properties` `white-list` | `true` → `false` | Paper 26.3 turns the whitelist on in a new file, which would refuse every player |
| `server.properties` `management-server-secret` | random → empty | No per install value in git. The management server stays off |
| `bukkit.yml` `connection-throttle` | `4000` → `-1` | Every login comes from Velocity's address ([every Paper mode](../README.md#every-paper-mode)) |
| `config/paper-global.yml` `proxies.velocity.enabled` | `false` → `true` | Velocity modern forwarding |
| `config/paper-global.yml` `proxies.velocity.secret` | `''` → `'{{forwarding-secret}}'` | The proxy's forwarding secret from the panel |
| `config/paper-global.yml` `update-checker.enabled` | `true` → `false` | Versions are pinned in `module.toml` |
| `config/paper-world-defaults.yml` `anticheat.anti-xray` `enabled`, `hidden-blocks` and `max-block-height` | `false`, Paper's list and `64` → `true`, the same list plus `ancient_debris`, `nether_gold_ore` and `nether_quartz_ore`, and `128` | Xray clients see stone in place of ores enclosed in rock, with engine mode 1, the cheapest ([Paper's guide](https://docs.papermc.io/paper/anti-xray)). Set here for every world, with the guide's nether ores and height, since a file in the nether's own folder stops Paper's first start |
| `plugins/bStats/config.yml` `enabled` | `true` → `false` | No metrics. The install ID is stored as zeros |
| `plugins/LuckPerms/config.yml` `storage-method` | `h2` → `mariadb` | Every server shares one database, so a change made anywhere reaches all of them |
| `plugins/LuckPerms/config.yml` `data.address`, `database`, `username` | `localhost`, `minecraft`, `root` → `'{{db-address}}'`, `luckperms`, `'{{db-user}}'` | The game database's address from the panel, LuckPerms' own database, and this component's own database user |
| `plugins/LuckPerms/config.yml` `data.password` | `''` → `'{{db-password}}'` | The component's secret setting |
| `plugins/LuckPerms/config.yml` `maximum-pool-size` and `minimum-idle` | `10` and `10` → `4` and `4` | Game instances keep few database connections, so many of them do not exhaust the database |
| `plugins/LuckPerms/config.yml` `auto-install-translations` | `true` → `false` | It downloads and updates translation files without a pin. Messages stay in English |
| `plugins/LuckPerms/config.yml` `auto-op` | `false` → `true` | Admins become operators through `luckperms.autoop` ([ranks](../../README.md#6-ranks)), as LuckPerms recommends over `*`, which would also turn on switches that plugins keep off for operators, such as Grim's exemption from its checks. `/op` and `/deop` no longer work |
| `plugins/GrimAC/config.yml` `check-for-updates` | `true` → `false` | Versions are pinned in `module.toml` |
| `eula.txt` `eula` | `false` → `true` | Paper starts only with the EULA accepted |

## Module

[module.toml](module.toml) holds the pinned jars as downloads, `Smp.jar` as a build, and Paper's start line with the network's `{{java}}`, the heap from the memory setting (4096 MB by default) and no other flags, as Paper's docs suggest. Its settings are `max-players`, which no file uses, so the base sets the player limit from it live (`server.properties` keeps 20 until then); `menu-label` and `menu-icon`, the SMP's entry in the lobby menu ("SMP" with a grass block), which no file uses either; and the database user and password, both secret, which fill placeholders and so apply at the next start. The config files also get `{{address}}`, `{{port}}`, the database's address and the proxy's forwarding secret, so without a proxy component the SMP does not start. On its first start, Paper downloads the Minecraft server from Mojang, and LuckPerms and Grim download a few libraries, checked against checksums they carry.

## Traps

- LuckPerms keeps `server: global`. Set `server: smp` before granting permissions for this server only.
- Grim's bundled PacketEvents changes a final field, which Java 27 warns about and a later Java will block, so check Grim before each Java upgrade.
- A console line sent while Paper starts waits until the start ends and can then fail, as `say` did right after "Done". Send console lines once the server is up.
